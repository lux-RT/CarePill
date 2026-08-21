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

read_property() {
    local wanted="$1"
    awk -v wanted="$wanted" '
        /^[[:space:]]*#/ || /^[[:space:]]*$/ { next }
        {
            equals = index($0, "=")
            if (equals == 0) next
            key = substr($0, 1, equals - 1)
            sub(/^[[:space:]]+/, "", key)
            sub(/[[:space:]]+$/, "", key)
            if (key == wanted) {
                value = substr($0, equals + 1)
                sub(/^[[:space:]]+/, "", value)
                sub(/[[:space:]]+$/, "", value)
                print value
                exit
            }
        }
    ' "$KEYSTORE_PROPERTIES"
}

fail() {
    echo "$1" >&2
    exit 1
}

store_file=""
for property in storeFile storePassword keyAlias keyPassword; do
    value="$(read_property "$property")"
    [[ -n "$value" ]] || fail "keystore.properties must define a non-empty $property"
    if [[ "$property" == "storeFile" ]]; then
        store_file="$value"
    fi
done

case "$store_file" in
    /*) keystore_path="$store_file" ;;
    *) keystore_path="$ROOT_DIR/$store_file" ;;
esac
[[ -f "$keystore_path" ]] || fail "Keystore file does not exist"

./gradlew clean testDebugUnitTest lintRelease assembleRelease

[[ -f "$APK" ]] || fail "Release APK was not produced"

sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$sdk_root" && -n "${HOME:-}" && -d "$HOME/Library/Android/sdk" ]]; then
    sdk_root="$HOME/Library/Android/sdk"
fi

apksigner="$(command -v apksigner || true)"
if [[ -z "$apksigner" && -n "$sdk_root" && -d "$sdk_root/build-tools" ]]; then
    apksigner="$(find "$sdk_root/build-tools" -type f -name apksigner -perm -111 2>/dev/null | sort | tail -n 1)"
fi
[[ -n "$apksigner" && -x "$apksigner" ]] || fail "Could not find SDK apksigner; set ANDROID_SDK_ROOT or ANDROID_HOME"

"$apksigner" verify --verbose --print-certs "$APK"

if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$APK"
elif command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$APK"
else
    fail "Could not find shasum or sha256sum"
fi
