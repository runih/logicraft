<p align="center">
  <img src="logo_concepts/logo_5_banner_v2.png" alt="LogiCraft" width="600">
</p>

<p align="center">
  <b>Logistics pipes, autocrafting &amp; storage networks for Minecraft.</b><br>
  A tiered, RF-powered pipe network with an inventory terminal.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-62B47A?logo=minecraft&logoColor=white" alt="Minecraft 1.21.1">
  <img src="https://img.shields.io/badge/NeoForge-21.1.267-E68C37" alt="NeoForge 21.1.267">
  <img src="https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white" alt="Java 21">
  <img src="https://img.shields.io/badge/version-0.6.0-blue" alt="Version 0.6.0">
  <img src="https://img.shields.io/badge/license-All%20Rights%20Reserved-lightgrey" alt="License">
</p>

---

## Why LogiCraft exists

> *Take the chores out of building, without taking the game out of Minecraft.*

For me, one mod changed how I played: **Logistics Pipes**. You placed a pipe, asked for 64 torches, and the network found the coal and sticks, crafted the torches and sent them down the pipes to your chest. A big base stopped being a wall of chests and started to look after itself.

Then I moved on to newer versions of Minecraft and their modpacks, and it was gone. There are good storage mods out there. None of them gave me that feeling of a real *logistics network*: pipes that each have a job, items you can watch travel, and a base you design instead of a box you dump things into.

So I built the mod I kept wishing for.

### What it is meant to feel like

- **Less hauling, more building.** Ask the network for what you need. It finds it, crafts it if it has to, and brings it to you.
- **Earned, not handed to you.** Every item moved costs RF. Pipes go from Iron to Gold, Diamond and Emerald, Storage Cards grow one tier at a time, and the best parts need real resources. The network should grow with your progress, not skip it.
- **Something you can watch.** Items travel visibly through the pipes and power flows along them, so you can see what your network is doing and why.
- **A good neighbour.** It runs alongside Create, JEI and Mekanism instead of trying to replace them.

### Built with AI, and that is why I need you

I designed LogiCraft and built it together with AI. It has grown into a real mod, with pipes, modules, autocrafting, storage, power and redstone. That much code deserves a careful look from people who know Java and Minecraft modding well.

If that is you, I would love your help:

- **Review the code.** Point out what is fragile, slow, unclear or simply wrong.
- **Improve it.** Pull requests with cleaner designs, bug fixes or better performance are very welcome.
- **Tell me about balance.** If something feels too strong, too cheap or too much of a grind, I want to know.

The heart of the mod is in `logistics/` (the network and routing) and `blockentity/pipe/PipeTransferLogic.java` (how items move). Open an issue, send a pull request or start a discussion. Honest feedback is the most useful kind. See [Contributing](#contributing).

---

## Overview

**LogiCraft** is a NeoForge mod for Minecraft 1.21.1 that lets you move, store and craft items with a network of pipes. Connect your chests, machines and crafters, then ask the network for what you need. It finds the items, routes them to you, and crafts anything that's missing.

## Features

- **Pipe network**: Connection and Routing pipes link inventories together. Routing tables, priorities and hop counts keep items flowing the right way. **Power Upgrades** in routers set how fast items travel and how many Connection pipes they can bridge, and faster costs more RF.
- **Tiered pipes**: Request, Supply, Request, Extractor and Crafting pipes come in **Iron, Gold, Diamond and Emerald** tiers. A better metal means a more capable pipe.
- **Modular pipes (Mk. I–IV)**: Slot in modules and configure them with a right-click. Modules include Request, Supply, Extractor, Basic, Polymorph, Supply Mod, Crafting, Power and Redstone.
- **Inventory terminal**: Request pipes give you a searchable view of the whole network, with Storage, Crafting and Requests tabs. You can sort by name, mod or amount, and request crafts on demand.
- **Autocrafting**: Crafting pipes drive an **Improved Crafting Grid**, furnaces, smokers, blast furnaces or the **Autocrafter**. Recipe Memory cards save patterns.
- **Storage**: The **Storage Vault** holds its items on upgradeable **Storage Cards (Mk. I–V)**. The **Remote Vault** with **Key Cards** and the **Logistics Tablet** give you access from anywhere, even from another dimension through a powered **Chunk Rod** dimension link.
- **Power**: The network runs on RF. Use a **LogiDynamo** or **Power Converter** to supply it, and **Power Upgrades** to raise throughput. A **Power Controller** shows energy, storage and in-flight requests.
- **Redstone over pipes**: **Redstone Links**, **Signal Keys**, the **Redstone Pipe**, and **Redstone / Logic / Mask cards** carry and combine signals (AND, OR, XOR, NOT) across the network. A Redstone module can also simply pass a signal on to chosen sides of its pipe.
- **Fabricators**: The **Pipe Fabricator** and **Module Fabricator** build pipes and modules from RF and ingredients.
- **Portable tools**: The **Mobile Chest**, **Mobile Crafting Grid** and **Logistics Tablet** put the network in your pocket.
- **Facades**: The **Facade Fabricator** slices any solid block into facades for your pipes, with Cover and Open modes, socket styles and trim. Torches, levers and buttons can be mounted on them.
- **Quality of life**: Pipe Plugs, Debug Goggles, a **Chunk Rod** chunk loader with border display and a window for its settings, and an in-game Welcome Booklet.

## Documentation

Guides with recipes and diagrams for each part of the mod:

| Guide | Covers |
| --- | --- |
| [Beginner Tools](docs/beginner-tools.md) | Mobile Chest and Mobile Crafting Grid |
| [Pipes & Modules](docs/logistics-pipes-and-modules.md) | Pipe types, tiers, Modular Pipes, modules and autocrafting |
| [Autocrafting](docs/autocrafting.md) | Improved Crafting Grid, Autocrafter, Crafting pipes and Recipe Memory |
| [Storage Vault](docs/storage-vault.md) | Storage Vault and Storage Cards |
| [Remote Storage](docs/remote-storage.md) | Remote Vault, Key Cards and the Logistics Tablet |
| [Fluids & Gases](docs/fluids.md) | Capsules, Fluid Extractor/Outlet/Provider/Supply modules and filters |
| [Power Distribution](docs/power-distribution.md) | Power Controller, Power Converter, Power modules, Energy Cells and upgrades |
| [Redstone Distribution](docs/redstone-distribution.md) | Redstone Links, Signal Keys, Redstone Pipe and logic modules |

The images in `docs/images/` are generated from the mod's textures and recipes by `scripts/generate_doc_images.py`.

## Compatibility

| Mod | Status |
| --- | --- |
| [Create](https://github.com/Creators-of-Create/Create) | Optional integration (LogiDynamo) |
| [JEI](https://github.com/mezz/JustEnoughItems) | Optional integration (recipe transfer, network recipes) |
| [Mekanism](https://github.com/mekanism/Mekanism) | Tested alongside it; not required |

## Requirements

- Minecraft **1.21.1**
- NeoForge **21.1.267** or newer in the 21.1 line
- Java **21**
- At least **4 GB of RAM** allocated when playing with Create and Mekanism

## Installation

### Modpack (client + server)

Pre-packaged zips are built into `dist/` by the packaging script (see [Packaging](#packaging)):

| File | Contents |
| --- | --- |
| `logicraft-client-<version>.zip` | LogiCraft, Create, Ponder, Flywheel, Mekanism, JEI, MezzConfig |
| `logicraft-ftb-import-<version>.zip` | Same as the client pack, importable into the FTB App |
| `logicraft-server-<version>.zip` | Dedicated server with `start.sh` and the server mods |

**Client:** Create a Minecraft 1.21.1 NeoForge instance in Prism, MultiMC, ATLauncher, the FTB App or the official launcher. Then copy the pack's `mods` folder into it. Full steps are in [`scripts/pack/README-client.txt`](scripts/pack/README-client.txt).

**Server:** Install Java 21, unzip the server pack and run `./start.sh`. The first run installs NeoForge and asks you to accept the EULA. Open TCP port `25565`. Full steps are in [`scripts/pack/README-server.txt`](scripts/pack/README-server.txt).

### Single jar

Drop `logicraft-<version>.jar` into the `mods` folder of a NeoForge 1.21.1 instance. Add Create and JEI as well if you want those integrations.

## Getting started

1. Place a **Connection Pipe** next to a chest.
2. Link more pipes and inventories to build the network.
3. Add a **Power Converter** or **LogiDynamo** to supply RF.
4. Use a **Request Pipe** or the **Logistics Tablet** to request items.
5. Browse the **LogiCraft** creative tab to see everything. The **Welcome Booklet** in-game covers the basics.

## Building from source

You need JDK 21. The Gradle wrapper downloads everything else.

```bash
git clone <this-repo-url>
cd Mod

./gradlew build          # compile, test and build build/libs/logicraft-<version>.jar
./gradlew runClient      # launch a dev client
./gradlew runServer      # launch a dev server (--nogui)
./gradlew runData        # run data generation into src/generated/resources
./gradlew test           # run the JUnit tests
```

The dev runtime also loads Create, JEI and Mekanism, so you can test the integrations. The mod is built with [ModDevGradle](https://github.com/neoforged/ModDevGradle) and Parchment mappings.

### Packaging

```bash
./gradlew jar
./scripts/package-modpack.sh
```

This writes the client, FTB-import and server zips to `dist/`. The dependency jars come from your Gradle cache, so run a build first.

## Project layout

```
src/main/java/net/okkara/logicraft/
├── block/ blockentity/   Pipes, vaults, crafters, fabricators, redstone, Chunk Rod
├── item/                 Modules, cards, upgrades, mobile tools
├── logistics/            Network graph, routing and item transit
├── menu/ client/         Containers, screens and renderers
├── network/              Packets
├── recipe/               Fabricator and custom recipes
├── integration/          Create and JEI support
├── config/               Common and client configs
└── registry/             Blocks, items, menus, data components
src/main/resources/       Blockstates, models, textures, lang
src/test/java/            JUnit tests
scripts/                  Modpack packaging
```

## Configuration

Config files are generated on first launch in the `config/` folder: `logicraft-common.toml` and `logicraft-client.toml`.

## Contributing

Issues and pull requests are welcome, and code review most of all (see [Looking for reviewers](#looking-for-reviewers)). The core logistics code is in `logistics/` and `blockentity/pipe/`, and `PipeTransferLogic` is a good place to start. For bugs, please include your LogiCraft, NeoForge and Minecraft versions, plus the crash report or `latest.log` if there is one.

## License

**All Rights Reserved.** © okkara. Contact the author before redistributing or including this mod in a modpack.
