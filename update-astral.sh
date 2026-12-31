#!/usr/bin/env bash
# Installs the newest AstralSMP build into this server. Run it from the start script, before java, while the server is off.
# If anything goes wrong it changes nothing and the server can still start with what it has.
cd "$(dirname "$(readlink -f "$0")")" || exit 0
raw=https://raw.githubusercontent.com/fafareal622/AstralSMP
tmp=$(mktemp -d) || exit 0
trap 'rm -rf "$tmp"' EXIT
stop() { echo "[AstralSMP] $1 Keeping the current version."; exit 0; }
get() { curl -fsSL --retry 2 --connect-timeout 10 --max-time 120 -o "$2" "$1"; }
value() { sed -n "s/^$1=//p" "$tmp/build.txt" | head -n 1; }

[ -f server.properties ] || stop "server.properties is not in this folder."
get "$raw/builds/build.txt" "$tmp/build.txt" || stop "Could not reach GitHub."
version=$(value version) commit=$(value commit) jar=$(value jar_sha256) pack=$(value pack_sha1)
[[ $version =~ ^[0-9.]+$ && $commit =~ ^[0-9a-f]{40}$ && $jar =~ ^[0-9a-f]{64}$ && $pack =~ ^[0-9a-f]{40}$ ]] || stop "The build information is damaged."

mkdir -p plugins astral-backups
if ! echo "$jar  plugins/AstralSMP.jar" | sha256sum -c --status 2>/dev/null; then
    get "$raw/$commit/AstralSMP.jar" "$tmp/new.jar" || stop "Could not download the plugin."
    echo "$jar  $tmp/new.jar" | sha256sum -c --status || stop "The downloaded plugin is damaged."
    cp "$tmp/new.jar" plugins/AstralSMP.jar.part || stop "Could not write to the plugins folder."
    for old in plugins/AstralSMP*.jar; do            # two versions at once would clash
        [ -e "$old" ] && mv "$old" "astral-backups/$(date +%Y%m%d-%H%M%S)-$(basename "$old")"
    done
    mv plugins/AstralSMP.jar.part plugins/AstralSMP.jar
    echo "[AstralSMP] Installed version $version."
else
    echo "[AstralSMP] Version $version is already installed."
fi

grep -vE '^[[:space:]]*(resource-pack|resource-pack-sha1|require-resource-pack)[[:space:]]*[=:]' server.properties > "$tmp/server.properties"
[ -s "$tmp/server.properties" ] && [ -n "$(tail -c 1 "$tmp/server.properties")" ] && echo >> "$tmp/server.properties"
cat >> "$tmp/server.properties" <<PROPERTIES
require-resource-pack=true
resource-pack=$raw/$commit/AstralPack.zip
resource-pack-sha1=$pack
PROPERTIES
[ -e astral-backups/server.properties.original ] || cp -p server.properties astral-backups/server.properties.original
cat "$tmp/server.properties" > server.properties
echo "[AstralSMP] Players must accept the resource pack to join."
