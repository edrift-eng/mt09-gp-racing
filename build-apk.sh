#!/usr/bin/env bash
# MT-09 GP Racing — manual APK pipeline (no Gradle).
#
# Layout expected (relative to this script):
#   app/src/main/AndroidManifest.xml
#   app/src/main/java/**/*.java
#   app/src/main/res/**            (optional)
#   app/src/main/assets/**         (optional)
#   app/src/main/jniLibs/<abi>/*.so (optional)
#   app/libs/*.jar                  (optional, compile + dex)
#
# Output: build/outputs/MT09-GP-Racing-v<version>.apk  (debug-signed)
# Package com.edrift.mt09gp, minSdk 26, targetSdk 35.
#
# Toolchain (durable, no system paths):
#   ~/workspace/toolchains/jdk-17          Temurin JDK 17
#   ~/workspace/toolchains/android-sdk     cmdline-tools 12.0,
#                                          platforms/android-35,
#                                          build-tools/35.0.1, platform-tools
# Override with JAVA_HOME / ANDROID_HOME / BUILD_TOOLS_VERSION if needed.
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TOOLCHAINS="${TOOLCHAINS:-$HOME/workspace/toolchains}"
export JAVA_HOME="${JAVA_HOME:-$TOOLCHAINS/jdk-17}"
export ANDROID_HOME="${ANDROID_HOME:-$TOOLCHAINS/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-35.0.1}"
BUILD_TOOLS="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION"
ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"

PACKAGE="com.edrift.mt09gp"
MIN_SDK=26
TARGET_SDK=35
VERSION_CODE="${VERSION_CODE:-51}"
VERSION_NAME="${VERSION_NAME:-1.9.32}"
OUT_APK="$PROJECT_DIR/build/outputs/MT09-GP-Racing-v$VERSION_NAME.apk"
KEYSTORE="${KEYSTORE:-$PROJECT_DIR/debug.keystore}"

# RAM is tight on this VM: modest heap, no daemons anywhere.
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:--Xmx512m}"
export PATH="$JAVA_HOME/bin:$BUILD_TOOLS:$ANDROID_HOME/platform-tools:$PATH"

SRC="$PROJECT_DIR/app/src/main"
WORK="$PROJECT_DIR/build/intermediates"
GEN="$WORK/gen"
CLASSES="$WORK/classes"
DEX="$WORK/dex"

for tool in "$JAVA_HOME/bin/java" "$JAVA_HOME/bin/javac" "$JAVA_HOME/bin/keytool" \
            "$BUILD_TOOLS/aapt2" "$BUILD_TOOLS/d8" "$BUILD_TOOLS/zipalign" \
            "$BUILD_TOOLS/apksigner" "$ANDROID_JAR" "$SRC/AndroidManifest.xml"; do
    [ -e "$tool" ] || { echo "ERROR: missing $tool" >&2; exit 1; }
done

echo "==> Cleaning intermediates"
rm -rf "$WORK"
mkdir -p "$GEN" "$CLASSES" "$DEX" "$(dirname "$OUT_APK")"

# --- 1. Compile resources ---------------------------------------------------
LINK_INPUTS=()
if [ -d "$SRC/res" ] && [ -n "$(find "$SRC/res" -type f -print -quit)" ]; then
    echo "==> aapt2 compile (res)"
    "$BUILD_TOOLS/aapt2" compile --dir "$SRC/res" -o "$WORK/compiled-res.zip"
    LINK_INPUTS+=("$WORK/compiled-res.zip")
fi

# --- 2. Link: manifest + resources + assets -> unsigned APK, generate R.java
echo "==> aapt2 link (package=$PACKAGE min=$MIN_SDK target=$TARGET_SDK)"
LINK_ARGS=(
    link -o "$WORK/unsigned.apk"
    --manifest "$SRC/AndroidManifest.xml"
    -I "$ANDROID_JAR"
    --min-sdk-version "$MIN_SDK"
    --target-sdk-version "$TARGET_SDK"
    --version-code "$VERSION_CODE"
    --version-name "$VERSION_NAME"
    --java "$GEN"
)
[ -d "$SRC/assets" ] && LINK_ARGS+=(-A "$SRC/assets")
"$BUILD_TOOLS/aapt2" "${LINK_ARGS[@]}" "${LINK_INPUTS[@]}"

# --- 3. Compile Java (app sources + generated R.java) -----------------------
echo "==> javac"
mapfile -d '' JAVA_SOURCES < <(find "$SRC/java" "$GEN" -name '*.java' -print0 2>/dev/null)
[ "${#JAVA_SOURCES[@]}" -gt 0 ] || { echo "ERROR: no Java sources under $SRC/java" >&2; exit 1; }
CLASSPATH="$ANDROID_JAR"
shopt -s nullglob
LIB_JARS=("$PROJECT_DIR"/app/libs/*.jar)
shopt -u nullglob
for jar in "${LIB_JARS[@]}"; do CLASSPATH="$CLASSPATH:$jar"; done
# -source/-target 17 (not --release: android.* APIs are not in the JDK).
# d8 desugars language features for minSdk 26, but core-library APIs newer
# than API 26 will still fail at runtime — stick to API 26 java.* APIs.
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 -nowarn \
    -classpath "$CLASSPATH" -d "$CLASSES" "${JAVA_SOURCES[@]}"

# --- 4. Dex -----------------------------------------------------------------
echo "==> d8 (min-api $MIN_SDK)"
mapfile -d '' CLASS_FILES < <(find "$CLASSES" -name '*.class' -print0)
"$BUILD_TOOLS/d8" --min-api "$MIN_SDK" --lib "$ANDROID_JAR" \
    --output "$DEX" "${CLASS_FILES[@]}" "${LIB_JARS[@]}"

# --- 5. Package dex (+ native libs) into the APK ----------------------------
echo "==> Packaging classes.dex"
cp "$WORK/unsigned.apk" "$WORK/with-dex.apk"
# -j: store dex at APK root. Stored (-0) so zipalign can align it.
(cd "$DEX" && zip -q -0 -j "$WORK/with-dex.apk" classes*.dex)
if [ -d "$SRC/jniLibs" ] && [ -n "$(find "$SRC/jniLibs" -name '*.so' -print -quit)" ]; then
    # jniLibs layout is jniLibs/<abi>/*.so; APK needs lib/<abi>/*.so.
    mkdir -p "$WORK/nativelibs"
    cp -a "$SRC/jniLibs" "$WORK/nativelibs/lib"
    (cd "$WORK/nativelibs" && zip -q -0 -r "$WORK/with-dex.apk" lib)
fi

# --- 6. Align (must be before signing) --------------------------------------
echo "==> zipalign"
"$BUILD_TOOLS/zipalign" -f -p 4 "$WORK/with-dex.apk" "$WORK/aligned.apk"

# --- 7. Debug keystore + sign ------------------------------------------------
if [ ! -f "$KEYSTORE" ]; then
    echo "==> Generating debug keystore: $KEYSTORE"
    "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
        -storepass android -keypass android -alias androiddebugkey \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi
echo "==> apksigner sign"
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" \
    --ks-pass pass:android --key-pass pass:android \
    --out "$OUT_APK" "$WORK/aligned.apk"

# --- 8. Verify ----------------------------------------------------------------
echo "==> apksigner verify"
"$BUILD_TOOLS/apksigner" verify --verbose "$OUT_APK"
"$BUILD_TOOLS/zipalign" -c -p 4 "$OUT_APK" && echo "zipalign check: OK"
echo "==> aapt dump badging"
"$BUILD_TOOLS/aapt" dump badging "$OUT_APK" | head -5
echo "==> Done: $OUT_APK ($(du -h "$OUT_APK" | cut -f1))"
