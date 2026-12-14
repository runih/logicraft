#!/usr/bin/env bash
# LogiCraft server launcher: installs NeoForge on first run, then starts the server.
set -euo pipefail
cd "$(dirname "$0")"

NEO="@NEO@"

if ! command -v java >/dev/null 2>&1; then
    echo "Java 21 is required but was not found. On Debian/Ubuntu: sudo apt install openjdk-21-jre-headless" >&2
    exit 1
fi
JAVA_MAJOR=$(java -version 2>&1 | head -n 1 | sed -E 's/.*"([0-9]+).*/\1/')
if [ "$JAVA_MAJOR" -lt 21 ]; then
    echo "Java 21 or newer is required (found $JAVA_MAJOR)." >&2
    exit 1
fi

if ! grep -qi '^eula=true' eula.txt 2>/dev/null; then
    echo "You must accept the Minecraft EULA (https://aka.ms/MinecraftEULA) to run a server."
    if [ -t 0 ]; then
        read -r -p "Do you accept it? [y/N] " answer
        case "$answer" in
            [yY]*) echo "eula=true" > eula.txt ;;
            *) echo "EULA not accepted."; exit 1 ;;
        esac
    else
        echo "Set eula=true in eula.txt, then run ./start.sh again." >&2
        exit 1
    fi
fi

if [ ! -d "libraries/net/neoforged/neoforge/$NEO" ]; then
    echo "Installing NeoForge $NEO (first run only)..."
    java -jar "neoforge-$NEO-installer.jar" --installServer
fi

exec ./run.sh nogui
