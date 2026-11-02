import io
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile

import verify_native_alignment as native


def elf(abi="arm64-v8a", alignment=16384, *, offset=0, virtual=0, second_alignment=None):
    elf_class, machine = native.ABIS[abi]
    count = 1 if second_alignment is None else 2
    size = 64 if elf_class == 2 else 52
    phsize = 56 if elf_class == 2 else 32
    ident = b"\x7fELF" + bytes((elf_class, 1, 1)) + bytes(9)
    fmt = "<HHIQQQIHHHHHH" if elf_class == 2 else "<HHIIIIIHHHHHH"
    header = struct.pack(fmt, 3, machine, 1, 0, size, 0, 0, size, phsize, count, 0, 0, 0)
    length = max(size + count * phsize, offset + 1)
    programs = []
    for align in ((alignment,) if count == 1 else (alignment, second_alignment)):
        if elf_class == 2:
            programs.append(struct.pack("<IIQQQQQQ", 1, 5, offset, virtual, 0, 1, 1, align))
        else:
            programs.append(struct.pack("<IIIIIIII", 1, offset, virtual, 0, 1, 1, 5, align))
    return (ident + header + b"".join(programs)).ljust(length, b"\0")


class NativeAlignmentTest(unittest.TestCase):
    def check_archive(self, libraries, *, suffix=".apk"):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / ("petu" + suffix)
            with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
                for name, value in libraries.items():
                    archive.writestr(name, value)
                archive.writestr("assets/not-a-native-library.so", b"ignored asset")
            return native.verify_archive(path)

    def test_apk_and_bundle_check_all_64_bit_native_libraries(self):
        for suffix, prefix in ((".apk", ""), (".aab", "base/")):
            with self.subTest(suffix=suffix):
                report = self.check_archive({
                    prefix + "lib/arm64-v8a/libfirst.so": elf(),
                    prefix + "lib/x86_64/libsecond.so": elf("x86_64"),
                    prefix + "lib/armeabi-v7a/libfirst.so": elf("armeabi-v7a", 4096),
                }, suffix=suffix)
                self.assertEqual(report["libraries"], 3)
                self.assertEqual(report["checked_64_bit"], 2)

    def test_rejects_4_kb_library_or_later_4_kb_segment(self):
        for abi in ("arm64-v8a", "x86_64"):
            for data in (elf(abi, 4096), elf(abi, second_alignment=4096)):
                with self.subTest(abi=abi), self.assertRaisesRegex(ValueError, "16 KB"):
                    self.check_archive({f"lib/{abi}/libcamera.so": data})

    def test_rejects_noncongruent_offsets_even_with_16_kb_alignment(self):
        with self.assertRaisesRegex(ValueError, "16 KB"):
            native.verify_elf(io.BytesIO(elf(offset=0, virtual=4096)), len(elf()), "arm64-v8a")

    def test_accepts_congruent_nonzero_offsets(self):
        data = elf(offset=4096, virtual=4096)
        self.assertEqual(native.verify_elf(io.BytesIO(data), len(data), "arm64-v8a"), 1)

    def test_larger_declared_alignment_must_also_be_congruent(self):
        data = elf(alignment=32768, offset=16384, virtual=0)
        with self.assertRaisesRegex(ValueError, "16 KB"):
            native.verify_elf(io.BytesIO(data), len(data), "arm64-v8a")

    def test_rejects_wrong_abi_truncation_and_malformed_program_table(self):
        good = elf()
        wrong_order = good[:5] + b"\x02" + good[6:]
        bad_phoff = bytearray(good)
        struct.pack_into("<Q", bad_phoff, 32, len(good) + 1)
        huge_phnum = bytearray(good)
        struct.pack_into("<H", huge_phnum, 56, 0xffff)
        for data in (b"not ELF", good[:30], good[:80], elf("x86_64"), wrong_order,
                     bytes(bad_phoff), bytes(huge_phnum)):
            with self.subTest(length=len(data)), self.assertRaises(ValueError):
                native.verify_elf(io.BytesIO(data), len(data), "arm64-v8a")

    def test_rejects_out_of_bounds_loadable_segment_and_empty_load_table(self):
        good = elf()
        no_load = bytearray(good)
        struct.pack_into("<I", no_load, 64, 0)
        truncated_segment = bytearray(good)
        struct.pack_into("<Q", truncated_segment, 64 + 32, len(good) + 1)
        struct.pack_into("<Q", truncated_segment, 64 + 40, len(good) + 1)
        for data in (no_load, truncated_segment):
            with self.subTest(data=data), self.assertRaises(ValueError):
                native.verify_elf(io.BytesIO(data), len(data), "arm64-v8a")

    def test_32_bit_only_architecture_cannot_bypass_64_bit_check(self):
        for abi in ("armeabi-v7a", "x86"):
            with self.subTest(abi=abi), self.assertRaisesRegex(ValueError, "64-bit counterpart"):
                self.check_archive({f"lib/{abi}/libcamera.so": elf(abi, 4096)})

    def test_checks_native_code_in_feature_modules_too(self):
        with self.assertRaisesRegex(ValueError, "feature/lib/arm64-v8a/libbad.so"):
            self.check_archive({"base/lib/arm64-v8a/libgood.so": elf(),
                                "feature/lib/arm64-v8a/libbad.so": elf(alignment=4096)}, suffix=".aab")

    def test_empty_or_unknown_native_architecture_is_not_a_pass(self):
        for libraries in ({}, {"lib/unknown/libcamera.so": elf()}):
            with self.subTest(libraries=libraries), self.assertRaises(ValueError):
                self.check_archive(libraries)


if __name__ == "__main__":
    unittest.main()
