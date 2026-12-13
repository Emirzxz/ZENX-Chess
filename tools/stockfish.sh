#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
case ${1:-android} in
 android)
    name=stockfish-android-arm64-universal
    hash=ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426
    dest=app/src/main/jniLibs/arm64-v8a/libstockfish.so ;;
 linux)
    name=stockfish-linux-x86-64-universal
    hash=9defc0d4e55d49c65a6d042f3e571a39fcea499ade6dbe741b53b8c65e03611f
    dest=build/stockfish ;;
 *) exit 2 ;;
esac
archive=build/$name.tar.gz
mkdir -p build "$(dirname "$dest")"
verify() { echo "$hash  $archive" | shasum -a 256 -c -; }
if ! [[ -f $archive ]] || ! verify; then
    curl --retry 3 -fLsS "https://github.com/official-stockfish/Stockfish/releases/download/sf_19/$name.tar.gz" -o "$archive"
    verify
fi
tar xOzf "$archive" "stockfish/$name" > "$dest.tmp"
chmod 755 "$dest.tmp"
mv "$dest.tmp" "$dest"
