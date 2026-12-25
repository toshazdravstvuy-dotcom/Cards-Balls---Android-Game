#!/bin/bash
# Собирает APK программами из Android SDK, который уже есть на серверах GitHub. Gradle не нужен.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
# Самые новые из установленных, без пробных версий.
TOOLS=$(ls -d "$SDK"/build-tools/* | grep -E '/[0-9.]+$' | sort -V | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-* | grep -E 'android-[0-9.]+$' | sort -V | tail -1)/android.jar
NAME="Csino_&_Other Android"
CODE=${GITHUB_RUN_NUMBER:-1}
echo "Инструменты: $TOOLS"
echo "Android: $JAR"
rm -rf work out
mkdir -p work/classes work/dex work/assets out

echo "Картинки и звуки"
for z in assets/*.zip; do unzip -qo "$z" -d work/assets; done

echo "Ресурсы"
"$TOOLS/aapt2" compile --dir res -o work/res.zip
"$TOOLS/aapt2" link -o work/app.apk -I "$JAR" --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$CODE" --version-name "1.0.$CODE" -A work/assets -0 ogg work/res.zip

echo "Код"
find src -name '*.java' > work/files.txt
javac --release 17 -encoding UTF-8 -XDstringConcat=inline -nowarn -d work/classes -cp "$JAR" @work/files.txt
(cd work/classes && zip -qr ../classes.jar .)
"$TOOLS/d8" --release --min-api 26 --lib "$JAR" --output work/dex work/classes.jar
(cd work/dex && zip -q ../app.apk classes*.dex)

echo "Подпись"
"$TOOLS/zipalign" -f -p 4 work/app.apk work/aligned.apk
"$TOOLS/apksigner" sign --ks key/debug.keystore --ks-pass pass:android --out "out/$NAME.apk" work/aligned.apk
"$TOOLS/apksigner" verify "out/$NAME.apk"
rm -f out/*.idsig
rm -rf work
ls -la out
