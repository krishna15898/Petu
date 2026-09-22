#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

CACHE_ROOT="/workspaces/.petu-cache"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$CACHE_ROOT/gradle}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$CACHE_ROOT/android-sdk}"
export ANDROID_HOME="$ANDROID_SDK_ROOT"

mkdir -p "$GRADLE_USER_HOME" "$ANDROID_SDK_ROOT"

need_packages=()
command -v curl >/dev/null 2>&1 || need_packages+=(curl)
command -v unzip >/dev/null 2>&1 || need_packages+=(unzip)
command -v java >/dev/null 2>&1 || need_packages+=(openjdk-17-jdk-headless)

if (("${#need_packages[@]}" > 0)); then
  echo "Installing missing host packages: ${need_packages[*]}"
  sudo apt-get update
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y "${need_packages[@]}"
fi

if ! command -v java >/dev/null 2>&1; then
  echo "Java installation failed." >&2
  exit 1
fi

JAVA_BIN="$(readlink -f "$(command -v java)")"
export JAVA_HOME="$(dirname "$(dirname "$JAVA_BIN")")"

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
yes | "$SDKMANAGER" --licenses >/dev/null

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
