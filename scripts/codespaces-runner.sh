#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

CACHE_ROOT="/workspaces/.petu-cache"
RUNNER_ROOT="$CACHE_ROOT/actions-runner"
LOG_FILE="$CACHE_ROOT/actions-runner.log"
PID_FILE="$CACHE_ROOT/actions-runner.pid"

repo_from_remote() {
  local remote
  remote="$(git remote get-url origin)"
  remote="${remote%.git}"
  remote="${remote#https://github.com/}"
  remote="${remote#git@github.com:}"
  printf '%s\n' "$remote"
}

REPO="${GITHUB_REPOSITORY:-$(repo_from_remote)}"
RUNNER_NAME="${PETU_RUNNER_NAME:-petu-${CODESPACE_NAME:-codespace}}"

require_cmd() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "Missing required command: $1" >&2
    exit 1
  }
}

require_cmd gh
require_cmd curl
require_cmd tar

install_runner() {
  mkdir -p "$RUNNER_ROOT"

  if [[ ! -x "$RUNNER_ROOT/run.sh" ]]; then
    echo "Downloading latest GitHub Actions runner..."
    local release_json tag version asset url tmp
    release_json="$(gh api repos/actions/runner/releases/latest)"
    tag="$(printf '%s' "$release_json" | python3 -c 'import json,sys; print(json.load(sys.stdin)["tag_name"])')"
    version="${tag#v}"
    asset="actions-runner-linux-x64-${version}.tar.gz"
    url="$(printf '%s' "$release_json" | python3 -c 'import json,sys; d=json.load(sys.stdin); a=sys.argv[1]; print(next(x["browser_download_url"] for x in d["assets"] if x["name"]==a))' "$asset")"
    tmp="$(mktemp)"
    curl -fL --retry 3 --retry-delay 2 "$url" -o "$tmp"
    tar -xzf "$tmp" -C "$RUNNER_ROOT"
    rm -f "$tmp"
  fi

  if [[ ! -f "$RUNNER_ROOT/.runner" ]]; then
    echo "Registering repository-level runner for $REPO..."
    local token=""
    if token="$(gh api --method POST "repos/$REPO/actions/runners/registration-token" --jq .token 2>/dev/null)"; then
      :
    else
      echo
      echo "The Codespaces integration token cannot create runner registration tokens."
      echo "Open: https://github.com/$REPO/settings/actions/runners/new"
      echo "Choose Linux / x64, then copy only the short-lived token shown after --token."
      read -r -s -p "Paste runner registration token (input hidden): " token
      echo
    fi
    if [[ -z "$token" ]]; then
      echo "No runner registration token supplied." >&2
      exit 1
    fi
    (
      cd "$RUNNER_ROOT"
      ./config.sh         --url "https://github.com/$REPO"         --token "$token"         --name "$RUNNER_NAME"         --labels "petu-codespace"         --work "_work"         --unattended         --replace
    )
  fi
}

runner_pid() {
  if [[ -f "$PID_FILE" ]]; then
    cat "$PID_FILE"
  fi
}

is_running() {
  local pid
  pid="$(runner_pid || true)"
  [[ -n "$pid" ]] && kill -0 "$pid" >/dev/null 2>&1
}

start_runner() {
  install_runner

  if is_running; then
    echo "Petu Codespaces runner is already running (pid $(runner_pid))."
    return 0
  fi

  if [[ -f "$CACHE_ROOT/env.sh" ]]; then
    # shellcheck disable=SC1091
    source "$CACHE_ROOT/env.sh"
  fi

  echo "Starting runner $RUNNER_NAME for $REPO..."
  (
    cd "$RUNNER_ROOT"
    nohup ./run.sh >"$LOG_FILE" 2>&1 &
    echo $! >"$PID_FILE"
  )

  local pid
  pid="$(runner_pid)"
  for _ in {1..30}; do
    if ! kill -0 "$pid" >/dev/null 2>&1; then
      echo "Runner exited during startup. Last log lines:" >&2
      tail -n 40 "$LOG_FILE" >&2 || true
      exit 1
    fi
    if grep -q "Listening for Jobs" "$LOG_FILE" 2>/dev/null; then
      echo "Runner online and listening for jobs."
      echo "Label: petu-codespace"
      echo "Log: $LOG_FILE"
      return 0
    fi
    sleep 1
  done

  echo "Runner process is alive but did not report readiness within 30 seconds."
  tail -n 40 "$LOG_FILE" || true
}

stop_runner() {
  if ! is_running; then
    echo "Runner is not running."
    rm -f "$PID_FILE"
    return 0
  fi

  local pid
  pid="$(runner_pid)"
  kill "$pid" >/dev/null 2>&1 || true
  for _ in {1..15}; do
    kill -0 "$pid" >/dev/null 2>&1 || break
    sleep 1
  done
  kill -9 "$pid" >/dev/null 2>&1 || true
  rm -f "$PID_FILE"
  echo "Runner stopped."
}

status_runner() {
  echo "Repository: $REPO"
  if is_running; then
    echo "Local runner process: running (pid $(runner_pid))"
  else
    echo "Local runner process: stopped"
  fi

  if ! gh api "repos/$REPO/actions/runners"     --jq '.runners[] | select(.labels[].name == "petu-codespace") | {name,status,busy,labels:[.labels[].name]}' 2>/dev/null; then
    echo "GitHub runner-list API is unavailable to the Codespaces integration token."
    echo "Use repository Settings > Actions > Runners to confirm server-side status."
  fi
}

remove_runner() {
  stop_runner
  if [[ -f "$RUNNER_ROOT/.runner" ]]; then
    local token
    token="$(gh api --method POST "repos/$REPO/actions/runners/remove-token" --jq .token)"
    (
      cd "$RUNNER_ROOT"
      ./config.sh remove --token "$token"
    )
  fi
  rm -rf "$RUNNER_ROOT"
  echo "Runner registration removed."
}

case "${1:-start}" in
  install)
    install_runner
    ;;
  start)
    start_runner
    ;;
  stop)
    stop_runner
    ;;
  status)
    status_runner
    ;;
  remove)
    remove_runner
    ;;
  *)
    echo "Usage: $0 {install|start|stop|status|remove}" >&2
    exit 2
    ;;
esac
