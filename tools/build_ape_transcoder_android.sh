#!/usr/bin/env bash
# Rebuild the arm64 APE -> FLAC transcoder. FFmpeg is LGPL-2.1-or-later, built without GPL components.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP="$ROOT/android/app"
NDK="${ANDROID_NDK_HOME:-/opt/android-sdk/ndk/27.2.12479018}"
SRC="${FFMPEG_SRC:-/tmp/mingjian-ape/ffmpeg-7.1.1}"
API=23
ABI=arm64-v8a
SYSROOT="$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot"
OUT="$APP/src/main/jniLibs/$ABI"
WRAPPER="/tmp/mingjian-ape/android-clang-${API}"

test -x "$SRC/configure" || { echo "FFmpeg source missing: $SRC" >&2; exit 1; }
test -d "$SYSROOT" || { echo "NDK sysroot missing: $SYSROOT" >&2; exit 1; }
mkdir -p "$OUT"

cat > "$WRAPPER" <<EOF
#!/usr/bin/env bash
exec /usr/bin/clang --target=aarch64-linux-android${API} \
  --sysroot="$SYSROOT" -resource-dir "$NDK/toolchains/llvm/prebuilt/linux-x86_64/lib/clang/18" \
  -fuse-ld=lld --rtlib=compiler-rt \
  -isystem "$SYSROOT/usr/include/aarch64-linux-android" \
  -L"$SYSROOT/usr/lib/aarch64-linux-android/${API}" "\$@"
EOF
chmod +x "$WRAPPER"
"$WRAPPER" -x c - -o /tmp/mingjian-ape/cc-test <<'EOF'
int main(void) { return 0; }
EOF
test -s /tmp/mingjian-ape/cc-test || { echo "Android cross-compiler test failed" >&2; exit 1; }

cd "$SRC"
if [ ! -f ffbuild/config.mak ]; then
  ./configure \
    --target-os=android \
    --arch=aarch64 \
    --cpu=armv8-a \
    --enable-cross-compile \
    --cc="$WRAPPER" \
    --cxx="$WRAPPER" \
    --host-cc=/usr/bin/clang \
    --ar=/usr/bin/ar \
    --ranlib=/usr/bin/ranlib \
    --strip=/usr/bin/strip \
    --nm=/usr/bin/nm \
    --enable-static \
    --disable-shared \
    --enable-pic \
    --disable-programs \
    --disable-doc \
    --disable-network \
    --disable-autodetect \
    --disable-avdevice \
    --disable-avfilter \
    --disable-swscale \
    --disable-postproc \
    --disable-zlib \
    --disable-bzlib \
    --disable-lzma \
    --disable-iconv \
    --disable-everything \
    --enable-avformat \
    --enable-avcodec \
    --enable-avutil \
    --enable-swresample \
    --enable-decoder=ape \
    --enable-encoder=flac \
    --enable-demuxer=ape \
    --enable-muxer=flac \
    --enable-protocol=file \
    --extra-cflags="-O3 -fPIC -DANDROID" \
    --extra-ldflags="-fPIC"
fi
make -j"$(nproc)"

"$WRAPPER" \
  -shared -fPIC -O2 -DANDROID \
  -I"$SRC" \
  -o "$OUT/libape_transcoder.so" \
  "$APP/src/main/cpp/ape_transcoder.c" \
  -Wl,--start-group \
  libavformat/libavformat.a \
  libavcodec/libavcodec.a \
  libswresample/libswresample.a \
  libavutil/libavutil.a \
  -Wl,--end-group \
  -Wl,-z,max-page-size=16384 \
  -Wl,-z,common-page-size=16384 \
  -lm -landroid -llog
/usr/bin/strip --strip-unneeded "$OUT/libape_transcoder.so"
/usr/bin/readelf -h "$OUT/libape_transcoder.so" | grep -E 'Class|Machine'
ls -lh "$OUT/libape_transcoder.so"
