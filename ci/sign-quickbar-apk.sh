#!/usr/bin/env bash
set -euo pipefail

tools="${ANDROID_HOME:?}/build-tools/36.0.0"
input="${RUNNER_TEMP:?}/quickbar-unsigned-release/app-nonRoot_game-release-unsigned.apk"
expected_cert="${QUICKBAR_RELEASE_CERT_SHA256,,}"
expected_cert="${expected_cert//:/}"
[[ "$expected_cert" =~ ^[0-9a-f]{64}$ ]] || { echo 'Invalid release certificate SHA-256.' >&2; exit 1; }
for key in QUICKBAR_KEYSTORE_BASE64 QUICKBAR_KEYSTORE_PASSWORD QUICKBAR_KEY_ALIAS; do
  [[ -n "${!key:-}" ]] || { echo "Missing apk-release secret: $key" >&2; exit 1; }
done
export QUICKBAR_KEY_PASSWORD="${QUICKBAR_KEY_PASSWORD:-$QUICKBAR_KEYSTORE_PASSWORD}"

[[ "$CANDIDATE_SHA" =~ ^[0-9a-f]{40}$ ]]
read -r name version_code < <(python3 - "$CANDIDATE_SHA" <<'PY'
import sys
from ci.sync_moonlight import GRADLE, TRACKED, git, quickbar_version

sha = sys.argv[1]
name, code = quickbar_version(git("show", f"{sha}:{GRADLE.as_posix()}").stdout,
                             git("show", f"{sha}:{TRACKED.as_posix()}").stdout)
print(name, code)
PY
)

badging=$("$tools/aapt2" dump badging "$input")
grep -Fq "package: name='com.limelight.artemisquickbar' versionCode='$version_code' versionName='$name'" <<< "$badging"
if grep -q '^application-debuggable' <<< "$badging"; then
  echo 'Refusing to publish a debuggable APK.' >&2
  exit 1
fi

umask 077
scratch=$(mktemp -d "$RUNNER_TEMP/quickbar-sign.XXXXXX")
trap 'rm -f -- "$scratch/keystore" "$scratch/aligned.apk"; rmdir -- "$scratch"' EXIT
printf '%s' "$QUICKBAR_KEYSTORE_BASE64" | base64 --decode > "$scratch/keystore"
unset QUICKBAR_KEYSTORE_BASE64
"$tools/zipalign" -P 16 -f 4 "$input" "$scratch/aligned.apk"

mkdir -p "$RUNNER_TEMP/quickbar-signed-release"
apk="$RUNNER_TEMP/quickbar-signed-release/Artemis-QuickBar-$version_code.apk"
"$tools/apksigner" sign --ks "$scratch/keystore" --ks-key-alias "$QUICKBAR_KEY_ALIAS" \
  --ks-pass env:QUICKBAR_KEYSTORE_PASSWORD --key-pass env:QUICKBAR_KEY_PASSWORD \
  --v4-signing-enabled false --out "$apk" "$scratch/aligned.apk"
unset QUICKBAR_KEYSTORE_PASSWORD QUICKBAR_KEY_PASSWORD

certs=$("$tools/apksigner" verify --print-certs "$apk")
actual_cert=$(sed -nE 's/^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-fA-F]+)$/\1/p' <<< "$certs")
if [[ "${actual_cert,,}" != "$expected_cert" ]]; then
  echo 'The signed APK does not have exactly the expected release certificate.' >&2
  exit 1
fi
"$tools/zipalign" -c -P 16 4 "$apk"
size=$(wc -c < "$apk")
(( size > 0 && size <= 128 * 1024 * 1024 )) || { echo 'APK exceeds updater size limits.' >&2; exit 1; }
printf 'tag=v%s\nversion_code=%s\n' "$name" "$version_code" >> "$GITHUB_OUTPUT"
