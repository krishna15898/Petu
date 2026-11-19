import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch
from urllib.error import HTTPError

import play_draft as draft


class PlayDraftTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.directory = Path(temp.name)
        self.bundle = self.directory / draft.SIGNED_BUNDLE
        self.bundle.write_bytes(b"synthetic upload-signed bundle")
        self.play = Mock()
        self.active = {"name": "Currently served", "status": "completed", "versionCodes": ["1800"]}
        self.new = {"name": "Petu v2.21.0", "status": "draft", "versionCodes": ["1804"]}
        self.record = {"tag": "v2.21.0", "version_code": 1804, "version_name": "2.21.0", "package": draft.delivery.PACKAGE}

    def responses(self):
        return [{"id": "1234"}, {"releases": [{"releaseLifecycleState": "RELEASE_LIFECYCLE_STATE_PUBLISHED"}]},
                {"track": "alpha", "releases": [self.active]}, {"bundles": [{"versionCode": 1800}]},
                {"versionCode": 1804, "sha256": draft.ci.file_hash(self.bundle)},
                {"track": "alpha", "releases": [self.active, self.new]}, {"id": "1234"}]

    def save(self, track="alpha"):
        plan = draft.prepare_edit(self.play, track, self.record["version_code"])
        draft.save_draft(self.play, plan, self.record, self.directory)

    def test_latest_and_pinned_releases_use_separate_endpoints_and_reject_unpublished_tags(self):
        for requested, endpoint in [("latest", "latest"), ("v2.21.0", "tags/v2.21.0")]:
            with self.subTest(requested=requested), patch.object(draft.ci, "api", return_value={
                "tag_name": "v2.21.0", "draft": True, "prerelease": False,
            }) as api, self.assertRaisesRegex(ValueError, "stable GitHub release"):
                draft.select_release(requested, self.directory)
            api.assert_called_once_with(f"repos/{draft.delivery.REPO}/releases/{endpoint}")

    def test_preserves_live_release_and_commits_only_as_draft_without_interrupting_review(self):
        self.play.request.side_effect = self.responses()
        self.save()
        calls = self.play.request.call_args_list
        self.assertEqual(calls[5].args[:2], ("PUT", "/edits/1234/tracks/alpha"))
        self.assertEqual(calls[5].kwargs["payload"], {"track": "alpha", "releases": [self.active, self.new]})
        self.assertEqual(calls[-1].args, ("POST", "/edits/1234:commit?changesInReviewBehavior=ERROR_IF_IN_REVIEW"
                                         "&changesNotSentForReview=true", "commit testing draft"))
        self.assertEqual(calls[-1].kwargs, {})

    def test_play_can_require_omitting_review_parameter_on_the_same_draft(self):
        rejection = draft.PlayError("commit testing draft", 400,
                                    "The query parameter changesNotSentForReview must not be set.")
        self.play.request.side_effect = [*self.responses()[:-1], rejection, {"id": "1234"}]
        self.save()
        calls = self.play.request.call_args_list
        self.assertEqual(len(calls), 8)
        self.assertEqual(calls[-1].args, (
            "POST", "/edits/1234:commit?changesInReviewBehavior=ERROR_IF_IN_REVIEW", "commit testing draft",
        ))
        self.assertEqual(calls[-1].kwargs, {})

    def test_unrelated_commit_failures_are_propagated_without_retry(self):
        for status, message in [(400, "Release rejected"), (409, "Edit conflict"), (503, "Unavailable")]:
            with self.subTest(status=status):
                self.play.reset_mock()
                self.play.request.side_effect = [*self.responses()[:-1], draft.PlayError("commit", status, message)]
                with self.assertRaisesRegex(draft.PlayError, message):
                    self.save()
                self.assertEqual(self.play.request.call_count, 7)

    def test_http_errors_expose_only_a_bounded_redacted_google_message(self):
        message = "Upload rejected.\ncredential-value Bearer other-secret https://example.org/private?token=x"
        body = json.dumps({"error": {"message": message, "details": ["hidden"]}}).encode()
        for data, expected in [(body, ": Upload rejected. *** Bearer *** [URL]"), (b"<html>private</html>", "")]:
            with self.subTest(expected=expected):
                error = HTTPError("https://example.org", 400, "Bad Request", {}, io.BytesIO(data))
                with patch.object(draft, "urlopen", side_effect=error), self.assertRaises(draft.PlayError) as failure:
                    draft.Play("credential-value").request("POST", "/edits/1234:commit", "commit")
                self.assertEqual(str(failure.exception), f"Google Play commit failed (HTTP 400){expected}")

    def test_existing_draft_in_console_is_preserved(self):
        for state in ("DRAFT", "NOT_SENT_FOR_REVIEW", "IN_REVIEW"):
            with self.subTest(state=state):
                self.play.reset_mock()
                self.play.request.side_effect = [
                    {"id": "1234"}, {"releases": [{"releaseLifecycleState": f"RELEASE_LIFECYCLE_STATE_{state}"}]},
                ]
                with self.assertRaisesRegex(ValueError, "unpublished release"):
                    self.save()
                self.assertEqual(self.play.request.call_count, 2)

    def test_internal_history_uses_internal_and_writes_to_the_track_returned_by_the_edit(self):
        for edit_track in ("internal", "qa"):
            with self.subTest(edit_track=edit_track):
                self.play.reset_mock()
                responses = self.responses()
                responses[2]["track"] = responses[5]["track"] = edit_track
                self.play.request.side_effect = responses
                self.save("internal")
                calls = self.play.request.call_args_list
                self.assertEqual(calls[1].args[:2], ("GET", "/tracks/internal/releases"))
                self.assertEqual(calls[2].args[:2], ("GET", "/edits/1234/tracks/internal"))
                self.assertEqual(calls[5].args[:2], ("PUT", f"/edits/1234/tracks/{edit_track}"))
                self.assertEqual(calls[5].kwargs["payload"]["track"], edit_track)

    def test_missing_history_stops_before_upload(self):
        self.play.request.side_effect = [{"id": "1234"}, draft.PlayError("read internal release history", 404)]
        with self.assertRaisesRegex(ValueError, "HTTP 404 for /tracks/internal/releases"):
            self.save("internal")
        self.assertEqual(self.play.request.call_count, 2)

    def test_unexpected_track_cannot_redirect_upload(self):
        responses = self.responses()
        responses[2]["track"] = "production"
        self.play.request.side_effect = responses
        with self.assertRaisesRegex(ValueError, "unexpected testing track"):
            self.save("internal")
        self.assertEqual(self.play.request.call_count, 3)

    def test_existing_draft_in_edit_is_preserved(self):
        responses = self.responses()
        responses[2]["releases"].append(self.new)
        self.play.request.side_effect = responses
        with self.assertRaisesRegex(ValueError, "already has a draft"):
            self.save()
        self.assertEqual(self.play.request.call_count, 3)

    def test_refuses_production_and_a_version_already_on_the_destination(self):
        with self.assertRaisesRegex(ValueError, "closed testing"):
            self.save("production")
        self.play.request.assert_not_called()
        responses = self.responses()
        responses[2]["releases"] = [{**self.active, "versionCodes": ["1804"]}]
        self.play.request.side_effect = responses
        with self.assertRaisesRegex(ValueError, "already on Closed testing"):
            self.save()
        self.assertEqual(self.play.request.call_count, 3)

    def test_promote_verified_version_to_closed_or_open_without_upload(self):
        self.bundle.unlink()
        for track in ("alpha", "beta"):
            with self.subTest(track=track):
                self.play.reset_mock()
                responses = self.responses_for_existing_bundle(track)
                self.play.request.side_effect = responses
                with patch.object(draft, "download_apk") as verify:
                    self.save(track)
                verify.assert_called_once_with(self.play, self.directory, self.record)
                calls = self.play.request.call_args_list
                self.assertEqual(calls[1].args[1], f"/tracks/{track}/releases")
                self.assertEqual(calls[4].args[:2], ("PUT", f"/edits/1234/tracks/{track}"))
                self.assertEqual(calls[4].kwargs["payload"]["releases"], [self.active, self.new])
                self.assertEqual(len(calls), 6)

    def responses_for_existing_bundle(self, track):
        return [{"id": "1234"}, {"releases": []}, {"track": track, "releases": [self.active]},
                {"bundles": [{"versionCode": 1804}]},
                {"track": track, "releases": [self.active, self.new]}, {"id": "1234"}]

    def test_failed_verification_prevents_promotion(self):
        self.play.request.side_effect = self.responses_for_existing_bundle("beta")
        with patch.object(draft, "download_apk", side_effect=ValueError("APK identity differs")), \
                self.assertRaisesRegex(ValueError, "identity differs"):
            self.save("beta")
        self.assertEqual(self.play.request.call_count, 4)

    def test_does_not_commit_if_play_omits_live_release_or_reports_wrong_bundle(self):
        for field, index, value in (("releases", 5, [self.new]), ("sha256", 4, "0" * 64)):
            with self.subTest(field=field):
                self.play.reset_mock()
                responses = self.responses()
                responses[index][field] = value
                self.play.request.side_effect = responses
                with self.assertRaises(ValueError):
                    self.save()
                self.assertEqual(self.play.request.call_count, index + 1)

    @patch.dict(os.environ, {"PLAY_APP_SIGNING_CERT_SHA256": "b" * 64})
    def test_universal_apk_must_match_signer_and_release_identity(self):
        record = {"package": draft.delivery.PACKAGE, "version_name": "2.21.0", "version_code": 1804}

        def request(method, path, _operation, *, download=None):
            if download is None:
                return {"generatedApks": [
                    {"certificateSha256Hash": "a" * 64, "generatedUniversalApk": {"downloadId": "wrong"}},
                    {"certificateSha256Hash": "b" * 64, "generatedUniversalApk": {"downloadId": "right"}},
                ]}
            self.assertEqual(path, "/generatedApks/1804/downloads/right:download?alt=media")
            download.write_bytes(b"synthetic Play APK")

        self.play.request.side_effect = request
        with patch.object(draft.delivery, "apk_info", return_value=record), \
                patch.object(draft.delivery, "tools", return_value=self.directory), \
                patch.object(draft.delivery, "run", return_value="Signer #1 certificate SHA-256 digest: " + "c" * 64):
            with self.assertRaisesRegex(ValueError, "APK signature differs"):
                draft.download_apk(self.play, self.directory, record)
        self.assertFalse((self.directory / "SHA256SUMS").exists())
