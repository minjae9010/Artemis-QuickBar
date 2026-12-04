import contextlib
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

from ci.sync_moonlight import TRACKED, candidate, quickbar_version


BASE_GRADLE = '''android {
    compileSdk 37
    defaultConfig {
        versionName "12.2"
        versionCode = 315
    }
    productFlavors {
        root {
            applicationId "com.limelight.root"
        }
        nonRoot {
            applicationId "com.limelight"
        }
    }
}
'''


class MoonlightSyncTest(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.upstream = Path(work.name) / "upstream"
        self.fork = Path(work.name) / "fork"
        self.upstream.mkdir()
        self.git(self.upstream, "init", "-b", "main")
        self.identity(self.upstream)
        self.write(self.upstream, "app/build.gradle", BASE_GRADLE)
        self.write(self.upstream, "app/main.txt", "Moonlight base\n")
        self.commit(self.upstream, "Moonlight base")
        self.old = self.git(self.upstream, "rev-parse", "HEAD")
        self.git(self.upstream, "tag", "v12.2")

        self.git(self.upstream, "clone", str(self.upstream), str(self.fork))
        self.identity(self.fork)
        fork_gradle = (BASE_GRADLE.replace('"12.2"', '"12.2.2"')
                       .replace("315", "316").replace('"com.limelight.root"', '"com.limelight.artemisquickbar.root"')
                       .replace('"com.limelight"', '"com.limelight.artemisquickbar"')
                       .replace("nonRoot {", "nonRoot_game {"))
        self.write(self.fork, "app/build.gradle", fork_gradle)
        self.write(self.fork, "app/quickbar.txt", "QuickBar wiring\n")
        self.write(self.fork, "app/main.txt", "QuickBar base\n")
        self.write(self.fork, ".github/workflows/fork.yml", "fork workflow\n")
        self.write(self.fork, TRACKED, f"v12.2 {self.old}\n")
        self.commit(self.fork, "QuickBar changes")
        self.base = self.git(self.fork, "rev-parse", "HEAD")

    def git(self, cwd, *args):
        return subprocess.run(["git", "-C", str(cwd), *args], check=True,
                              text=True, stdout=subprocess.PIPE).stdout.strip()

    def identity(self, repo):
        self.git(repo, "config", "user.name", "CI fixture")
        self.git(repo, "config", "user.email", "ci@example.invalid")

    def commit(self, repo, description):
        self.git(repo, "add", ".")
        self.git(repo, "commit", "-m", description)

    def write(self, repo, path, value):
        path = repo / path
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(value, encoding="utf-8")

    def prepare(self, tag):
        with contextlib.chdir(self.fork):
            return candidate(tag, os.fspath(self.upstream))

    def next_release(self, code=316, gradle=BASE_GRADLE):
        gradle = gradle.replace('"12.2"', '"12.3"').replace("315", str(code))
        self.write(self.upstream, "app/build.gradle", gradle)
        self.write(self.upstream, "app/new.txt", "New upstream feature\n")
        self.write(self.upstream, ".github/workflows/new.yml", "upstream workflow\n")
        self.commit(self.upstream, "Moonlight next release")
        self.git(self.upstream, "tag", "v12.3")
        return self.git(self.upstream, "rev-parse", "HEAD")

    def test_same_release_is_noop(self):
        self.assertIsNone(self.prepare("v12.2"))
        self.assertEqual(self.git(self.fork, "rev-parse", "HEAD"), self.base)

    def test_new_release_merges_app_changes_but_not_its_workflow(self):
        upstream = self.next_release(gradle=BASE_GRADLE.replace("compileSdk 37", "compileSdk 38"))
        base, sha = self.prepare("v12.3")
        self.assertEqual(base, self.base)
        self.assertEqual(self.git(self.fork, "show", "-s", "--format=%P", sha), f"{base} {upstream}")
        self.assertEqual((self.fork / TRACKED).read_text(), f"v12.3 {upstream}\n")
        self.assertEqual((self.fork / "app/main.txt").read_text(), "QuickBar base\n")
        self.assertTrue((self.fork / "app/new.txt").exists())
        self.assertTrue((self.fork / ".github/workflows/fork.yml").exists())
        self.assertFalse((self.fork / ".github/workflows/new.yml").exists())
        gradle = (self.fork / "app/build.gradle").read_text()
        self.assertIn('versionName "12.3.1"', gradle)
        self.assertIn("versionCode = 317", gradle)
        self.assertIn("compileSdk 38", gradle)
        self.assertIsNone(self.prepare("v12.3"))

    def test_source_conflict_aborts_without_advancing_head(self):
        self.next_release()
        self.write(self.upstream, "app/main.txt", "Moonlight next\n")
        self.commit(self.upstream, "Conflict in app source")
        self.git(self.upstream, "tag", "-f", "v12.3")
        with self.assertRaisesRegex(ValueError, "Manual merge required for: app/main.txt"):
            self.prepare("v12.3")
        self.assertEqual(self.git(self.fork, "rev-parse", "HEAD"), self.base)
        self.assertEqual(self.git(self.fork, "status", "--porcelain"), "")

    def test_retagged_tracked_release_is_not_accepted(self):
        self.next_release(code=400)
        self.git(self.upstream, "tag", "-f", "v12.2")
        with self.assertRaisesRegex(ValueError, "moved the tracked release tag"):
            self.prepare("v12.2")


class QuickBarVersionTest(unittest.TestCase):
    def test_quickbar_revision_must_be_positive_and_match_tracked_moonlight(self):
        tracked = f"v12.2 {'a' * 40}\n"
        self.assertEqual(quickbar_version(BASE_GRADLE.replace('"12.2"', '"12.2.4"'), tracked),
                         ("12.2.4", 315))
        for name in ("12.2.0", "12.3.3", "12.2", "12.2-quickbar.3"):
            with self.subTest(name=name), self.assertRaises(ValueError):
                quickbar_version(BASE_GRADLE.replace('"12.2"', f'"{name}"'), tracked)

    def test_three_component_upstream_keeps_its_own_patch(self):
        tracked = f"v12.2.2 {'a' * 40}\n"
        gradle = BASE_GRADLE.replace('"12.2"', '"12.2.2.1"')
        self.assertEqual(quickbar_version(gradle, tracked), ("12.2.2.1", 315))
        with self.assertRaises(ValueError):
            quickbar_version(BASE_GRADLE.replace('"12.2"', '"12.2.2"'), tracked)


if __name__ == "__main__":
    unittest.main()
