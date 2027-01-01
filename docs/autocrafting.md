<p align="center"><img src="images/banner_crafting.png" alt="Autocrafting" width="720"></p>

[← Back to README](../README.md) · [Beginner Tools](beginner-tools.md) · [Pipes & Modules](logistics-pipes-and-modules.md) · **Autocrafting** · [Storage Vault](storage-vault.md) · [Remote Storage](remote-storage.md) · [Power](power-distribution.md) · [Redstone](redstone-distribution.md)

---

# Improved Crafting Grid & Autocrafting

A [pipe network](logistics-pipes-and-modules.md) can do more than move items. It can **craft what it is missing**. You set up a crafter once, attach a Crafting pipe, and from then on anyone who asks the network for that item gets it made on demand.

![Crafting blocks](images/crafting_blocks.png)

| Part | Role |
| --- | --- |
| **Improved Crafting Grid** | A crafting table with a persistent grid, an 18-slot buffer and saved recipes. |
| **Autocrafter** | A compact crafter locked to one recipe. |
| **Pipe Fabricator** | **Builds the pipes** (and the Autocrafter and Module Fabricator). Every pipe is made here. |
| **Module Fabricator** | **Builds the modules** and power upgrades for Modular Pipes. |
| **Crafting Pipe / Crafting Module** | Drives a crafter: sets its recipe and fetches its ingredients. |
| **Recipe Memory** | A chip that stores recipes for the Improved Crafting Grid. |

> **Important:** LogiCraft's own pipes and modules **can't be made in a Crafting Table**. They are built in the [Pipe Fabricator and Module Fabricator](#pipe-fabricator-and-module-fabricator), which also take part in autocrafting. Set them up early.

## Contents

- [How autocrafting works](#how-autocrafting-works)
- [Pipe Fabricator and Module Fabricator](#pipe-fabricator-and-module-fabricator)
- [Improved Crafting Grid](#improved-crafting-grid)
- [Recipe Memory](#recipe-memory)
- [Autocrafter](#autocrafter)
- [Crafting Pipe and Crafting Module](#crafting-pipe-and-crafting-module)
- [Furnaces and other machines](#furnaces-and-other-machines)
- [Setting up your first autocrafted item](#setting-up-your-first-autocrafted-item)
- [Tips and troubleshooting](#tips-and-troubleshooting)

---

## How autocrafting works

![Crafting chain](images/crafting_chain.png)

1. Someone **wants** an item. It could be you in a [Request pipe](logistics-pipes-and-modules.md#pipe-types) terminal, a Supply pipe, or another crafter that needs it as an ingredient.
2. The network checks its stock. If it can't cover the want, it looks for a **Crafting pipe** whose crafter makes that item.
3. The Crafting pipe **orders the missing ingredients** from the network, delivers them to the crafter, and the crafter crafts.
4. The finished item becomes ordinary network stock, and the original request is fulfilled.

A Crafting pipe **never acts on its own**. It doesn't pull ingredients or start crafts until something actually wants what it makes and the stock can't cover it. It repeats as many times as needed, or until an ingredient runs out.

Crafts can be **chained**. If an ingredient is itself made by another crafter on the network, the network plans through both steps. The Request pipe's **Crafting** tab lists everything craftable and asks you to confirm a craft, showing how many item types it will use.

> Like everything on the network, crafting needs [power](power-distribution.md).

---

## Pipe Fabricator and Module Fabricator

The two **Fabricators** are the machines that build LogiCraft's own items. They are also crafters in their own right. A Crafting pipe can drive them like an Improved Crafting Grid, so the network can build pipes and modules **on demand**.

![Fabricator chain](images/fabricator_chain.png)

| | **Pipe Fabricator** | **Module Fabricator** |
| --- | --- | --- |
| **How you get it** | Crafted by hand (Crafting Table, 3 Iron Ingots, Redstone). | Built **in the Pipe Fabricator**. |
| **What it builds** | Every pipe: Connection, Routing, Request, Supply, Request, Extractor, Crafting, Basic, Terminus and Redstone. Also all four **Modular Pipes**, the **Autocrafter** and the **Module Fabricator** itself. | The **modules**: Request, Supply, Extractor (4 tiers), Basic, Polymorph, Supply Mod, Crafting, Power, Redstone. Also the **Redstone Logic Card** and the Gold, Diamond and Emerald **Power Upgrades**. |
| **Grid layout** | 3 slots in a row | 3 slots in a column |

![Pipe Fabricator recipe](images/recipe_pipe_fabricator.png)
![Module Fabricator recipe](images/recipe_module_fabricator.png)

Each Fabricator only knows its own recipes, so you can't build a module in the Pipe Fabricator or the other way round. The full recipe lists are in [Pipes & Modules](logistics-pipes-and-modules.md#crafting-the-pipes).

### Powering a Fabricator

A Fabricator **holds no RF itself**. It draws power through an **adjacent pipe**:

1. Place the Fabricator **against a pipe** that belongs to a network.
2. That network needs [power](power-distribution.md#1-powering-the-network), meaning a source or [Power Controller](power-distribution.md#power-controller) it can reach.

Each recipe has its own **RF cost**. Higher tiers cost more, from 20 RF for a Connection Pipe up to 180 RF for a Modular Pipe Mk. IV. The cost is taken from the network when the craft starts. If the Fabricator isn't touching a pipe, or the network can't afford the cost, it won't start. The **Make** button tells you why (see below).

### Building something by hand

1. Open the Fabricator and pick an item from its **build list**.
2. Put the ingredients in the 3 slots. **Ghost icons** show what each slot still needs.
3. Press **Make**. The ingredients and RF are spent at once and a **2-second build animation** plays. Then the item lands in the **output slot**.

A slot can hold a stack, so *"2 Iron Ingots"* fills **one** slot. That is how every recipe fits in three slots. A slot must hold **enough** of its ingredient, and **no other slot may hold anything extra**.

The **Make** button shows why it can't start:

| Message | Meaning |
| --- | --- |
| *Select an item to build first* | Pick a recipe in the build list. |
| *Add the ingredients the recipe needs* | A slot is missing an ingredient or has too few. |
| *Not enough RF buffered in the attached network* | The network can't afford the recipe's RF cost. |
| *Empty the output slot first* | The previous result is still in the output slot. |

### Other ways to start a craft

| Trigger | How |
| --- | --- |
| **Make button** | In the screen. |
| **Redstone pulse** | A rising edge (off to on), like a dispenser. Holding the signal high doesn't repeat. It crafts once if everything is in place. |
| **Crafting Pipe or Module** | The network builds it for you (below). |

### Autocrafting pipes and modules

Attach a **Crafting Pipe** (or Crafting Module) to a Fabricator and the network can order its recipes:

- The Fabricator offers **every recipe it knows**. A Request pipe lists each one as requestable and shows it on the **Crafting** tab.
- Ask for, say, *Iron Supply Pipe*, and the Crafting pipe fetches the ingredients (a Routing Pipe, a Hopper, Paper) into the Fabricator. The Fabricator crafts, and the pipe moves it out to the network.
- Only **one recipe runs at a time**. The Fabricator switches to a new recipe only when it is idle and its current recipe has no orders left. Ingredients left over from the old recipe are **sent back into the network** first.
- Crafts **chain**. A Modular Pipe needs a Routing Pipe, and a Routing Pipe needs a Connection Pipe, Paper and a Dispenser. The network plans through each step. A finished part that the next recipe needs goes straight into the grid.

> **Tip:** put a Pipe Fabricator and a Module Fabricator, each with a Crafting pipe, on the same network. You can then order pipes, modules and Power Upgrades from a Request pipe's **Crafting** tab instead of building them by hand. The raw ingredients and RF still have to be on the network.

---

## Improved Crafting Grid

A crafting table that keeps its contents. Place it, set a recipe, then attach a Crafting pipe so the network can use it.

![Improved Crafting Grid recipe](images/recipe_improved_crafting_grid.png)

### The screen

| Area | What it does |
| --- | --- |
| **3×3 grid** | The recipe. Each cell has two layers (see below). |
| **Result** | Shows what the pattern crafts. Shift-click to craft repeatedly. |
| **Buffer (18 slots)** | Holds the ingredients the grid uses. Crafting takes them from here. |
| **Recipe Memory slot** | Insert a [Recipe Memory](#recipe-memory) chip to save and load patterns. |
| **Network section** | Appears on the left when a **Request pipe** is attached. It lets you browse and take network items, and sort them by name, mod or amount. |
| **Insert slot** | Place an item here to send it back to the network. Only with a Request pipe attached. |

### Pattern vs real items

Every grid cell has **two layers**:

- A **real item**, placed the way you would in a Crafting Table. It is used up when crafting.
- A **phantom pattern item**: a ghost that only marks *which* item belongs there. It consumes nothing. The ingredient is taken from the **buffer** instead.

A real item wins over the ghost. To set a ghost, **middle-click** (or use a number key) with an item. The original isn't touched. To clear it, click the empty-handed cell. This is what lets a Crafting pipe keep the grid stocked from the buffer while the pattern stays put.

When a craft uses a real item from a cell, it uses the cell's items first, but **keeps the last one** while the buffer holds the same item. The buffer is used up before the cell empties.

### Choosing between alternative items

Some recipes accept several items in a cell, such as any planks or any glass pane. **Right-click** a ghost item (with an empty cursor) to open a **Use instead** picker. It lists every item that still makes the same recipe, with the current one highlighted in green. Click one to swap it in.

The **All matching cells** checkbox is on by default. While it is on, every ghost cell holding the same item changes too, so a chest changes all eight planks at once. Untick it to change only the cell you clicked. Cells holding real items are never changed. The Autocrafter has the same picker (left-click an empty pattern slot).

### Buttons

| Button | Meaning |
| --- | --- |
| **Inv / Buf** | Where shift-clicked crafts go: your **inventory** or the crafting **buffer**. Click to switch. If the chosen place is full, the other is used. |
| **Times** + **Request** | With a Request pipe attached: enter how many crafts you want and press **Request** to have the network fetch the ingredients into the buffer. A warning reads *"Not enough … in the buffer — press Request"* when something is short. |
| **Clear grid** | Empties the pattern. Real items in the grid go to the buffer. |
| **Save recipe** | Stores the current pattern in the Recipe Memory chip. |

If you use **JEI**, its recipe transfer (the **+** button) fills the pattern directly.

### Remote viewers

When someone opens the grid from afar with a Logistics Tablet and a Remote Key Card, a bar with a pulsing red dot appears above the window: **Connected: name1, name2**. Everyone using the grid sees it, in the grid itself and on the Tablet, so you can tell when someone is watching you craft. Your own name is never listed.

---

## Recipe Memory

A memory chip for the Improved Crafting Grid. It stores 3×3 patterns **on the chip itself**, so moving it to another grid moves your recipes too.

![Recipe Memory tiers](images/recipe_memory_cards.png)

| Chip | Recipes | Recipe |
| --- | --- | --- |
| **Mk. I** | 5 | ![](images/recipe_recipe_memory_mk1.png) |
| **Mk. II** | 9 | ![](images/recipe_recipe_memory_mk2.png) |
| **Mk. III** | 18 | ![](images/recipe_recipe_memory_mk3.png) |
| **Mk. IV** | 36 | ![](images/recipe_recipe_memory_mk4.png) |

Put the chip in the grid's **Recipe Memory slot**:

- **Save recipe** stores the current pattern. Duplicates and an empty grid are refused, and so is saving into a full chip.
- **Left-click** a saved recipe to load it into the grid.
- **Right-click** a saved recipe to delete it.

The saved recipes show as *"Recipes 3/9"* in the screen, and the chip's tooltip shows how many it holds.

---

## Autocrafter

A glass-walled, standalone crafter. It has a bare 3×3 grid with **no buffer and no output slot**. Ingredients arrive straight into the grid cells, and the finished item goes out to the network.

![Autocrafter recipe](images/recipe_autocrafter.png)

Make it in the **Pipe Fabricator** (see [Pipes & Modules](logistics-pipes-and-modules.md#crafting-the-pipes)).

### Setting a recipe

1. Open the Autocrafter and put the recipe in the grid. With JEI, use its **+** button.
2. Press **Lock**. It remembers the pattern and **freezes the grid**. Nothing crafts, accepts ingredients or allows manual changes while it is unlocked.
3. Attach a pipe on **any side**. The block has pipe ports on every face.

| Button | Meaning |
| --- | --- |
| **Lock / Unlock** | Locking snapshots the grid as the pattern. Unlocking lifts the freeze but **keeps** the pattern, so you can tweak one ingredient and lock it again. |
| **Reset** | Starts over. It wipes the grid and forgets the pattern. |
| **Rotate layout** | Turns the recipe drawn inside the block by a quarter turn so it reads the right way up from where you stand. It is purely visual. |
| **Out: …** | Cycles the output mode (below). |

The grid shows a ghost of the last item in each cell, and a pipe may only refill a cell with that item type.

### Output modes

Click the **Out** button to cycle between three modes:

| Mode | Behaviour |
| --- | --- |
| **Out: Network** | A Crafting pipe triggers crafts and the result goes into the pipe network. A finished item is real network supply the moment it is made, so any Request or Request pipe can pull it. It never falls into the world. |
| **Out: Collect** | **Right-click** crafts one item and gives it straight to you, skipping the screen. If ingredients are missing, it asks the network for them. **Shift-right-click** still opens the screen. A Crafting pipe can't trigger crafts in this mode. |
| **Out: Drop** | Crafts **by itself** whenever the grid is stocked and puts the result into an inventory below (for example a hopper), or drops it below the block. A Crafting pipe only feeds ingredients. |

If ingredients are missing in Collect mode you get *"Missing from the network: …"*, or *"Attach a Crafting pipe or module to request the missing ingredients"* when none is attached.

### Redstone

Slot a **Redstone Upgrade** to report what the Autocrafter is doing (*Crafting*, *Missing*, *Output full*, *Ready*) as a redstone level. See [Redstone Distribution](redstone-distribution.md#autocrafter-redstone-upgrade).

---

## Crafting Pipe and Crafting Module

The Crafting pipe (or a **Crafting Module** in a Modular Pipe) is what connects a crafter to the network.

![Iron Crafting Pipe recipe](images/recipe_iron_crafting_pipe.png)
![Crafting Module recipe](images/recipe_crafting_module.png)

Attach it **against** the crafter. Its screen has two modes:

| Mode | Drives | Setup |
| --- | --- | --- |
| **Crafting** | An attached **Improved Crafting Grid** (or another of our crafters) | Fill the 3×3 recipe in the pipe. It is handed to the grid. While every slot is empty, the grid keeps whatever pattern it already has. |
| **Furnace** | A Furnace, Smoker or Blast Furnace | Set the item to feed into its input slot. The product is exported to the network. |

The pipe is the network's **gateway** to the crafter. Other pipes can pull the crafter's finished items out, and the crafter's missing ingredients are requested through it. It **never accepts pushed items**. Ingredients only arrive because the pipe ordered them for a craft.

### Contents tab

The pipe's screen has a **Setup** tab and a **Contents** tab, which shows what the crafter is currently holding:

- Items are labelled *In the crafter*, *In the pipe's buffer*, *On its way here* or *Finished product*.
- **Send all to network** returns everything (ingredients, buffer, finished products and items in transit) to the network and **cancels the orders** for this crafter. Anything nothing will accept yet stays put.

Use it if a recipe changed or something is stuck.

---

## Extension module

Some machine recipes need more than one input from the network, such as an alloy of copper **and** redstone in a Mekanism Infusing Factory. The **Crafting module** handles the main ingredient. An **Extension module** (in another Modular Pipe touching the same machine) adds the extra ingredients.

1. Put the Crafting module in a Modular Pipe against the machine and set its recipe.
2. Put an **Extension module** in a second Modular Pipe against the same machine. Open it and set the items it needs **per craft** (for example 1 redstone).
3. Open the Crafting module's **Extensions** tab and click the Extension module to link them.
4. If the machine has per-side settings (Mekanism's side configuration), set the face the Extension pipe touches to **Extra**.

When the Crafting pipe and the Extension pipe are connected through other pipes, a faint **dotted line** runs along those pipes between the two, so you can see what is linked to what. The link only works for Extension pipes on the **same machine**; one moved to a pipe on another machine is not linked and shows no line.

The Crafting module stays in control. It counts what it has delivered and only sends a new batch when the Extension pipe's items have arrived too, so both ingredients enter the machine together. It sends up to **32 crafts** at a time and checks the machine's free input slots, so the machine is not overloaded.

---

## Furnaces and other machines

Crafting isn't only for crafting tables:

- A **furnace, smoker or blast furnace** works in *Furnace* mode. The furnace manages its own fuel. To keep it lit, put a **Request** module filtered to charcoal or coal on the same pipe. A Supply module can fill the fuel slot.
- Another **machine that turns one input into a product**, such as a smelting machine from another mod, can be driven the same way.
- The **Pipe Fabricator** and **Module Fabricator** can be driven by a Crafting pipe too. The network can then build **any recipe they know**, one at a time.

---

## Setting up your first autocrafted item

For example, *sticks* made from planks, with an Improved Crafting Grid:

1. Build a small [network](logistics-pipes-and-modules.md#building-a-network) with a chest of planks and [power](power-distribution.md).
2. Place an **Improved Crafting Grid** and put the stick recipe in the grid. Middle-click planks into the two cells of the recipe.
3. Attach a **Crafting Pipe** to the grid, in *Crafting* mode.
4. Attach a **Request Pipe** (with a chest) somewhere else on the network.
5. Open the Request pipe's **Crafting** tab, pick *Stick*, set an amount and confirm.

The network pulls planks to the grid, crafts the sticks and delivers them to your chest.

---

## Tips and troubleshooting

| Problem | Try this |
| --- | --- |
| Nothing is crafted | Check the network has [power](power-distribution.md). A Request pipe shows *Out of power*. |
| Crafting pipe seems idle | It only works when something wants the item. Ask for it through a Request pipe. |
| Grid ignores the recipe | In the pipe's *Crafting* mode, an all-empty pipe recipe keeps the grid's own pattern. Fill the pipe's pattern to override it. |
| Autocrafter does nothing | It must be **locked**. In *Collect* mode a pipe can't trigger it, and in *Drop* mode only feeds it. |
| A request is shown in red | A request in the Requests tab turns red when nothing it depends on (the item or anything it is crafted from) has been delivered for **5 minutes**. A slow craft that is still making progress stays normal. Click it to see what is missing as a tree. |
| An order is stuck | Open the crafter's **Contents** tab and press **Send all to network**. Or use **Reset Everything** on a [Power Controller](power-distribution.md#power-controller). |
| Wrong recipe loaded | Use **Clear grid**, or **Reset** on an Autocrafter. |
