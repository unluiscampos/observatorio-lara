#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Ruta del SDK Android}"
: "${ECJ_JAR:?Ruta del compilador ECJ 3.38.0}"
: "${LARA_KEYSTORE:?Ruta privada a la clave de firma original}"
: "${LARA_STOREPASS:?Contraseña del almacén}"
: "${LARA_KEYPASS:?Contraseña de la clave}"
B="$ANDROID_HOME/build-tools/35.0.0"
P="$ANDROID_HOME/platforms/android-35/android.jar"
rm -rf out; mkdir -p out/{classes,generated,dex} dist
"$B/aapt2" compile --dir res -o out/res.zip
"$B/aapt2" link -I "$P" --manifest AndroidManifest.xml -A assets --java out/generated -o out/base.apk out/res.zip
java -jar "$ECJ_JAR" -source 1.8 -target 1.8 -bootclasspath "$P:$B/core-lambda-stubs.jar" -d out/classes $(find src out/generated -name '*.java')
"$B/d8" --min-api 23 --lib "$P" --output out/dex $(find out/classes -name '*.class')
(cd out/dex && zip -q ../base.apk classes.dex)
"$B/zipalign" -f -p 4 out/base.apk out/aligned.apk
VERSION=$(sed -nE 's/.*android:versionName="([^"]+)".*/\1/p' AndroidManifest.xml | head -1)
APK="dist/Observatorio_Lara_v$VERSION.apk"
"$B/apksigner" sign --ks "$LARA_KEYSTORE" --ks-key-alias lara --ks-pass env:LARA_STOREPASS --key-pass env:LARA_KEYPASS --out "$APK" out/aligned.apk
"$B/apksigner" verify --verbose "$APK"
printf 'v%s\n' "$VERSION" > dist/version.txt
echo "$APK"
