#!/usr/bin/env python3
"""Check packaged native ELF compatibility with Android's 16 KB page size.

Accepts an APK or Android App Bundle. This checks every packaged native library's
ELF headers, not just ZIP alignment: zipalign cannot repair a 4 KB-linked ELF.
APK ZIP alignment remains a separate `zipalign -c -P 16 4` check. A passing result
does not replace testing the app on a 16 KB Android device/emulator.
"""
from __future__ import annotations

import argparse
from pathlib import Path
import re
import struct
from typing import BinaryIO
import zipfile

PAGE_SIZE = 16 * 1024
# ELF class and machine for the Android ABIs packaged by the application.
ABIS = {"arm64-v8a": (2, 183), "x86_64": (2, 62),
        "armeabi-v7a": (1, 40), "x86": (1, 3)}
MAX_LIBRARY_SIZE = 512 * 1024 * 1024


def verify_elf(source: BinaryIO, size: int, abi: str) -> int:
    """Validate ELF/program headers and return the number of loadable segments."""
    if abi not in ABIS:
        raise ValueError(f"Unsupported Android ABI: {abi}")
    ident = source.read(16)
    if len(ident) != 16 or ident[:4] != b"\x7fELF":
        raise ValueError("Missing or truncated ELF identification")
    elf_class, machine = ABIS[abi]
    if ident[4] != elf_class or ident[5] != 1 or ident[6] != 1:
        raise ValueError(f"ELF class/byte order/version does not match {abi}")
    header_format = "<HHIQQQIHHHHHH" if elf_class == 2 else "<HHIIIIIHHHHHH"
    header_size = 64 if elf_class == 2 else 52
    header = source.read(header_size - 16)
    if len(header) != header_size - 16:
        raise ValueError("Truncated ELF header")
    values = struct.unpack(header_format, header)
    kind, actual_machine, version = values[:3]
    phoff, ehsize, phentsize, phnum = values[4], values[7], values[8], values[9]
    expected_phsize = 56 if elf_class == 2 else 32
    if kind != 3 or actual_machine != machine or version != 1 or ehsize != header_size:
        raise ValueError(f"Invalid shared-library ELF header for {abi}")
    if (phoff < header_size or phentsize != expected_phsize or not 0 < phnum < 4096
            or phoff + phnum * phentsize > size):
        raise ValueError("Invalid or truncated ELF program-header table")
    source.seek(phoff)
    table = source.read(phnum * phentsize)
    if len(table) != phnum * phentsize:
        raise ValueError("Truncated ELF program-header table")
    loads = 0
    for i in range(phnum):
        segment = struct.unpack_from("<IIQQQQQQ" if elf_class == 2 else "<IIIIIIII",
                                     table, i * phentsize)
        if segment[0] != 1:  # PT_LOAD
            continue
        loads += 1
        if elf_class == 2:
            offset, virtual, file_size, memory_size, alignment = (
                segment[2], segment[3], segment[5], segment[6], segment[7])
        else:
            offset, virtual, file_size, memory_size, alignment = (
                segment[1], segment[2], segment[4], segment[5], segment[7])
        if file_size > memory_size or offset + file_size > size:
            raise ValueError("Invalid or truncated ELF loadable segment")
        if elf_class == 2 and (alignment < PAGE_SIZE or alignment & (alignment - 1)
                              or offset % alignment != virtual % alignment):
            raise ValueError("64-bit PT_LOAD is not aligned for 16 KB pages")
    if not loads:
        raise ValueError("ELF contains no loadable segments")
    return loads


def verify_archive(path: Path) -> dict:
    suffix = path.suffix.lower()
    if suffix not in {".apk", ".aab"}:
        raise ValueError("Expected an .apk or .aab artifact")
    pattern = (r"lib/([^/]+)/[^/]+\.so" if suffix == ".apk" else
               r"[^/]+/lib/([^/]+)/[^/]+\.so")
    abis: set[str] = set()
    names: set[str] = set()
    checked_64_bit = 0
    with zipfile.ZipFile(path) as archive:
        for entry in archive.infolist():
            match = re.fullmatch(pattern, entry.filename)
            if not match:
                continue
            if entry.filename in names:
                raise ValueError(f"Duplicate native library: {entry.filename}")
            names.add(entry.filename)
            abi = match[1]
            if not 0 < entry.file_size <= MAX_LIBRARY_SIZE:
                raise ValueError(f"Invalid native library size: {entry.filename}")
            try:
                with archive.open(entry) as source:
                    verify_elf(source, entry.file_size, abi)
            except ValueError as error:
                raise ValueError(f"{entry.filename}: {error}") from None
            abis.add(abi)
            checked_64_bit += int(ABIS[abi][0] == 2)
    if not names:
        raise ValueError("Artifact contains no packaged native libraries")
    # Play requires a corresponding 64-bit architecture when shipping 32-bit
    # native code. Do not mistake a 32-bit-only artifact for a successful 16 KB
    # check, or require ARM code in an intentionally x86_64-only artifact.
    for narrow, wide in (("armeabi-v7a", "arm64-v8a"), ("x86", "x86_64")):
        if narrow in abis and wide not in abis:
            raise ValueError(f"Native ABI {narrow} is missing its 64-bit counterpart {wide}")
    return dict(libraries=len(names), checked_64_bit=checked_64_bit, abis=sorted(abis))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artifact", type=Path)
    args = parser.parse_args()
    try:
        report = verify_archive(args.artifact)
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        parser.exit(1, f"Native alignment verification failed: {error}\n")
    print(f"16 KB native ELF alignment verified: {report['libraries']} libraries, "
          f"{report['checked_64_bit']} 64-bit ({', '.join(report['abis'])}).")
