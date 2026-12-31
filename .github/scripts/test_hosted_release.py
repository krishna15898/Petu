import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import hosted_release as release


class HostedReleaseTest(unittest.TestCase):
    def test_release_request_targets_explicit_repository_with_structured_json(self):
        response = dict(id=7, draft=True)
        payload = dict(body="Two lines\nwith literal $() and quotes: \"hello\"", draft=True)
        with patch.object(release.subprocess, "run", return_value=subprocess.CompletedProcess(
                [], 0, json.dumps(response), "")) as request:
            self.assertEqual(release.release_api("POST", "releases", payload), response)
        args, kwargs = request.call_args
        self.assertEqual(args[0], ["gh", "api", "--method", "POST",
                         f"repos/{release.delivery.REPO}/releases", "--input", "-"])
        self.assertEqual(json.loads(kwargs["input"]), payload)

    def test_release_rejection_reports_status_and_reason_without_credentials(self):
        secret = "synthetic-gh-token"
        error = dict(status="403", message=f"Resource not accessible by integration: {secret}")
        with patch.dict(os.environ, GH_TOKEN=secret), patch.object(release.subprocess, "run",
                return_value=subprocess.CompletedProcess([], 1, json.dumps(error), "")), \
                self.assertRaises(RuntimeError) as caught:
            release.release_api("POST", "releases", {})
        self.assertIn("HTTP 403", str(caught.exception))
        self.assertIn("Resource not accessible by integration", str(caught.exception))
        self.assertNotIn(secret, str(caught.exception))

    def test_cli_failure_redacts_download_query_and_reports_http_status(self):
        error = "gh: Not Found (https://api.github.com/releases?token=synthetic) (HTTP 404)"
        with patch.object(release.subprocess, "run", return_value=subprocess.CompletedProcess(
                [], 1, "", error)), self.assertRaises(RuntimeError) as caught:
            release.release_api("POST", "releases", {})
        self.assertIn("HTTP 404", str(caught.exception))
        self.assertNotIn("token=", str(caught.exception))

    def test_release_validation_error_keeps_field_and_error_code(self):
        error = dict(message="Validation Failed", status="422",
                     errors=[dict(resource="Release", field="tag_name", code="already_exists")])
        with patch.object(release.subprocess, "run", return_value=subprocess.CompletedProcess(
                [], 1, json.dumps(error), "")), self.assertRaises(RuntimeError) as caught:
            release.release_api("POST", "releases", {})
        self.assertIn("HTTP 422", str(caught.exception))
        self.assertIn("tag_name", str(caught.exception))
        self.assertIn("already_exists", str(caught.exception))

    def test_created_draft_must_match_exact_tag_source_and_draft_state(self):
        valid = dict(id=7, draft=True, tag_name="v2.19.0", target_commitish="a" * 40)
        for changed in ({"draft": False}, {"tag_name": "v2.18.4"},
                        {"target_commitish": "b" * 40}, {"id": None}):
            with self.subTest(changed=changed), patch.object(release, "release_api",
                    return_value=valid | changed), self.assertRaises(ValueError):
                release.create_signed_draft("v2.19.0", "a" * 40, "notes")

    def test_tag_creation_pins_exact_source_before_build(self):
        response = dict(ref="refs/tags/v2.19.0", object=dict(type="commit", sha="a" * 40))
        with patch.object(release, "release_api", side_effect=[release.PublicationError("404", "not found"), response]) as request:
            release.create_release_tag("v2.19.0", "a" * 40)
        self.assertEqual(request.call_args.args, ("POST", "git/refs",
                                        dict(ref="refs/tags/v2.19.0", sha="a" * 40)))

    def test_tag_moved_to_another_source_blocks_publication(self):
        response = dict(ref="refs/tags/v2.19.0", object=dict(type="commit", sha="b" * 40))
        with patch.object(release, "release_api", return_value=response), \
                self.assertRaisesRegex(ValueError, "tag changed"):
            release.assert_release_tag("v2.19.0", "a" * 40)

    def test_retry_reuses_matching_tag_without_overwriting_it(self):
        response = dict(ref="refs/tags/v2.19.0", object=dict(type="commit", sha="a" * 40))
        with patch.object(release, "release_api", return_value=response) as request:
            release.create_release_tag("v2.19.0", "a" * 40)
        request.assert_called_once_with("GET", "git/ref/tags/v2.19.0")

    def test_main_publication_requires_owner_dispatch_and_exact_approved_commit(self):
        owner = release.delivery.REPO.split("/", 1)[0]
        good = dict(GITHUB_REPOSITORY=release.delivery.REPO, GITHUB_EVENT_NAME="workflow_dispatch",
                    GITHUB_REF="refs/heads/main", GITHUB_SHA="a" * 40,
                    GITHUB_ACTOR=owner, GITHUB_TRIGGERING_ACTOR=owner,
                    APPROVED_RELEASE_SHA="a" * 40)
        for changes in ({}, {"GITHUB_EVENT_NAME": "push"}, {"GITHUB_EVENT_NAME": "pull_request"},
                        {"GITHUB_REPOSITORY": "someone/Petu"},
                        {"GITHUB_REF": "refs/heads/feature"}, {"GITHUB_SHA": "b" * 40},
                        {"GITHUB_ACTOR": "other-user"},
                        {"GITHUB_TRIGGERING_ACTOR": "other-user"},
                        {"GITHUB_TRIGGERING_ACTOR": ""},
                        {"APPROVED_RELEASE_SHA": ""}, {"APPROVED_RELEASE_SHA": "b" * 40}):
            with self.subTest(changes=changes), patch.dict(os.environ, good | changes, clear=True), \
                    patch.object(release.ci, "run", return_value="a" * 40):
                if changes:
                    with self.assertRaises(ValueError):
                        release.main_source_guard()
                else:
                    release.main_source_guard()
        with patch.dict(os.environ, good, clear=True), patch.object(
                release.ci, "run", return_value="b" * 40), self.assertRaises(ValueError):
            release.main_source_guard()

    def test_version_code_includes_old_prereleases_and_exceeds_workflow_counter(self):
        rows = [dict(assets=[dict(name="signed-build.json")], code=746),
                dict(assets=[dict(name="signed-build.json")], code=735),
                dict(assets=[dict(name="petu-release.apk")])]

        def download(row, directory, names):
            Path(directory, "signed-build.json").write_text(json.dumps(dict(version_code=row["code"])))

        with patch.dict(os.environ, GITHUB_RUN_NUMBER="733"), \
                patch.object(release.delivery, "download_assets", side_effect=download):
            self.assertEqual(release.next_version_code(rows), 747)
        with patch.dict(os.environ, GITHUB_RUN_NUMBER="800"):
            self.assertEqual(release.next_version_code([]), 800)

    def test_malformed_published_version_fails_closed(self):
        row = dict(assets=[dict(name="signed-build.json")])
        for code in (None, True, "746", 0, 2_100_000_000):
            def download(row, directory, names):
                Path(directory, "signed-build.json").write_text(json.dumps(dict(version_code=code)))
            with self.subTest(code=code), patch.dict(os.environ, GITHUB_RUN_NUMBER="733"), \
                    patch.object(release.delivery, "download_assets", side_effect=download), \
                    self.assertRaises(ValueError):
                release.next_version_code([row])

    def test_release_listing_ignores_drafts_across_all_pages(self):
        pages = [[dict(draft=True, id=i) for i in range(99)] + [dict(draft=False, id=100)],
                 [dict(draft=False, id=101)]]
        with patch.object(release.ci, "api", side_effect=pages) as api:
            self.assertEqual([r["id"] for r in release.published_releases()], [100, 101])
            self.assertEqual(api.call_count, 2)

    def test_no_release_for_direct_push_or_unchanged_build_inputs(self):
        for current in (dict(required=True, pr=None), dict(required=False, pr=dict(number=1))):
            with self.subTest(current=current), patch.object(release, "main_source_guard"), \
                    patch.object(release.ci, "plan"), \
                    patch.object(release.ci, "load_plan", return_value=current), \
                    patch.object(release.ci, "output") as output, \
                    patch.object(release.candidates, "select") as select, \
                    patch.object(release, "create_release_tag") as tag:
                release.plan()
                output.assert_called_once_with("publish", False)
                select.assert_not_called()
                tag.assert_not_called()

    def test_plan_uses_task_owned_variable_not_reserved_github_env(self):
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory, "env")
            candidate = dict(manifest=dict(version_code=1747,
                             version_info=dict(tag="v2.19.0", version="2.19.0")))
            with patch.dict(os.environ, GITHUB_ENV=str(target), GITHUB_SHA="a" * 40), \
                    patch.object(release, "main_source_guard"), patch.object(release.ci, "plan"), \
                    patch.object(release.ci, "load_plan", return_value=dict(required=True, pr=dict(number=1), source_fingerprint="fp")), \
                    patch.object(release.ci, "source_fingerprint", return_value="fp"), \
                    patch.object(release.ci, "output"), \
                    patch.object(release.ci, "temp_file", side_effect=lambda name: Path(directory, name)), \
                    patch.object(release.candidates, "select", return_value=candidate), \
                    patch.object(release.delivery, "require_absent_release"), \
                    patch.object(release, "create_release_tag") as tag, \
                    patch.object(release, "published_releases", return_value=[]), \
                    patch.object(release, "next_version_code", return_value=747):
                release.plan()
                tag.assert_called_once_with("v2.19.0", "a" * 40)
            self.assertEqual(target.read_text(), "PETU_VERSION_CODE=1747\nPETU_VERSION_NAME=2.19.0\n")

    def test_stale_candidate_version_stops_before_tag_creation(self):
        candidate = dict(manifest=dict(version_code=1747,
                         version_info=dict(tag="v2.19.0", version="2.19.0")))
        with patch.object(release, "main_source_guard"), patch.object(release.ci, "plan"), \
                patch.object(release.ci, "load_plan", return_value=dict(required=True,
                    pr=dict(number=141), source_fingerprint="fp")), \
                patch.object(release.ci, "source_fingerprint", return_value="fp"), \
                patch.object(release.ci, "output"), patch.object(release.candidates, "select", return_value=candidate), \
                patch.object(release, "published_releases", return_value=[dict(tag_name="v2.20.0")]), \
                patch.object(release, "create_release_tag") as tag, self.assertRaisesRegex(ValueError, "version is stale"):
            release.plan()
        tag.assert_not_called()

    def test_obsolete_push_cannot_publish_older_app_inputs(self):
        with patch.object(release, "main_source_guard"), patch.object(release.ci, "plan"), \
                patch.object(release.ci, "load_plan", return_value=dict(required=True,
                    pr=dict(number=141), source_fingerprint="older")), \
                patch.object(release.ci, "source_fingerprint", return_value="latest"), \
                patch.object(release.ci, "summary"), patch.object(release.ci, "output") as output, \
                patch.object(release.candidates, "select") as select:
            release.plan()
        output.assert_called_once_with("publish", False)
        select.assert_not_called()

    def test_publication_rejects_advanced_version_before_signing(self):
        with tempfile.TemporaryDirectory() as directory:
            version = Path(directory, "version.json")
            version.write_text(json.dumps(dict(tag="v2.19.0", version="2.19.0")))
            with patch.dict(os.environ, GITHUB_SHA="a" * 40, PETU_VERSION_CODE="747"), \
                    patch.object(release, "main_source_guard"), \
                    patch.object(release.ci, "load_plan", return_value=dict(required=True, pr=dict(number=1))), \
                    patch.object(release.ci, "temp_file", return_value=version), \
                    patch.object(release.delivery, "require_absent_release"), \
                    patch.object(release, "published_releases", return_value=[]), \
                    patch.object(release, "next_version_code", return_value=748), \
                    patch.object(release.delivery, "run") as sign, self.assertRaises(ValueError):
                release.publish()
            sign.assert_not_called()

    def test_signed_release_publishes_only_after_matching_uploaded_readback(self):
        self.check_publication(tamper=False)

    def test_upload_corruption_leaves_signed_draft_unpublished(self):
        self.check_publication(tamper=True)

    def check_publication(self, tamper):
        expected = dict(package=release.delivery.PACKAGE, version_code=747, version_name="2.19.0")
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            version, unsigned = root / "version.json", root / "app-release-unsigned.apk"
            version.write_text(json.dumps(dict(tag="v2.19.0", version="2.19.0")))
            promotion = root / "promotion.json"
            unsigned.write_bytes(b"synthetic unsigned APK")
            promotion.write_text(json.dumps(dict(path=str(unsigned), artifact_id=7,
                producer=dict(id=123, run_attempt=1), manifest=dict(
                    apk_sha256=release.delivery.digest(unsigned), pr_head_sha="a" * 40,
                    tested_merge_sha="b" * 40, source_fingerprint="fp", inputs_sha256="inputs"))))
            uploaded = {}
            published = dict(draft=False, prerelease=False, html_url="https://example.test/release")
            draft = dict(id=7, tag_name="v2.19.0", draft=True, target_commitish="a" * 40,
                         assets=[dict(name=n) for n in ("petu-release.apk", "signed-build.json", "SHA256SUMS")])

            def run(*args):
                if "apksigner" in str(args[0]):
                    Path(args[args.index("--out") + 1]).write_bytes(b"synthetic signed APK")
                return ""

            def upload(row, paths):
                uploaded.update({path.name: path.read_bytes() for path in paths})

            def download(row, destination, names):
                for name in names:
                    Path(destination, name).write_bytes(uploaded[name] + (b"tampered" if tamper else b""))

            def render(args, **kwargs):
                if "--output" in args:
                    Path(args[args.index("--output") + 1]).write_text("Synthetic release notes")
                return subprocess.CompletedProcess(args, 1, "", "unsigned")

            with patch.dict(os.environ, GITHUB_SHA="a" * 40, PETU_VERSION_CODE="747",
                            GITHUB_RUN_ID="123", KEYSTORE_BASE64="dGVzdA==", RELEASE_KEY_ALIAS="synthetic"), \
                    patch.object(release, "main_source_guard"), \
                    patch.object(release.ci, "load_plan", return_value=dict(required=True,
                        pr=dict(number=137, title="feat: test", body="test notes"))), \
                    patch.object(release.ci, "temp_file", side_effect=lambda name: version if name == "petu-ci-version.json" else promotion), \
                    patch.object(release.delivery, "require_absent_release"), \
                    patch.object(release, "published_releases", return_value=[]), \
                    patch.object(release, "next_version_code", return_value=747), \
                    patch.object(Path, "glob", return_value=[unsigned]), \
                    patch.object(release.delivery, "apk_info", return_value=expected), \
                    patch.object(release, "assert_release_tag"), \
                    patch.object(release.delivery, "tools", return_value=root), \
                    patch.object(release.delivery, "certificate"), \
                    patch.object(release.delivery, "upload_host_guard"), \
                    patch.object(release.delivery, "run", side_effect=run), \
                    patch.object(release.subprocess, "run", side_effect=render), \
                    patch.object(release, "release_api", side_effect=[draft | {"assets": []}, draft, published, published]) as requests, \
                    patch.object(release.delivery, "require_release", side_effect=AssertionError("New drafts must be read by returned ID")), \
                    patch.object(release.delivery, "upload_assets", side_effect=upload), \
                    patch.object(release.delivery, "download_assets", side_effect=download):
                if tamper:
                    with self.assertRaisesRegex(ValueError, "readback mismatch"):
                        release.publish()
                else:
                    release.publish()
            edits = [call for call in requests.call_args_list if call.args[0] == "PATCH"]
            self.assertEqual(len(edits), 0 if tamper else 1)
            self.assertTrue(requests.call_args_list[0].args[2]["draft"])
            if not tamper:
                self.assertEqual(edits[0].args, ("PATCH", "releases/7", dict(draft=False, make_latest="true")))
                self.assertEqual([(call.args[0], call.args[1]) for call in requests.call_args_list],
                                 [("POST", "releases"), ("GET", "releases/7"),
                                  ("PATCH", "releases/7"), ("GET", "releases/7")])
            self.assertEqual(set(uploaded), {"petu-release.apk", "signed-build.json", "SHA256SUMS"})


if __name__ == "__main__":
    unittest.main()
