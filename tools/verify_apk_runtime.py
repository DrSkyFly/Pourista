#!/usr/bin/env python3
"""Проверяет упаковку APK; не заменяет запуск на телефоне или эмуляторе."""

import argparse
from dataclasses import dataclass, field
from pathlib import Path
import re
import struct
import subprocess
import sys
from zipfile import BadZipFile, ZipFile, ZIP_STORED


@dataclass
class Element:
    name: str
    attrs: dict[str, str] = field(default_factory=dict)
    children: list["Element"] = field(default_factory=list)


def read_manifest(apk: Path, aapt2: str) -> Element:
    result = subprocess.run(
        [aapt2, "dump", "xmltree", str(apk), "--file", "AndroidManifest.xml"],
        check=True, capture_output=True, text=True,
    )
    root = Element("root")
    stack = [(-1, root)]
    for line in result.stdout.splitlines():
        match = re.match(r"^(\s*)E: ([^\s(]+)", line)
        if match:
            indent = len(match[1])
            while stack[-1][0] >= indent:
                stack.pop()
            node = Element(match[2])
            stack[-1][1].children.append(node)
            stack.append((indent, node))
            continue
        match = re.match(r'^\s*A: ([^=(]+)(?:\([^)]*\))?=(.*)$', line)
        if match:
            key = match[1].replace("http://schemas.android.com/apk/res/android:", "android:")
            literal = re.match(r'^"([^"]*)"', match[2])
            stack[-1][1].attrs[key] = literal[1] if literal else match[2]
    manifests = [node for node in root.children if node.name == "manifest"]
    if len(manifests) != 1 or not manifests[0].attrs.get("package"):
        raise ValueError("aapt2 did not return a manifest with a package name")
    return manifests[0]


def dex_classes(data: bytes) -> dict[str, int]:
    # Нужны class_defs, а не type_ids: последние содержат и ссылки на отсутствующие классы.
    if len(data) < 112 or not re.fullmatch(rb"dex\n0(?:3[5-9]|40)\x00", data[:8]):
        raise ValueError("unsupported DEX header (expected standalone DEX 035–040)")
    if struct.unpack_from("<I", data, 40)[0] != 0x12345678:
        raise ValueError("unsupported DEX byte order")

    def table(header: int, stride: int) -> tuple[int, int]:
        count, offset = struct.unpack_from("<II", data, header)
        if offset + count * stride > len(data):
            raise ValueError("truncated DEX table")
        return count, offset

    string_count, string_offset = table(56, 4)
    type_count, type_offset = table(64, 4)
    class_count, class_offset = table(96, 32)

    def class_name(type_index: int) -> str:
        if type_index >= type_count:
            raise ValueError("invalid DEX type index")
        string_index = struct.unpack_from("<I", data, type_offset + type_index * 4)[0]
        if string_index >= string_count:
            raise ValueError("invalid DEX string index")
        offset = struct.unpack_from("<I", data, string_offset + string_index * 4)[0]
        for _ in range(5):
            byte = data[offset]
            offset += 1
            if byte < 128:
                break
        else:
            raise ValueError("invalid DEX string length")
        end = data.index(b"\0", offset)
        name = data[offset:end].decode("utf-8", errors="surrogatepass")
        if not (name.startswith("L") and name.endswith(";")):
            raise ValueError("invalid DEX class descriptor")
        return name[1:-1].replace("/", ".")

    return {
        class_name(struct.unpack_from("<I", data, class_offset + index * 32)[0]):
        struct.unpack_from("<I", data, class_offset + index * 32 + 4)[0]
        for index in range(class_count)
    }


def apk_classes(apk: Path) -> dict[str, int]:
    classes = {}
    with ZipFile(apk) as archive:
        dex_names = [name for name in archive.namelist() if re.fullmatch(r"classes(?:[2-9]|[1-9]\d+)?\.dex", name)]
        if not dex_names:
            raise ValueError(f"no DEX files in {apk}")
        for name in dex_names:
            classes.update(dex_classes(archive.read(name)))
    return classes


def audio_resources(apk: Path) -> tuple[int, list[str]]:
    # SoundPool.load(context, resId) открывает resource FD: ZIP-сжатие делает его недоступным.
    with ZipFile(apk) as archive:
        sounds = [
            item for item in archive.infolist()
            if re.fullmatch(r"res/raw(?:-[^/]+)?/[^/]+\.(?:wav|ogg|mp3|m4a|aac|flac|opus)",
                            item.filename, re.IGNORECASE)
        ]
    return len(sounds), sorted(item.filename for item in sounds if item.compress_type != ZIP_STORED)


def required_classes(manifest: Element) -> dict[str, str]:
    package = manifest.attrs["package"]
    required = {}

    def add(node: Element, attr: str = "android:name") -> None:
        name = node.attrs.get(attr)
        if name:
            if name.startswith("@"):
                raise ValueError(f"unresolved component name in <{node.name}>: {name}")
            if name.startswith("."):
                name = package + name
            elif "." not in name:
                name = package + "." + name
            # Платформенные компоненты поставляет Android, а не приложение.
            if not name.startswith("android."):
                required[name] = f"<{node.name}> {attr}"

    for application in manifest.children:
        if application.name != "application":
            continue
        add(application)
        add(application, "android:appComponentFactory")
        for node in application.children:
            if node.name in {"activity", "provider", "service", "receiver"}:
                add(node)
            elif node.name == "activity-alias":
                add(node, "android:targetActivity")
            if node.name == "provider":
                for metadata in node.children:
                    if metadata.name == "meta-data" and metadata.attrs.get("android:value") == "androidx.startup":
                        add(metadata)
    if not required:
        raise ValueError("manifest contains no application classes to verify")
    return required


def stable_external_classes(classes: dict[str, int], package: str) -> set[str]:
    # Имена D8/R8-лямбд меняются между сборками; сравниваем только внешние верхнеуровневые классы.
    return {
        name for name, flags in classes.items()
        if not flags & 0x1000 and "$" not in name
        and not name.startswith((package + ".", "android."))
        and name.rsplit(".", 1)[-1] not in {"R", "BuildConfig"}
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--aapt2", required=True, help="path to Android SDK aapt2")
    parser.add_argument("--reference-apk", type=Path,
                        help="optional unminified APK with the same dependency versions")
    args = parser.parse_args()
    try:
        manifest = read_manifest(args.apk, args.aapt2)
        classes = apk_classes(args.apk)
        required = required_classes(manifest)
        missing = {name: why for name, why in required.items() if name not in classes}
        sound_count, compressed_sounds = audio_resources(args.apk)
        if args.reference_apk:
            reference = apk_classes(args.reference_apk)
            for name in stable_external_classes(reference, manifest.attrs["package"]) - classes.keys():
                missing.setdefault(name, "external class present in reference APK")
        if missing:
            print(f"FAIL: {len(missing)} required classes missing from DEX definitions:", file=sys.stderr)
            ordered = sorted(missing.items(), key=lambda item: (item[1].startswith("external"), item[0]))
            for name, why in ordered[:40]:
                print(f"  {name} ({why})", file=sys.stderr)
            if len(missing) > 40:
                print(f"  ... and {len(missing) - 40} more", file=sys.stderr)
        if compressed_sounds:
            print(f"FAIL: {len(compressed_sounds)} raw audio resources are ZIP-compressed; "
                  "SoundPool requires uncompressed resources:", file=sys.stderr)
            for name in compressed_sounds:
                print(f"  {name}", file=sys.stderr)
        if missing or compressed_sounds:
            return 1
        print(f"PASS: {len(required)} manifest/startup classes found in {len(classes)} DEX definitions.")
        if sound_count:
            print(f"PASS: all {sound_count} raw audio resources are stored without ZIP compression.")
        if args.reference_apk:
            print("PASS: stable external classes from reference APK are present.")
        return 0
    except (OSError, ValueError, IndexError, struct.error, BadZipFile, subprocess.CalledProcessError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
