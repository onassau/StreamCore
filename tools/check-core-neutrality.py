#!/usr/bin/env python3
"""Engineering-only Core neutrality smoke gate. Not included in the APK."""
import argparse
import io
import hashlib
import struct
import re
import sys
import zipfile
from pathlib import Path

# Known prohibited service identifiers; extend during dependency/feature reviews.
TERMS = ("tmdb", "themoviedb", "the movie database", "tvdb", "thetvdb",
         "the tv database", "trakt", "imdb", "justwatch", "omdb", "omdbapi",
         "netflix", "disney+", "hbo max", "prime video", "apple tv+")
PATTERN = re.compile(
    rb"(?<![A-Za-z0-9])(?:" +
    b"|".join(re.escape(t.encode("ascii")) for t in TERMS) +
    rb")(?![A-Za-z0-9])", re.I
)

def matched(data):
    # Raw UTF-8/ASCII (DEX, native strings, files) and both UTF-16 alignments
    # (Android resource string pools). Avoid reporting matched content.
    if PATTERN.search(data):
        return True
    for encoding in ("utf-16-le", "utf-16-be"):
        for offset in (0, 1):
            decoded = data[offset:].decode(encoding, errors="replace")
            if PATTERN.search(decoded.encode("utf-8")):
                return True
    return False

# Exact fingerprints from the independently inspected previous verified Core APK
# (e5adfa1 / artifact 16893074668). AndroidX URL/TLD recognition regexes list
# registered top-level domains; these four strings contain no service endpoint
# or integration. No wildcard, file-wide, term-wide or library-wide exemption.
GENERIC_TLD_REGEX_SHA256 = frozenset({
    "3b69025d71212af7eb75fb559f88c45766f2585822519f922fe02ba948a362bd",
    "57346bb180f93bfabe92964cd90b8ccf7c5f69512a2a61a288c24505fdc06204",
    "b59a3d4b3d811acdae078458b3d62d0cd653bb78679fe1794283d592a1d42ccd",
    "f2101b2e2a59585193a40007e25872f96ab9b0e8e9318368181b5aa883dbc106",
})

def dex_strings(data):
    # Standard DEX string_ids table; fail closed on invalid input.
    if len(data) < 112 or not re.fullmatch(rb"dex\n0[0-9]{2}\x00", data[:8]):
        raise ValueError("Invalid DEX header")
    count, offset = struct.unpack_from("<II", data, 56)
    if count > len(data) // 4 or offset + 4 * count > len(data):
        raise ValueError("Invalid DEX string table")
    for i in range(count):
        pos = struct.unpack_from("<I", data, offset + 4 * i)[0]
        if pos >= len(data):
            raise ValueError("Invalid DEX string offset")
        for _ in range(5):
            byte = data[pos]
            pos += 1
            if byte < 128:
                break
        else:
            raise ValueError("Invalid DEX string length")
        end = data.index(b"\x00", pos)
        yield data[pos:end]

def dex_hits(data):
    # DEX stores ASCII within MUTF-8; test actual strings rather than
    # interpreting arbitrary bytecode as UTF-16. Keep all unreviewed hits.
    for value in dex_strings(data):
        if PATTERN.search(value):
            if hashlib.sha256(value).hexdigest() in GENERIC_TLD_REGEX_SHA256:
                continue
            yield sorted({m.group().decode("ascii").lower() for m in PATTERN.finditer(value)})

def apk_hits(path):
    hits = []
    with zipfile.ZipFile(path) as archive:
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            data = archive.read(entry)
            if matched(entry.filename.encode()):
                hits.append(entry.filename)
            elif re.fullmatch(r"classes[0-9]*\.dex", entry.filename):
                for terms in dex_hits(data):
                    hits.append(entry.filename + " [" + ", ".join(terms) + "]")
            elif matched(data):
                hits.append(entry.filename)
    return hits

def self_test():
    assert matched(b"https://api.themoviedb.org/3")
    assert matched("Trakt integration".encode("utf-16-le"))
    assert matched(b"\x00" + "IMDb".encode("utf-16-be"))
    assert not matched(b"generic metadata service; player provider")
    assert not matched(b"unrelatedtmdbword")
    fixture = io.BytesIO()
    with zipfile.ZipFile(fixture, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("resources.arsc", "TVDB".encode("utf-16-le"))
        z.writestr("assets/neutral.txt", b"neutral metadata")
    fixture.seek(0)
    assert apk_hits(fixture) == ["resources.arsc"]
    # Tiny synthetic DEX string table verifies real service names still fail.
    strings = [b"generic metadata", b"https://api.themoviedb.org/3", b"imdb"]
    data = bytearray(112 + 4 * len(strings))
    data[:8] = b"dex\n035\x00"
    struct.pack_into("<II", data, 56, len(strings), 112)
    for i, value in enumerate(strings):
        struct.pack_into("<I", data, 112 + 4 * i, len(data))
        data.extend(bytes([len(value)]) + value + b"\x00")
    assert list(dex_hits(data)) == [["themoviedb"], ["imdb"]]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path)
    parser.add_argument("--apk", type=Path, action="append", default=[])
    parser.add_argument("--dependencies", type=Path)
    args = parser.parse_args()
    self_test()
    hits = []
    if args.root:
        roots = [args.root / "app/src", args.root / "fastlane/metadata/android", args.root / "Demo-data"]
        files = [args.root / f for f in ("app/build.gradle.kts", "app/proguard-rules.pro",
                 "settings.gradle.kts", "build.gradle.kts", "gradle.properties")]
        for root in roots:
            if not root.is_dir():
                raise SystemExit("Required Core source/listing directory missing: " + str(root))
            files.extend(p for p in root.rglob("*") if p.is_file())
        for path in files:
            if path.is_file() and (matched(str(path.relative_to(args.root)).encode()) or matched(path.read_bytes())):
                hits.append(str(path.relative_to(args.root)))
    if args.dependencies and matched(args.dependencies.read_bytes()):
        hits.append("Core runtime dependency report")
    for apk in args.apk:
        hits.extend(f"{apk.name}:{entry}" for entry in apk_hits(apk))
    if hits:
        for path in hits:
            print("Core neutrality violation:", path, file=sys.stderr)
        return 1
    print("Core neutrality smoke gate passed (known identifiers; not a full license or behavior audit).")
    return 0

if __name__ == "__main__":
    sys.exit(main())
