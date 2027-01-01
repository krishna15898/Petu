#!/usr/bin/env python3
"""Verify named JNI contracts in the actual minified APK, without running inference.

Contracts come from LiteRT-LM v0.21.0's kotlin/.../jni/litertlm.cc. Reading defined
DEX methods (not string references or R8 mapping entries) detects removal, renaming,
signature changes and static conversion. No APK string values are printed.
"""
from pathlib import Path
import argparse
import re
import struct
import zipfile

PREFIX = "Lcom/google/ai/edge/litertlm/"
CONTRACTS = {
    "ThinkingConfig": {("getEnableThinking", "()Z"), ("getThinkingTokenBudget", "()I")},
    "SamplerConfig": {("getTopK", "()I"), ("getTopP", "()D"),
                      ("getTemperature", "()D"), ("getSeed", "()I")},
    "InputData$Text": {("getText", "()Ljava/lang/String;")},
    "InputData$Audio": {("getBytes", "()[B")},
    "InputData$Image": {("getBytes", "()[B")},
    "BenchmarkInfo": {("<init>", "(DDIIDDLjava/util/Map;ID)V")},
    "LiteRtLmJni$TextScoringResult": {("<init>", "([F[I[[F)V")},
    "SyncPlan": {("<init>", "(ZJJJLjava/lang/String;)V")},
    "ModelSync$wrapRangeFetcher$1": {("fetch", "(JJJ)I")},
    "EmbeddingResponse": {("<init>", "([F)V")},
    "LiteRtLmJniException": {("<init>", "(Ljava/lang/String;)V")},
    "RepetitionPenaltyConfig": {(name, "()Ljava/lang/Float;") for name in
                                ("getRepetitionPenalty", "getPresencePenalty", "getFrequencyPenalty")}
                               | {("getWindowSize", "()Ljava/lang/Integer;")},
    "NoRepeatNgramConfig": {(name, "()Ljava/lang/Integer;") for name in ("getNoRepeatNgramSize", "getWindowSize")},
    "Conversation$JniMessageCallbackImpl": {("onMessage", "(Ljava/lang/String;)V"),
                                            ("onDone", "(Ljava/lang/String;)V"), ("onError", "(ILjava/lang/String;)V")},
    "Session$StreamCallback": {("onNext", "(Ljava/lang/String;)V"),
                               ("onDone", "()V"), ("onError", "(ILjava/lang/String;)V")},
}
REQUIRED = {PREFIX + name + ";": methods for name, methods in CONTRACTS.items()}


def defined_methods(data: bytes, wanted: set[str]) -> dict[str, set[tuple[str, str]]]:
    """Read class_data definitions from standard single-header Android DEX files."""
    if len(data) < 112 or data[:4] != b"dex\n" or data[4:8] not in (
        b"035\0", b"037\0", b"038\0", b"039\0", b"040\0",
    ):
        raise ValueError("Unsupported or truncated DEX header")

    def u32(offset):
        return struct.unpack_from("<I", data, offset)[0]

    def uleb(offset):
        value = 0
        for shift in range(0, 35, 7):
            byte = data[offset]
            offset += 1
            value |= (byte & 127) << shift
            if byte < 128:
                return value, offset
        raise ValueError("Invalid DEX ULEB128")

    string_count, strings = u32(56), u32(60)
    type_count, types = u32(64), u32(68)
    proto_count, protos = u32(72), u32(76)
    method_count, methods = u32(88), u32(92)
    class_count, classes = u32(96), u32(100)

    def string(index):
        if index >= string_count:
            raise ValueError("Invalid DEX string index")
        _, start = uleb(u32(strings + 4 * index))
        # All contract identifiers/descriptors are ASCII. Avoid reading unrelated
        # APK strings, including build credentials, into diagnostic output.
        return data[start:data.index(0, start)].decode("ascii", errors="replace")

    def typename(index):
        if index >= type_count:
            raise ValueError("Invalid DEX type index")
        return string(u32(types + 4 * index))

    def signature(index):
        if index >= proto_count:
            raise ValueError("Invalid DEX prototype index")
        offset = protos + 12 * index
        parameters = u32(offset + 8)
        args = "" if not parameters else "".join(
            typename(struct.unpack_from("<H", data, parameters + 4 + 2 * i)[0])
            for i in range(u32(parameters))
        )
        return "(" + args + ")" + typename(u32(offset + 4))

    found = {}
    for i in range(class_count):
        offset = classes + 32 * i
        class_index = u32(offset)
        name = typename(class_index)
        if name not in wanted:
            continue
        found[name] = set()
        cursor = u32(offset + 24)
        if not cursor:
            continue
        counts = []
        for _ in range(4):
            count, cursor = uleb(cursor)
            counts.append(count)
        for _ in range(counts[0] + counts[1]):
            _, cursor = uleb(cursor)  # field index delta
            _, cursor = uleb(cursor)  # access flags
        for count in counts[2:]:
            method_index = 0
            for _ in range(count):
                delta, cursor = uleb(cursor)
                method_index += delta
                flags, cursor = uleb(cursor)
                _, cursor = uleb(cursor)  # code offset
                if method_index >= method_count:
                    raise ValueError("Invalid DEX method index")
                owner, proto, member = struct.unpack_from("<HHI", data, methods + 8 * method_index)
                if owner != class_index:
                    raise ValueError("DEX method owner differs from its definition")
                if not flags & 8:  # JNI GetMethodID contracts require instance methods.
                    found[name].add((string(member), signature(proto)))
    return found


def verify_apk(apk: Path, required=REQUIRED) -> None:
    found = {}
    with zipfile.ZipFile(apk) as archive:
        dexes = [n for n in archive.namelist() if re.fullmatch(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex", n)]
        if not dexes:
            raise ValueError("APK contains no DEX files")
        for name in dexes:
            definitions = defined_methods(archive.read(name), set(required))
            if found.keys() & definitions.keys():
                raise ValueError("Duplicate JNI class definitions across DEX files")
            found.update(definitions)
    missing = [name + "->" + method + sig for name, members in required.items()
               for method, sig in sorted(members - found.get(name, set()))]
    if missing:
        raise ValueError("Minified APK lost LiteRT-LM JNI contracts: " + ", ".join(missing))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    verify_apk(args.apk)
    print("Minified APK retains all pinned LiteRT-LM JNI contracts.")
