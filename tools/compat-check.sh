#!/usr/bin/env bash
# Boot the dedicated server and ask it, over RCON, which compat materials Tinkers loaded.
#
# A compat material loads when its common tag (c:ingots/<metal>) has an item, or when the debug option
# forceIntegrationMaterials is on. "/tconstruct materials stats tconstruct:head <id>" answers with the
# material's head stats when it is loaded, and an unknown-material error when it is not: so with DoHy
# in run/mods and the option off, a loaded Paladium material proves DoHy's tag, and an unknown NTM one
# proves the gate.
#
# Usage: tools/compat-check.sh "<ids expected loaded>" "<ids expected absent>" [title]
# GRADLE_EXTRA: extra Gradle arguments (the Mantle jar).
set -uo pipefail
LOADED_EXPECTED="${1:-}"
ABSENT_EXPECTED="${2:-}"
TITLE="${3:-Compat materials}"
OUT="compat-check.out"
LOG="compat-boot.log"
RUN_DIR="run"
PORT=25575

mkdir -p "$RUN_DIR"
printf 'eula=true\n' > "$RUN_DIR/eula.txt"
props="$RUN_DIR/server.properties"
touch "$props"
sed -i '/^enable-rcon=/d; /^rcon\.password=/d; /^rcon\.port=/d' "$props"
printf 'enable-rcon=true\nrcon.password=ci\nrcon.port=%s\n' "$PORT" >> "$props"
grep -q '^level-type=' "$props" || printf 'level-type=minecraft\\:flat\nonline-mode=false\n' >> "$props"

cat > rcon.py <<'RCON'
import socket, struct, sys
s = socket.create_connection(("127.0.0.1", int(sys.argv[1])), timeout=60)
def send(kind, body, rid):
    data = struct.pack("<ii", rid, kind) + body.encode() + b"\x00\x00"
    s.sendall(struct.pack("<i", len(data)) + data)
    size = struct.unpack("<i", s.recv(4))[0]
    got = b""
    while len(got) < size:
        got += s.recv(size - len(got))
    return got[8:-2].decode(errors="replace")
send(3, "ci", 1)
for number, command in enumerate(sys.argv[2:], 2):
    print(send(2, command, number).replace("\n", " | "))
RCON

./gradlew runServer ${GRADLE_EXTRA:-} --console=plain > "$LOG" 2>&1 &
GRADLE_PID=$!
up=0
for _ in $(seq 1 900); do
    if grep -q 'Done ([0-9.]*s)' "$LOG" 2>/dev/null; then up=1; break; fi
    kill -0 "$GRADLE_PID" 2>/dev/null || break
    sleep 1
done

status=0
{
    echo "## $TITLE"
    echo
    if [ "$up" -ne 1 ]; then
        echo ":x: The server never reached \`Done\`."
        grep -vE '^[[:space:]]+at ' "$LOG" | tail -40
    else
        sleep 5
        # a mod can bring tags only with a later reload: ask once right away and once after a minute
        declare -A startup
        for id in $LOADED_EXPECTED $ABSENT_EXPECTED; do
            startup[$id]=$(python3 -I rcon.py "$PORT" "tconstruct materials stats tconstruct:head $id" 2>&1 | head -c 400)
        done
        first=$(for id in $LOADED_EXPECTED $ABSENT_EXPECTED; do printf '%s=%s\n' "$id" "${startup[$id]:0:60}"; done)
        sleep 60
        echo "Material loads in the log (time, count):"
        echo '```'
        grep -E "Loaded [0-9]+ materials in|Reloading ResourceManager|Starting minecraft server|Done \(" "$LOG" | cut -c1-200 | head -20
        echo '```'
        echo "Right after Done:"
        echo '```'; echo "$first"; echo '```'
        # NTM NEXT: is each ingot in its common tag once the server runs, and does a /reload change the answer?
        if ls run/mods/hbm-*.jar > /dev/null 2>&1; then
            probe() {
                python3 -I rcon.py "$PORT" "forceload add 0 0" "setblock 0 -50 0 minecraft:barrel" > /dev/null 2>&1
                for pair in ingot_titanium:titanium ingot_desh:workers_alloy ingot_dura_steel:dura_steel \
                            ingot_starmetal:starmetal ingot_combine_steel:cmbsteel ingot_schrabidium:schrabidium \
                            ingot_lead:lead; do
                    item="hbm:${pair%%:*}"; tag="c:ingots/${pair#*:}"
                    answer=$(python3 -I rcon.py "$PORT" \
                      "item replace block 0 -50 0 container.0 with $item" \
                      "execute if items block 0 -50 0 container.0 #$tag" 2>&1 | tail -1 | cut -c1-120)
                    echo "$item in #$tag: $answer"
                done
            }
            echo "NTM NEXT ingots in their tags, in the running server (a barrel tested with execute if items):"
            echo '```'; probe; echo '```'
            python3 -I rcon.py "$PORT" "reload" > /dev/null 2>&1
            sleep 30
            echo "After /reload:"
            echo '```'
            probe
            for id in tconstruct:titanium tconstruct:dura_steel tconstruct:schrabidium; do
                printf '%s=%s\n' "$id" "$(python3 -I rcon.py "$PORT" "tconstruct materials stats tconstruct:head $id" 2>&1 | head -c 60)"
            done
            grep -E "Loaded [0-9]+ materials in" "$LOG" | cut -c1-120
            echo '```'
        fi
        echo "Verdict on the state right after start (what a server sees until its first /reload):"
        for id in $LOADED_EXPECTED $ABSENT_EXPECTED; do
            answer="${startup[$id]}"
            if grep -qiE "unknown|invalid|incorrect|error|<--\[HERE\]" <<< "$answer"; then present=0; else present=1; fi
            if grep -qw -- "$id" <<< "$LOADED_EXPECTED"; then
                [ "$present" -eq 1 ] && echo ":white_check_mark: \`$id\` loaded: ${answer:0:160}" \
                                     || echo ":x: \`$id\` not loaded: ${answer:0:200}"
            else
                [ "$present" -eq 0 ] && echo ":white_check_mark: \`$id\` absent, as expected" \
                                     || echo ":x: \`$id\` loaded although its tag should be empty: ${answer:0:160}"
            fi
        done
        echo
        problems=$(grep -E "ERROR|WARN" "$LOG" | grep -iE "tconstruct:($(echo $LOADED_EXPECTED $ABSENT_EXPECTED | tr ' ' '\n' | sed 's/.*://' | paste -sd'|'))([^a-z_]|$)" | sort -u | cut -c1-300 | head -30)
        if [ -n "$problems" ]; then
            echo ":x: Errors or warnings naming these materials:"
            echo '```'; echo "$problems"; echo '```'
        else
            echo ":white_check_mark: No error or warning names them."
        fi
        python3 -I rcon.py "$PORT" "stop" > /dev/null 2>&1 || true
    fi
} > "$OUT"
for _ in $(seq 1 60); do kill -0 "$GRADLE_PID" 2>/dev/null || break; sleep 1; done
kill -9 "$GRADLE_PID" 2>/dev/null || true
grep -q ":x:" "$OUT" && status=1
tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" < "$OUT"
exit "$status"
