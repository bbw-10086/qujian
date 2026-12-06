#!/bin/bash
# 不依赖 Gradle / Android Studio，直接用 SDK 里的 aapt2 + javac + d8 出包。
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export PATH="$JAVA_HOME/bin:$PATH"

SDK="$HOME/Library/Android/sdk"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"

for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$PLATFORM"; do
  [ -e "$f" ] || { echo "缺少: $f"; exit 1; }
done

rm -rf build
mkdir -p build/gen build/obj build/dex

MANIFEST=app/AndroidManifest.xml
OUT=取件.apk
if [ "${1:-}" = "debug" ]; then
  MANIFEST=build/AndroidManifest.debug.xml
  sed 's|<application|<application android:debuggable="true"|' app/AndroidManifest.xml > "$MANIFEST"
  OUT=取件-debug.apk
  echo "=== 调试包（带 testSms 入口）==="
fi

echo "[1/5] 编译资源"
"$BT/aapt2" compile --dir app/res -o build/res.zip

echo "[2/5] 链接资源 + 生成 R.java"
"$BT/aapt2" link -o build/base.apk \
  -I "$PLATFORM" \
  --manifest "$MANIFEST" \
  --java build/gen \
  --min-sdk-version 21 \
  --target-sdk-version 28 \
  build/res.zip

echo "[3/5] 编译 Java"
javac -encoding UTF-8 -source 8 -target 8 -nowarn \
  -bootclasspath "$PLATFORM" \
  -d build/obj \
  $(find app/src build/gen -name '*.java')

echo "[4/5] 生成 dex 并装进 APK"
"$BT/d8" --release --min-api 21 --lib "$PLATFORM" \
  --output build/dex $(find build/obj -name '*.class')
cp build/dex/classes.dex build/classes.dex
(cd build && zip -q base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk

echo "[5/5] 签名"
if [ ! -f keystore.jks ]; then
  keytool -genkeypair -v -keystore keystore.jks -alias qujian \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass qujian123 -keypass qujian123 \
    -dname "CN=QuJian, OU=Home, O=Home, L=Shijiazhuang, ST=Hebei, C=CN" >/dev/null 2>&1
  echo "  已生成 keystore.jks"
fi

"$BT/apksigner" sign --ks keystore.jks \
  --ks-pass pass:qujian123 --key-pass pass:qujian123 \
  --out "$OUT" build/aligned.apk

"$BT/apksigner" verify "$OUT"
echo
echo "完成: $(pwd)/$OUT"
ls -lh "$OUT"
