#!/usr/bin/env bash
set -euo pipefail

jar="${1:-target/release-signal.jar}"
expected_commit="${2:-}"
if [[ ! -s "$jar" ]]; then
  printf 'Build the JAR before running the smoke test: %s\n' "$jar" >&2
  exit 1
fi

temp_dir="$(mktemp -d)"
server_pid=''
address=''

stop_server() {
  if [[ -n "$server_pid" ]]; then
    kill "$server_pid" 2>/dev/null || true
    wait "$server_pid" 2>/dev/null || true
    server_pid=''
  fi
}

cleanup() {
  stop_server
  rm -rf -- "$temp_dir"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

start_server() {
  APP_BIND=127.0.0.1 PORT=0 APP_FORCE_UNHEALTHY="$1" \
    java -jar "$jar" >"$temp_dir/server.log" 2>&1 &
  server_pid=$!

  local port=''
  for attempt in {1..60}; do
    port="$(sed -n 's/^Release Signal listening on 127\.0\.0\.1:\([0-9][0-9]*\)$/\1/p' "$temp_dir/server.log")"
    if [[ -n "$port" ]]; then
      address="http://127.0.0.1:$port"
      return
    fi
    if ! kill -0 "$server_pid" 2>/dev/null; then
      break
    fi
    sleep .1
  done

  cat "$temp_dir/server.log" >&2
  printf 'Release Signal did not start in time.\n' >&2
  exit 1
}

assert_response() {
  local path="$1" expected_code="$2" fragment="$3" method="${4:-GET}" code
  code="$(curl --silent --show-error --max-time 5 --request "$method" \
    --output "$temp_dir/body" --write-out '%{http_code}' "$address$path")"

  if [[ "$code" != "$expected_code" ]] || ! grep -Fq -- "$fragment" "$temp_dir/body"; then
    printf '%s %s expected HTTP %s and %s, got HTTP %s\n' "$method" "$path" "$expected_code" "$fragment" "$code" >&2
    cat "$temp_dir/body" >&2
    exit 1
  fi
  printf 'PASS %s %s returned HTTP %s\n' "$method" "$path" "$code"
}

start_server false
assert_response / 200 'Release Signal'
assert_response /app.css 200 '.status-panel'
assert_response /app.js 200 'refreshChecks'
assert_response /health 200 '"status":"UP"'
assert_response /version 200 '"application":"Release Signal"'
if [[ -n "$expected_commit" ]]; then
  assert_response /version 200 "\"commit\":\"$expected_commit\""
fi
assert_response /missing 404 '"error":"not_found"'
assert_response /health 405 '"error":"method_not_allowed"' POST

stop_server
start_server true
assert_response /health 503 '"reason":"forced_for_lab"'
assert_response /version 200 '"application":"Release Signal"'

printf 'Smoke tests passed.\n'
