#!/usr/bin/env bash
# build-apk.sh - builds the Android APK for the dashboard without Gradle.
#
# The app is one Activity around a WebView (android/java/.../MainActivity.java) that opens the
# deployed site. That is small enough to build with the four command-line tools that ship in the
# Android SDK - aapt2, d8, zipalign and apksigner - so there is no Gradle wrapper, no dependency
# download and no network beyond the SDK packages themselves.
#
# Needs: JDK 17+ on PATH, and `%LOCALAPPDATA%\Android\Sdk` holding platforms;android-35 and
# build-tools;35.0.0 (android/install-sdk.bat installs them).
#
# Run: npm run apk        (or: bash scripts/build-apk.sh)
# Out: apk/attendance-dashboard.apk and apk/attendance-dashboard-apk.zip
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
AND="$ROOT/android"
SDK="${ANDROID_HOME:-${LOCALAPPDATA:-$HOME}/Android/Sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
OUT="$AND/build"
PKG_PATH="com/aaradhya/attendance"

# ---- toolchain -------------------------------------------------------------------------------
AAPT2="$BT/aapt2.exe"; [ -x "$AAPT2" ] || AAPT2="$BT/aapt2"
ZIPALIGN="$BT/zipalign.exe"; [ -x "$ZIPALIGN" ] || ZIPALIGN="$BT/zipalign"
D8_JAR="$BT/lib/d8.jar"
SIGNER_JAR="$BT/lib/apksigner.jar"
for f in "$AAPT2" "$ZIPALIGN" "$D8_JAR" "$SIGNER_JAR" "$JAR"; do
  [ -e "$f" ] || { echo "missing $f - run android/install-sdk.bat first" >&2; exit 1; }
done

# `java` on Windows is usually the javapath shim, which has no keytool next to it, so look in the
# real JDK folders too.
KEYTOOL=""
for cand in "$(dirname "$(command -v java)")/keytool.exe" \
            "$(dirname "$(command -v java)")/keytool" \
            /c/Program\ Files/Java/jdk*/bin/keytool.exe \
            /c/Program\ Files/Eclipse\ Adoptium/*/bin/keytool.exe; do
  if [ -x "$cand" ]; then KEYTOOL="$cand"; break; fi
done
[ -n "$KEYTOOL" ] || { echo "keytool not found - a full JDK 17+ is needed, not just a JRE" >&2; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "==> 1/5  link resources (aapt2)"
"$AAPT2" compile --dir "$AND/res" -o "$OUT/res.zip"
"$AAPT2" link -o "$OUT/base.apk" -I "$JAR" \
  --manifest "$AND/AndroidManifest.xml" \
  --java "$OUT/gen" \
  --min-sdk-version 29 --target-sdk-version 35 \
  --version-code 1 --version-name 1.0 \
  "$OUT/res.zip"

echo "==> 2/5  compile + dex the Activity (javac, d8)"
javac --release 17 -classpath "$JAR" -d "$OUT/classes" \
  "$OUT/gen/$PKG_PATH/R.java" "$AND/java/$PKG_PATH/MainActivity.java"
java -cp "$D8_JAR" com.android.tools.r8.D8 --release --lib "$JAR" --min-api 29 \
  --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

echo "==> 3/5  pack classes.dex into the APK, then align it"
python "$ROOT/scripts/add-dex.py" "$OUT/base.apk" "$OUT/dex/classes.dex"
"$ZIPALIGN" -f -p 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "==> 4/5  sign (a local key: this app is installed by sideloading, not through Play)"
KS="$AND/attendance.keystore"
if [ ! -f "$KS" ]; then
  "$KEYTOOL" -genkeypair -keystore "$KS" -storetype PKCS12 -alias attendance \
    -storepass attendance -keypass attendance -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Attendance Dashboard, O=Personal, C=IN" >/dev/null
fi
mkdir -p "$ROOT/apk"
java -jar "$SIGNER_JAR" sign --ks "$KS" --ks-pass pass:attendance --key-pass pass:attendance \
  --ks-key-alias attendance --min-sdk-version 29 \
  --v4-signing-enabled false \
  --out "$ROOT/apk/attendance-dashboard.apk" "$OUT/aligned.apk"
java -jar "$SIGNER_JAR" verify --print-certs "$ROOT/apk/attendance-dashboard.apk" | head -4

echo "==> 5/5  zip the APK with its install notes"
python "$ROOT/scripts/make-app-zip.py"

ls -lh "$ROOT/apk"
