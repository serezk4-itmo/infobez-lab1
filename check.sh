#!/usr/bin/env bash
set -euo pipefail
tmp=$(mktemp -d)
export JWT_SECRET=$(openssl rand -hex 32)
export DEMO_PASSWORD=$(openssl rand -hex 16)
export PORT=18763
export DB_PATH="$tmp/notes.db"
build/install/notes/bin/notes &
pid=$!
trap 'kill "$pid" || true; rm -rf "$tmp"' EXIT
# Use a separate port for the temporary database.
base=http://127.0.0.1:$PORT
for i in {1..60}; do
  kill -0 "$pid"
  if [[ -f "$DB_PATH" ]] && curl -s -o /dev/null "$base/api/data"; then break; fi
  sleep 0.5
done

check() {
  local expected=$1 endpoint=$2
  shift 2
  local code
  code=$(curl -sS -o "$tmp/output" -w '%{http_code}' "$base/$endpoint" "$@")
  echo "$endpoint HTTP $code (expected $expected)"
  [[ "$code" == "$expected" ]]
}
check 401 api/data
check 401 api/data --json '{"text":"test"}'
check 401 auth/login --json '{"login":"demo","password":"wrong"}'
check 200 auth/login --json "{\"login\":\"demo\",\"password\":\"$DEMO_PASSWORD\"}"
token=$(jq -er .token "$tmp/output")
check 401 api/data -H "Authorization: Bearer ${token}invalid"
auth="Authorization: Bearer $token"
check 200 api/data -H "$auth"
jq -e '. == []' "$tmp/output"
check 400 api/data -H "$auth" --json '{"text":" "}'
check 201 api/data -H "$auth" --json '{"text":"<b>test</b>"}'
jq -e '.text == "&lt;b&gt;test&lt;/b&gt;"' "$tmp/output"
check 200 api/data -H "$auth"
jq -e '. == [{"text":"&lt;b&gt;test&lt;/b&gt;"}]' "$tmp/output"
