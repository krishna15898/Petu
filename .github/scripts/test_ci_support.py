#!/usr/bin/env python3
"""Fast CI orchestration tests; no Android SDK, credentials or network required."""
from contextlib import contextmanager
import base64
import copy
import importlib.util
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import zipfile

SPEC = importlib.util.spec_from_file_location("ci_support", Path(__file__).with_name("ci_support.py"))
CI = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CI)
REPO = "krishna15898/Petu"
HEAD = "a" * 40
MERGE = "b" * 40


@contextmanager
def working_directory(path):
    previous = Path.cwd()
    os.chdir(path)
    try:
        yield
    finally:
        os.chdir(previous)


def pr_data():
    return {"number": 118, "merged_at": "2026-10-01T10:00:00Z", "merge_commit_sha": MERGE,
            "head": {"sha": HEAD, "repo": {"full_name": REPO}},
            "base": {"ref": "main", "sha": "c" * 40, "repo": {"full_name": REPO}}}


def run_data():
    return {"id": 123, "run_attempt": 2, "run_number": 600, "status": "completed",
            "conclusion": "success", "event": "pull_request", "path": CI.WORKFLOW,
            "head_sha": HEAD, "head_repository": {"full_name": REPO}}


class PlanningTest(unittest.TestCase):
    def test_docs_allowlist_is_narrow(self):
        for path in ["AGENTS.md", "README.md", "TESTING.md", "docs/threat-model.md", "docs/a.md", ".claude/skills/petu/SKILL.md",
                     ".github/AGENTS.md", ".github/pull_request_template.md"]:
            with self.subTest(path=path):
                self.assertFalse(CI.is_build_path(path))
        for path in ["app/src/main/assets/NOTICE.md", "feature/period/build.gradle.kts",
                     "settings.gradle.kts", "gradle/libs.versions.toml", "build-logic/x.kt",
                     "core/backup/a.kt", CI.WORKFLOW, "unknown.txt"]:
            with self.subTest(path=path):
                self.assertTrue(CI.is_build_path(path))

    def test_merge_requires_exact_main_commit_and_repository(self):
        pr = pr_data()
        self.assertEqual(pr, CI.matching_merge([pr], MERGE, REPO))
        self.assertIsNone(CI.matching_merge([pr], HEAD, REPO))
        for mutation in [dict(merged_at=None), dict(merge_commit_sha=HEAD),
                         dict(base={"ref": "other", "repo": {"full_name": REPO}}),
                         dict(base={"ref": "main", "repo": {"full_name": "other/repo"}})]:
            with self.subTest(mutation=mutation):
                self.assertIsNone(CI.matching_merge([dict(pr, **mutation)], MERGE, REPO))
        with self.assertRaises(RuntimeError):
            CI.matching_merge([pr, copy.deepcopy(pr)], MERGE, REPO)

    def test_unknown_diff_fails_toward_full_build(self):
        for base in ["", "0" * 40, "--help", "main"]:
            self.assertIsNone(CI.changed_paths(base))
        with patch.object(CI.subprocess, "run", return_value=subprocess.CompletedProcess([], 0)), \
                patch.object(CI.subprocess, "check_output", side_effect=subprocess.CalledProcessError(1, "git")):
            self.assertIsNone(CI.changed_paths(HEAD))

    def test_key_changes_invalidate_promotion(self):
        keys = dict.fromkeys(CI.INPUT_NAMES, "test-key")
        original = CI.input_fingerprint(keys)
        for key in CI.INPUT_NAMES:
            with self.subTest(key=key):
                self.assertNotEqual(original, CI.input_fingerprint(dict(keys, **{key: "changed"})))
        self.assertEqual(original, CI.input_fingerprint(dict(reversed(list(keys.items())))))

    def test_releases_need_no_provider_credentials(self):
        with tempfile.TemporaryDirectory() as root, working_directory(root), \
                patch.dict(os.environ, {"GITHUB_EVENT_NAME": "push"}, clear=True), \
                patch.object(CI, "output") as output:
            CI.prepare_inputs()
            self.assertEqual("", Path("local.properties").read_text())

    def test_pr_without_secrets_has_credential_free_candidate(self):
        with tempfile.TemporaryDirectory() as root, working_directory(root), \
                patch.dict(os.environ, {"GITHUB_EVENT_NAME": "pull_request"}, clear=True), \
                patch.object(CI, "output") as output:
            CI.prepare_inputs()
            output.assert_called_once_with("candidate_ready", True)
            self.assertEqual("", Path("local.properties").read_text())

    def test_minified_navigation_enum_must_keep_its_reflective_class_name(self):
        with tempfile.TemporaryDirectory() as root, working_directory(root):
            mapping = Path("app/build/outputs/mapping/release/mapping.txt")
            mapping.parent.mkdir(parents=True)
            lines = [f"{route} -> {route}:" for route in CI.ROUTES]
            mapping.write_text("\n".join(lines))
            CI.check_routes()
            enum = "com.mrperfectlyfine.petu.ui.settings.LegalDocument"
            mapping.write_text("\n".join(lines).replace(f"{enum} -> {enum}:", f"{enum} -> a.b:"))
            with self.assertRaisesRegex(RuntimeError, "LegalDocument"):
                CI.check_routes()

    def test_personal_ai_secrets_are_ignored_even_when_present_in_the_environment(self):
        inputs = {"GITHUB_EVENT_NAME": "pull_request", "FITBIT_CLIENT_ID": "public-client",
                  "GEMINI_API_KEY": "synthetic-personal-gemini", "OPENAI_API_KEY": "synthetic-personal-openai",
                  "CLAUDE_API_KEY": "synthetic-personal-claude"}
        with tempfile.TemporaryDirectory() as root, working_directory(root), \
                patch.dict(os.environ, inputs, clear=True), patch.object(CI, "output") as output:
            CI.prepare_inputs()
            self.assertEqual("", Path("local.properties").read_text())
            output.assert_called_once_with("candidate_ready", True)
        self.assertEqual(CI.input_fingerprint(inputs), CI.input_fingerprint({"FITBIT_CLIENT_ID": "public-client"}))

    def test_plan_skips_docs_but_not_manual_verification(self):
        with tempfile.TemporaryDirectory() as root:
            event = Path(root) / "event.json"
            event.write_text(json.dumps({"pull_request": pr_data()}))
            env = {"GITHUB_EVENT_PATH": str(event), "GITHUB_EVENT_NAME": "pull_request",
                   "GITHUB_REPOSITORY": REPO, "GITHUB_SHA": MERGE, "RUNNER_TEMP": root}
            with patch.dict(os.environ, env), patch.object(CI, "changed_paths", return_value=["README.md"]), \
                    patch.object(CI, "source_fingerprint", return_value="f"), patch.object(CI, "output") as out, \
                    patch.object(CI, "summary"):
                CI.plan()
                self.assertIn(unittest.mock.call("build_required", False), out.call_args_list)
                with patch.dict(os.environ, {"GITHUB_EVENT_NAME": "workflow_dispatch"}):
                    CI.plan()
                    self.assertTrue(json.loads((Path(root) / "petu-ci-plan.json").read_text())["required"])


    def test_release_skip_suppresses_publication_only_for_the_merged_pr(self):
        pr = dict(pr_data(), labels=[{"name": "release:skip"}])
        with tempfile.TemporaryDirectory() as root:
            event = Path(root) / "event.json"
            event.write_text(json.dumps({"before": HEAD, "pull_request": pr}))
            env = {"GITHUB_EVENT_PATH": str(event), "GITHUB_EVENT_NAME": "push",
                   "GITHUB_REPOSITORY": REPO, "GITHUB_SHA": MERGE, "RUNNER_TEMP": root,
                   "GITHUB_OUTPUT": str(Path(root) / "output")}
            with patch.dict(os.environ, env), \
                    patch.object(CI, "changed_paths", return_value=[CI.WORKFLOW]), \
                    patch.object(CI, "source_fingerprint", return_value="f"), \
                    patch.object(CI, "summary") as summary, patch.object(CI, "api", return_value=[pr]) as api:
                CI.plan()
                self.assertFalse(CI.load_plan()["required"])
                self.assertIn("release:skip", summary.call_args.args[0])
                api.assert_called_once_with(f"repos/{REPO}/commits/{MERGE}/pulls?per_page=100")

                with patch.dict(os.environ, {"GITHUB_EVENT_NAME": "pull_request"}):
                    CI.plan()
                    self.assertTrue(CI.load_plan()["required"])

                api.side_effect = [[dict(pr, labels=[])], []]
                CI.plan()
                self.assertTrue(CI.load_plan()["required"])
                self.assertEqual(api.call_args.args[0], f"repos/{REPO}/releases?per_page=30")

    def test_dispatch_publication_keeps_exact_merged_pr_eligibility(self):
        with tempfile.TemporaryDirectory() as root:
            event = Path(root, "event.json")
            event.write_text("{}")
            env = {"GITHUB_EVENT_PATH": str(event), "GITHUB_EVENT_NAME": "workflow_dispatch",
                   "GITHUB_REPOSITORY": REPO, "GITHUB_SHA": MERGE, "RUNNER_TEMP": root,
                   "GITHUB_OUTPUT": str(Path(root, "output"))}
            for labels, files, existing_release, expected in (
                ([], [{"filename": "README.md"}], False, False),
                ([], [{"filename": "README.md", "previous_filename": "app/build.gradle.kts"}], False, True),
                ([{"name": "release:skip"}], [{"filename": CI.WORKFLOW}], False, False),
                ([], [{"filename": CI.WORKFLOW}], True, False),
            ):
                with self.subTest(labels=labels, files=files, existing_release=existing_release), \
                        patch.dict(os.environ, env, clear=True), patch.object(CI, "run", return_value=HEAD), \
                        patch.object(CI, "changed_paths", return_value=["README.md"]), \
                        patch.object(CI, "source_fingerprint", return_value="f"), patch.object(CI, "summary"), \
                        patch.object(CI, "api", side_effect=[
                            [dict(pr_data(), labels=labels)], files,
                            [dict(draft=False, tag_name="v1.0.0", target_commitish=MERGE)] if existing_release else [],
                        ]) as api:
                    CI.plan(publication=True)
                    self.assertEqual(CI.load_plan()["required"], expected)
                    api.assert_any_call(f"repos/{REPO}/commits/{MERGE}/pulls?per_page=100")
                    api.assert_any_call(f"repos/{REPO}/pulls/118/files?per_page=100&page=1")


class ConfigurationCacheTest(unittest.TestCase):
    def test_missing_key_disables_persistent_configuration_cache(self):
        with patch.dict(os.environ, {"GRADLE_ENCRYPTION_KEY": ""}), patch.object(CI, "output") as out:
            CI.configuration_cache()
            out.assert_called_once_with("enabled", False)

    def test_key_validation_does_not_disclose_invalid_secrets(self):
        for value in ["invalid-secret!", base64.b64encode(b"short").decode()]:
            with self.subTest(value=value), patch.dict(os.environ, {"GRADLE_ENCRYPTION_KEY": value}):
                with self.assertRaises(ValueError) as error:
                    CI.configuration_cache()
                self.assertNotIn(value, str(error.exception))

    def test_encryption_key_and_baked_input_rotation_use_distinct_caches(self):
        with tempfile.TemporaryDirectory() as root, working_directory(root):
            def fingerprint(key, properties):
                Path("local.properties").write_text(properties)
                with patch.dict(os.environ, {"GRADLE_ENCRYPTION_KEY": base64.b64encode(key).decode()}), \
                        patch.object(CI, "output") as out:
                    CI.configuration_cache()
                    self.assertIn(unittest.mock.call("enabled", True), out.call_args_list)
                    return next(call.args[1] for call in out.call_args_list if call.args[0] == "fingerprint")
            original = fingerprint(b"a" * 32, "OPENAI_API_KEY=test-key")
            self.assertEqual(original, fingerprint(b"a" * 32, "OPENAI_API_KEY=test-key"))
            self.assertNotEqual(original, fingerprint(b"b" * 32, "OPENAI_API_KEY=test-key"))
            self.assertNotEqual(original, fingerprint(b"a" * 32, "OPENAI_API_KEY=rotated"))
            self.assertNotEqual(original, fingerprint(b"a" * 16, "OPENAI_API_KEY=test-key"))


class ApkVersionTest(unittest.TestCase):
    def test_cached_build_must_emit_current_versions_for_both_apks(self):
        for explicit_code in ("", "901"):
            with self.subTest(explicit_code=explicit_code), tempfile.TemporaryDirectory() as root, \
                    working_directory(root), patch.dict(os.environ, GITHUB_RUN_NUMBER="812",
                                                       PETU_VERSION_NAME="1.2.3", PETU_VERSION_CODE=explicit_code):
                expected = int(explicit_code or "812")
                paths = [Path(f"app/build/outputs/apk/{variant}/output-metadata.json")
                         for variant in ("debug", "release")]
                valid = {"elements": [{"versionCode": expected, "versionName": "1.2.3"}]}
                for path in paths:
                    path.parent.mkdir(parents=True)
                    path.write_text(json.dumps(valid))
                CI.check_versions()
                for path in paths:
                    for invalid in [{"versionCode": expected - 1, "versionName": "1.2.3"},
                                    {"versionCode": expected, "versionName": "1.2.2"}]:
                        with self.subTest(path=path, invalid=invalid):
                            path.write_text(json.dumps({"elements": [invalid]}))
                            with self.assertRaises(RuntimeError):
                                CI.check_versions()
                            path.write_text(json.dumps(valid))


class FingerprintTest(unittest.TestCase):
    def test_tracked_source_modes_rename_and_assets(self):
        with tempfile.TemporaryDirectory() as root, working_directory(root):
            def git(*args):
                return subprocess.check_output(["git", *args], stderr=subprocess.DEVNULL)
            git("init", "-q")
            git("config", "user.name", "CI test")
            git("config", "user.email", "ci-test@example.invalid")
            Path("app/assets").mkdir(parents=True)
            Path("README.md").write_text("initial docs")
            Path("app/assets/help.md").write_text("shipped asset")
            Path("gradlew").write_text("#!/bin/sh\n")
            def commit():
                git("add", "-A")
                git("commit", "-qm", "fixture")
            commit()
            initial = CI.source_fingerprint()
            Path("README.md").write_text("new docs")
            commit()
            self.assertEqual(initial, CI.source_fingerprint())
            Path("local.properties").write_text("untracked secret")
            self.assertEqual(initial, CI.source_fingerprint())
            Path("local.properties").unlink()
            Path("app/assets/help.md").write_text("changed shipped asset")
            commit()
            asset_changed = CI.source_fingerprint()
            self.assertNotEqual(initial, asset_changed)
            git("update-index", "--chmod=+x", "gradlew")
            git("commit", "-qm", "mode")
            mode_changed = CI.source_fingerprint()
            self.assertNotEqual(asset_changed, mode_changed)
            git("mv", "app/assets/help.md", "app/assets/renamed.md")
            git("commit", "-qm", "rename")
            self.assertNotEqual(mode_changed, CI.source_fingerprint())


class CandidateTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.apk = self.root / CI.APK_NAME
        self.apk.write_bytes(b"test APK fixture")
        self.producer, self.pr = run_data(), pr_data()
        self.manifest = {"schema": 1, "repository": REPO, "workflow": CI.WORKFLOW,
                         "pr_number": 118, "pr_head_sha": HEAD, "tested_merge_sha": MERGE,
                         "run_id": 123, "run_attempt": 2, "version_code": 600,
                         "source_fingerprint": "source", "version": "1.2.3",
                         "inputs_sha256": "keys", "apk_sha256": CI.file_hash(self.apk)}

    def test_only_successful_trusted_pr_run_is_eligible(self):
        self.assertTrue(CI.valid_producer(self.producer, self.pr, REPO))
        changes = [{"conclusion": "failure"}, {"status": "in_progress"}, {"event": "push"},
                   {"path": "other.yml"}, {"head_sha": MERGE}, {"head_repository": None},
                   {"head_repository": {"full_name": "fork/Petu"}}]
        for change in changes:
            with self.subTest(change=change):
                self.assertFalse(CI.valid_producer(dict(self.producer, **change), self.pr, REPO))
        fork = copy.deepcopy(self.pr)
        fork["head"]["repo"]["full_name"] = "fork/Petu"
        self.assertFalse(CI.valid_producer(self.producer, fork, REPO))

    def validate(self, manifest):
        CI.validate_manifest(manifest, self.producer, self.pr, REPO,
                             "source", "1.2.3", "keys", self.apk)

    def test_manifest_matches_and_every_invariant_is_checked(self):
        self.validate(self.manifest)
        for key in self.manifest:
            with self.subTest(key=key), self.assertRaises(ValueError):
                self.validate(dict(self.manifest, **{key: "mismatch"}))
        self.apk.write_bytes(b"tampered")
        with self.assertRaises(ValueError):
            self.validate(self.manifest)

    def test_malformed_manifest_rejected(self):
        for value in [[], None, "text"]:
            with self.subTest(value=value), self.assertRaises(ValueError):
                self.validate(value)
        with self.assertRaises(ValueError):
            self.validate(dict(self.manifest, tested_merge_sha=None))

    def archive(self, extra=None):
        archive = self.root / "candidate.zip"
        with zipfile.ZipFile(archive, "w") as target:
            target.writestr(CI.MANIFEST_NAME, json.dumps(self.manifest))
            target.writestr(CI.APK_NAME, self.apk.read_bytes())
            if extra:
                target.writestr(extra, b"unexpected")
        return archive

    def test_candidate_archive_only_extracts_expected_files(self):
        dest = self.root / "unpacked"
        self.assertEqual(self.manifest, CI.extract_candidate(self.archive(), dest))
        self.assertEqual(self.apk.read_bytes(), (dest / CI.APK_NAME).read_bytes())
        for extra in ["../../escape", "runner.sh", "subdir/file"]:
            with self.subTest(extra=extra), self.assertRaises(ValueError):
                CI.extract_candidate(self.archive(extra), dest)

    def test_candidate_manifest_size_limit(self):
        archive = self.root / "oversized.zip"
        with zipfile.ZipFile(archive, "w") as target:
            target.writestr(CI.MANIFEST_NAME, " " * 65537)
            target.writestr(CI.APK_NAME, b"apk")
        with self.assertRaises(ValueError):
            CI.extract_candidate(archive, self.root / "oversized")

    def test_no_candidate_falls_back_to_verification(self):
        data = {"pr": self.pr, "source_fingerprint": "source"}
        with patch.dict(os.environ, {"GITHUB_REPOSITORY": REPO}), \
                patch.object(CI, "load_plan", return_value=data), \
                patch.object(CI, "api", return_value={"workflow_runs": []}), \
                patch.object(CI, "output") as out, patch.object(CI, "summary"):
            CI.reuse()
            out.assert_called_once_with("reuse", False)

    def test_candidate_lookup_error_falls_back_to_verification(self):
        with patch.dict(os.environ, {"GITHUB_REPOSITORY": REPO}), \
                patch.object(CI, "load_plan", return_value={"pr": self.pr}), \
                patch.object(CI, "api", side_effect=subprocess.CalledProcessError(1, "gh")), \
                patch.object(CI, "output") as out, patch.object(CI, "summary"):
            CI.reuse()
            out.assert_called_once_with("reuse", False)


class WorkflowContractTest(unittest.TestCase):
    def test_signer_probe_is_protected_and_handles_wrapped_keystores(self):
        workflow = (Path(__file__).parents[1] / "workflows/check-apk-signer.yml").read_text()
        for guard in ("on: workflow_dispatch", "permissions: {}", "environment: github-apk-signing",
                      "github.ref == 'refs/heads/main'", "github.actor == github.repository_owner",
                      "github.triggering_actor == github.repository_owner",
                      r'required("KEYSTORE_BASE64").replaceAll("(?U)\\s+", "")',
                      "Base64.getDecoder().decode(encoded)", "sig.verify(proof)"):
            self.assertIn(guard, workflow)
        self.assertNotIn("uses:", workflow)
        self.assertNotIn("hosted_release.py", workflow)

    def test_skipped_draft_checks_do_not_share_the_ready_build_check_name(self):
        workflow = (Path(__file__).parents[1] / "workflows/android-ci.yml").read_text()
        build = workflow.split("  verify-pr:\n", 1)[1].split("  publish-main:\n", 1)[0]
        # Ready and draft events can finish out of order on the same SHA. Their
        # check names must differ so a skipped draft result cannot hide the build.
        self.assertIn("name: ${{ github.event_name == 'pull_request' && github.event.pull_request.draft && 'draft-no-build' || 'verify-pr' }}", build)
    def test_hosted_verification_keeps_production_secrets_and_publication_separate(self):
        workflow = (Path(__file__).parents[1] / "workflows/android-ci.yml").read_text().split("  publish-main:\n", 1)[0]
        self.assertIn("contents: read", workflow)
        for forbidden in ("secrets.KEYSTORE_BASE64", "secrets.RELEASE_STORE_PASSWORD", "secrets.RELEASE_KEY_PASSWORD",
                          "pull_request_target:", "contents: write", "release_delivery.py", "ciUnitTest",
                          "lintLocal", "unittest discover", "connectedDebugAndroidTest"):
            self.assertNotIn(forbidden, workflow)
        for required in ("pull_request:", "ready_for_review", "converted_to_draft", "synchronize",
                         "github.event_name == 'pull_request' && github.event.pull_request.draft == false",
                         "cancel-in-progress: ${{ github.event_name == 'pull_request' ||",
                         ":app:assembleDebug :app:assembleRelease", ":app:bundleRelease",
                         "candidate_delivery.py pack-play", "play-bundle-pr-",
                         "verifyModuleBoundaries verifySourceHygiene", "ci_support.py check-routes",
                         "ci_support.py check-jni", "ci_support.py check-versions"):
            self.assertIn(required, workflow)
        self.assertNotIn("github.event_name != 'pull_request'", workflow)

    def test_merge_skips_pr_verification_and_release_build_failure_stops_signing(self):
        workflow = (Path(__file__).parents[1] / "workflows/android-ci.yml").read_text()
        build = workflow.split("  verify-pr:\n", 1)[1].split("  publish-main:\n", 1)[0]
        for required in (":app:assembleDebug :app:assembleRelease", ":app:bundleRelease",
                         "candidate_delivery.py pack-play", "play-bundle-pr-"):
            self.assertIn(required, build)
        self.assertIn("ci_support.py check-jni", build)
        compile_step = build.split("      - name: Build debug and release R8 APKs\n", 1)[1].split("      - name:", 1)[0]
        self.assertNotIn("continue-on-error", compile_step)
        release = workflow.split("  publish-main:\n", 1)[1]
        self.assertIn("    environment: github-apk-signing\n", release)
        self.assertNotIn("github-apk-signing", build)
        # Main skips verify-pr, so publication must not depend on that skipped job.
        self.assertNotIn("needs:", release)
        self.assertNotIn(":app:assembleDebug", release)
        self.assertNotIn("./gradlew", release)
        self.assertNotIn("setup-gradle", release)
        self.assertNotIn("uses: ./.github/actions/setup-android", release)
        self.assertIn("hosted_release.py plan", release)
        self.assertIn("hosted_release.py publish", release)
        self.assertIn("actions: read", release)
        self.assertIn("actions/upload-artifact", build)
        self.assertIn("candidate_delivery.py pack", build)
        # Main validates a retained candidate and never compiles a fallback.
        self.assertNotIn("always()", release)

    def test_encrypted_configuration_state_never_shares_the_default_decryption_keystore(self):
        root = Path(__file__).parents[2]
        workflow = (root / ".github/workflows/android-ci.yml").read_text()
        self.assertNotIn(".gradle/configuration-cache", workflow)
        self.assertIn("!~/.gradle/caches/**/cc-keystore/**", workflow)
        setup = (root / ".github/actions/setup-android/action.yml").read_text()
        self.assertIn("if: steps.configuration.outputs.enabled == 'true'", setup)
        self.assertIn("${{ github.job }}", setup)

    def test_dependency_submission_only_runs_on_main_dependency_inputs(self):
        root = Path(__file__).parents[2]
        text = (root / ".github/workflows/dependency-submission.yml").read_text()
        self.assertIn("branches: [main]", text)
        self.assertNotIn("pull_request:", text)
        self.assertIn("workflow_dispatch:", text)
        workflow_settings, submission_job = text.split("  submit-dependencies:\n", 1)
        self.assertIn("contents: read", workflow_settings)
        self.assertNotIn("contents: write", workflow_settings)
        self.assertIn("group: petu-dependency-submission-${{ github.ref }}", workflow_settings)
        self.assertIn("if: github.ref == 'refs/heads/main'", submission_job)
        self.assertIn("contents: write", submission_job)
        self.assertIn("persist-credentials: false", submission_job)
        for pattern in ["**/*.gradle.kts", "gradle/**", "build-logic/**", "**/gradle.lockfile"]:
            self.assertIn(pattern, text)
        self.assertIn("--no-configuration-cache", text)
        self.assertIn("dependency-graph: generate-and-submit", text)
        self.assertIn("cache-provider: external", text)
        self.assertNotIn("cache/save", text)

    def test_approved_release_only_runs_on_verified_main(self):
        text = (Path(__file__).parents[1] / "workflows/android-ci.yml").read_text()
        verify, release = text.split("  publish-main:\n", 1)
        self.assertNotIn("  push:", verify)
        self.assertIn("github.event_name == 'workflow_dispatch' && inputs.approve_release_sha == ''", verify)
        self.assertIn("github.event_name == 'workflow_dispatch'", release)
        self.assertIn("inputs.approve_release_sha != ''", release)
        self.assertIn("inputs.pr_number == ''", release)
        self.assertIn("github.actor == github.repository_owner", release)
        self.assertIn("github.triggering_actor == github.repository_owner", release)
        self.assertIn("github.ref == 'refs/heads/main'", release)
        self.assertIn("github.repository == 'krishna15898/Petu'", release)
        self.assertNotIn("needs:", release)
        self.assertIn("ref: ${{ github.sha }}", release)
        self.assertIn("hosted_release.py publish", release)
        self.assertNotIn("release_delivery.py sign", text)
        self.assertNotIn("actions/upload-artifact", release)
        self.assertNotIn("./gradlew", release)

    def test_publication_concurrency_is_separate_from_verification(self):
        workflow = (Path(__file__).parents[1] / "workflows/android-ci.yml").read_text()
        verify, release = workflow.split("  publish-main:\n", 1)
        self.assertIn("format('android-approval-{0}', github.run_id)", verify)
        self.assertIn("format('android-verification-{0}-{1}',", verify)
        self.assertNotIn("petu-github-apk-publication", verify)
        self.assertIn(
            "    concurrency:\n      group: petu-github-apk-publication\n      cancel-in-progress: false",
            release,
        )

    def test_required_check_enforces_event_specific_results(self):
        workflow = Path(__file__).parents[1] / "workflows/android-ci.yml"
        # Retain legacy helper rejection coverage without reporting it as current CI.
        self.assertNotIn("require-checks", workflow.read_text())
        for event in ("pull_request", "workflow_dispatch", "push"):
            for tests in ("success", "failure", "cancelled", "skipped", ""):
                for build in ("success", "failure", "cancelled", "skipped", ""):
                    expected = build == "success" and (
                        (event == "pull_request" and tests == "skipped") or
                        (event == "workflow_dispatch" and tests == "success"))
                    with self.subTest(event=event, tests=tests, build=build), \
                            patch.dict(os.environ, GITHUB_EVENT_NAME=event,
                                       UNIT_TESTS_RESULT=tests, BUILD_APKS_RESULT=build), \
                            patch.object(CI, "summary"):
                        if expected:
                            CI.require_checks()
                        else:
                            with self.assertRaises(RuntimeError):
                                CI.require_checks()


if __name__ == "__main__":
    unittest.main()
