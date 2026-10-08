#!/usr/bin/env bash
set -euo pipefail

ARCH="$(uname -m)"
if [[ "$ARCH" != "aarch64" && "$ARCH" != "arm64" ]]; then
  echo "This smoke test is intended for an OCI Ampere A1 ARM64 VM." >&2
  exit 1
fi

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

export DEBIAN_FRONTEND=noninteractive
sudo apt-get update
sudo apt-get install -y --no-install-recommends \
  openjdk-17-jdk-headless \
  curl \
  unzip \
  ca-certificates \
  git \
  file

JAVA_BIN="$(readlink -f "$(command -v java)")"
export JAVA_HOME="$(dirname "$(dirname "$JAVA_BIN")")"

SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/android-sdk}"
export ANDROID_SDK_ROOT="$SDK_ROOT"
export ANDROID_HOME="$SDK_ROOT"
CMDLINE="$SDK_ROOT/cmdline-tools/latest"
SDKMANAGER="$CMDLINE/bin/sdkmanager"

mkdir -p "$SDK_ROOT"

if [[ ! -x "$SDKMANAGER" ]]; then
  echo "Installing Android command-line tools..."
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  zip="$tmp/commandline-tools.zip"
  curl -fL --retry 3 --retry-delay 2 \
    "https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip" \
    -o "$zip"
  echo "4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583  $zip" | sha256sum -c -
  unzip -q "$zip" -d "$tmp/unpacked"
  mkdir -p "$CMDLINE"
  cp -R "$tmp/unpacked/cmdline-tools/." "$CMDLINE/"
fi

export PATH="$JAVA_HOME/bin:$CMDLINE/bin:$SDK_ROOT/platform-tools:$PATH"

echo "Accepting Android SDK licenses..."
set +o pipefail
yes | "$SDKMANAGER" --licenses >/dev/null
license_status=${PIPESTATUS[1]}
set -o pipefail
if [[ "$license_status" -ne 0 ]]; then
  exit "$license_status"
fi

echo "Installing Petu Android SDK packages..."
compile_sdk="$(sed -n 's/^compileSdk = "\([0-9][0-9.]*\)"/\1/p' gradle/libs.versions.toml)"
[[ "$compile_sdk" =~ ^[0-9]+(\.[0-9]+)?$ ]]
"$SDKMANAGER" \
  "platform-tools" \
  "platforms;android-$compile_sdk" \
  "build-tools;36.0.0"

cat > local.properties <<EOF
sdk.dir=$SDK_ROOT
EOF

echo
echo "== OCI A1 environment =="
uname -a
echo "Architecture: $(uname -m)"
echo "CPU count: $(nproc)"
free -h || true
java -version
./gradlew --version

echo
echo "== Installed Android host binaries =="
for tool in \
  "$SDK_ROOT/build-tools/36.0.0/aapt2" \
  "$SDK_ROOT/build-tools/36.0.0/zipalign" \
  "$SDK_ROOT/platform-tools/adb"; do
  if [[ -e "$tool" ]]; then
    file "$tool" || true
  fi
done

echo
echo "== Petu OCI A1 smoke build =="
echo "Running the same full gate requested for the Oracle viability test."
set +e
./gradlew verify :app:assembleRelease --stacktrace --no-daemon --max-workers=2
status=$?
set -e

if [[ "$status" -ne 0 ]]; then
  echo
  echo "OCI A1 smoke build FAILED (exit $status)."
  echo "If the error is Exec format/AAPT2 startup, capture the first failing task and"
  echo "the Installed Android host binaries output above; Google\'s Linux Android"
  echo "build tools are commonly x86_64 even on an ARM64 host."
  exit "$status"
fi

echo
echo "OCI A1 smoke build PASSED."
find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' -print -exec sha256sum {} \;
