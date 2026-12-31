#!/usr/bin/env bash
# Builds the coach's voice for arm64 Android and puts its two parts into the app:
#   app/src/main/jniLibs/arm64-v8a/libcoachvoice.so   the speech program (run as a process, like Stockfish)
#   app/src/main/assets/voice/                        English pronunciation data, the same for every voice (1 MB)
# The voices themselves are not in the app: players download the one they like (VoiceCatalog.kt).
#
# Requirements: Android NDK r26+ (ANDROID_NDK_HOME or ANDROID_HOME/ndk/<ver>), cmake, make, curl, unzip.
# HOST=1 builds the program for this computer instead, into build/coachvoice/host/coachvoice (for the tests).
set -euo pipefail

VERSION=1.13.8
VERSION_SHA=b0374cc56dbc186d442ae73d5de743bb092470b640c4c50ce7b029044c0c4fa8
ORT=1.28.2
VOICE=vits-piper-en_US-kristin-medium-int8
VOICE_SHA=16289d7ee8e6b2311a0a0af6531a55f498f82499644a1bb6fddb991fe6fa950c
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/build/coachvoice"
ASSETS="$ROOT/app/src/main/assets/voice"
GH=https://github.com
mkdir -p "$WORK"; cd "$WORK"

fetch() { # url file sha256
  [[ -f "$2" ]] || curl -fsSL "$1" -o "$2"
  echo "$3  $2" | sha256sum -c --quiet
}

# ---- pronunciation data, from the archive of the Piper voice "Kristin". The model goes to build/ for the tests only.
fetch "$GH/k2-fsa/sherpa-onnx/releases/download/tts-models/$VOICE.tar.bz2" voice.tar.bz2 "$VOICE_SHA"
rm -rf voice "$ASSETS"; mkdir -p voice "$ASSETS/espeak-ng-data/lang/gmw"
tar xjf voice.tar.bz2 -C voice --strip-components=1
cp voice/tokens.txt "$ASSETS/"
# Only what English needs: the other languages' dictionaries are 18 MB.
D=voice/espeak-ng-data
cp $D/{phontab,phonindex,phondata,intonations,en_dict} "$ASSETS/espeak-ng-data/"
cp $D/lang/gmw/en* "$ASSETS/espeak-ng-data/lang/gmw/"
[[ "${VOICE_ONLY:-}" == 1 ]] && exit 0

# ---- the program
fetch "$GH/k2-fsa/sherpa-onnx/archive/refs/tags/v$VERSION.tar.gz" src.tar.gz "$VERSION_SHA"
[[ -d src ]] || { mkdir src; tar xzf src.tar.gz -C src --strip-components=1 --exclude='go-api-examples' --exclude='scripts/go'; }
FLAGS=(-DCMAKE_BUILD_TYPE=MinSizeRel -DBUILD_SHARED_LIBS=OFF -DSHERPA_ONNX_ENABLE_TTS=ON -DSHERPA_ONNX_ENABLE_C_API=ON
  -DSHERPA_ONNX_ENABLE_SPEAKER_DIARIZATION=OFF -DSHERPA_ONNX_ENABLE_BINARY=OFF -DSHERPA_ONNX_BUILD_C_API_EXAMPLES=OFF
  -DSHERPA_ONNX_ENABLE_PORTAUDIO=OFF -DSHERPA_ONNX_ENABLE_WEBSOCKET=OFF -DSHERPA_ONNX_ENABLE_JNI=OFF
  -DBUILD_PIPER_PHONMIZE_EXE=OFF -DBUILD_PIPER_PHONMIZE_TESTS=OFF -DBUILD_ESPEAK_NG_EXE=OFF -DBUILD_ESPEAK_NG_TESTS=OFF)
JOBS="$(nproc 2>/dev/null || echo 4)"

if [[ "${HOST:-}" == 1 ]]; then
  # Shared, because the prebuilt static ONNX Runtime only fits the compiler it was made with.
  cmake -S src -B host "${FLAGS[@]}" -DBUILD_SHARED_LIBS=ON
  cmake --build host -j"$JOBS" --target sherpa-onnx-c-api
  L="$WORK/host/lib"; cp "$WORK"/host/_deps/onnxruntime-src/lib/libonnxruntime.so* "$L/"
  g++ -Os -Isrc -x c++ "$ROOT/native/coachvoice/main.c" -x none -L"$L" -lsherpa-onnx-c-api -Wl,-rpath,"$L" -Wl,-rpath-link,"$L" -o host/coachvoice
  echo "Installed $WORK/host/coachvoice"; exit 0
else
  NDK="${ANDROID_NDK_HOME:-}"
  if [[ -z "$NDK" && -n "${ANDROID_HOME:-}" && -d "$ANDROID_HOME/ndk" ]]; then NDK="$ANDROID_HOME/ndk/$(ls "$ANDROID_HOME/ndk" | sort -V | tail -1)"; fi
  [[ -d "$NDK" ]] || { echo "Set ANDROID_NDK_HOME to your NDK (r26 or newer)"; exit 1; }
  BIN="$NDK/toolchains/llvm/prebuilt/$(uname -s | tr '[:upper:]' '[:lower:]')-x86_64/bin"
  A=onnxruntime-android-arm64-v8a-static_lib-$ORT
  fetch "$GH/csukuangfj/onnxruntime-libs/releases/download/v$ORT/$A.zip" ort.zip bc68410f35f13df82c260830bf476ee5565f5efd0ec7622297829a929613c6c0
  [[ -d "$A" ]] || unzip -q ort.zip
  export SHERPA_ONNXRUNTIME_LIB_DIR="$WORK/$A/lib" SHERPA_ONNXRUNTIME_INCLUDE_DIR="$WORK/$A/include"
  cmake -S src -B android "${FLAGS[@]}" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26
  cmake --build android -j"$JOBS" --target sherpa-onnx-c-api
  CC=("$BIN/aarch64-linux-android26-clang++" -static-libstdc++ -Wl,-z,max-page-size=16384); LINK=(-llog -ldl -lm)
  OUT="$ROOT/app/src/main/jniLibs/arm64-v8a/libcoachvoice.so"; STRIP="$BIN/llvm-strip"
fi

mapfile -t LIBS < <(find android -name '*.a')
LIBS+=("$SHERPA_ONNXRUNTIME_LIB_DIR/libonnxruntime.a")
mkdir -p "$(dirname "$OUT")"
"${CC[@]}" -Os -fPIE -pie -Isrc -x c++ "$ROOT/native/coachvoice/main.c" -x none -Wl,--gc-sections \
  -Wl,--start-group "${LIBS[@]}" -Wl,--end-group "${LINK[@]}" -o "$OUT"
"$STRIP" "$OUT"
echo "Installed $(du -h "$OUT" | cut -f1) voice program at $OUT, $(du -sh "$ASSETS" | cut -f1) pronunciation data at $ASSETS"
