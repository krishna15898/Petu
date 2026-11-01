import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import hosted_release as release


class HostedReleaseTest(unittest.TestCase):
    def test_main_publication_rejects_pr_fork_other_ref_and_wrong_checkout(self):
        good = dict(GITHUB_REPOSITORY=release.delivery.REPO, GITHUB_EVENT_NAME="push",
                    GITHUB_REF="refs/heads/main", GITHUB_SHA="a" * 40)
        for changes in ({}, {"GITHUB_EVENT_NAME": "pull_request"},
                        {"GITHUB_REPOSITORY": "someone/Petu"},
                        {"GITHUB_REF": "refs/heads/feature"}, {"GITHUB_SHA": "b" * 40}):
            with self.subTest(changes=changes), patch.dict(os.environ, good | changes), \
                    patch.object(release.ci, "run", return_value="a" * 40):
                if changes:
                    with self.assertRaises(ValueError):
                        release.main_source_guard()
                else:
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
                    patch.object(release.ci, "version") as version:
                release.plan()
                output.assert_called_once_with("publish", False)
                version.assert_not_called()

    def test_plan_uses_task_owned_variable_not_reserved_github_env(self):
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory, "env")
            with patch.dict(os.environ, GITHUB_ENV=str(target)), \
                    patch.object(release, "main_source_guard"), patch.object(release.ci, "plan"), \
                    patch.object(release.ci, "load_plan", return_value=dict(required=True, pr=dict(number=1))), \
                    patch.object(release.ci, "version"), patch.object(release.ci, "output"), \
                    patch.object(release, "published_releases", return_value=[]), \
                    patch.object(release, "next_version_code", return_value=747):
                release.plan()
            self.assertEqual(target.read_text(), "PETU_VERSION_CODE=747\n")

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
            unsigned.write_bytes(b"synthetic unsigned APK")
            uploaded = {}
            published = dict(draft=False, prerelease=False, html_url="https://example.test/release")
            draft = dict(draft=True, target_commitish="a" * 40,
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

            with patch.dict(os.environ, GITHUB_SHA="a" * 40, PETU_VERSION_CODE="747",
                            GITHUB_RUN_ID="123", KEYSTORE_BASE64="dGVzdA==", RELEASE_KEY_ALIAS="synthetic"), \
                    patch.object(release, "main_source_guard"), \
                    patch.object(release.ci, "load_plan", return_value=dict(required=True,
                        pr=dict(number=137, title="feat: test", body="test notes"))), \
                    patch.object(release.ci, "temp_file", return_value=version), \
                    patch.object(release.delivery, "require_absent_release"), \
                    patch.object(release, "published_releases", return_value=[]), \
                    patch.object(release, "next_version_code", return_value=747), \
                    patch.object(Path, "glob", return_value=[unsigned]), \
                    patch.object(release.delivery, "apk_info", return_value=expected), \
                    patch.object(release.delivery, "tools", return_value=root), \
                    patch.object(release.delivery, "certificate"), \
                    patch.object(release.delivery, "upload_host_guard"), \
                    patch.object(release.delivery, "run", side_effect=run) as commands, \
                    patch.object(release.subprocess, "run"), \
                    patch.object(release.delivery, "require_release", side_effect=[draft, draft, published]), \
                    patch.object(release.delivery, "upload_assets", side_effect=upload), \
                    patch.object(release.delivery, "download_assets", side_effect=download):
                if tamper:
                    with self.assertRaisesRegex(ValueError, "readback mismatch"):
                        release.publish()
                else:
                    release.publish()
            edits = [call for call in commands.call_args_list if call.args[:3] == ("gh", "release", "edit")]
            self.assertEqual(len(edits), 0 if tamper else 1)
            self.assertEqual(set(uploaded), {"petu-release.apk", "signed-build.json", "SHA256SUMS"})


if __name__ == "__main__":
    unittest.main()
