import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch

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

    def responses(self):
        return [{"id": "1234"}, {"releases": [{"releaseLifecycleState": "RELEASE_LIFECYCLE_STATE_PUBLISHED"}]},
                {"track": "alpha", "releases": [self.active]}, {"bundles": [{"versionCode": 1800}]},
                {"versionCode": 1804, "sha256": draft.ci.file_hash(self.bundle)},
                {"track": "alpha", "releases": [self.active, self.new]}, {"id": "1234"}]

    def save(self, track="alpha"):
        draft.save_draft(self.play, track, "v2.21.0", 1804, self.bundle)

    def test_preserves_live_release_and_commits_only_as_draft_without_interrupting_review(self):
        self.play.request.side_effect = self.responses()
        self.save()
        calls = self.play.request.call_args_list
        self.assertEqual(calls[5].args[:2], ("PUT", "/edits/1234/tracks/alpha"))
        self.assertEqual(calls[5].kwargs["payload"], {"track": "alpha", "releases": [self.active, self.new]})
        self.assertEqual(calls[-1].args[:2], (
            "POST", "/edits/1234:commit?changesNotSentForReview=true&changesInReviewBehavior=ERROR_IF_IN_REVIEW",
        ))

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

    def test_internal_selection_uses_plays_qa_track_alias(self):
        responses = self.responses()
        responses[2]["track"] = responses[5]["track"] = "qa"
        self.play.request.side_effect = responses
        self.save("internal")
        self.assertEqual(self.play.request.call_args_list[5].args[:2], ("PUT", "/edits/1234/tracks/qa"))

    def test_existing_draft_in_edit_is_preserved(self):
        responses = self.responses()
        responses[2]["releases"].append(self.new)
        self.play.request.side_effect = responses
        with self.assertRaisesRegex(ValueError, "already has a draft"):
            self.save()
        self.assertEqual(self.play.request.call_count, 3)

    def test_refuses_production_and_existing_version_code(self):
        with self.assertRaisesRegex(ValueError, "testing track"):
            self.save("production")
        self.play.request.assert_not_called()
        responses = self.responses()
        responses[3] = {"bundles": [{"versionCode": 1804}]}
        self.play.request.side_effect = responses
        with self.assertRaisesRegex(ValueError, "already has version code 1804"):
            self.save()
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
