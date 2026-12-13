#!/usr/bin/env bash
# Sign only after all tests. No signing material is placed in the workspace or cache.
set -euo pipefail
trap 'echo "::error::Signed APK validation failed at package-apk.sh:$LINENO"' ERR
: "${VERSION:?}" "${GITHUB_RUN_NUMBER:?}" "${RUNNER_TEMP:?}" "${ANDROID_HOME:?}"
tools="$ANDROID_HOME/build-tools/35.0.0"
unsigned=app/build/outputs/apk/release/app-release-unsigned.apk
out="build/distribution"
mkdir -p "$out"
apk="$out/ZENX-Chess-v$VERSION.apk"
test -s "$unsigned"
keydir=$(mktemp -d "$RUNNER_TEMP/zenx.XXXXXXXX")
trap 'rm -rf "$keydir"' EXIT
umask 077
if [[ -n ${SIGNING_STORE_BASE64:-}${SIGNING_PASSWORD:-}${SIGNING_ALIAS:-} ]]; then
  : "${SIGNING_STORE_BASE64:?}" "${SIGNING_PASSWORD:?}" "${SIGNING_ALIAS:?}"
  printf %s "$SIGNING_STORE_BASE64" | base64 --decode > "$keydir/key.p12"
  signing="Repository signing key."
else
  export SIGNING_PASSWORD=$(openssl rand -hex 32)
  SIGNING_ALIAS=zenx
  keytool -genkeypair -noprompt -keystore "$keydir/key.p12" -storetype PKCS12 -storepass:env SIGNING_PASSWORD \
    -alias "$SIGNING_ALIAS" -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=ZENX Chess build'
  signing="One-build signing key. Export saved games before uninstalling an older build; in-place upgrades require a matching key."
  echo "::warning::$signing"
fi
"$tools/apksigner" sign --ks "$keydir/key.p12" --ks-key-alias "$SIGNING_ALIAS" \
  --ks-pass env:SIGNING_PASSWORD --key-pass env:SIGNING_PASSWORD --out "$apk" "$unsigned"
"$tools/apksigner" verify --verbose --print-certs "$apk"
"$tools/aapt" dump badging "$apk" > build/metadata.txt
grep -F "package: name='com.zenx.chess' versionCode='$GITHUB_RUN_NUMBER' versionName='$VERSION'" build/metadata.txt
grep -F "native-code: 'arm64-v8a'" build/metadata.txt
if grep -q 'application-debuggable' build/metadata.txt; then exit 1; fi
unzip -tq "$apk"
unzip -p "$apk" lib/arm64-v8a/libstockfish.so | cmp - app/src/main/jniLibs/arm64-v8a/libstockfish.so
timeout 90 python3 tools/check-android-engine.py "$apk"
cp build/corresponding-source.tar.gz "$out/"
gzip -t "$out/corresponding-source.tar.gz"
(cd "$out" && sha256sum "ZENX-Chess-v$VERSION.apk" corresponding-source.tar.gz > SHA256SUMS)
cat > "$out/notes.md" <<NOTES
**ZENX Chess v$VERSION** · build $GITHUB_RUN_NUMBER · ARM64-v8a · Android 8.0+ · Stockfish 19

$signing

### Features and fixes
- Offline Stockfish analysis with Multi-PV arrows and PGN/FEN import and export.
- Sandbox tools for spawning, replacing, deleting and moving pieces, including custom jumps and unrestricted captures.
- Board taps now use the current tool, color and selection from one editor state. Undo and redo restore rule switches as well as edited positions.

Verified with Compose interaction tests, chess and UCI tests, APK signature checks and the packaged ARM64 engine. See SHA256SUMS for file integrity and corresponding-source.tar.gz for source and licenses.
NOTES
