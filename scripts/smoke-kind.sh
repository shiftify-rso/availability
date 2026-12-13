#!/usr/bin/env bash
# Saves a week for the dev user "test" (which has an employee_id in the dev realm) through the gateway, reads it
# back with If-Match/ETag, and finds availability.changed on Kafka. Leaves "test" with a different week each run.
set -euo pipefail

kc=(kubectl --context kind-shiftify)
api=http://localhost/api/availability/v1/availability

"${kc[@]}" -n shiftify-dev rollout status deployment/availability --timeout=120s
"${kc[@]}" -n platform wait kafkaconnector/availability-outbox --for=condition=Ready --timeout=120s

token_for() {
    local password
    password=$("${kc[@]}" -n platform get secret realm-shiftify-dev-users -o jsonpath="{.data.$1-password}" | base64 --decode)
    printf '%s' "$password" | curl -fsS --max-time 15 \
        --data grant_type=password --data client_id=dev-cli --data "username=$1" \
        --data-urlencode password@- 'http://localhost/auth/realms/shiftify-dev/protocol/openid-connect/token' |
        python3 -c 'import json, sys; print(json.load(sys.stdin)["access_token"])'
}
token=$(token_for test)
admin_token=$(token_for admin)

current=$(curl -fsS --max-time 15 "$api/me" -H "Authorization: Bearer $token")
read -r employee_id version < <(python3 -c 'import json, sys; d = json.load(sys.stdin); print(d["employee_id"], d["version"])' <<<"$current")

minute=$(( (version % 50) + 10 ))
week=$(printf '{"slots":[{"day":"monday","start":"08:%02d","end":"12:00","kind":"prefer"},{"day":"monday","start":"12:00","end":"16:00","kind":"prefer"},{"day":"sunday","start":"00:00","end":"24:00","kind":"unavailable"}]}' "$minute")
saved=$(curl -fsS --max-time 15 -X PUT "$api/me" -H "Authorization: Bearer $token" -H "If-Match: \"$version\"" \
    -H 'Content-Type: application/json' --data-binary "$week")
new_version=$(python3 -c '
import json, sys
d = json.load(sys.stdin)
assert [(s["day"], s["start"], s["end"], s["kind"]) for s in d["slots"]] == [
    ("monday", "08:%s" % sys.argv[1], "16:00", "prefer"), ("sunday", "00:00", "24:00", "unavailable")], d
print(d["version"])' "$(printf '%02d' "$minute")" <<<"$saved")
test "$new_version" = "$((version + 1))"
printf 'PASS the week was saved, merged and its version went from %s to %s\n' "$version" "$new_version"

status=$(curl -sS -o /dev/null -w '%{http_code}' --max-time 15 -X PUT "$api/me" -H "Authorization: Bearer $token" \
    -H "If-Match: \"$version\"" -H 'Content-Type: application/json' --data-binary '{"slots":[]}')
test "$status" = 412
curl -fsS --max-time 15 "$api/employees/$employee_id" -H "Authorization: Bearer $admin_token" |
    python3 -c 'import json, sys; assert json.load(sys.stdin)["version"] == int(sys.argv[1])' "$new_version"
printf 'PASS a stale If-Match is refused, and an admin reads the same week\n'

broker=$("${kc[@]}" -n platform get pod -l strimzi.io/cluster=kafka,strimzi.io/broker-role=true -o name | head -1)
read_records() {
    "${kc[@]}" -n platform exec "$broker" -c kafka -- bin/kafka-console-consumer.sh \
        --bootstrap-server localhost:9092 --topic availability.availability.v1 --from-beginning --timeout-ms 15000 \
        --property print.headers=true --property print.key=true 2>/dev/null || true
}
read_records | python3 -c '
import json
import sys

employee_id, version = sys.argv[1], int(sys.argv[2])
for line in sys.stdin:
    parts = line.split("\t", 2)
    if len(parts) != 3 or parts[1] != employee_id or "type:availability.changed" not in parts[0].split(","):
        continue
    event = json.loads(parts[2])
    if event["version"] == version:
        assert len(event["slots"]) == 2 and event["occurred_at"], event
        print("PASS availability.changed appeared with the expected Kafka key, type and full week")
        break
else:
    sys.exit("No availability.changed record with version %d on availability.availability.v1" % version)
' "$employee_id" "$new_version"
