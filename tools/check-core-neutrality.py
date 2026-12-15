#!/usr/bin/env python3
"""Engineering-only Core neutrality smoke gate. Not included in the APK."""
import argparse
import io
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

def apk_hits(path):
    hits = []
    with zipfile.ZipFile(path) as archive:
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            if matched(entry.filename.encode()) or matched(archive.read(entry)):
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
        z.writestr("classes.dex", b"neutral metadata")
    fixture.seek(0)
    assert apk_hits(fixture) == ["resources.arsc"]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path)
    parser.add_argument("--apk", type=Path, action="append", default=[])
    parser.add_argument("--dependencies", type=Path)
    args = parser.parse_args()
    self_test()
    hits = []
    if args.root:
        roots = [args.root / "app/src", args.root / "fastlane/metadata/android"]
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
