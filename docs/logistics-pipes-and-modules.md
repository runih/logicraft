<p align="center"><img src="images/banner_pipes.png" alt="Pipes & Modules" width="720"></p>

[← Back to README](../README.md) · [Beginner Tools](beginner-tools.md) · **Pipes & Modules** · [Autocrafting](autocrafting.md) · [Storage Vault](storage-vault.md) · [Remote Storage](remote-storage.md) · [Power](power-distribution.md) · [Redstone](redstone-distribution.md)

---

# Logistics Pipes & Modules

Pipes are the heart of LogiCraft. Pipes placed next to each other join into one **logistics network**. Any inventory touching a pipe becomes part of that network. A **Request** pipe says *"I want 64 cobblestone"*, and the network finds the cobblestone and delivers it.

![A simple pipe network](images/pipe_network.png)

> The pipe network needs RF to move items. See [Power Distribution](power-distribution.md) for how to supply it.

## Contents

- [Building a network](#building-a-network)
- [Pipe types](#pipe-types)
- [Tiers](#tiers)
- [Modular pipes and modules](#modular-pipes-and-modules)
- [Autocrafting](#autocrafting)
- [Helper items](#helper-items)
- [Crafting the pipes](#crafting-the-pipes)

---

## Building a network

1. Place a **Connection Pipe** (or any pipe) against a chest. The pipe attaches to the inventory and shows a small socket.
2. Run more pipes from it. Pipes link automatically to any pipe they touch.
3. Attach pipes to other inventories: more chests, machines, furnaces, [Storage Vaults](storage-vault.md).
4. Give the network [power](power-distribution.md).

Pipes link to the pipes around them automatically. A **Pipe Plug** stops a pipe linking on one side. Right-click the side with a plug, and sneak + empty hand removes it.

![Pipe Plug recipe](images/recipe_pipe_plug.png)

---

## Pipe types

![Pipe types](images/pipe_types.png)

| Pipe | Role |
| --- | --- |
| **Connection Pipe** | The base pipe. It just links things and always relays power. |
| **Routing Pipe** | Routes items through the network. It also has a slot for a [Power Upgrade](#transit-speed-rf-cost-and-reach), and it is the base for every pipe below. |
| **Supply Pipe** | **Pulls** items from the network to keep the attached inventory stocked. Its filter slots hold the item and the target amount. |
| **Provider Pipe** | **Offers** what its inventory holds to the rest of the network. It attaches to every inventory it touches, not just one. |
| **Request Pipe** | A **terminal**. Browse everything on the network, search it, and request items (or order crafts) into the attached inventory. |
| **Extractor Pipe** | **Pushes** items out of its inventory into the network, in batches. Nine filter slots work as a whitelist, or a blacklist with the toggle on. |
| **Basic Pipe** | A passive **home** for items. It takes the items named in its filter, or with *Default* on, anything nobody else claims. |
| **Terminus Pipe** | The **overflow** destination. Items go here when the Basic pipe that names them is full. With nothing attached it drops them into the world. |
| **Crafting Pipe** | Drives a crafter: an [Improved Crafting Grid](autocrafting.md), or a furnace, smoker or blast furnace. |
| **Redstone Pipe** | Reads and emits redstone on every side. See [Redstone Distribution](redstone-distribution.md). |

### Supply Pipe options

| Option | Meaning |
| --- | --- |
| **Partial** | ON: fetch whatever the network has toward the target. OFF: wait until the network holds the whole missing amount, then fetch it all at once. |
| **Per slot** | ON: the filter amount is kept in *every slot* of the attached inventory. For example, 16 cobblestone puts 16 in each chest cell, instead of 16 in total. |
| **Drop to world** | ON: with nothing attached, the pipe still pulls its items and drops them at the pipe. |

### Priority and routing tables

Open a pipe and use **Routes** to view its **routing table**: every other pipe it can reach, in how many hops, and its priority. Priority decides which of several valid destinations is preferred. A pipe's priority also adds to every pipe behind it.

### Transit speed, RF cost and reach

Items travel visibly through the pipes. **Connection pipes** just carry an item onward at the speed it already has. Every **Routing pipe**, every pipe built on it and every **Modular Pipe** is a **router**. An item takes on the speed of the **Power Upgrade** in the router it passes, or the base speed if the router has none. Put a stronger upgrade in the routers along a route to speed it up.

| Power Upgrade in the router | Item speed | RF per transfer | Connection pipes it can bridge |
| --- | --- | --- | --- |
| None or Iron | 1 block/s | ×1 | 8 |
| Gold | 3 blocks/s | ×2 | 16 |
| Diamond | 6 blocks/s | ×4 | 32 |
| Emerald | 12 blocks/s | ×8 | 64 |

- **Faster costs more RF.** The base cost per transfer (20 RF, `transferCostRF` in the config) is multiplied as shown, and it is paid by the pipe the item leaves.
- **Reach.** A router powers the Connection pipes after it for as far as its tier bridges (`maxConnectionPipeRun` in the config, ×1, ×2, ×4, ×8). See [How far power reaches](power-distribution.md#how-far-power-reaches).
- **The slowest router counts.** A router with a weaker upgrade in the middle of a route slows items back down, so plan which routers get the upgrades. A slow network with a fast router between two far-apart points is a good way to cover a long distance.
- Hover a Power Upgrade to see its speed, RF multiplier and reach.

---

## Tiers

Request, Supply, Request, Extractor and Crafting pipes come in four **tiers**. The tier sets how fast the pipe moves items.

![Pipe tiers](images/pipe_tiers.png)

| Tier | Throughput |
| --- | --- |
| Iron | 1 item/s |
| Gold | 16 items/s |
| Diamond | 32 items/s |
| Emerald | 64 items/s |

Each tier is shown by a coloured ring on the pipe, and the speed appears in the item's tooltip.

---

## Modular pipes and modules

A **Modular Pipe** is one pipe with several **module slots**. Each module does the job of one pipe type, and **every module in a pipe runs at the same time**. One block can be a Request, a Supply and a Crafting pipe at once.

![Modular pipes](images/modular_pipes.png)

Right-click a Modular Pipe to open it. Right-click a module to configure it. A Modular Pipe also has a **pipe Power Upgrade slot**, which sets how fast it passes items and how far it reaches, as described in [Transit speed, RF cost and reach](#transit-speed-rf-cost-and-reach). This is separate from the **Power module**, which supplies RF to the block the pipe touches.

### Modules

![Modules](images/modules.png)

| Module | Does the job of | Notes |
| --- | --- | --- |
| **Request** | Supply Pipe | Filter + target amounts. |
| **Supply** | Provider Pipe | Offers the attached inventory's items. |
| **Extractor** (Iron → Emerald) | Extractor Pipe | Tiered the same way as pipes. Upgrade by combining it with the next metal. |
| **Basic** | Basic Pipe | Sneak + right-click a Storage Vault to copy its item types into the filter. |
| **Polymorph** | none | No filter. It keeps restocking whatever item types already sit in the attached inventory. The *Extract last item* option controls whether the final item of a kind can be taken. |
| **Supply Mod** | none | Works on whole mods. Passive: accepts any item from the listed mods. Active: pulls every item from those mods into the inventory. |
| **Crafting** | Crafting Pipe | Lets the attached block fetch its own ingredients and craft on demand. |
| **Extension** | none | Adds extra ingredients to every craft of a linked Crafting module, such as the redstone for an alloy. See [Extension module](autocrafting.md#extension-module). |
| **Power** | none | Delivers RF to the machine it touches. See [Power](power-distribution.md). |
| **Redstone** | none | Combines up to four redstone channels. See [Redstone](redstone-distribution.md). |
| **Redstone Logic Card** | none | Combines or splits channels by level, with Mask Cards. |

---

## Autocrafting

Crafting pipes and modules let the network **craft what it is missing**, using an Improved Crafting Grid, an Autocrafter, a furnace or another machine. Recipe Memory chips save patterns.

![Crafting blocks](images/crafting_blocks.png)

The full guide is in **[Improved Crafting Grid & Autocrafting](autocrafting.md)**.

---

## Helper items

| Item | Use |
| --- | --- |
| **Logistics Tablet** | Right-click a pipe to order items from the network to it. |
| **Pipe Plug** | Stops a pipe linking on one side. |
| **Debug Goggles** | Show debug information about the pipes and machines you look at. |
| **Chunk Rod** | Outlines chunk borders. When powered by redstone it keeps its chunk loaded. Right-click it to open its window: display mode, info side and the dimension link. |

The Logistics Tablet is made in the Module Fabricator from an empty Mobile Crafting Grid, a Power Module and an Iron Request Pipe. A grid that still holds items in its buffers is not accepted, so empty it first. It costs 2000 RF, far more than anything else the fabricator makes, and it takes a while to build: the more RF a craft costs, the disproportionately longer it takes (at least 2 seconds), so the tablet takes about 10 minutes.

![Logistics Tablet recipe](images/recipe_logistics_tablet.png)

---

## Crafting the pipes

Pipes and modules are made in two machines, using RF from an attached network:

1. **Pipe Fabricator**: crafted by hand from a Crafting Table, 3 Iron Ingots and Redstone.
2. **Module Fabricator**: made *in* the Pipe Fabricator.

![Pipe Fabricator recipe](images/recipe_pipe_fabricator.png)
![Module Fabricator recipe](images/recipe_module_fabricator.png)

In a fabricator, select the item you want, add the ingredients and press **Create**. The fabricator draws its RF cost from the pipe network it is attached to.

### Pipe Fabricator recipes

| Result | Recipe |
| --- | --- |
| Connection Pipe ×8 | ![](images/recipe_connection_pipe.png) |
| Routing Pipe | ![](images/recipe_routing_pipe.png) |
| Basic Pipe | ![](images/recipe_basic_pipe.png) |
| Terminus Pipe | ![](images/recipe_terminus_pipe.png) |
| Iron Supply Pipe | ![](images/recipe_iron_supply_pipe.png) |
| Iron Provider Pipe | ![](images/recipe_iron_provider_pipe.png) |
| Iron Request Pipe | ![](images/recipe_iron_request_pipe.png) |
| Iron Extractor Pipe | ![](images/recipe_iron_extractor_pipe.png) |
| Iron Crafting Pipe | ![](images/recipe_iron_crafting_pipe.png) |
| Redstone Pipe | ![](images/recipe_redstone_pipe.png) |
| Modular Pipe Mk. I | ![](images/recipe_modular_pipe_mk1.png) |
| Modular Pipe Mk. II | ![](images/recipe_modular_pipe_mk2.png) |
| Modular Pipe Mk. III | ![](images/recipe_modular_pipe_mk3.png) |
| Modular Pipe Mk. IV | ![](images/recipe_modular_pipe_mk4.png) |

Gold, Diamond and Emerald **Extractor** pipes are made by upgrading the previous tier in the Pipe Fabricator, using 4 Gold Ingots, 2 Diamonds or 2 Emeralds.

### Module Fabricator recipes

| Result | Recipe |
| --- | --- |
| Supply Module | ![](images/recipe_supply_module.png) |
| Provider Module | ![](images/recipe_provider_module.png) |
| Iron Extractor Module | ![](images/recipe_iron_extractor_module.png) |
| Basic Module | ![](images/recipe_basic_module.png) |
| Polymorph Module | ![](images/recipe_polymorph_module.png) |
| Supply Mod Module | ![](images/recipe_supply_mod_module.png) |
| Crafting Module | ![](images/recipe_crafting_module.png) |
| Extension Module | ![](images/recipe_extension_module.png) |
| Power Module | ![](images/recipe_power_module.png) |
| Redstone Module | ![](images/recipe_redstone_module.png) |
| Redstone Logic Card | ![](images/recipe_redstone_logic_card.png) |

Gold, Diamond and Emerald **Extractor modules** upgrade the previous tier with 2 Gold Ingots, 1 Diamond or 1 Emerald.
