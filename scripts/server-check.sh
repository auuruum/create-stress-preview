#!/usr/bin/env bash
# Checks forecasts on a dedicated NeoForge server: with the built jar installed, or without the mod.
# Usage: scripts/server-check.sh true|false
# Needs run/server/eula.txt with eula=true (https://aka.ms/MinecraftEULA). Set WRAP to run the client headless.
set -euo pipefail
cd "$(dirname "$0")/.."
has_mod=${1:?true or false}
server=run/server client=run/server-check

grep -qs '^eula=true' $server/eula.txt || { echo "Accept the Minecraft EULA in $server/eula.txt first"; exit 1; }
rm -rf $server/world $server/mods $client
mkdir -p $server/mods $client
if [ "$has_mod" = true ]; then
    ./gradlew :neoforge:jar --console=plain -q
    cp neoforge/build/libs/*.jar $server/mods/
fi
printf 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=25599\nlevel-type=flat\nspawn-monsters=false\nview-distance=6\n' > $server/server.properties
# Operator rights for the offline player "Dev"
python3 - > $server/ops.json <<'PY'
import hashlib, json, uuid
digest = bytearray(hashlib.md5(b"OfflinePlayer:Dev").digest())
digest[6] = digest[6] & 0x0F | 0x30
digest[8] = digest[8] & 0x3F | 0x80
print(json.dumps([{"uuid": str(uuid.UUID(bytes=bytes(digest))), "name": "Dev", "level": 4, "bypassesPlayerLimit": False}]))
PY
printf 'onboardAccessibility:false\nskipMultiplayerWarning:true\ntutorialStep:none\nguiScale:2\nrenderDistance:6\nmaxFps:60\n' > $client/options.txt

setsid ./gradlew :neoforge:runServer --console=plain > $server/console.log 2>&1 &
server_pid=$!
trap 'pkill -f "$PWD/neoforge/build/moddev/[s]erverRunVmArgs" || true; wait $server_pid || true' EXIT
timeout 90 bash -c "until grep -q 'Done (' $server/console.log; do kill -0 $server_pid || exit 1; sleep 1; done" \
    || { tail -30 $server/console.log; exit 1; }
${WRAP:-} ./gradlew :neoforge:runServerCheck -PserverHasMod="$has_mod" --console=plain > $client/console.log 2>&1 || true
cat $client/report.txt
grep -q 'failures: 0' $client/report.txt
