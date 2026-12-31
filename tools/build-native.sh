#!/usr/bin/env bash
# MAHAKEY: builds libmahakey_asr.so for Android from TinyASR (Rust staticlib)
# plus the JNI glue native/tinyasr-jni/mahakey_asr.c.
set -euo pipefail
ROOT="${MAHAKEY_ROOT:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
TINY="$ROOT/windows/tinyasr"
NDK="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the NDK directory}"
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
API=26

echo "== tinyasr sources: $(ls "$TINY/src" | wc -l) files"
cd "$TINY"
for triple in aarch64-linux-android x86_64-linux-android; do
  if [ "$triple" = "aarch64-linux-android" ]; then
    export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TOOLCHAIN/bin/aarch64-linux-android${API}-clang"
  else
    export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$TOOLCHAIN/bin/x86_64-linux-android${API}-clang"
  fi
  echo "== cargo build $triple"
  cargo build --release --features c-api --target "$triple"
done

CLANG="$TOOLCHAIN/bin/clang"
for abi in arm64-v8a x86_64; do
  if [ "$abi" = "arm64-v8a" ]; then triple=aarch64-linux-android; else triple=x86_64-linux-android; fi
  out="$ROOT/app/src/main/jniLibs/$abi"
  mkdir -p "$out"
  # 16 KB page-size compatible shared library (required for Android 15+ / targetSdk 35+)
  "$CLANG" --target=${triple}${API} -O2 -fPIC -shared \
    -I "$TINY/include" \
    -o "$out/libmahakey_asr.so" \
    "$ROOT/native/tinyasr-jni/mahakey_asr.c" \
    "$TINY/target/$triple/release/libtinyasr.a" \
    -lm -Wl,-z,max-page-size=16384 -Wl,--gc-sections -Wl,-strip-all
  echo "built $out/libmahakey_asr.so ($(stat -c%s "$out/libmahakey_asr.so") bytes)"
done
echo NATIVE_BUILD_DONE
