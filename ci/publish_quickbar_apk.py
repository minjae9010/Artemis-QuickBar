#!/usr/bin/env python3
"""Publish a verified APK and resume this workflow's own drafts on retry."""

import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import time


UPSTREAM_TAG = re.compile(r"v[0-9]+(?:\.[0-9]+){1,2}")
APK_NAME = re.compile(r"Artemis-QuickBar-([1-9][0-9]{0,9})\.apk")
SHA = re.compile(r"[0-9a-f]{40}")
DIGEST = re.compile(r"sha256:[0-9a-f]{64}")


def run(*args):
    return subprocess.run(args, check=True, text=True, encoding="utf-8", stdout=subprocess.PIPE).stdout


def api(*args):
    return json.loads(run("gh", "api", *args))


def find_release(repo, tag):
    pages = api("--paginate", "--slurp", f"repos/{repo}/releases?per_page=100")
    releases = [release for page in pages for release in page]
    matches = [release for release in releases if release["tag_name"] == tag]
    if len(matches) > 1:
        raise ValueError(f"Multiple releases found for {tag}")
    published_codes = [int(match[1]) for release in releases
                       if not release["draft"] and not release["prerelease"]
                       for asset in release["assets"] if (match := APK_NAME.fullmatch(asset["name"]))]
    return matches[0] if matches else None, max(published_codes, default=0)


def has_asset(release, name, *, digest=None, url=None):
    return any(asset["name"] == name and asset["state"] == "uploaded"
               and DIGEST.fullmatch(asset.get("digest") or "")
               and (digest is None or asset["digest"] == digest)
               and (url is None or asset["browser_download_url"] == url)
               for asset in release["assets"])


def commit_at_tag(ref):
    refs = {name: sha for sha, name in (line.split() for line in run("git", "ls-remote", "origin", ref, ref + "^{}").splitlines())}
    return refs.get(ref + "^{}", refs.get(ref))


def publish(repo, server, sha, upstream_tag, tag, code, apk):
    if not (SHA.fullmatch(sha) and UPSTREAM_TAG.fullmatch(upstream_tag)
            and re.fullmatch(rf"{re.escape(upstream_tag)}\.[1-9][0-9]*", tag)):
        raise ValueError("Invalid release tag or source revision")
    if not (0 < code <= 2147483647 and apk.name == f"Artemis-QuickBar-{tag}.apk"):
        raise ValueError("Invalid APK version or file name")
    legacy_name = f"Artemis-QuickBar-{code}.apk"
    names = (apk.name, legacy_name)
    with apk.open("rb") as file:
        digest = "sha256:" + hashlib.file_digest(file, "sha256").hexdigest()

    run("git", "fetch", "--no-tags", "origin", "refs/heads/main")
    run("git", "merge-base", "--is-ancestor", sha, "FETCH_HEAD")
    ref = f"refs/tags/{tag}"
    target = commit_at_tag(ref)
    if target is not None and target != sha:
        raise ValueError(f"Tag {tag} already points to another commit. Bump the QuickBar version.")

    existing, latest_code = find_release(repo, tag)
    if existing and not existing["draft"]:
        if target != sha or existing["prerelease"] or not all(
            has_asset(existing, name, url=f"{server}/{repo}/releases/download/{tag}/{name}") for name in names
        ):
            raise ValueError(f"Existing release {tag} does not match the expected tag and APK")
        return f"Release {tag} is already published."
    if code <= latest_code:
        raise ValueError(f"versionCode {code} must be greater than published versionCode {latest_code}")

    marker = f"<!-- quickbar-auto-release:{sha} -->"
    if existing and marker not in (existing.get("body") or ""):
        raise ValueError(f"Draft {tag} was not created by this workflow for the tested commit")
    if target is None:
        run("git", "push", "origin", f"{sha}:{ref}")
    if existing is None:
        url = f"{server}/{repo}/releases/download/{tag}/{apk.name}"
        notes = (f"[{apk.name}]({url}) is the manual download. The compatibility asset contains the same signed APK.\n\n"
                 f"Based on Moonlight Android {upstream_tag}. Built and verified from `{sha}`.\n\n{marker}")
        run("gh", "release", "create", tag, "--repo", repo, "--verify-tag", "--draft",
            "--title", f"Artemis QuickBar {tag}", "--notes", notes)
        # GitHub can acknowledge draft creation before the release list sees it.
        for delay in (0, 1, 2, 4, 8):
            if delay:
                time.sleep(delay)
            existing, _ = find_release(repo, tag)
            if existing is not None:
                break

    if not existing or not existing["draft"] or marker not in (existing.get("body") or ""):
        raise ValueError(f"Expected workflow-owned draft for {tag}")
    if not has_asset(existing, apk.name, digest=digest):
        run("gh", "release", "upload", tag, str(apk), "--repo", repo, "--clobber")
    if not has_asset(existing, legacy_name, digest=digest):
        # Installed builds already look up the numeric filename. Publish identical
        # bytes under that name as well so they can update without reinstalling.
        with tempfile.TemporaryDirectory() as tmp:
            legacy = shutil.copyfile(apk, Path(tmp) / legacy_name)
            run("gh", "release", "upload", tag, f"{legacy}#Legacy auto-update compatibility", "--repo", repo, "--clobber")

    endpoint = f"repos/{repo}/releases/{existing['id']}"
    uploaded = api(endpoint)
    if not uploaded["draft"] or not all(has_asset(uploaded, name, digest=digest) for name in names):
        raise ValueError("GitHub did not report the expected APK SHA-256 for both draft assets")
    run("gh", "api", "--method", "PATCH", endpoint, "-F", "draft=false", "-f", "make_latest=true")
    return f"Published signed {apk.name} as {tag}."


def main():
    env = os.environ
    code = int(env["RELEASE_VERSION_CODE"])
    tag = env["RELEASE_TAG"]
    apk = Path(env["RUNNER_TEMP"]) / "quickbar-signed-release" / f"Artemis-QuickBar-{tag}.apk"
    result = publish(env["GITHUB_REPOSITORY"], env["GITHUB_SERVER_URL"], env["CANDIDATE_SHA"],
                     env["UPSTREAM_TAG"], tag, code, apk)
    print(result)
    with Path(env["GITHUB_STEP_SUMMARY"]).open("a", encoding="utf-8") as summary:
        summary.write(result + "\n")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"QuickBar publishing stopped: {error}") from error
