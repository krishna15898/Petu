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
if (("${#need_packages[@]}" > 0)); then
  sudo apt-get update
  sudo apt-get install -y "${need_packages[@]}"
fi

SDKMANAGER="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$SDKMANAGER" ]]; then
  echo "Installing Android command-line tools into persistent Codespaces storage..."
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT

  # Bootstrap package only. sdkmanager then installs the project-specific SDK pieces.
  curl -fsSL     "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"     -o "$tmp/cmdline-tools.zip"
  unzip -q "$tmp/cmdline-tools.zip" -d "$tmp/unpacked"

  mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools/latest"
  cp -R "$tmp/unpacked/cmdline-tools/." "$ANDROID_SDK_ROOT/cmdline-tools/latest/"
fi

COMPILE_SDK="$(awk -F'"' '/^compileSdk = / { print $2; exit }' gradle/libs.versions.toml)"
if [[ -z "$COMPILE_SDK" ]]; then
  echo "Could not resolve compileSdk from gradle/libs.versions.toml" >&2
  exit 1
fi

yes | "$SDKMANAGER" --licenses >/dev/null
"$SDKMANAGER"   "platform-tools"   "platforms;android-$COMPILE_SDK"   "build-tools;36.0.0"

# local.properties is gitignored. Preserve any owner-provided values while keeping
# sdk.dir synchronized with the persistent SDK location.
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

# Codespaces repository/user secrets with these names are injected as environment
# variables. Never print them; only copy them into the already-gitignored file.
set_local_property "FITBIT_CLIENT_ID" "${FITBIT_CLIENT_ID:-}"
set_local_property "GEMINI_API_KEY" "${GEMINI_API_KEY:-}"
set_local_property "OPENAI_API_KEY" "${OPENAI_API_KEY:-}"

chmod +x gradlew scripts/*.sh .devcontainer/*.sh

echo "Warming the persistent Gradle wrapper cache..."
./gradlew --version >/dev/null

echo
echo "Petu Codespaces Android environment is ready."
echo "Android SDK: $ANDROID_SDK_ROOT"
echo "Gradle cache: $GRADLE_USER_HOME"
echo "Run: bash scripts/codespaces-verify.sh"
echo "For a signed release, add the required Codespaces secrets first, then run:"
echo "  bash scripts/codespaces-release.sh v2.11.0"
