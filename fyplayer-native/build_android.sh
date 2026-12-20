#!/usr/bin/env bash
set -euo pipefail

# Builds libfyplayer_native.so for Android TV ABIs (arm64-v8a, armeabi-v7a, x86_64)
# Requires: rustup + cargo-ndk + ANDROID_NDK_HOME
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OUT_DIR="${SCRIPT_DIR}/../app/src/main/jniLibs"

command -v cargo-ndk >/dev/null 2>&1 || {
  echo "Install cargo-ndk first: cargo install cargo-ndk"
  exit 1
}

cargo ndk \
  --manifest-path "${SCRIPT_DIR}/Cargo.toml" \
  -t arm64-v8a \
  -t armeabi-v7a \
  -t x86_64 \
  -o "${OUT_DIR}" \
  build --release

echo "Built libfyplayer_native.so into ${OUT_DIR}"
