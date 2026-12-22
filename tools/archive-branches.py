#!/usr/bin/env python3
"""Archive a reviewed, exact branch inventory. No credential values are accepted."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
PLAN = ROOT / "docs/governance/archive-plan-v067.json"
REPO = "onassau/StreamCore"
SHA = re.compile(r"[0-9a-f]{40}")
BRANCH = re.compile(r"(?:feature|fix|chore|experiment|release)/[A-Za-z0-9][A-Za-z0-9.\-]*")
PERMANENT = {"main", "develop", "release/v0.5.15", "feature/v067-trailer-intelligence"}


class ArchiveError(RuntimeError):
    pass


def run(args, label):
    result = subprocess.run(args, cwd=ROOT, capture_output=True, text=True)
    if result.returncode:
        # Never pass subprocess stderr through: authentication/remote details may be sensitive.
        raise ArchiveError(label + " failed; inspect repository policy or connectivity.")
    return result.stdout


def validate(plan):
    if plan.get("repository") != REPO or plan.get("snapshot") != "2026-12-22-v067":
        raise ArchiveError("Unexpected repository/snapshot")
    if set(plan.get("keep", [])) != PERMANENT:
        raise ArchiveError("Keep set changed")
    seen = set()
    for entry in plan["entries"]:
        branch = entry["branch"]
        if not BRANCH.fullmatch(branch) or branch in PERMANENT or branch in seen:
            raise ArchiveError("Invalid or duplicate archive candidate")
        if not SHA.fullmatch(entry["sha"]) or entry["archiveTag"] != "archive/" + branch:
            raise ArchiveError("Invalid archive checkpoint")
        seen.add(branch)
    if len(seen) != 14:
        raise ArchiveError("Unexpected snapshot size")
    return plan["entries"]


def remote_refs():
    raw = run(["git", "ls-remote", "--refs", "origin"], "Read remote refs")
    refs = {}
    for line in raw.splitlines():
        sha, ref = line.split("\t", 1)
        if not SHA.fullmatch(sha):
            raise ArchiveError("Unexpected remote object ID")
        refs[ref] = sha
    return refs


def open_pr_branches():
    raw = run(["gh", "api", "--paginate", "--slurp",
               "repos/" + REPO + "/pulls?state=open&per_page=100"], "Read open PRs")
    return {pr[key]["ref"] for page in json.loads(raw) for pr in page for key in ("base", "head")}


def checkpoint(entry, refs, open_branches):
    branch = entry["branch"]
    sha = entry["sha"]
    head = refs.get("refs/heads/" + branch)
    tag = refs.get("refs/tags/" + entry["archiveTag"])
    if branch in open_branches:
        raise ArchiveError("Open pull request references " + branch)
    if head is not None and head != sha:
        raise ArchiveError("Branch moved: " + branch)
    if tag is not None and tag != sha:
        raise ArchiveError("Archive tag does not match: " + branch)
    if head is None and tag != sha:
        raise ArchiveError("Branch missing without verified archive: " + branch)
    return head, tag


def archive(plan, mode, confirm):
    entries = validate(plan)
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("GITHUB_REPOSITORY") != REPO or os.environ.get("GITHUB_REF") != "refs/heads/main":
        raise ArchiveError("Run only via the repository's manual workflow on main")
    if mode != "plan" and confirm != mode + ":" + plan["snapshot"]:
        raise ArchiveError("Missing exact reviewed phase confirmation")
    refs = remote_refs()
    if any("refs/heads/" + b not in refs for b in PERMANENT):
        raise ArchiveError("A retained head is missing; stop and review the plan")
    # The trailer and roadmap heads must already be integrated into the retained
    # feature branch; an archive tag is not a substitute for integration.
    feature = refs["refs/heads/feature/v067-trailer-intelligence"]
    required = [plan["developmentSha"]] + [e["sha"] for e in entries if e["branch"] in {
        "experiment/v067-trailer-foundation", "chore/v067-trailers-v13-roadmap",
        "chore/v12-distributed-knowledge-roadmap"}]
    for sha in required:
        run(["git", "merge-base", "--is-ancestor", sha, feature], "Verify consolidated trailer history")
    open_branches = open_pr_branches()
    for entry in entries:
        head, tag = checkpoint(entry, refs, open_branches)
        if mode == "retire" and tag != entry["sha"]:
            raise ArchiveError("Every archive tag must already be verified before retirement")
        print(entry["branch"], entry["sha"], "retired" if head is None else "tagged" if tag else "planned")

    if mode == "plan":
        return

    for entry in entries:
        branch, sha = entry["branch"], entry["sha"]
        refs = remote_refs()
        head, tag = checkpoint(entry, refs, open_pr_branches())
        if mode == "tag" and tag is None:
            run(["gh", "api", "--method", "POST", "repos/" + REPO + "/git/refs",
                 "-f", "ref=refs/tags/" + entry["archiveTag"], "-f", "sha=" + sha], "Create archive tag for " + branch)
            if remote_refs().get("refs/tags/" + entry["archiveTag"]) != sha:
                raise ArchiveError("Tag verification failed: " + branch)
            print("Created and verified", entry["archiveTag"])
        elif mode == "retire" and head is not None:
            if tag != sha:
                raise ArchiveError("Archive tag vanished or changed: " + branch)
            ref = "refs/heads/" + branch
            # Explicit lease protects a concurrent head update. The only refspec is
            # a deletion; this never force-moves a branch or tag to another commit.
            run(["git", "push", "--force-with-lease=" + ref + ":" + sha,
                 "origin", ":" + ref], "Retire " + branch)
            after = remote_refs()
            if ref in after or after.get("refs/tags/" + entry["archiveTag"]) != sha:
                raise ArchiveError("Retirement verification failed: " + branch)
            print("Retired, archive verified", branch)
    after = remote_refs()
    if any(after.get("refs/tags/" + entry["archiveTag"]) != entry["sha"] for entry in entries):
        raise ArchiveError("Final archive verification failed")
    if mode == "retire" and any("refs/heads/" + e["branch"] in after for e in entries):
        raise ArchiveError("Some branches remain; do not bypass protection")
    print("All", len(entries), "archive checkpoints verified; mode:", mode)


def self_test(plan):
    import copy
    entries = validate(plan)
    entry = entries[0]
    head = "refs/heads/" + entry["branch"]
    tag = "refs/tags/" + entry["archiveTag"]
    sha = entry["sha"]
    assert checkpoint(entry, {head: sha}, set()) == (sha, None)
    assert checkpoint(entry, {tag: sha}, set()) == (None, sha)
    cases = [({head: "0" * 40}, set()), ({head: sha, tag: "0" * 40}, set()),
             ({}, set()), ({head: sha}, {entry["branch"]})]
    for refs, prs in cases:
        try:
            checkpoint(entry, refs, prs)
        except ArchiveError:
            continue
        raise AssertionError("Unsafe checkpoint accepted")
    altered = copy.deepcopy(plan)
    altered["entries"][0]["branch"] = "main"
    try:
        validate(altered)
    except ArchiveError:
        print("Archive policy fixtures passed")
        return
    raise AssertionError("Protected branch accepted")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mode", choices=("plan", "tag", "retire"), default="plan")
    parser.add_argument("--confirm", default="")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    plan = json.loads(PLAN.read_text())
    try:
        if args.self_test:
            self_test(plan)
        else:
            archive(plan, args.mode, args.confirm)
    except ArchiveError as e:
        print("Archive stopped:", e, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
