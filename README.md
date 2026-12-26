# Artemis QuickBar

English · [한국어](README.ko.md)

An Android streaming client based on Moonlight Android v12.2 that retains Artemis input features and Apollo integrations and adapts the quick bar and touch gestures from Moonlit Artemis. See [Upstream projects](#upstream-projects) for the original repositories and the exact versions used.

## Install and update

Download the signed non-root APK from [GitHub Releases](https://github.com/minjae9010/Artemis-QuickBar/releases/latest). The release package is `com.limelight.artemisquickbar`, separate from Moonlight, Artemis, Moonlit Artemis, and this project's debug build. Pair again if you are moving from the debug build.

The release app checks GitHub at most once per day when you open the computer list. Settings also has a manual check and a switch to turn automatic checks off. If a newer release is available, the app offers to download it, then verifies the GitHub asset checksum, package ID, version code, and APK signer before opening Android's installer. You approve the installation in Android. Debug and root builds do not use the update feed.

## Quick bar and touch

- Drag any quick bar button to move the bar. Tap the monitor button for the next display, hold it to choose one, or use **Switch Monitor** from the in-stream menu. The keyboard button toggles the Android on-screen keyboard.
- Set **Host Monitor Count** to a value from 1 to 12 and use the display order shown in the Sunshine or Apollo host log. The client sends Ctrl+Alt+Shift+F1 through F12. It tracks the last display requested by this client and cannot query the host's current display.
- With **Two-finger pinch to zoom** enabled in multi-touch mode, pinch or move two fingers to zoom and pan. Hold one finger still for about 300 ms before placing the second finger to scroll instead. Disable the setting to pass two-finger gestures to the host.
- The quick bar may be hidden in Settings. The existing dedicated pan/zoom toggle remains optional.

## Display and stereo modes

For a complete remote desktop, use **Fit** and hold the zoom button to reset panning. **Fill** crops the edges when aspect ratios differ. Full screen hides Android system bars by default.

**Render Mode** defaults to 2D. On an OpenGL ES 3.0 device with a side-by-side display, select **AI SBS 3D** or **AI SBS 3D Movie** and reconnect. Set the stream resolution for one eye. Movie mode waits up to 100 ms per frame for a matching depth map. Live mode uses the latest available map. Both modes use SDR and disable picture-in-picture for that session. Adjust depth, convergence and eye balance in video settings. If initialization fails, the client returns to 2D.

The **Performance Monitor** category includes overlay and logging controls. Low-latency frame processing and tight vsync are optional and select balanced pacing. The packet-loss workaround sends additional control traffic and defaults to off.

## Local debug build

Use JDK 21, Android SDK Platform 37.0, NDK 29.0.14206865 and the included Gradle 9.7.1 wrapper. Set `ANDROID_HOME` or set `sdk.dir` in your local `local.properties`. Build-Tools 36.0.0 is the AGP default.

```sh
git submodule update --init --recursive
./gradlew :app:testNonRoot_gameDebugUnitTest :app:assembleNonRoot_gameDebug
```

On Windows, use `gradlew.bat`. The standard non-root APK is generated at `app/build/outputs/apk/nonRoot_game/debug/app-nonRoot_game-debug.apk`. Its Android application ID is `com.limelight.artemisquickbar.debug`. It keeps separate settings and pairing data from the original distributions.

## CI and Moonlight updates

[Android CI](https://github.com/minjae9010/Artemis-QuickBar/actions/workflows/android-ci.yml) runs on `main` pushes and pull requests. It runs JVM tests, builds both non-root APK variants, verifies package IDs, and installs the debug APK on an API 35 emulator to check that the computer list and settings open. The completed run provides the debug APK and test reports. It does not connect to a real Sunshine or Apollo host.

[Moonlight release sync](https://github.com/minjae9010/Artemis-QuickBar/actions/workflows/moonlight-sync.yml) checks official stable Moonlight Android releases every three hours and can also run manually. [`ci/moonlight-upstream.txt`](ci/moonlight-upstream.txt) records the last integrated tag and commit. The sync keeps QuickBar's workflows and application IDs, adjusts its version, and only fast-forwards `main` to the exact tested merge. Conflicts, failed verification, or a concurrent change to `main` leave `main` unchanged. Once signing is configured, the workflow signs the verified non-root APK and publishes it as the latest stable GitHub Release.

## Maintainer releases

To enable automatic publishing, create the `apk-release` GitHub Actions environment and save the existing release key there as `QUICKBAR_KEYSTORE_BASE64` (the keystore file encoded in Base64). Add `QUICKBAR_KEYSTORE_PASSWORD` and `QUICKBAR_KEY_ALIAS` to the same environment. Set `QUICKBAR_KEY_PASSWORD` only if the key password differs from the keystore password. Do not commit the keystore or any of these values. The environment can be restricted to the `main` branch.

Run `apksigner verify --print-certs` on a previously distributed QuickBar APK and set the **repository Actions variable** `QUICKBAR_RELEASE_CERT_SHA256` to its signer certificate's SHA-256 digest, not the APK file's checksum. Leave the variable unset to sync and test without publishing. The workflow checks the APK's package ID, version, and signing certificate, and publishes only after GitHub reports the uploaded APK's matching SHA-256 digest. If release publishing fails after `main` advances, rerun the failed job. To test and publish the current `main` without waiting for a new Moonlight release, use **Run workflow** with `publish_current` enabled. A new release needs a new tag and a higher `versionCode`; the workflow does not replace a published APK.

For a manual release, use the same signing key and the steps below.

Use `verify_only` in **Run workflow** to test the configured signing key on the current `main` without creating a tag or publishing an APK.

The version is the full Moonlight version followed by the QuickBar patch number. For example, the fourth QuickBar patch on Moonlight `12.2` is `12.2.4`, tagged `v12.2.4`. For a QuickBar-only release, increment only the last number. When syncing a new Moonlight version, start at `.1` (`12.3.1` for Moonlight `12.3`, or `12.3.2.1` for Moonlight `12.3.2`). The internal Android `versionCode` in `app/build.gradle` always increases, even when the QuickBar patch number resets.

Build with `./gradlew :app:assembleNonRoot_gameRelease`, zip-align the unsigned APK, and sign and verify it with Android SDK Build-Tools. Keep using the same release signing certificate and keep the private key backed up outside the repository. A different certificate cannot update existing installations.

Publish the stable GitHub Release at the matching source tag and name the universal APK `Artemis-QuickBar-<tag>.apk`, for example `Artemis-QuickBar-v12.2.4.apk`. Upload the same signed APK as `Artemis-QuickBar-<versionCode>.apk` for compatibility with existing in-app updates. The updater verifies the asset SHA-256 and accepts only a code greater than the installed one. Its feed is [the latest stable release](https://github.com/minjae9010/Artemis-QuickBar/releases/latest). Forks should update the feed location in `UpdateRelease.java`.

## Upstream projects

Artemis QuickBar is hosted as a standalone repository, so GitHub does not show a “forked from” link. It is not an official distribution of any of the projects below.

| Original project | Version used | What it provides |
| --- | --- | --- |
| [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) | [v12.2](https://github.com/moonlight-stream/moonlight-android/releases/tag/v12.2) (`b48494c`) | Base Android client and native streaming core |
| [Artemis by ClassicOldSong](https://github.com/ClassicOldSong/moonlight-android) | [v20.2.6](https://github.com/ClassicOldSong/moonlight-android/releases/tag/v20.2.6) (`4de0227`) | Artemis input features and Apollo integrations |
| [Moonlit Artemis by 4had45](https://github.com/4had45/moonlit-artemis) | [v20.2.6-moonlit.1](https://github.com/4had45/moonlit-artemis/releases/tag/v20.2.6-moonlit.1), feature commit [`8b1f8a10`](https://github.com/4had45/moonlit-artemis/commit/8b1f8a109a85db1528a770d350dcd66935bda72b) | Quick bar, monitor switching, two-finger gestures, and pointer mapping when zoomed in |

The integration uses the upstream release tags, with Artemis v20.2.6 as the merge base for the Moonlit release. The two best common ancestors of Moonlight v12.2 and Artemis v20.2.6 are `27ded2ad` and `f10085f5`. The [Artemis development branch at c5cf27f4](https://github.com/ClassicOldSong/moonlight-android/commit/c5cf27f4dc822db0e863c4691e7a70c74bea977a) adds Janyger’s MiDaS stereo conversion, decoder options and input improvements. QuickBar retains its settings search, package, signing and universal APK. The native core and recursive submodules are pinned to the versions used by Moonlight v12.2, with a separate Apollo server-command adapter derived from the Artemis core.

## License

Artemis QuickBar is licensed under the [GNU GPL v3](LICENSE.txt). See the [source credits](app/src/main/assets/licenses/Artemis-QuickBar.txt) for upstream authorship and native component revisions.
