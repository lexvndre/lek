#!/usr/bin/env bash
# Compila o APK da Jornada só com as ferramentas do Android SDK (sem Gradle).
# Gera android/out/jornada-unsigned.apk (alinhado, sem assinatura).
set -euxo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
JAR="$(ls -d "$SDK"/platforms/android-[0-9][0-9] | sort -V | tail -1)/android.jar"
VC="${VERSION_CODE:-1}"
rm -rf build && mkdir -p build/obj build/dex build/gen
python3 android/prep.py

"$BT/aapt2" compile --dir android/res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest android/AndroidManifest.xml -A build/assets \
  --min-sdk-version 24 --target-sdk-version 34 --version-code "$VC" --version-name "3.$VC" --java build/gen build/res.zip

javac -source 1.8 -target 1.8 -bootclasspath "$JAR" -d build/obj $(find android/src build/gen -name '*.java')
"$BT/d8" --min-api 24 --lib "$JAR" --output build/dex $(find build/obj -name '*.class')

cp build/base.apk build/unaligned.apk
(cd build/dex && zip -j ../unaligned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unaligned.apk build/aligned.apk
mkdir -p android/out
cp build/aligned.apk android/out/jornada-unsigned.apk
cp "$BT/lib/apksigner.jar" android/out/apksigner.jar
ls -la android/out/
# A assinatura é feita fora do repositório público (a chave não fica aqui).
