import copy
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import candidate_delivery as candidate
from test_ci_support import working_directory

REPO = "krishna15898/Petu"
HEAD = "a" * 40
MERGE = "b" * 40


def fixtures():
    pr = dict(number=141, head=dict(sha=HEAD, repo=dict(full_name=REPO)), base=dict(ref="main"))
    run = dict(id=123, run_attempt=2, run_number=800, status="completed", conclusion="success",
               event="pull_request", path=candidate.ci.WORKFLOW, head_sha=HEAD,
               head_repository=dict(full_name=REPO), actor=dict(login="krishna15898"))
    apk = b"original compiled PR APK"
    manifest = dict(schema=candidate.ci.SCHEMA, repository=REPO, workflow=candidate.ci.WORKFLOW,
                    pr_number=141, pr_head_sha=HEAD, run_id=123, run_attempt=2, version_code=1800,
                    version="2.19.0", source_fingerprint="fingerprint", inputs_sha256="inputs",
                    apk_sha256=hashlib.sha256(apk).hexdigest(), tested_merge_sha=MERGE,
                    release_bump="patch",
                    version_info=dict(version="2.19.0", tag="v2.19.0"))
    return pr, run, apk, manifest


class CandidateDeliveryTest(unittest.TestCase):
    def test_play_bundle_is_separate_bounded_data_bound_to_the_verified_candidate(self):
        _, _, _, manifest = fixtures()
        env = {"FITBIT_CLIENT_ID": "public-client", "OPENAI_API_KEY": "synthetic-personal-key"}
        manifest["inputs_sha256"] = candidate.ci.input_fingerprint(env)
        with tempfile.TemporaryDirectory() as root, working_directory(root), patch.dict(os.environ, env, clear=True), \
                patch.object(candidate.ci, "source_fingerprint", return_value="fingerprint"):
            candidate_dir = Path("release-candidate"); candidate_dir.mkdir()
            (candidate_dir / candidate.ci.MANIFEST_NAME).write_text(json.dumps(manifest))
            bundle = Path("app/build/outputs/bundle/release/app-release.aab")
            bundle.parent.mkdir(parents=True)
            with zipfile.ZipFile(bundle, "w") as archive:
                archive.writestr("base/manifest/AndroidManifest.xml", b"synthetic manifest")
            original = bundle.read_bytes()
            candidate.pack_play_bundle()
            self.assertEqual({"manifest.json", "petu-release-unsigned.aab"}, {p.name for p in Path("play-bundle").iterdir()})
            self.assertEqual(original, Path("play-bundle/petu-release-unsigned.aab").read_bytes())
            packed = json.loads(Path("play-bundle/manifest.json").read_text())
            self.assertEqual(hashlib.sha256(original).hexdigest(), packed["aab_sha256"])
            self.assertEqual(manifest["pr_head_sha"], packed["pr_head_sha"])
            self.assertEqual("unsigned_play_bundle", packed["artifact_kind"])
            self.assertNotIn("synthetic-personal-key", json.dumps(packed))
            self.assertEqual(manifest, json.loads((candidate_dir / candidate.ci.MANIFEST_NAME).read_text()))

    def test_play_bundle_rejects_changed_inputs_missing_or_oversized_bundle_before_output(self):
        _, _, _, manifest = fixtures()
        env = {"FITBIT_CLIENT_ID": "public-client"}
        manifest["inputs_sha256"] = candidate.ci.input_fingerprint(env)
        with tempfile.TemporaryDirectory() as root, working_directory(root), patch.dict(os.environ, env, clear=True), \
                patch.object(candidate.ci, "source_fingerprint", return_value="fingerprint"):
            candidate_dir = Path("release-candidate"); candidate_dir.mkdir()
            (candidate_dir / candidate.ci.MANIFEST_NAME).write_text(json.dumps(manifest))
            with self.assertRaisesRegex(ValueError, "missing"):
                candidate.pack_play_bundle()
            bundle = Path("app/build/outputs/bundle/release/app-release.aab")
            bundle.parent.mkdir(parents=True)
            with bundle.open("wb") as stream:
                stream.truncate(512 * 1024**2 + 1)
            with self.assertRaisesRegex(ValueError, "oversized"):
                candidate.pack_play_bundle()
            with patch.object(candidate.ci, "input_fingerprint", return_value="changed"):
                with self.assertRaisesRegex(ValueError, "current verified"):
                    candidate.pack_play_bundle()
            self.assertFalse(Path("play-bundle").exists())

    def test_only_completed_owner_same_repository_builds_can_be_promoted(self):
        pr, run, _, _ = fixtures()
        self.assertTrue(candidate.trusted_producer(run, pr, REPO))
        for changed in (dict(status="in_progress"), dict(conclusion="failure"),
                        dict(actor=dict(login="someone")), dict(head_sha="c" * 40),
                        dict(head_repository=dict(full_name="other/Petu"))):
            with self.subTest(changed=changed):
                self.assertFalse(candidate.trusted_producer(run | changed, pr, REPO))
        manual = run | dict(event="workflow_dispatch", head_branch="main", head_sha="c" * 40)
        self.assertTrue(candidate.trusted_producer(manual, pr, REPO))
        self.assertFalse(candidate.trusted_producer(manual | dict(head_branch="feature"), pr, REPO))

    def test_selection_reuses_exact_pr_bytes_without_a_build(self):
        self.check_selection()

    def test_tampered_apk_is_rejected_without_a_build_fallback(self):
        self.check_selection(tamper=True)

    def test_expired_candidate_is_rejected_before_download(self):
        self.check_selection(expired=True)

    def test_archive_must_match_the_authenticated_artifact_digest(self):
        self.check_selection(bad_digest=True)

    def test_malformed_candidate_metadata_is_rejected_without_a_build(self):
        for changes in (dict(version_info=[]), dict(version_code=1800.0)):
            with self.subTest(changes=changes):
                self.check_selection(manifest_changes=changes)

    def test_changed_release_policy_requires_a_fresh_candidate(self):
        self.check_selection(manifest_changes=dict(release_bump="major"))

    def test_invalid_newest_candidate_never_falls_back_to_older_valid_bytes(self):
        pr, newest, apk, manifest = fixtures()
        older = newest | dict(id=122, run_number=799)
        streams = {}
        artifacts = {}
        for run in (newest, older):
            stream = io.BytesIO()
            values = manifest | dict(run_id=run["id"], version_code=1000 + run["run_number"])
            with zipfile.ZipFile(stream, "w") as archive:
                archive.writestr(candidate.ci.APK_NAME, apk)
                archive.writestr(candidate.ci.MANIFEST_NAME, json.dumps(values))
            streams[run["id"]] = stream.getvalue()
            artifacts[run["id"]] = dict(id=run["id"],
                name=f"release-candidate-pr-141-{run['id']}-2", size_in_bytes=stream.tell(),
                digest="sha256:" + hashlib.sha256(stream.getvalue()).hexdigest())

        def api(path):
            for run in (newest, older):
                if f"/runs/{run['id']}/artifacts?" in path:
                    return dict(artifacts=[artifacts[run["id"]]])
            return dict(workflow_runs=[newest, older] if "event=pull_request" in path else [])

        def download(args, **kwargs):
            run_id = int(args[-1].split("/")[-2])
            kwargs["stdout"].write(streams[run_id])
            return subprocess.CompletedProcess(args, 0)

        for changes in (dict(digest="sha256:" + "0" * 64), dict(expired=True)):
            with self.subTest(changes=changes), tempfile.TemporaryDirectory() as directory, \
                    patch.dict(os.environ, GITHUB_REPOSITORY=REPO, RUNNER_TEMP=directory), \
                    patch.object(candidate.ci, "api", side_effect=api) as requests, \
                    patch.object(candidate.subprocess, "run", side_effect=download):
                original = artifacts[newest["id"]]
                artifacts[newest["id"]] = original | changes
                try:
                    with self.assertRaisesRegex(ValueError, "main will not rebuild"):
                        candidate.select(pr, "fingerprint", "inputs")
                    self.assertFalse(any("/runs/122/artifacts?" in str(call) for call in requests.call_args_list))
                finally:
                    artifacts[newest["id"]] = original

    def check_selection(self, *, tamper=False, expired=False, manifest_changes=None, bad_digest=False):
        pr, run, apk, manifest = fixtures()
        if manifest_changes:
            manifest.update(manifest_changes)
        stream = io.BytesIO()
        with zipfile.ZipFile(stream, "w") as archive:
            archive.writestr(candidate.ci.APK_NAME, apk + (b"tampered" if tamper else b""))
            archive.writestr(candidate.ci.MANIFEST_NAME, json.dumps(manifest))
        artifact = dict(id=7, name="release-candidate-pr-141-123-2", expired=expired, size_in_bytes=stream.tell(),
                        digest="sha256:" + ("0" * 64 if bad_digest else hashlib.sha256(stream.getvalue()).hexdigest()))

        def api(path):
            if "artifacts?" in path:
                return dict(artifacts=[artifact])
            return dict(workflow_runs=[run] if "event=pull_request" in path else [])

        def download(args, **kwargs):
            self.assertEqual(args, ["gh", "api", f"repos/{REPO}/actions/artifacts/7/zip"])
            kwargs["stdout"].write(stream.getvalue())
            return subprocess.CompletedProcess(args, 0)

        with tempfile.TemporaryDirectory() as directory, patch.dict(os.environ,
                GITHUB_REPOSITORY=REPO, RUNNER_TEMP=directory), \
                patch.object(candidate.ci, "api", side_effect=api), \
                patch.object(candidate.subprocess, "run", side_effect=download) as requests:
            if tamper or expired or manifest_changes or bad_digest:
                with self.assertRaisesRegex(ValueError, "main will not rebuild"):
                    candidate.select(pr, "fingerprint", "inputs")
                if expired:
                    requests.assert_not_called()
            else:
                result = candidate.select(pr, "fingerprint", "inputs")
                self.assertEqual(Path(result["path"]).read_bytes(), apk)
                self.assertEqual(result["manifest"], manifest)
                self.assertEqual(result["artifact_id"], 7)

    def test_pr_plan_uses_unique_version_code_and_preserves_head_identity(self):
        pr, _, _, _ = fixtures()
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            event = root / "event.json"
            event.write_text(json.dumps(dict(pull_request=pr)))
            env = dict(GITHUB_EVENT_PATH=str(event), GITHUB_EVENT_NAME="pull_request",
                       GITHUB_REPOSITORY=REPO, GITHUB_RUN_NUMBER="800", GITHUB_ENV=str(root / "env"),
                       RUNNER_TEMP=directory)
            with patch.dict(os.environ, env), patch.object(candidate.ci, "output"), \
                    patch.object(candidate.ci, "version"), \
                    patch.object(candidate.ci, "source_fingerprint", return_value="fingerprint"), \
                    patch.object(candidate.subprocess, "run", return_value=subprocess.CompletedProcess([], 0)):
                candidate.plan_pr()
            self.assertEqual((root / "env").read_text(), "PETU_VERSION_CODE=1800\n")
            saved = json.loads((root / "petu-ci-plan.json").read_text())
            self.assertEqual(saved["pr"]["head"]["sha"], HEAD)

    def test_pack_records_explicit_version_and_real_checkout_for_manual_build(self):
        pr, _, apk, manifest = fixtures()
        with tempfile.TemporaryDirectory() as directory, working_directory(directory):
            root = Path(directory)
            target = root / "app/build/outputs/apk/release/app-release-unsigned.apk"
            target.parent.mkdir(parents=True)
            target.write_bytes(apk)
            (root / "petu-ci-version.json").write_text(json.dumps(manifest["version_info"]))
            env = dict.fromkeys(candidate.ci.INPUT_NAMES, "synthetic-provider-default")
            env.update(GITHUB_REPOSITORY=REPO, GITHUB_RUN_ID="123", GITHUB_RUN_ATTEMPT="2",
                       GITHUB_RUN_NUMBER="800", PETU_VERSION_CODE="1800", PETU_VERSION_NAME="2.19.0",
                       GITHUB_SHA="c" * 40, RUNNER_TEMP=directory)
            with patch.dict(os.environ, env), \
                    patch.object(candidate.ci, "load_plan", return_value=dict(pr=pr, source_fingerprint="fingerprint")), \
                    patch.object(candidate.ci, "check_routes"), patch.object(candidate.ci, "check_jni"), \
                    patch.object(candidate.ci, "check_versions"), patch.object(candidate.ci, "run", return_value=MERGE):
                candidate.pack()
            saved = json.loads((root / "release-candidate/manifest.json").read_text())
            self.assertEqual(saved["version_code"], 1800)
            self.assertEqual(saved["tested_merge_sha"], MERGE)
            self.assertEqual(saved["version_info"], manifest["version_info"])
            self.assertEqual(saved["apk_sha256"], hashlib.sha256(apk).hexdigest())

    def test_merged_manual_refresh_accepts_real_squash_without_pr_head_ancestry(self):
        with tempfile.TemporaryDirectory() as directory, working_directory(directory):
            root = Path(directory)

            def git(*args):
                return subprocess.check_output(["git", "-c", "user.name=Test", "-c",
                    "user.email=test@example.invalid", *args], text=True, stderr=subprocess.PIPE).strip()

            git("init", "-b", "main")
            (root / "source").write_text("base")
            git("add", "source")
            git("commit", "-m", "base")
            base = git("rev-parse", "HEAD")
            git("checkout", "-b", "feature")
            (root / "source").write_text("feature")
            git("commit", "-am", "feature")
            head = git("rev-parse", "HEAD")
            git("checkout", "main")
            git("merge", "--squash", "feature")
            git("commit", "-m", "squashed feature")
            merged = git("rev-parse", "HEAD")
            self.assertEqual(subprocess.run(["git", "merge-base", "--is-ancestor", head, merged]).returncode, 1)
            pr = fixtures()[0] | dict(merged=True, merge_commit_sha=merged,
                head=dict(sha=head, repo=dict(full_name=REPO)))
            event = root / "event.json"
            event.write_text(json.dumps(dict(inputs=dict(pr_number="141"))))
            env = dict(GITHUB_EVENT_PATH=str(event), GITHUB_EVENT_NAME="workflow_dispatch",
                       GITHUB_REF="refs/heads/main", GITHUB_REPOSITORY=REPO,
                       GITHUB_RUN_NUMBER="800", GITHUB_ENV=str(root / "env"), RUNNER_TEMP=directory)
            with patch.dict(os.environ, env), patch.object(candidate.ci, "api", return_value=pr), \
                    patch.object(candidate.ci, "output"), patch.object(candidate.ci, "version"):
                candidate.plan_pr()
                self.assertEqual(candidate.ci.load_plan()["pr"]["head"]["sha"], head)
                git("checkout", "--detach", base)
                with self.assertRaisesRegex(ValueError, "recorded merged commit"):
                    candidate.plan_pr()

    def test_open_pr_still_requires_original_head_ancestry(self):
        pr = fixtures()[0]
        with tempfile.TemporaryDirectory() as directory:
            event = Path(directory) / "event.json"
            event.write_text(json.dumps(dict(pull_request=pr)))
            with patch.dict(os.environ, GITHUB_EVENT_PATH=str(event), GITHUB_EVENT_NAME="pull_request",
                            GITHUB_REPOSITORY=REPO), \
                    patch.object(candidate.subprocess, "run", return_value=subprocess.CompletedProcess([], 1)):
                with self.assertRaisesRegex(ValueError, "does not contain the PR head"):
                    candidate.plan_pr()


if __name__ == "__main__":
    unittest.main()
