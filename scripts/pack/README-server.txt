LogiCraft @VERSION@ - dedicated server (Minecraft 1.21.1, NeoForge @NEO@)

Contains: LogiCraft, Create, Ponder, Flywheel and Mekanism (with Generators, Additions and Tools).
Players need the matching client pack (logicraft-client-@VERSION@.zip).

SETUP
1. Install Java 21 on the server (Debian/Ubuntu: sudo apt install openjdk-21-jre-headless).
2. Upload this folder to the server and unzip it:    unzip logicraft-server-@VERSION@.zip
3. Start it:                                         cd logicraft-server-@VERSION@ && ./start.sh
   The first run installs NeoForge and asks you to accept the Minecraft EULA (or edit eula.txt: eula=true).
4. Open port 25565 (TCP) in the firewall so players can connect.

RUNNING IT IN THE BACKGROUND
    tmux new -s minecraft ./start.sh        (detach with Ctrl+B then D, reattach with: tmux attach -t minecraft)

MEMORY
Edit user_jvm_args.txt (default -Xms2G -Xmx6G).

UPDATING LOGICRAFT
Stop the server, replace mods/logicraft-*.jar with the new jar and start again. The world is in the world/ folder.

NOTES
- JEI is only in the client pack; the server does not need it.
