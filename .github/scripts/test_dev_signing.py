"""Exercise the real signing tools with a disposable Android package and key."""
import base64
import hashlib
import os
from pathlib import Path
import secrets
import subprocess
import tempfile
import unittest

SCRIPT = Path(__file__).with_name("sign_dev.sh")
SDK = Path(os.environ.get("ANDROID_HOME", "/nonexistent"))
TOOLS = SDK / "build-tools/36.0.0"
JAR = SDK / "platforms/android-37.2/android.jar"


class DevWorkflow(unittest.TestCase):
    def test_isolation(self):
        workflow = (SCRIPT.parents[1] / "workflows/preview-apk.yml").read_text()
        build, sign = workflow.split("\n  sign:")
        for job in (build, sign):
            self.assertIn("github.ref == 'refs/heads/main'", job)
            for actor in ("actor", "triggering_actor"):
                self.assertIn(f"github.{actor} == github.repository_owner", job)
        self.assertNotIn("secrets.", build)
        self.assertIn("-Ppetu.unsignedDev", build)
        self.assertIn("environment: petu-dev-signing", sign)
        self.assertIn("ref: ${{ github.sha }}", sign)
        self.assertNotIn("gradlew", sign)
        self.assertFalse((SCRIPT.parents[2] / "debug.keystore").exists())


@unittest.skipUnless(JAR.exists() and TOOLS.exists(), "requires Android 37.2 and build tools 36")
class DevSigning(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        root = Path(tmp.name)
        cls.apk = root / "unsigned/app-dev-unsigned.apk"
        cls.apk.parent.mkdir()
        cls.out = root / "petu-dev-23-1.apk"
        cls.env = dict(os.environ, RUNNER_TEMP=str(root), GITHUB_RUN_NUMBER="23",
                       GITHUB_RUN_ATTEMPT="1", DEV_KEYSTORE_PASSWORD=secrets.token_hex(20))
        key = root / "test.p12"
        args = ["-keystore", key, "-alias", "petu-dev", "-storetype", "PKCS12",
                "-storepass:env", "DEV_KEYSTORE_PASSWORD"]
        subprocess.run(["keytool", "-genkeypair", *args, "-keyalg", "RSA",
                        "-dname", "CN=Test", "-validity", "2"], env=cls.env, check=True)
        cert = subprocess.check_output(["keytool", "-exportcert", *args], env=cls.env)
        cls.env.update(DEV_CERT_SHA256=hashlib.sha256(cert).hexdigest(),
                       DEV_KEYSTORE_BASE64=base64.b64encode(key.read_bytes()).decode())
        manifest = root / "AndroidManifest.xml"
        (root / "res/values").mkdir(parents=True)
        (root / "res/values/strings.xml").write_text('<resources><string name="name">Petu Dev</string></resources>')
        manifest.write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                            'package="com.mrperfectlyfine.petu.preview" android:versionCode="23" '
                            'android:versionName="dev.23"><uses-sdk android:minSdkVersion="29"/>'
                            '<application android:label="@string/name"/></manifest>')
        subprocess.run([TOOLS / "aapt", "package", "-S", root / "res", "-M", manifest, "-I", JAR,
                        "-F", root / "raw.apk"], check=True)
        subprocess.run([TOOLS / "zipalign", "-P", "16", "4", root / "raw.apk", cls.apk], check=True)
        cls.unsigned = cls.apk.read_bytes()

    def invoke(self, success=False, **changes):
        result = subprocess.run(["bash", SCRIPT], env={**self.env, **changes},
                                capture_output=True, text=True)
        self.assertEqual(result.returncode == 0, success, result.stderr)
        self.assertEqual(self.out.exists(), success)
        self.assertFalse(list(self.out.parent.glob("dev-sign.*")))
        for name in ("DEV_KEYSTORE_BASE64", "DEV_KEYSTORE_PASSWORD"):
            self.assertNotIn(self.env[name], result.stdout + result.stderr)

        return result.stderr

    def test_reject_invalid_inputs(self):
        self.invoke(DEV_CERT_SHA256="")
        self.invoke(DEV_CERT_SHA256="0" * 64)
        for pin in ("ec33962697c27891cd86bee8aa17f623d852659207efbbb9b4e3d978266293f2",
                    "962e299f24ba64d168a7c9176050c6a62c9315f757b30343c4f2b0121d05dd20"):
            self.assertIn("dedicated Dev certificate", self.invoke(DEV_CERT_SHA256=pin))
        self.invoke(DEV_KEYSTORE_BASE64="")
        self.invoke(DEV_KEYSTORE_PASSWORD=secrets.token_hex(20))
        self.assertIn("Unexpected package or version", self.invoke(GITHUB_RUN_NUMBER="24"))

    def test_sign_once(self):
        self.invoke(True, DEV_CERT_SHA256=self.env["DEV_CERT_SHA256"].upper())
        self.out.replace(self.apk)
        self.addCleanup(self.apk.write_bytes, self.unsigned)
        self.invoke()
