#!/usr/bin/env bash
# Builds dist/logicraft-server-<version>.zip and dist/logicraft-client-<version>.zip.
# Also syncs the README version badge and update.json to mod_version.
# Run ./gradlew jar first so build/libs holds the current mod jar. The dependency jars are taken from the Gradle cache.
set -euo pipefail

cd "$(dirname "$0")/.."
VERSION=$(grep '^mod_version=' gradle.properties | cut -d= -f2)
NEO=$(grep '^neo_version=' gradle.properties | cut -d= -f2)

# Keep the README version badge in step with mod_version.
sed -i.bak -E "s#badge/version-[^\"]*-blue\" alt=\"Version [^\"]*\"#badge/version-$VERSION-blue\" alt=\"Version $VERSION\"#" README.md && rm -f README.md.bak

# Keep update.json (read by NeoForge's update checker) pointing at the current version.
sed -i.bak -E "s#\"1.21.1-(latest|recommended)\": \"[^\"]*\"#\"1.21.1-\\1\": \"$VERSION\"#" update.json && rm -f update.json.bak

CACHE="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1"
DIST=dist
WORK=$DIST/work

pick() { # pick <cache subdirectory> <file name>
    local found
    found=$(find "$CACHE/$1" -name "$2" 2>/dev/null | head -n 1)
    [ -n "$found" ] || { echo "missing in Gradle cache: $1/$2" >&2; exit 1; }
    echo "$found"
}

CREATE_V=$(grep '^create_version=' gradle.properties | cut -d= -f2)
PONDER_V=$(grep '^ponder_version=' gradle.properties | cut -d= -f2)
FLYWHEEL_V=$(grep '^flywheel_version=' gradle.properties | cut -d= -f2)
JEI_V=$(grep '^jei_version=' gradle.properties | cut -d= -f2)
MEZZ_V=$(grep '^mezzconfig_version=' gradle.properties | cut -d= -f2)
MEKA_V=$(grep '^mekanism_version=' gradle.properties | cut -d= -f2)
MC=$(grep '^minecraft_version=' gradle.properties | cut -d= -f2)

COMMON=(
    "build/libs/logicraft-$VERSION.jar"
    "$(pick "com.simibubi.create/create-$MC/$CREATE_V" "create-$MC-$CREATE_V.jar")"
    "$(pick "net.createmod.ponder/Ponder-NeoForge-$MC/$PONDER_V" "Ponder-NeoForge-$MC-$PONDER_V.jar")"
    "$(pick "dev.engine-room.flywheel/flywheel-neoforge-$MC/$FLYWHEEL_V" "flywheel-neoforge-$MC-$FLYWHEEL_V.jar")"
    "$(pick "mekanism/Mekanism/$MEKA_V" "Mekanism-$MEKA_V.jar")"
    "$(pick "mekanism/Mekanism/$MEKA_V" "Mekanism-$MEKA_V-generators.jar")"
    "$(pick "mekanism/Mekanism/$MEKA_V" "Mekanism-$MEKA_V-additions.jar")"
    "$(pick "mekanism/Mekanism/$MEKA_V" "Mekanism-$MEKA_V-tools.jar")"
)
CLIENT_ONLY=(
    "$(pick "mezz.jei/jei-$MC-neoforge/$JEI_V" "jei-$MC-neoforge-$JEI_V.jar")"
    "$(pick "maven.modrinth/mezzconfig/$MEZZ_V" "mezzconfig-$MEZZ_V.jar")"
)

INSTALLER="$DIST/neoforge-$NEO-installer.jar"
mkdir -p "$DIST"
[ -f "$INSTALLER" ] || curl -fL -o "$INSTALLER" "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"

rm -rf "$WORK"
for side in server client; do
    root="$WORK/logicraft-$side-$VERSION"
    mkdir -p "$root/mods"
    cp "${COMMON[@]}" "$root/mods/"
    cp "$INSTALLER" "$root/"
    sed "s/@NEO@/$NEO/g; s/@VERSION@/$VERSION/g" "scripts/pack/README-$side.txt" > "$root/README.txt"
done
cp "${CLIENT_ONLY[@]}" "$WORK/logicraft-client-$VERSION/mods/"
cp scripts/pack/start.sh "$WORK/logicraft-server-$VERSION/start.sh"
sed -i.bak "s/@NEO@/$NEO/g" "$WORK/logicraft-server-$VERSION/start.sh" && rm "$WORK/logicraft-server-$VERSION/start.sh.bak"
chmod +x "$WORK/logicraft-server-$VERSION/start.sh"
printf -- '-Xms2G\n-Xmx6G\n' > "$WORK/logicraft-server-$VERSION/user_jvm_args.txt"
printf 'eula=false\n' > "$WORK/logicraft-server-$VERSION/eula.txt"

for side in server client; do
    rm -f "$DIST/logicraft-$side-$VERSION.zip"
    (cd "$WORK" && zip -qr "../logicraft-$side-$VERSION.zip" "logicraft-$side-$VERSION")
done
# CurseForge-format zip that the FTB App / CurseForge app can import directly (jars ship inside overrides/)
CF="$WORK/curseforge"
mkdir -p "$CF/overrides"
cp -R "$WORK/logicraft-client-$VERSION/mods" "$CF/overrides/mods"
cat > "$CF/manifest.json" <<EOF
{
  "minecraft": {"version": "$MC", "modLoaders": [{"id": "neoforge-$NEO", "primary": true}]},
  "manifestType": "minecraftModpack",
  "manifestVersion": 1,
  "name": "LogiCraft",
  "version": "$VERSION",
  "author": "okkara",
  "files": [],
  "overrides": "overrides"
}
EOF
rm -f "$DIST/logicraft-ftb-import-$VERSION.zip"
(cd "$CF" && zip -qr "../../logicraft-ftb-import-$VERSION.zip" manifest.json overrides)

rm -rf "$WORK"
ls -lh "$DIST"/*.zip
