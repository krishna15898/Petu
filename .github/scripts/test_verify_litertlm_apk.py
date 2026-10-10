"""Release regressions: retained references must not masquerade as JNI definitions."""
import importlib.util
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile

SPEC = importlib.util.spec_from_file_location("jni_check", Path(__file__).with_name("verify_litertlm_apk.py"))
JNI = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(JNI)
CLASS = JNI.PREFIX + "ThinkingConfig;"
REQUIRED = {CLASS: {("getEnableThinking", "()Z")}}


def dex(*, class_name=CLASS, method="getEnableThinking", result="Z", defined=True, static=False):
    """Small DEX class with one method id; definition is independently optional."""
    data = bytearray(184)
    data[:8] = b"dex\n039\0"
    for offset, value in ((36, 112), (40, 0x12345678), (56, 3), (60, 112),
                          (64, 2), (68, 124), (72, 1), (76, 132),
                          (88, 1), (92, 144), (96, 1), (100, 152)):
        struct.pack_into("<I", data, offset, value)
    for i, value in enumerate((class_name, method, result)):
        struct.pack_into("<I", data, 112 + 4 * i, len(data))
        raw = value.encode("ascii")
        data.extend(bytes([len(raw)]) + raw + b"\0")
    struct.pack_into("<II", data, 124, 0, 2)  # class and return type
    struct.pack_into("<III", data, 132, 2, 1, 0)  # no arguments
    struct.pack_into("<HHI", data, 144, 0, 0, 1)
    struct.pack_into("<IIIIIIII", data, 152, 0, 1, 0xffffffff, 0, 0xffffffff, 0, len(data), 0)
    data.extend(bytes([0, 0, int(defined and static), int(defined and not static)]))
    if defined:
        data.extend(bytes([0, 9 if static else 1, 0]))  # index delta, flags, code offset
    struct.pack_into("<I", data, 32, len(data))
    return bytes(data)


class JniApkTest(unittest.TestCase):
    def verify(self, *dexes):
        with tempfile.TemporaryDirectory() as directory:
            apk = Path(directory) / "release.apk"
            with zipfile.ZipFile(apk, "w") as archive:
                for i, data in enumerate(dexes, 1):
                    archive.writestr("classes" + (str(i) if i > 1 else "") + ".dex", data)
            JNI.verify_apk(apk, REQUIRED)

    def test_actual_instance_definition_in_secondary_dex_passes(self):
        self.verify(dex(class_name="Lexample/Other;"), dex())

    def test_removed_or_renamed_getter_fails_despite_string_and_method_references(self):
        for variant in (dex(defined=False), dex(method="a"), dex(class_name="La;")):
            with self.subTest(variant=variant[:8]), self.assertRaisesRegex(ValueError, "getEnableThinking"):
                self.verify(variant)

    def test_wrong_signature_or_static_conversion_cannot_satisfy_instance_jni(self):
        for variant in (dex(result="I"), dex(static=True)):
            with self.subTest(variant=variant[:8]), self.assertRaisesRegex(ValueError, "getEnableThinking"):
                self.verify(variant)

    def test_missing_invalid_or_duplicate_dex_fails_closed(self):
        for variants in ((), (b"not DEX",), (dex(), dex())):
            with self.subTest(count=len(variants)), self.assertRaises(ValueError):
                self.verify(*variants)

    def test_unloaded_asset_dex_cannot_satisfy_packaged_contract(self):
        with tempfile.TemporaryDirectory() as directory:
            apk = Path(directory) / "release.apk"
            with zipfile.ZipFile(apk, "w") as archive:
                archive.writestr("classes.dex", dex(defined=False))
                archive.writestr("classes-fake.dex", dex())
                archive.writestr("assets/classes2.dex", dex())
            with self.assertRaisesRegex(ValueError, "getEnableThinking"):
                JNI.verify_apk(apk, REQUIRED)


if __name__ == "__main__":
    unittest.main()
