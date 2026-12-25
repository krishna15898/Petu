import os
from pathlib import Path
import subprocess
import tempfile
import unittest

INSTALL = Path(__file__).with_name("install-git-hooks.sh").resolve()


class HookInstallerTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.repo = self.root / "repo"
        self.git("init", "-q", str(self.repo), cwd=self.root)
        self.git("config", "user.name", "Fixture")
        self.git("config", "user.email", "fixture@example.invalid")
        self.hook = self.repo / ".git/hooks/pre-commit"

    def git(self, *args, cwd=None):
        return subprocess.run(["git", *args], cwd=cwd or self.repo,
                              check=True, capture_output=True, text=True)

    def install(self, cwd=None):
        return subprocess.run(["bash", str(INSTALL)], cwd=cwd or self.repo,
                              capture_output=True, text=True)

    def test_install_and_repeat(self):
        self.assertEqual(self.install().returncode, 0)
        before = self.hook.stat()
        self.assertTrue(os.access(self.hook, os.X_OK))
        self.assertEqual(self.install().returncode, 0)
        self.assertEqual(before.st_ino, self.hook.stat().st_ino)
        self.assertEqual(before.st_mtime_ns, self.hook.stat().st_mtime_ns)

    def test_existing_hook_preserved(self):
        self.hook.write_text("#!/bin/sh\nexit 7\n")
        self.hook.chmod(0o700)
        self.assertNotEqual(self.install().returncode, 0)
        self.assertEqual(self.hook.read_text(), "#!/bin/sh\nexit 7\n")
        self.assertEqual(self.hook.stat().st_mode & 0o777, 0o700)

    def test_nonexecutable_identical_hook_preserved(self):
        self.assertEqual(self.install().returncode, 0)
        self.hook.chmod(0o600)
        self.assertNotEqual(self.install().returncode, 0)
        self.assertEqual(self.hook.stat().st_mode & 0o777, 0o600)

    def test_symlink_preserved(self):
        target = self.root / "unrelated"
        target.write_text("untouched")
        self.hook.symlink_to(target)
        self.assertNotEqual(self.install().returncode, 0)
        self.assertTrue(self.hook.is_symlink())
        self.assertEqual(target.read_text(), "untouched")

    def test_dangling_symlink_preserved(self):
        target = self.root / "absent"
        self.hook.symlink_to(target)
        self.assertNotEqual(self.install().returncode, 0)
        self.assertTrue(self.hook.is_symlink())
        self.assertFalse(target.exists())

    def test_directory_target_preserved(self):
        self.hook.mkdir()
        self.assertNotEqual(self.install().returncode, 0)
        self.assertEqual(list(self.hook.iterdir()), [])

    def test_relative_hooks_path(self):
        (self.repo / "custom").mkdir()
        self.git("config", "core.hooksPath", "custom")
        self.assertEqual(self.install().returncode, 0)
        self.assertTrue((self.repo / "custom/pre-commit").is_file())
        self.assertFalse(self.hook.exists())

    def test_linked_worktree(self):
        self.git("commit", "--allow-empty", "-qm", "fixture")
        worktree = self.root / "linked"
        self.git("worktree", "add", "-qb", "fixture", str(worktree))
        self.assertEqual(self.install(worktree).returncode, 0)
        self.assertTrue(self.hook.is_file())

    def test_symlinked_hooks_directory(self):
        target = self.root / "external"
        target.mkdir()
        (self.repo / "custom").symlink_to(target, target_is_directory=True)
        self.git("config", "core.hooksPath", "custom")
        self.assertNotEqual(self.install().returncode, 0)
        self.assertEqual(list(target.iterdir()), [])

    def test_missing_hooks_directory(self):
        self.git("config", "core.hooksPath", "missing")
        self.assertNotEqual(self.install().returncode, 0)
        self.assertFalse((self.repo / "missing").exists())

    def test_outside_and_bare_repo(self):
        self.assertNotEqual(self.install(self.root).returncode, 0)
        bare = self.root / "bare.git"
        self.git("init", "--bare", "-q", str(bare), cwd=self.root)
        self.assertNotEqual(self.install(bare).returncode, 0)

    def test_concurrent_install(self):
        children = [subprocess.Popen(["bash", str(INSTALL)], cwd=self.repo,
                                     stdout=subprocess.PIPE, stderr=subprocess.PIPE)
                    for _ in range(6)]
        for child in children:
            child.communicate(timeout=10)
            self.assertEqual(child.returncode, 0)
        self.assertTrue(os.access(self.hook, os.X_OK))
        self.assertEqual(list(self.hook.parent.glob(".petu-hook-*")), [])

    def test_hook_behavior(self):
        self.assertEqual(self.install().returncode, 0)
        scripts = self.repo / "scripts"
        scripts.mkdir()
        (scripts / "preflight.sh").write_text("#!/bin/bash\nprintf 'ran\\n' >> ran\n")
        (self.repo / "README.md").write_text("fixture")
        self.git("add", "README.md")
        self.git("commit", "-qm", "docs")
        self.assertFalse((self.repo / "ran").exists())
        (self.repo / "Test.kt").write_text("// fixture")
        self.git("add", "Test.kt")
        self.git("commit", "-qm", "source")
        self.assertEqual((self.repo / "ran").read_text(), "ran\n")


if __name__ == "__main__":
    unittest.main()
