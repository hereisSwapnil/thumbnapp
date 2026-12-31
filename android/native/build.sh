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
# Keep verified upstream files untouched. Only the first 1.6 s uses
# 160 ms refreshes, still subject to the runtime's load and onset guards.
mkdir -p out/runtime
cp upstream/Cargo.toml out/runtime/
cp -R upstream/src out/runtime/
python3 - <<'PATCH'
from pathlib import Path
p = Path("out/runtime/src/session.rs")
source = p.read_text()
old = "let refresh = if self.opt.low_cpu { REFRESH * 2 } else { REFRESH };"
assert source.count(old) == 1
p.write_text(source.replace(old, """// Modified by Thumbnapp for quicker initial updates.
        let refresh = if self.opt.low_cpu { REFRESH * 2 }
            else if self.pos <= SR * 8 / 5 { REFRESH / 2 }
            else { REFRESH };"""))
PATCH
cargo build --manifest-path out/runtime/Cargo.toml --release --offline --features c-api --target aarch64-linux-android --lib
mkdir -p out/jni/arm64-v8a
"$bin/aarch64-linux-android33-clang" -O2 -shared -fPIC -Iupstream/include bridge.c \
    out/runtime/target/aarch64-linux-android/release/libtinyasr.a -landroid -llog -ldl -lm \
    -Wl,-z,max-page-size=16384,--no-undefined,--exclude-libs,ALL,--gc-sections -s -o out/jni/arm64-v8a/libkip_asr.so
