package com.limelight.updates;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class UpdateRelease {
    static final String REPOSITORY = "minjae9010/Artemis-QuickBar";
    static final String API = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";
    private static final String DOWNLOAD_BASE = "https://github.com/" + REPOSITORY + "/releases/download/";
    private static final long MAX_APK_SIZE = 128L * 1024 * 1024;
    private static final Pattern TAG = Pattern.compile("v[0-9][a-zA-Z0-9._-]{0,79}");
    private static final Pattern ASSET = Pattern.compile("Artemis-QuickBar-([1-9][0-9]{0,9})\\.apk");
    private static final Pattern DIGEST = Pattern.compile("sha256:[a-f0-9]{64}");

    final String tag;
    final String downloadUrl;
    final String digest;
    final long size;
    final int versionCode;

    private UpdateRelease(String tag, String downloadUrl, String digest, long size, int versionCode) {
        this.tag = tag;
        this.downloadUrl = downloadUrl;
        this.digest = digest;
        this.size = size;
        this.versionCode = versionCode;
    }

    static UpdateRelease parse(String response, int installedVersionCode) throws JSONException {
        JSONObject release = new JSONObject(response);
        String tag = release.getString("tag_name");
        if (release.getBoolean("draft") || release.getBoolean("prerelease") || !TAG.matcher(tag).matches()) {
            return null;
        }

        JSONArray assets = release.getJSONArray("assets");
        UpdateRelease update = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String name = asset.optString("name");
            Matcher match = ASSET.matcher(name);
            if (!match.matches() || !"uploaded".equals(asset.optString("state"))) {
                continue;
            }
            long version = Long.parseLong(match.group(1));
            if (version <= installedVersionCode || version > Integer.MAX_VALUE ||
                    (update != null && version <= update.versionCode)) {
                continue;
            }
            String url = DOWNLOAD_BASE + tag + "/" + name;
            String digest = asset.optString("digest");
            long size = asset.optLong("size", -1);
            if (!url.equals(asset.optString("browser_download_url")) || !DIGEST.matcher(digest).matches() ||
                    size <= 0 || size > MAX_APK_SIZE) {
                continue;
            }
            update = new UpdateRelease(tag, url, digest.substring("sha256:".length()), size, (int) version);
        }
        return update;
    }
}
