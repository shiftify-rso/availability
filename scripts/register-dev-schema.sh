#!/usr/bin/env bash
set -euo pipefail

schema=contracts/events/availability.changed.v1.schema.json
registry=http://apicurio-app-service.platform.svc:8080/apis/registry/v3
path="$registry/groups/default/artifacts"
artifact=availability.availability.changed.v1

registry_curl() {
    kubectl --context kind-shiftify -n platform exec pod/connect-connect-0 -- \
        curl -sS --max-time 30 "$@"
}

artifact_body=$(python3 - "$schema" "$artifact" <<'PY'
import json
import sys
from pathlib import Path

print(json.dumps({
    "artifactId": sys.argv[2],
    "artifactType": "JSON",
    "firstVersion": {
        "version": "1",
        "content": {
            "contentType": "application/json",
            "content": Path(sys.argv[1]).read_text(encoding="utf-8"),
        },
    },
}))
PY
)
registry_curl --fail-with-body --retry 5 --retry-connrefused -H 'Content-Type: application/json' \
    --data-binary "$artifact_body" "$path?ifExists=FIND_OR_CREATE_VERSION&canonical=true"

rule="$path/$artifact/rules"
status=$(registry_curl -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' \
    --data-binary '{"ruleType":"COMPATIBILITY","config":"BACKWARD"}' "$rule")
if [[ $status != 204 && $status != 409 ]]; then
    printf 'Failed to set the Apicurio compatibility rule (HTTP %s).\n' "$status" >&2
    exit 1
fi

registry_curl --fail-with-body "$rule/COMPATIBILITY" | python3 -c \
    'import json, sys; sys.exit(0 if json.load(sys.stdin)["config"] == "BACKWARD" else "Expected BACKWARD compatibility")'
