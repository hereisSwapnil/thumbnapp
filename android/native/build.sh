#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
python3 fetch.py
ndk="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.1.12297006}"
case "$(uname -s)" in
  Darwin) host=darwin-x86_64 ;;
  Linux) host=linux-x86_64 ;;
  *) echo 'Use macOS or Linux' >&2; exit 1 ;;
esac
bin="$ndk/toolchains/llvm/prebuilt/$host/bin"
# Apply Android session controls only to the copy. Fail on upstream changes.
mkdir -p out/runtime
cp upstream/Cargo.toml out/runtime/
cp -R upstream/src out/runtime/
(cd out/runtime && patch -f -F 0 -p1 < ../../runtime.patch)
cargo build --manifest-path out/runtime/Cargo.toml --release --offline --features c-api --target aarch64-linux-android --lib
mkdir -p out/jni/arm64-v8a
"$bin/aarch64-linux-android33-clang" -O2 -shared -fPIC -Iupstream/include bridge.c \
    out/runtime/target/aarch64-linux-android/release/libtinyasr.a -landroid -llog -ldl -lm \
    -Wl,-z,max-page-size=16384,--no-undefined,--exclude-libs,ALL,--gc-sections -s -o out/jni/arm64-v8a/libkip_asr.so
