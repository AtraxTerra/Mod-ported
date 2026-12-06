#!/usr/bin/env bash
# Check, after a server boot (tools/boot-test.sh), which compat materials Tinkers loaded.
#
# Tinkers logs at debug level "Loaded materials:" followed by one id per line, and "Skipped loading
# material <id> as it did not match the condition". A compat material loads when its common tag
# (c:ingots/<metal>) has an item, or when forceIntegrationMaterials is on: so with DoHy in run/mods
# and the option off, a loaded Paladium material proves DoHy's tag, and a skipped NTM one the gate.
#
# Usage: tools/compat-check.sh "<ids expected loaded>" "<ids expected skipped>" [title]
set -uo pipefail
LOADED_EXPECTED="${1:-}"
SKIPPED_EXPECTED="${2:-}"
TITLE="${3:-Compat materials}"
OUT="compat-check.out"
LOGS=()
for f in boot-test.log run/logs/debug.log run/logs/latest.log; do [ -f "$f" ] && LOGS+=("$f"); done

status=0
loaded=$(cat "${LOGS[@]}" 2>/dev/null \
  | awk '/Loaded materials:/{f=1; next} f && /^[[:space:]]+[a-z0-9_.-]+:[a-z0-9_\/.-]+[[:space:]]*$/{print $1; next} {f=0}' | sort -u)
{
    echo "## $TITLE"
    echo
    for id in $LOADED_EXPECTED; do
        if grep -qx "$id" <<< "$loaded"; then
            echo ":white_check_mark: \`$id\` loaded"
        else
            echo ":x: \`$id\` not loaded"
            cat "${LOGS[@]}" | grep -m3 "$id" | cut -c1-300
        fi
    done
    for id in $SKIPPED_EXPECTED; do
        if cat "${LOGS[@]}" | grep -q "Skipped loading material $id as"; then
            echo ":white_check_mark: \`$id\` skipped (its tag is empty)"
        else
            echo ":x: \`$id\` was not skipped"
        fi
    done
    echo
    ids=$(echo "$LOADED_EXPECTED $SKIPPED_EXPECTED" | tr ' ' '\n' | grep -v '^$' | sed 's/.*://' | paste -sd'|')
    if [ -n "$ids" ]; then
        problems=$(cat "${LOGS[@]}" | grep -E "ERROR|WARN" | grep -E "tconstruct:($ids)([^a-z_]|$)|molten_($ids)([^a-z_]|$)" | sort -u | cut -c1-300 | head -40)
        if [ -n "$problems" ]; then
            echo ":x: Errors or warnings naming these materials:"
            echo '```'; echo "$problems"; echo '```'
        else
            echo ":white_check_mark: No error or warning names them."
        fi
    fi
    echo "Materials loaded in all: $(grep -c . <<< "$loaded")"
} > "$OUT"
grep -q ":x:" "$OUT" && status=1
tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" < "$OUT"
exit "$status"
