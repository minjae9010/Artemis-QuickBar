package com.limelight.updates;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class UpdateReleaseTest {
    private static final String TAG = "v12.2.4";
    private static final String DIGEST = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private static JSONObject asset(int code) throws Exception {
        String name = "Artemis-QuickBar-" + code + ".apk";
        return new JSONObject().put("name", name).put("state", "uploaded").put("size", 1024)
                .put("digest", "sha256:" + DIGEST)
                .put("browser_download_url", "https://github.com/" + UpdateRelease.REPOSITORY +
                        "/releases/download/" + TAG + "/" + name);
    }

    private static JSONObject release(JSONObject... assets) throws Exception {
        JSONArray array = new JSONArray();
        for (JSONObject asset : assets) {
            array.put(asset);
        }
        return new JSONObject().put("tag_name", TAG).put("draft", false)
                .put("prerelease", false).put("assets", array);
    }

    @Test
    public void selectsNewerStableReleaseUsingVersionCode() throws Exception {
        UpdateRelease update = UpdateRelease.parse(release(asset(315), asset(317), asset(316)).toString(), 316);
        assertNotNull(update);
        assertEquals(317, update.versionCode);
        assertEquals(TAG, update.tag);
        assertEquals(DIGEST, update.digest);
        assertEquals(1024, update.size);
    }

    @Test
    public void rejectsSameOrOlderVersion() throws Exception {
        assertNull(UpdateRelease.parse(release(asset(316), asset(315)).toString(), 316));
    }

    @Test
    public void versionedDownloadCoexistsWithAutomaticUpdateAlias() throws Exception {
        String filename = "Artemis-QuickBar-" + TAG + ".apk";
        JSONObject manual = asset(318).put("name", filename)
                .put("browser_download_url", "https://github.com/" + UpdateRelease.REPOSITORY +
                        "/releases/download/" + TAG + "/" + filename);
        JSONObject legacy = asset(318);
        UpdateRelease update = UpdateRelease.parse(release(manual, legacy).toString(), 317);
        assertNotNull(update);
        assertEquals(318, update.versionCode);
        assertEquals(legacy.getString("browser_download_url"), update.downloadUrl);
    }

    @Test
    public void rejectsPrereleaseAndDraft() throws Exception {
        assertNull(UpdateRelease.parse(release(asset(317)).put("prerelease", true).toString(), 316));
        assertNull(UpdateRelease.parse(release(asset(317)).put("draft", true).toString(), 316));
    }

    @Test
    public void rejectsUntrustedDownloadUrlMissingDigestAndOversizedAsset() throws Exception {
        JSONObject badOrigin = asset(317).put("browser_download_url", "https://example.org/Artemis-QuickBar-317.apk");
        JSONObject noDigest = asset(318).put("digest", JSONObject.NULL);
        JSONObject big = asset(319).put("size", 999_999_999);
        assertNull(UpdateRelease.parse(release(badOrigin, noDigest, big).toString(), 316));
    }
}
