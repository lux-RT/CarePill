#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

KEYSTORE_PROPERTIES="$ROOT_DIR/keystore.properties"
APK="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"

if [[ ! -f "$KEYSTORE_PROPERTIES" ]]; then
    echo "Missing keystore.properties" >&2
    exit 1
fi

./gradlew clean testDebugUnitTest lintRelease assembleRelease

[[ -f "$APK" ]] || { echo "Release APK was not produced" >&2; exit 1; }

sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$sdk_root" && -n "${HOME:-}" && -d "$HOME/Library/Android/sdk" ]]; then
    sdk_root="$HOME/Library/Android/sdk"
fi

apksigner="$(command -v apksigner || true)"
if [[ -z "$apksigner" && -n "$sdk_root" && -d "$sdk_root/build-tools" ]]; then
    apksigner="$(find "$sdk_root/build-tools" -type f -name apksigner -perm -111 2>/dev/null | sort | tail -n 1)"
fi
[[ -n "$apksigner" && -x "$apksigner" ]] || {
    echo "Could not find SDK apksigner; set ANDROID_SDK_ROOT or ANDROID_HOME" >&2
    exit 1
}

"$apksigner" verify --verbose --print-certs "$APK"

if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$APK"
elif command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$APK"
else
    echo "Could not find shasum or sha256sum" >&2
    exit 1
fi
