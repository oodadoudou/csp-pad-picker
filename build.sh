#!/bin/bash
# Builds out/CSP-Pad-Picker-<version>.apk. KEYSTORE, KEY_PASS: the signing key; without them the local debug key is used.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
TOOLS=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1); JAR=$SDK/platforms/android-35/android.jar
KEYSTORE=${KEYSTORE:-$HOME/.android/debug.keystore}; export KEY_PASS=${KEY_PASS:-android}
VERSION=$(sed -n 's/.*versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
rm -rf out && mkdir -p out/classes
"$TOOLS/aapt2" compile --dir res -o out/res.zip
"$TOOLS/aapt2" link -o out/a.apk -I "$JAR" --manifest AndroidManifest.xml --java out/gen out/res.zip
find src out/gen -name '*.java' -print0 | xargs -0 javac -nowarn --release 17 -cp "$JAR" -d out/classes
find out/classes -name '*.class' -print0 | xargs -0 "$TOOLS/d8" --release --min-api 34 --lib "$JAR" --output out
(cd out && zip -q a.apk classes.dex)
"$TOOLS/zipalign" -f 4 out/a.apk out/b.apk
"$TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEY_PASS --out "out/CSP-Pad-Picker-$VERSION.apk" out/b.apk 2>/dev/null
ls -l "out/CSP-Pad-Picker-$VERSION.apk"
