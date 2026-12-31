#!/usr/bin/env python3
"""Fail-closed, shared change classifier for unsigned CI. No network or secrets."""
import argparse
import json
import os
import re
import subprocess
from pathlib import Path

KEYS = ("core", "integration", "companion", "release")
FULL = dict.fromkeys(KEYS, True)
IPC = {
    "MetadataContract.kt", "MetadataDetails.kt", "MetadataDialog.kt",
    "MetadataVisual.kt", "MetadataCache.kt", "MetadataPreferences.kt",
    "HeadlessLookupPanel.kt", "MetadataServiceClient.kt", "MetadataWire.kt", "RatingsWire.kt", "PeopleWire.kt", "MetadataEngine.kt", "SigningIdentity.kt", "MetadataHeadlessTest.kt", "IntelligentMatching.kt", "AutomaticMetadataPanel.kt", "RememberedMetadataMatch.kt",
}

def classify(paths, full=False):
    if full:
        return FULL.copy()
    result = dict.fromkeys(KEYS, False)
    for path in paths:
        if path in ("README.md", "CHANGELOG.md") or path.startswith("docs/"):
            continue
        if path.startswith("addons/"):
            if path.endswith("/README.md"):
                continue
            result["companion"] = result["integration"] = True
            continue
        if path.startswith("fastlane/metadata/android/"):
            # Listings are part of the neutrality policy.
            result["core"] = True
            continue
        if path.startswith("app/src/"):
            result["core"] = result["integration"] = True
            if Path(path).name in IPC:
                result["companion"] = True
            if (Path(path).name in {"MetadataServiceClient.kt", "MetadataWire.kt", "SigningIdentity.kt"} or
                path.endswith("/AndroidManifest.xml") or
                "/res/xml/" in path or "/jniLibs/" in path or
                "/cpp/" in path or not path.startswith(
                    ("app/src/main/", "app/src/test/", "app/src/androidTest/", "app/src/debug/"))):
                result["release"] = result["companion"] = True
            continue
        # Build files, dependencies, security/CI tooling, unfamiliar paths:
        # never assume that an unknown file is documentation.
        return FULL.copy()
    return result

def git(*args):
    return subprocess.check_output(["git", *args])

def determine():
    event = os.environ.get("GITHUB_EVENT_NAME", "")
    ref = os.environ.get("GITHUB_REF", "")
    target = os.environ.get("GITHUB_BASE_REF", "")
    if (event not in ("push", "pull_request") or
        ref.startswith(("refs/heads/release/", "refs/tags/")) or
        target.startswith("release/")):
        return FULL.copy(), "manual/release/tag/unknown event"
    try:
        payload = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
        base = payload["before"] if event == "push" else payload["pull_request"]["base"]["sha"]
        if not re.fullmatch(r"[0-9a-f]{40}", base) or base == "0" * 40:
            return FULL.copy(), "new branch or missing base"
        git("cat-file", "-e", base + "^{commit}")
        # Compare actual snapshots, including deletions and both sides of renames.
        raw = git("diff", "--no-renames", "--name-only", "-z", base, "HEAD", "--")
        paths = [os.fsdecode(p) for p in raw.split(b"\0") if p]
        return classify(paths), f"{len(paths)} changed paths"
    except (OSError, KeyError, TypeError, ValueError, subprocess.CalledProcessError):
        return FULL.copy(), "diff unavailable; all gates required"

def self_test():
    assert not any(classify(["README.md", "docs/badges/build.svg"]).values())
    assert classify(["app/src/main/java/nl/streamcore/Player.kt"]) == dict(core=True,integration=True,companion=False,release=False)
    assert classify(["app/src/main/java/nl/streamcore/MetadataContract.kt"]) == dict(core=True,integration=True,companion=True,release=False)
    assert classify(["addons/example/app/src/main/Example.kt"]) == dict(core=False,integration=True,companion=True,release=False)
    assert classify(["fastlane/metadata/android/en-US/title.txt"]) == dict(core=True,integration=False,companion=False,release=False)
    assert classify(["app/src/main/AndroidManifest.xml"]) == FULL
    assert classify(["app/src/main/java/nl/streamcore/ipc/MetadataWire.kt"]) == FULL
    assert classify(["app/src/main/java/nl/streamcore/MetadataServiceClient.kt"]) == FULL
    assert classify(["app/src/main/java/nl/streamcore/HeadlessLookupPanel.kt"]) == dict(core=True,integration=True,companion=True,release=False)
    assert classify(["app/build.gradle.kts"]) == FULL
    assert classify([".github/workflows/android.yml"]) == FULL
    assert classify(["unknown-file"]) == FULL
    assert classify(["docs/foo.md"],full=True) == FULL
    assert classify(["addons/example/README.md","app/src/main/java/nl/streamcore/Player.kt"])["core"]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    self_test()
    if args.self_test:
        print("Impact policy fixtures passed")
        return
    result, reason = determine()
    lines = [f"{k}={str(v).lower()}" for k,v in result.items()]
    print(reason + ": " + ", ".join(lines))
    with open(os.environ["GITHUB_OUTPUT"], "a") as out:
        out.write("\n".join(lines)+"\n")
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as out:
        out.write("### Change impact\n"+reason+"\n\n"+"".join(f"- {k}: {'required' if v else 'not applicable'}\n" for k,v in result.items()))

if __name__ == "__main__":
    main()
