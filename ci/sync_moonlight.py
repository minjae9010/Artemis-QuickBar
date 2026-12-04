#!/usr/bin/env python3
"""Build a forward-only Moonlight merge candidate without writing to a remote."""

import argparse
from pathlib import Path
import re
import subprocess
import tempfile


UPSTREAM = "https://github.com/moonlight-stream/moonlight-android.git"
TRACKED = Path("ci/moonlight-upstream.txt")
GRADLE = Path("app/build.gradle")
PROTECTED = (".github", "ci")
CANDIDATE_REF = "refs/heads/moonlight-sync"
TAG = re.compile(r"v[0-9]+(?:\.[0-9]+){1,2}")
SHA = re.compile(r"[0-9a-f]{40}")
NAME = re.compile(r"(?m)^(\s*versionName\s+)(['\"])([^'\"]+)\2[ \t]*$")
CODE = re.compile(r"(?m)^(\s*versionCode(?:[ \t]*=[ \t]*|[ \t]+))([0-9]+)[ \t]*$")


def git(*args, check=True):
    return subprocess.run(["git", *map(str, args)], check=check, text=True,
                          encoding="utf-8", stdout=subprocess.PIPE)


def version(gradle):
    names = list(NAME.finditer(gradle))
    codes = list(CODE.finditer(gradle))
    if len(names) != 1 or len(codes) != 1:
        raise ValueError("Expected one versionName and one versionCode in app/build.gradle")
    return names[0][3], int(codes[0][2])


def quickbar_version(gradle, tracked):
    name, code = version(gradle)
    tag, sha = tracked.split()
    if not TAG.fullmatch(tag) or not SHA.fullmatch(sha):
        raise ValueError("Invalid tracked Moonlight release")
    if not re.fullmatch(rf"{re.escape(tag[1:])}-quickbar\.[1-9][0-9]*", name):
        raise ValueError(f"Expected a QuickBar version based on Moonlight {tag}, got {name}")
    if not 0 < code <= 2147483647:
        raise ValueError("Invalid Android versionCode")
    return name, code


def set_version(gradle, name, code):
    version(gradle)
    gradle = NAME.sub(lambda m: f"{m[1]}{m[2]}{name}{m[2]}", gradle)
    return CODE.sub(lambda m: f"{m[1]}{code}", gradle)


def versioned_gradle_merge(name, code):
    # Both projects edit the same version lines on every release. Normalize just
    # those in the three inputs and let Git detect any remaining real conflicts.
    with tempfile.TemporaryDirectory() as tmp:
        files = []
        for stage in (2, 1, 3):
            source = git("show", f":{stage}:{GRADLE.as_posix()}").stdout
            file = Path(tmp) / str(stage)
            file.write_text(set_version(source, name, code), encoding="utf-8", newline="\n")
            files.append(file)
        merged = git("merge-file", "-p", *files, check=False)
        if merged.returncode:
            raise ValueError("app/build.gradle has conflicts beyond the version fields")
        GRADLE.write_text(merged.stdout, encoding="utf-8", newline="\n")
        git("add", "--", GRADLE.as_posix())


def check_identity(gradle):
    expected = {"com.limelight.artemisquickbar", "com.limelight.artemisquickbar.root"}
    actual = set(re.findall(r"(?m)^\s*applicationId\s+['\"]([^'\"]+)['\"]", gradle))
    if actual != expected:
        raise ValueError(f"Unexpected QuickBar application IDs: {sorted(actual)}")


def candidate(tag, upstream=UPSTREAM):
    if not TAG.fullmatch(tag):
        raise ValueError(f"Unsupported upstream release tag: {tag!r}")
    previous_tag, previous = TRACKED.read_text(encoding="utf-8").split()
    if not TAG.fullmatch(previous_tag) or not SHA.fullmatch(previous):
        raise ValueError("Invalid tracked upstream release")
    if git("status", "--porcelain").stdout:
        raise ValueError("Candidate preparation requires a clean checkout")

    base = git("rev-parse", "HEAD").stdout.strip()
    git("fetch", "--no-tags", upstream, f"refs/tags/{tag}")
    upstream_sha = git("rev-parse", "FETCH_HEAD^{commit}").stdout.strip()
    git("merge-base", "--is-ancestor", previous, base)
    if tag == previous_tag and upstream_sha != previous:
        raise ValueError(f"Upstream moved the tracked release tag {tag}")
    if upstream_sha == previous:
        return None
    if tuple(map(int, tag[1:].split("."))) <= tuple(map(int, previous_tag[1:].split("."))):
        raise ValueError(f"Upstream release {tag} does not advance {previous_tag}")
    git("merge-base", "--is-ancestor", previous, upstream_sha)

    filename = GRADLE.as_posix()
    _, fork_code = version(git("show", f"{base}:{filename}").stdout)
    _, upstream_code = version(git("show", f"{upstream_sha}:{filename}").stdout)
    name, code = f"{tag[1:]}-quickbar.1", max(fork_code + 1, upstream_code)
    git("merge", "--no-ff", "--no-commit", upstream_sha, check=False)
    has_merge = git("rev-parse", "-q", "--verify", "MERGE_HEAD", check=False).returncode == 0
    if not has_merge:
        # An owner may already have integrated the upstream commit manually.
        git("merge-base", "--is-ancestor", upstream_sha, base)
    try:
        # Do not import upstream workflow/automation changes into the fork.
        git("restore", f"--source={base}", "--staged", "--worktree", "--", *PROTECTED)
        conflicts = git("diff", "--name-only", "--diff-filter=U").stdout.splitlines()
        if filename in conflicts:
            versioned_gradle_merge(name, code)
            conflicts.remove(filename)
        if conflicts:
            raise ValueError("Manual merge required for: " + ", ".join(conflicts))
        gradle = set_version(GRADLE.read_text(encoding="utf-8"), name, code)
        check_identity(gradle)
        GRADLE.write_text(gradle, encoding="utf-8", newline="\n")
        tracked = f"{tag} {upstream_sha}\n"
        quickbar_version(gradle, tracked)
        TRACKED.write_text(tracked, encoding="utf-8")
        git("add", "--", filename, TRACKED.as_posix())
        git("commit", "-m", f"Sync Moonlight Android {tag}")
    except (OSError, ValueError, subprocess.CalledProcessError):
        if has_merge:
            git("merge", "--abort")
        raise
    return base, git("rev-parse", "HEAD").stdout.strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tag")
    parser.add_argument("--bundle", required=True, type=Path)
    parser.add_argument("--outputs", required=True, type=Path)
    args = parser.parse_args()
    result = candidate(args.tag)
    with args.outputs.open("a", encoding="utf-8") as out:
        if result is None:
            out.write("changed=false\n")
            print(f"Already on Moonlight {args.tag}")
            return
        base, sha = result
        git("update-ref", CANDIDATE_REF, sha)
        args.bundle.parent.mkdir(parents=True, exist_ok=True)
        git("bundle", "create", args.bundle, CANDIDATE_REF, f"^{base}")
        out.write(f"changed=true\nbase={base}\nsha={sha}\ntag={args.tag}\n")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"Moonlight sync stopped: {error}") from error
