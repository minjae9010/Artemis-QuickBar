#!/usr/bin/env bash
set -euo pipefail

sdkmanager="${ANDROID_HOME:?Android SDK missing}/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$sdkmanager" ]]; then
  sdkmanager=$(command -v sdkmanager)
fi
if [[ "${1:-}" == --build-tools-only ]]; then
  "$sdkmanager" --install 'build-tools;36.0.0'
  exit 0
fi

compile_sdk=$(sed -nE 's/^[[:space:]]*compileSdk[[:space:]=]+([0-9]+)[[:space:]]*$/\1/p' app/build.gradle)
ndk=$(sed -nE 's/^[[:space:]]*ndkVersion[[:space:]=]+"([0-9.]+)"[[:space:]]*$/\1/p' app/build.gradle)
[[ "$compile_sdk" =~ ^[0-9]+$ && "$ndk" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]

# SDK extension minor versions are part of the platform package name from API 37.
platform="android-$compile_sdk"
if (( compile_sdk >= 37 )); then
  platform+=.0
fi
"$sdkmanager" --install "platforms;$platform" "ndk;$ndk" 'build-tools;36.0.0' 'platform-tools'
