package com.limelight.updates;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;

import com.limelight.BuildConfig;
import com.limelight.LimeLog;
import com.limelight.R;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class AppUpdates {
    public static final String AUTO_CHECK_PREF = "quickbar_automatic_update_checks";
    public static final String MANUAL_CHECK_PREF = "quickbar_check_for_update";
    private static final String LAST_CHECK_PREF = "quickbar_last_auto_update_check";
    private static final String RELEASE_APP_ID = "com.limelight.artemisquickbar";
    private static final long CHECK_INTERVAL_MS = TimeUnit.DAYS.toMillis(1);
    private static final int MAX_RELEASE_JSON = 1024 * 1024;
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .followSslRedirects(false).readTimeout(30, TimeUnit.SECONDS).build();
    private static final AtomicBoolean CHECKING = new AtomicBoolean();
    private static final AtomicBoolean DOWNLOADING = new AtomicBoolean();

    private AppUpdates() {}

    public static boolean isSupported() {
        return !BuildConfig.DEBUG && RELEASE_APP_ID.equals(BuildConfig.APPLICATION_ID);
    }

    public static void check(AppCompatActivity activity, boolean manual) {
        if (!isSupported()) {
            return;
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity.getApplicationContext());
        long now = System.currentTimeMillis();
        long last = prefs.getLong(LAST_CHECK_PREF, 0);
        if (!manual && (!prefs.getBoolean(AUTO_CHECK_PREF, true) ||
                (now >= last && now - last < CHECK_INTERVAL_MS))) {
            return;
        }
        if (DOWNLOADING.get() || !CHECKING.compareAndSet(false, true)) {
            if (manual) {
                toast(activity, R.string.quickbar_update_busy);
            }
            return;
        }
        if (!manual) {
            prefs.edit().putLong(LAST_CHECK_PREF, now).apply();
        } else {
            toast(activity, R.string.quickbar_update_busy);
        }

        new Thread(() -> {
            try {
                UpdateRelease update = checkLatest();
                activity.runOnUiThread(() -> {
                    if (!isActive(activity)) {
                        return;
                    }
                    if (update != null) {
                        offerUpdate(activity, update);
                    } else if (manual) {
                        toast(activity, R.string.quickbar_no_update);
                    }
                });
            } catch (IOException | JSONException error) {
                LimeLog.warning("QuickBar update check failed: " + error.getClass().getSimpleName());
                if (manual) {
                    activity.runOnUiThread(() -> toast(activity, R.string.quickbar_update_check_failed));
                }
            } finally {
                CHECKING.set(false);
            }
        }, "quickbar-update-check").start();
    }

    private static UpdateRelease checkLatest() throws IOException, JSONException {
        Request request = new Request.Builder().url(UpdateRelease.API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Artemis-QuickBar/" + BuildConfig.VERSION_NAME).build();
        Call call = HTTP.newCall(request);
        call.timeout().timeout(30, TimeUnit.SECONDS);
        try (Response response = call.execute()) {
            if (response.code() == 404) {
                return null; // A new repository may not have published its first release yet.
            }
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new IOException("Update feed HTTP status " + response.code());
            }
            ByteArrayOutputStream json = new ByteArrayOutputStream();
            InputStream input = body.byteStream();
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1;) {
                if (json.size() + count > MAX_RELEASE_JSON) {
                    throw new IOException("Update feed too large");
                }
                json.write(buffer, 0, count);
            }
            return UpdateRelease.parse(new String(json.toByteArray(), StandardCharsets.UTF_8), BuildConfig.VERSION_CODE);
        }
    }

    private static void offerUpdate(AppCompatActivity activity, UpdateRelease update) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.quickbar_update_available)
                .setMessage(activity.getString(R.string.quickbar_update_confirm, update.tag))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.quickbar_download_update, (dialog, which) -> download(activity, update))
                .show();
    }

    private static void download(AppCompatActivity activity, UpdateRelease release) {
        if (!DOWNLOADING.compareAndSet(false, true)) {
            toast(activity, R.string.quickbar_update_busy);
            return;
        }
        Call call = HTTP.newCall(new Request.Builder().url(release.downloadUrl).build());
        call.timeout().timeout(10, TimeUnit.MINUTES);
        AlertDialog progress = new AlertDialog.Builder(activity)
                .setMessage(R.string.quickbar_update_downloading)
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> call.cancel())
                .setOnCancelListener(dialog -> call.cancel())
                .show();
        new Thread(() -> {
            try {
                File apk = downloadAndVerify(activity, release, call);
                activity.runOnUiThread(() -> {
                    if (isActive(activity) && !call.isCanceled()) {
                        openInstaller(activity, apk);
                    }
                });
            } catch (IOException | PackageManager.NameNotFoundException | NoSuchAlgorithmException error) {
                if (!call.isCanceled()) {
                    LimeLog.warning("QuickBar update download failed: " + error.getClass().getSimpleName());
                    activity.runOnUiThread(() -> toast(activity, R.string.quickbar_update_download_failed));
                }
            } finally {
                DOWNLOADING.set(false);
                activity.runOnUiThread(progress::dismiss);
            }
        }, "quickbar-update-download").start();
    }

    private static File downloadAndVerify(AppCompatActivity activity, UpdateRelease release, Call call)
            throws IOException, PackageManager.NameNotFoundException, NoSuchAlgorithmException {
        File directory = new File(activity.getCacheDir(), "quickbar-updates");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Could not create update cache");
        }
        File partial = new File(directory, "candidate.apk");
        File apk = new File(directory, "Artemis-QuickBar.apk");
        boolean verified = false;
        try {
            try (Response response = call.execute()) {
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null ||
                        (body.contentLength() >= 0 && body.contentLength() != release.size)) {
                    throw new IOException("Unexpected APK download response");
                }
                MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
                long size = 0;
                try (InputStream input = body.byteStream(); FileOutputStream output = new FileOutputStream(partial)) {
                    byte[] buffer = new byte[64 * 1024];
                    for (int count; (count = input.read(buffer)) != -1;) {
                        size += count;
                        if (size > release.size) {
                            throw new IOException("Update exceeds advertised size");
                        }
                        sha256.update(buffer, 0, count);
                        output.write(buffer, 0, count);
                    }
                }
                if (size != release.size || !release.digest.equals(toHex(sha256.digest()))) {
                    throw new IOException("APK checksum mismatch");
                }
            }
            verifyPackage(activity.getPackageManager(), partial, release.versionCode);
            if ((apk.exists() && !apk.delete()) || !partial.renameTo(apk)) {
                throw new IOException("Could not replace cached update");
            }
            verified = true;
            return apk;
        } finally {
            if (!verified) {
                partial.delete();
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static void verifyPackage(PackageManager manager, File archive, int expectedCode)
            throws IOException, PackageManager.NameNotFoundException {
        boolean modernSigning = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
        int flags = modernSigning ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo installed = manager.getPackageInfo(RELEASE_APP_ID, flags);
        PackageInfo candidate = manager.getPackageArchiveInfo(archive.getAbsolutePath(), flags);
        long candidateCode = candidate == null ? -1 :
                (modernSigning ? candidate.getLongVersionCode() : candidate.versionCode);
        long installedCode = modernSigning ? installed.getLongVersionCode() : installed.versionCode;
        if (candidate == null || !RELEASE_APP_ID.equals(candidate.packageName) ||
                candidateCode != expectedCode || candidateCode <= installedCode) {
            throw new IOException("Unexpected APK package or version");
        }
        Signature[] current = modernSigning ?
                (installed.signingInfo == null ? null : installed.signingInfo.getApkContentsSigners()) : installed.signatures;
        Signature[] next = modernSigning ?
                (candidate.signingInfo == null ? null : candidate.signingInfo.getApkContentsSigners()) : candidate.signatures;
        if (current == null || current.length == 0 || next == null ||
                !new HashSet<>(Arrays.asList(current)).equals(new HashSet<>(Arrays.asList(next)))) {
            throw new IOException("APK signer differs from installed app");
        }
    }

    private static String toHex(byte[] bytes) {
        String digits = "0123456789abcdef";
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(digits.charAt((value & 0xff) >>> 4));
            result.append(digits.charAt(value & 0x0f));
        }
        return result.toString();
    }

    private static void openInstaller(AppCompatActivity activity, File apk) {
        Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".updates", apk);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException error) {
            toast(activity, R.string.quickbar_update_installer_failed);
        }
    }

    private static boolean isActive(AppCompatActivity activity) {
        return !activity.isFinishing() && !activity.isDestroyed() &&
                activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED);
    }

    private static void toast(AppCompatActivity activity, int message) {
        if (isActive(activity)) {
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        }
    }
}
