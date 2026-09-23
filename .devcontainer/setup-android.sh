#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

CACHE_ROOT="/workspaces/.petu-cache"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$CACHE_ROOT/gradle}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$CACHE_ROOT/android-sdk}"
export ANDROID_HOME="$ANDROID_SDK_ROOT"

mkdir -p "$GRADLE_USER_HOME" "$ANDROID_SDK_ROOT"

for required_cmd in curl unzip tar; do
  if ! command -v "$required_cmd" >/dev/null 2>&1; then
    echo "Required bootstrap command '$required_cmd' is unavailable in this Codespace recovery environment." >&2
    exit 1
  fi
done

JDK_ROOT="$CACHE_ROOT/jdk-17"

system_java_is_17=false
if command -v java >/dev/null 2>&1; then
  if java -version 2>&1 | head -n 1 | grep -q '"17\.'; then
    system_java_is_17=true
  fi
fi

if [[ -x "$JDK_ROOT/bin/java" ]]; then
  export JAVA_HOME="$JDK_ROOT"
elif [[ "$system_java_is_17" == "true" ]]; then
  JAVA_BIN="$(readlink -f "$(command -v java)")"
  export JAVA_HOME="$(dirname "$(dirname "$JAVA_BIN")")"
else
  echo "Installing a private Temurin JDK 17 into persistent Codespaces storage..."
  tmp_jdk="$(mktemp -d)"
  curl -fL --retry 3 --retry-delay 2 \
    "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse" \
    -o "$tmp_jdk/jdk.tar.gz"
  mkdir -p "$tmp_jdk/extracted"
  tar -xzf "$tmp_jdk/jdk.tar.gz" -C "$tmp_jdk/extracted"
  jdk_dir="$(find "$tmp_jdk/extracted" -mindepth 1 -maxdepth 1 -type d | head -n 1)"
  if [[ -z "$jdk_dir" || ! -x "$jdk_dir/bin/java" ]]; then
    echo "Downloaded JDK archive did not contain a usable Java 17 installation." >&2
    exit 1
  fi
  rm -rf "$JDK_ROOT"
  mv "$jdk_dir" "$JDK_ROOT"
  rm -rf "$tmp_jdk"
  export JAVA_HOME="$JDK_ROOT"
fi

export PATH="$JAVA_HOME/bin:$PATH"
if ! "$JAVA_HOME/bin/java" -version 2>&1 | head -n 1 | grep -q '"17\.'; then
  echo "Petu Codespaces requires JDK 17; resolved JAVA_HOME=$JAVA_HOME" >&2
  "$JAVA_HOME/bin/java" -version >&2 || true
  exit 1
fi

SDKMANAGER="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$SDKMANAGER" ]]; then
  echo "Installing Android command-line tools into persistent Codespaces storage..."
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT

  TOOLS_ZIP="$tmp/commandline-tools.zip"
  curl -fL --retry 3 --retry-delay 2     "https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip"     -o "$TOOLS_ZIP"

  echo "4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583  $TOOLS_ZIP" | sha256sum -c -

  unzip -q "$TOOLS_ZIP" -d "$tmp/unpacked"
  mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools/latest"
  cp -R "$tmp/unpacked/cmdline-tools/." "$ANDROID_SDK_ROOT/cmdline-tools/latest/"
fi

export PATH="$JAVA_HOME/bin:$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$ANDROID_SDK_ROOT/platform-tools:$PATH"

COMPILE_SDK="$(awk -F'"' '/^compileSdk = / { print $2; exit }' gradle/libs.versions.toml)"
if [[ -z "$COMPILE_SDK" ]]; then
  echo "Could not resolve compileSdk from gradle/libs.versions.toml" >&2
  exit 1
fi

echo "Accepting Android SDK licenses..."
# sdkmanager exits after consuming the required confirmations, which causes `yes`
# to receive SIGPIPE. With `set -o pipefail` that otherwise aborts this bootstrap
# even though sdkmanager itself succeeded.
set +o pipefail
yes | "$SDKMANAGER" --licenses >/dev/null
license_status=${PIPESTATUS[1]}
set -o pipefail
if [[ "$license_status" -ne 0 ]]; then
  echo "Android SDK license acceptance failed with status $license_status." >&2
  exit "$license_status"
fi

echo "Installing Android SDK platform/build tools..."
"$SDKMANAGER"   "platform-tools"   "platforms;android-$COMPILE_SDK"   "build-tools;36.0.0"

ENV_FILE="$CACHE_ROOT/env.sh"
cat > "$ENV_FILE" <<EOF
export GRADLE_USER_HOME="$GRADLE_USER_HOME"
export ANDROID_SDK_ROOT="$ANDROID_SDK_ROOT"
export ANDROID_HOME="$ANDROID_HOME"
export JAVA_HOME="$JAVA_HOME"
export PATH="$JAVA_HOME/bin:$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$ANDROID_SDK_ROOT/platform-tools:\$PATH"
EOF

BASHRC_MARKER='source /workspaces/.petu-cache/env.sh'
if ! grep -Fqx "$BASHRC_MARKER" "$HOME/.bashrc" 2>/dev/null; then
  printf '\n%s\n' "$BASHRC_MARKER" >> "$HOME/.bashrc"
fi

touch local.properties
tmp_props="$(mktemp)"
grep -v '^sdk\.dir=' local.properties > "$tmp_props" || true
printf 'sdk.dir=%s\n' "$ANDROID_SDK_ROOT" >> "$tmp_props"
mv "$tmp_props" local.properties

set_local_property() {
  local key="$1"
  local value="$2"
  [[ -n "$value" ]] || return 0
  local tmp
  tmp="$(mktemp)"
  grep -v "^$key=" local.properties > "$tmp" || true
  printf '%s=%s\n' "$key" "$value" >> "$tmp"
  mv "$tmp" local.properties
}

set_local_property "FITBIT_CLIENT_ID" "${FITBIT_CLIENT_ID:-}"
set_local_property "GEMINI_API_KEY" "${GEMINI_API_KEY:-}"
set_local_property "OPENAI_API_KEY" "${OPENAI_API_KEY:-}"

chmod +x gradlew scripts/*.sh .devcontainer/*.sh

echo "Warming the persistent Gradle wrapper cache..."
./gradlew --version

echo
echo "Petu Codespaces Android environment is ready."
echo "Java: $(java -version 2>&1 | head -n 1)"
echo "Android SDK: $ANDROID_SDK_ROOT"
echo "Gradle cache: $GRADLE_USER_HOME"
echo "Environment file: $ENV_FILE"
echo "Run: bash scripts/codespaces-verify.sh"
