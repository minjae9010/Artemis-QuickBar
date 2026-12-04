import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from ci import publish_quickbar_apk as release


class PublishQuickBarTest(unittest.TestCase):
    repo = "owner/QuickBar"
    server = "https://github.com"
    sha = "a" * 40
    tag = "v12.3-quickbar.1"
    ref = "refs/tags/" + tag

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.apk = Path(tmp.name) / "Artemis-QuickBar-317.apk"
        self.apk.write_bytes(b"signing fixture")
        self.asset = {"name": self.apk.name, "state": "uploaded",
                      "digest": "sha256:" + hashlib.sha256(self.apk.read_bytes()).hexdigest(),
                      "browser_download_url": f"{self.server}/{self.repo}/releases/download/{self.tag}/{self.apk.name}"}
        self.draft = {"id": 42, "tag_name": self.tag, "body": f"<!-- quickbar-auto-release:{self.sha} -->",
                      "draft": True, "prerelease": False, "assets": []}
        self.page = f"repos/{self.repo}/releases?per_page=100"
        self.endpoint = f"repos/{self.repo}/releases/42"

    def publish(self):
        return release.publish(self.repo, self.server, self.sha, "v12.3", self.tag, 317, self.apk)

    def test_creates_tag_draft_and_uploads_before_making_latest(self):
        with patch.object(release, "run", return_value="") as run, patch.object(release, "api") as api:
            api.side_effect = [[[]], [[self.draft]], dict(self.draft, assets=[self.asset])]
            self.assertIn("Published signed", self.publish())
        calls = [call.args for call in run.call_args_list]
        self.assertIn(("git", "push", "origin", f"{self.sha}:{self.ref}"), calls)
        self.assertIn("--draft", next(call for call in calls if call[:3] == ("gh", "release", "create")))
        self.assertEqual(calls[-2][:4], ("gh", "release", "upload", self.tag))
        self.assertEqual(calls[-1], ("gh", "api", "--method", "PATCH", self.endpoint,
                                    "-F", "draft=false", "-f", "make_latest=true"))

    def test_mismatched_uploaded_digest_leaves_draft_unpublished(self):
        with patch.object(release, "commit_at_tag", return_value=self.sha), patch.object(release, "run") as run, \
             patch.object(release, "api", side_effect=[[[self.draft]], dict(self.draft, assets=[dict(self.asset, digest=None)])]):
            with self.assertRaisesRegex(ValueError, "expected APK SHA-256"):
                self.publish()
        self.assertFalse(any("PATCH" in call.args for call in run.call_args_list))

    def test_retry_reuses_an_already_uploaded_draft_asset(self):
        with patch.object(release, "commit_at_tag", return_value=self.sha), patch.object(release, "run") as run:
            draft = dict(self.draft, assets=[self.asset])
            with patch.object(release, "api", side_effect=[[[draft]], draft]):
                self.assertIn("Published signed", self.publish())
        self.assertFalse(any("upload" in call.args or "push" in call.args for call in run.call_args_list))

    def test_existing_public_release_is_left_untouched(self):
        published = dict(self.draft, draft=False, assets=[self.asset])
        with patch.object(release, "commit_at_tag", return_value=self.sha), patch.object(release, "run") as run, \
             patch.object(release, "api", return_value=[[published]]):
            self.assertIn("already published", self.publish())
        self.assertTrue(all(call.args[0] == "git" for call in run.call_args_list))

    def test_refuses_an_older_version_and_a_foreign_draft(self):
        newer = dict(self.draft, tag_name="v12.4-quickbar.1", draft=False,
                     assets=[dict(self.asset, name="Artemis-QuickBar-318.apk")])
        foreign = dict(self.draft, body="Manual draft")
        for existing, error in [(newer, "greater than published"), (foreign, "was not created by this workflow")]:
            with self.subTest(error=error), patch.object(release, "commit_at_tag", return_value=self.sha), \
                 patch.object(release, "run") as run, patch.object(release, "api", return_value=[[existing]]):
                with self.assertRaisesRegex(ValueError, error):
                    self.publish()
                self.assertFalse(any("push" in call.args or call.args[0] == "gh" for call in run.call_args_list))

    def test_a_tag_for_a_different_commit_is_not_overwritten(self):
        with patch.object(release, "commit_at_tag", return_value="b" * 40), patch.object(release, "run") as run:
            with self.assertRaisesRegex(ValueError, "already points to another commit"):
                self.publish()
        self.assertFalse(any("push" in call.args or call.args[0] == "gh" for call in run.call_args_list))
