#!/usr/bin/env python3
"""Which build of every app belongs to the next release, and do their contracts match?

The answer is read from the repositories at the moment of the check. No commit is written down here,
because a commit that somebody has to update is how these checks came to test apps that nobody would
publish. The rule, per app:

1. a commit that the caller names (the app whose release branch or pull request starts the check);
2. otherwise the highest build number above the published one, on develop or on a release branch;
   with the same number the release branch, because that is what will be signed. A release branch
   that was never published and that develop has passed does not count any more;
3. otherwise the published release itself, as the signed APK that people have.
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
from pathlib import Path

GITHUB = "https://github.com/onassau"
APPS = {
    "core": ("StreamCore", "nl.streamcore"),
    "companion": ("StreamCore-MetadataCompanion", "nl.streamcore.metadata.tmdb"),
    "mesh": ("StreamCore-SyncedDevicesMesh", "nl.streamcore.mesh"),
    "offline": ("StreamCore-OfflineTravelCinema", "nl.streamcore.offline"),
}
SHA = re.compile(r"[0-9a-f]{40}")
RELEASE = re.compile(r"v\d+\.\d+\.\d+")
IPC = "app/src/main/{}/nl/streamcore/ipc"


def git(repo, *args, check=True):
    p = subprocess.run(["git", "-C", str(repo), *args], text=True, capture_output=True)
    if check and p.returncode:
        raise RuntimeError(f"git {args[0]} in {repo}: {p.stderr.strip()[-400:]}")
    return p.stdout if p.returncode == 0 else None


def built(text):
    """Version name and build number from the Gradle file."""
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    code = re.search(r"versionCode\s*=\s*(\d+)", text)
    package = re.search(r'applicationId\s*=\s*"([^"]+)"', text)
    if not (name and code and package):
        raise ValueError("No version in the Gradle file")
    return package[1], name[1], int(code[1])


def choose(named, published, releases, develop):
    """named, develop: (ref, build) or None. published: (tag, build) or None. releases: list of (branch, build)."""
    if named:
        return *named, "candidate"
    floor = published[1] if published else 0
    # max() keeps the first of equal numbers: the release branch.
    newer = [r for r in [*releases, *([develop] if develop else [])] if r[1] > floor]
    if newer:
        return *max(newer, key=lambda r: r[1]), "candidate"
    if published:
        return *published, "published"
    raise ValueError("Nothing to publish and nothing published")


def self_test():
    d, p = ("origin/develop", 141), ("v0.8.1", 113)
    assert choose(None, p, [], d) == ("origin/develop", 141, "candidate")
    assert choose(None, p, [("origin/release/v0.8.1", 113), ("origin/release/v0.9.2", 141)], d) == ("origin/release/v0.9.2", 141, "candidate")
    assert choose(None, p, [("origin/release/v0.8.3", 115)], d) == ("origin/develop", 141, "candidate")
    assert choose(None, ("v0.8.1", 22), [("origin/release/v0.8.1", 22)], ("origin/develop", 22)) == ("v0.8.1", 22, "published")
    assert choose(None, None, [], ("origin/develop", 1)) == ("origin/develop", 1, "candidate")
    assert choose(("a" * 40, 7), p, [], d) == ("a" * 40, 7, "candidate")
    assert built('applicationId = "a.b"; versionCode = 12; versionName = "0.9.2"') == ("a.b", "0.9.2", 12)
    try:
        choose(None, None, [], None)
        raise AssertionError("An empty set was accepted")
    except ValueError:
        pass


def version(repo, ref):
    text = git(repo, "show", f"{ref}:app/build.gradle.kts", check=False)
    return built(text) if text else None


def resolve(root, app, named):
    name, package = APPS[app]
    repo = root / app
    if not (repo / ".git").exists():
        subprocess.run(["git", "clone", "--quiet", "--filter=blob:none", "--no-checkout", f"{GITHUB}/{name}.git", str(repo)], check=True)
    ref = None
    if named:
        if not SHA.fullmatch(named):
            raise ValueError(f"{app}: give a full commit")
        if git(repo, "cat-file", "-e", named + "^{commit}", check=False) is None:
            git(repo, "fetch", "--quiet", "origin", named)
        ref = (named, version(repo, named)[2])
    tags = [t for t in git(repo, "tag", "--list", "v*").split() if RELEASE.fullmatch(t)]
    published = max(((t, v[2]) for t in tags if (v := version(repo, t))), key=lambda t: t[1], default=None)
    heads = git(repo, "for-each-ref", "--format=%(refname:short)", "refs/remotes/origin/release/").split()
    releases = [(h, v[2]) for h in heads if RELEASE.fullmatch(h.rsplit("/", 1)[1]) and (v := version(repo, h))]
    develop = version(repo, "origin/develop")
    ref, build, kind = choose(ref, published, releases, ("origin/develop", develop[2]) if develop else None)
    found = version(repo, ref)
    if found[0] != package:
        raise ValueError(f"{app}: {ref} builds {found[0]}, not {package}")
    commit = git(repo, "rev-parse", ref + "^{commit}").strip()
    git(repo, "checkout", "--quiet", "--detach", commit)
    return {"repository": name, "package": package, "commit": commit, "from": "named commit" if named else ref.removeprefix("origin/"),
            "version": found[1], "build": build, "kind": kind, "published": published[0] if published else None}


def use(root, app, chosen):
    """The set that was chosen before, for a later job of the same run: develop may have moved in the meantime."""
    if chosen["repository"] != APPS[app][0] or not SHA.fullmatch(chosen["commit"]):
        raise ValueError(f"{app}: not an answer of this script")
    repo = root / app
    if not (repo / ".git").exists():
        subprocess.run(["git", "clone", "--quiet", "--filter=blob:none", "--no-checkout", f"{GITHUB}/{chosen['repository']}.git", str(repo)], check=True)
    if git(repo, "cat-file", "-e", chosen["commit"] + "^{commit}", check=False) is None:
        git(repo, "fetch", "--quiet", "origin", chosen["commit"])
    git(repo, "checkout", "--quiet", "--detach", chosen["commit"])
    return chosen


def contracts(root):
    """StreamCore defines the contracts; the copy in an add-on that is about to be published must be the same file.
    A published add-on may lack what was added since. Whether it still works follows from running it."""
    different, compared = [], []
    for app in list(APPS)[1:]:
        for kind in ("java", "aidl"):
            folder = root / app / IPC.format(kind)
            for file in sorted(folder.glob("*")) if folder.exists() else []:
                own = root / "core" / IPC.format(kind) / file.name
                compared.append(f"{app}/{file.name}")
                if not own.exists() or hashlib.sha256(own.read_bytes()).digest() != hashlib.sha256(file.read_bytes()).digest():
                    different.append(f"{app}/{file.name}")
    if not any(c.startswith("companion/") for c in compared) or not any(c.startswith("offline/") for c in compared):
        raise RuntimeError("The contract files were not found; the check would pass without comparing anything")
    return compared, different


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--self-test", action="store_true")
    p.add_argument("--root", type=Path, help="folder for the four checkouts")
    p.add_argument("--out", type=Path)
    p.add_argument("--strict", action="store_true", help="fail when a contract file differs in an app that is still to be published")
    p.add_argument("--same-as", type=Path, help="the report of a gate; fail when another commit would be published now")
    p.add_argument("--chosen", help="an earlier answer as JSON; replaces every rule and every named commit")
    for app in APPS:
        p.add_argument(f"--{app}", default="", help="exact commit; empty: what would be published now")
    o = p.parse_args()
    self_test()
    if o.self_test:
        print("Release set rules passed")
        return 0
    o.root.mkdir(parents=True, exist_ok=True)
    chosen = json.loads(o.chosen) if o.chosen else None
    apps = {app: use(o.root, app, chosen[app]) if chosen else resolve(o.root, app, getattr(o, app)) for app in APPS}
    compared, different = contracts(o.root)
    o.out.write_text(json.dumps({"apps": apps, "contracts": {"compared": compared, "different": different}}, indent=2) + "\n")
    lines = ["## The release set", "", "| App | Version | Build | Taken from | Commit |", "|---|---|---|---|---|"]
    lines += [f"| {a['repository']} | {a['version']} | {a['build']} | {a['from']}{' (signed APK)' if a['kind'] == 'published' else ''} | `{a['commit'][:12]}` |" for a in apps.values()]
    lines += ["", f"Contract files: {len(compared)} compared, " + (f"**different: {', '.join(different)}**" if different else "all the same as in StreamCore.")]
    print("\n".join(lines))
    if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
        Path(summary).open("a").write("\n".join(lines) + "\n\n")
    if output := os.environ.get("GITHUB_OUTPUT"):
        Path(output).open("a").write("".join(f"{app}={a['commit']}\n" for app, a in apps.items()) + f"json={json.dumps(apps)}\n")
    if o.same_as:
        tested = json.loads(o.same_as.read_text())
        moved = [f"{a['repository']} {a['commit'][:12]}" for app, a in apps.items() if tested["apps"][app]["commit"] != a["commit"]]
        if moved or not tested["compatible"]:
            print("Not tested together: " + (", ".join(moved) or "the gate failed") + ". Start the gate again on this branch.")
            return 1
    behind = [d for d in different if apps[d.split("/")[0]]["kind"] == "candidate"]
    if behind and o.strict:
        print("Update these files in the add-on before it is published: " + ", ".join(behind))
    return 1 if behind and o.strict else 0


if __name__ == "__main__":
    raise SystemExit(main())
