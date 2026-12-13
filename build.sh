#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to the Android 35 platform android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to Android build-tools 35.0.0}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir -p "$out"/{gen,classes,dex} dist
"$BUILD_TOOLS/aapt2" compile --dir res -o "$out/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml --java "$out/gen" -o "$out/base.apk" "$out/res.zip"
aar="${BT_AAR:-$out/bt.aar}"
if [[ ! -f "$aar" ]]; then
  curl -fsSL https://repo.maven.apache.org/maven2/org/lsposed/hiddenapibypass/hiddenapibypass/6.1/hiddenapibypass-6.1.aar -o "$aar"
fi
echo "e3161dd21c97a4540b1698a33f7062aeaa1450008e1e2176070e5380f7a6324c  $aar" | sha256sum -c -
unzip -p "$aar" classes.jar > "$out/bt.jar"
find src "$out/gen" -name '*.java' > "$out/sources"
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -nowarn -1.8 -classpath "$out/bt.jar" -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -d "$out/classes" @"$out/sources"
else
  javac -source 8 -target 8 -classpath "$out/bt.jar" -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -d "$out/classes" @"$out/sources"
fi
(cd "$out/classes" && zip -qr "$out/classes.jar" .)
"$BUILD_TOOLS/d8" --min-api 31 --lib "$ANDROID_JAR" --output "$out/dex" "$out/classes.jar" "$out/bt.jar"
(cd "$out/dex" && zip -q "$out/base.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
: "${SIGNING_KEY:?Set SIGNING_KEY to a keystore outside the project}"
: "${SIGNING_PASSWORD:?Set SIGNING_PASSWORD to its password}"
"$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEY" --ks-pass env:SIGNING_PASSWORD --out dist/bud-log-0.9.4.apk "$out/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose dist/bud-log-0.9.4.apk
