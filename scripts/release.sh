#!/usr/bin/env bash
set -euo pipefail

# TimeFan release builder.
#
# This device is arm64, so Google's x86_64 aapt2 cannot run. The build uses
# Ubuntu's native arm64 aapt2 plus the Java d8/apksigner tools. The resulting
# APK is a normal, release-signed Android package.
#
# Versioning follows Android's requirements:
#   * versionCode is a monotonically increasing integer
#   * versionName is a human-readable semantic version
#   * both are injected into AndroidManifest by aapt2
#
# Usage:
#   bash scripts/release.sh              # bump patch, e.g. 1.0.0 -> 1.0.1
#   bash scripts/release.sh --minor      # bump minor, e.g. 1.0.3 -> 1.1.0
#   bash scripts/release.sh --major      # bump major, e.g. 1.4.2 -> 2.0.0
#   bash scripts/release.sh --initial    # build current version unchanged
#   bash scripts/release.sh --rebuild    # rebuild current version unchanged
#   bash scripts/release.sh --force      # overwrite an existing dist APK
#
# Tool paths can be overridden with environment variables, e.g.:
#   KOTLINC_BIN=... ANDROID_JAR=... LINK_JAR=... R8_JAR=... bash scripts/release.sh

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

AAPT2="${AAPT2:-$(command -v aapt2 || true)}"
ZIPALIGN="${ZIPALIGN:-$(command -v zipalign || true)}"
APKSIGNER="${APKSIGNER:-$(command -v apksigner || true)}"
KEYTOOL="${KEYTOOL:-$(command -v keytool || true)}"
JAVA="${JAVA:-$(command -v java || true)}"
PYTHON="${PYTHON:-$(command -v python3 || true)}"
KOTLINC_BIN="${KOTLINC_BIN:-/root/timefan-tools/kotlinc/bin/kotlinc}"
ANDROID_JAR="${ANDROID_JAR:-/root/timefan-tools/android-35/android.jar}"
LINK_JAR="${LINK_JAR:-/root/timefan-tools/android-34-ext12/android.jar}"
R8_JAR="${R8_JAR:-/root/timefan-tools/r8.jar}"
KOTLIN_STDLIB="${KOTLIN_STDLIB:-/root/timefan-tools/kotlinc/lib/kotlin-stdlib.jar}"

VERSION_FILE="$ROOT/version.properties"
KEYSTORE_DIR="$ROOT/keystore"
KEYSTORE_PROPS="$KEYSTORE_DIR/keystore.properties"
DIST_DIR="$ROOT/dist"
MIN_SDK=26
TARGET_SDK=35
COMPILE_SDK=35

MODE="release"
FORCE=0
for arg in "$@"; do
  case "$arg" in
    --initial|--rebuild) MODE="rebuild" ;;
    --minor) MODE="minor" ;;
    --major) MODE="major" ;;
    --patch) MODE="release" ;;
    --force) FORCE=1 ;;
    -h|--help)
      sed -n '2,32p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 2
      ;;
  esac
done

need() {
  if [[ -z "$2" || ! -e "$2" ]]; then
    echo "Missing required tool: $1 ($2)" >&2
    echo "Set the matching environment variable or install the tool." >&2
    exit 1
  fi
}
need aapt2 "$AAPT2"
need zip "$(command -v zip || true)"
need unzip "$(command -v unzip || true)"
need jar "$(command -v jar || true)"
need sha256sum "$(command -v sha256sum || true)"
need zipalign "$ZIPALIGN"
need apksigner "$APKSIGNER"
need keytool "$KEYTOOL"
need java "$JAVA"
need python3 "$PYTHON"
need kotlinc "$KOTLINC_BIN"
need android.jar "$ANDROID_JAR"
need link-android.jar "$LINK_JAR"
need r8.jar "$R8_JAR"
need kotlin-stdlib.jar "$KOTLIN_STDLIB"
need version.properties "$VERSION_FILE"

get_prop() {
  local key="$1" file="$2"
  sed -n "s/^${key}=//p" "$file" | head -n 1 | tr -d '\r'
}

CURRENT_CODE="$(get_prop versionCode "$VERSION_FILE")"
CURRENT_NAME="$(get_prop versionName "$VERSION_FILE")"
if [[ ! "$CURRENT_CODE" =~ ^[0-9]+$ ]] || [[ ! "$CURRENT_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Invalid version.properties (versionCode must be an integer, versionName x.y.z)" >&2
  exit 1
fi

IFS='.' read -r V_MAJOR V_MINOR V_PATCH <<< "$CURRENT_NAME"
case "$MODE" in
  release)
    VERSION_CODE=$((CURRENT_CODE + 1))
    VERSION_NAME="$V_MAJOR.$V_MINOR.$((V_PATCH + 1))"
    ;;
  minor)
    VERSION_CODE=$((CURRENT_CODE + 1))
    VERSION_NAME="$V_MAJOR.$((V_MINOR + 1)).0"
    ;;
  major)
    VERSION_CODE=$((CURRENT_CODE + 1))
    VERSION_NAME="$((V_MAJOR + 1)).0.0"
    ;;
  rebuild)
    VERSION_CODE="$CURRENT_CODE"
    VERSION_NAME="$CURRENT_NAME"
    ;;
esac

APK_NAME="TimeFan-${VERSION_NAME}.apk"
FINAL_APK="$DIST_DIR/$APK_NAME"
if [[ -e "$FINAL_APK" && "$FORCE" -ne 1 ]]; then
  echo "Refusing to overwrite $FINAL_APK (use --force or bump the version)." >&2
  exit 1
fi

# Keep a stable signing identity across releases. Losing this keystore means
# future builds cannot update an installed TimeFan, so it is intentionally
# kept outside the APK and documented in the README.
mkdir -p "$KEYSTORE_DIR" "$DIST_DIR"
if [[ ! -f "$KEYSTORE_PROPS" ]]; then
  STORE_FILE="timefan-release.jks"
  STORE_PASSWORD="$("$PYTHON" -c 'import secrets,string; print("".join(secrets.choice(string.ascii_letters+string.digits) for _ in range(28)))')"
  KEY_PASSWORD="$STORE_PASSWORD"
  "$KEYTOOL" -genkeypair -noprompt \
    -keystore "$KEYSTORE_DIR/$STORE_FILE" \
    -alias timefan -keyalg RSA -keysize 4096 -validity 10000 \
    -storepass "$STORE_PASSWORD" -keypass "$KEY_PASSWORD" \
    -dname "CN=Tourisain, OU=TimeFan, O=Tourisain, L=Shanghai, ST=Shanghai, C=CN" >/dev/null
  cat > "$KEYSTORE_PROPS" <<EOF
storeFile=$STORE_FILE
storePassword=$STORE_PASSWORD
keyAlias=timefan
keyPassword=$KEY_PASSWORD
EOF
  chmod 600 "$KEYSTORE_DIR/$STORE_FILE" "$KEYSTORE_PROPS"
  echo "Created release keystore: keystore/$STORE_FILE"
fi

STORE_FILE="$(get_prop storeFile "$KEYSTORE_PROPS")"
STORE_PASSWORD="$(get_prop storePassword "$KEYSTORE_PROPS")"
KEY_ALIAS="$(get_prop keyAlias "$KEYSTORE_PROPS")"
KEY_PASSWORD="$(get_prop keyPassword "$KEYSTORE_PROPS")"
KEYSTORE_PATH="$KEYSTORE_DIR/$STORE_FILE"
need keystore "$KEYSTORE_PATH"

BUILD="$ROOT/build/release-$VERSION_NAME"
rm -rf "$BUILD"
mkdir -p "$BUILD/res" "$BUILD/classes" "$BUILD/dex" "$BUILD/gen"

echo "Building TimeFan $VERSION_NAME (versionCode $VERSION_CODE) ..."
echo "  minSdk=$MIN_SDK targetSdk=$TARGET_SDK compileSdk=$COMPILE_SDK"

"$AAPT2" compile --dir app/src/main/res -o "$BUILD/res.zip"
"$AAPT2" link \
  -o "$BUILD/linked.apk" \
  -I "$LINK_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  -A app/src/main/assets \
  --java "$BUILD/gen" \
  --min-sdk-version "$MIN_SDK" \
  --target-sdk-version "$TARGET_SDK" \
  --compile-sdk-version-code "$COMPILE_SDK" \
  --compile-sdk-version-name 15 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  "$BUILD/res.zip"

mapfile -t SOURCES < <(find app/src/main/java -name '*.kt' | sort)
if [[ "${#SOURCES[@]}" -eq 0 ]]; then
  echo "No Kotlin sources found." >&2
  exit 1
fi
"$KOTLINC_BIN" -jvm-target 1.8 \
  -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" \
  "${SOURCES[@]}"

(cd "$BUILD/classes" && jar cf "$BUILD/classes.jar" .)
"$JAVA" -cp "$R8_JAR" com.android.tools.r8.D8 \
  --release --min-api "$MIN_SDK" \
  --lib "$ANDROID_JAR" \
  --output "$BUILD/dex" \
  "$BUILD/classes.jar" "$KOTLIN_STDLIB"

cp "$BUILD/linked.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q -9 "$BUILD/unsigned.apk" classes.dex)
"$ZIPALIGN" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

"$APKSIGNER" sign \
  --ks "$KEYSTORE_PATH" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$STORE_PASSWORD" \
  --key-pass "pass:$KEY_PASSWORD" \
  --out "$BUILD/signed.apk" \
  "$BUILD/aligned.apk"

# --- verification gates -----------------------------------------------------
"$APKSIGNER" verify --verbose --print-certs "$BUILD/signed.apk" > "$BUILD/signature.txt"
grep -q '^Verifies$' "$BUILD/signature.txt"
"$ZIPALIGN" -c -v 4 "$BUILD/signed.apk" > "$BUILD/alignment.txt"
"$AAPT2" dump badging "$BUILD/signed.apk" > "$BUILD/badging.txt"
head -1 "$BUILD/badging.txt" | grep -q "versionCode='$VERSION_CODE'"
head -1 "$BUILD/badging.txt" | grep -q "versionName='$VERSION_NAME'"
grep -q "^targetSdkVersion:'$TARGET_SDK'" "$BUILD/badging.txt"

# Guard against a compressed resources.arsc, which Android rejects on R+.
if unzip -lv "$BUILD/signed.apk" | grep 'resources.arsc' | grep -q 'Defl:'; then
  echo "resources.arsc must be stored uncompressed." >&2
  exit 1
fi

SHA256="$(sha256sum "$BUILD/signed.apk" | awk '{print $1}')"
cp "$BUILD/signed.apk" "$FINAL_APK"
cat > "$DIST_DIR/TimeFan-${VERSION_NAME}-verify.txt" <<EOF
TimeFan release verification
============================
Package: com.tourisain.timefan
Version: $VERSION_NAME
versionCode: $VERSION_CODE
minSdk: $MIN_SDK
targetSdk: $TARGET_SDK
compileSdk: $COMPILE_SDK
APK: $APK_NAME
SHA-256: $SHA256
Built: $(date -u '+%Y-%m-%dT%H:%M:%SZ')

Signature
---------
$(cat "$BUILD/signature.txt")

Badging
-------
$(head -4 "$BUILD/badging.txt")
EOF
printf '%s  %s\n' "$SHA256" "$APK_NAME" > "$DIST_DIR/$APK_NAME.sha256"

TMP_VERSION="$(mktemp)"
cat > "$TMP_VERSION" <<EOF
# Current published release. \`scripts/release.sh\` bumps this automatically
# for every normal release build.
versionCode=$VERSION_CODE
versionName=$VERSION_NAME
EOF
mv "$TMP_VERSION" "$VERSION_FILE"

echo
echo "Release ready:"
echo "  APK      $FINAL_APK"
echo "  Verify   $DIST_DIR/TimeFan-${VERSION_NAME}-verify.txt"
echo "  SHA-256  $SHA256"
echo "  Version  $VERSION_NAME (versionCode $VERSION_CODE)"
echo
echo "Install with: adb install -r '$FINAL_APK'"