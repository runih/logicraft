<p align="center"><img src="images/banner_redstone.png" alt="Redstone" width="720"></p>

[← Back to README](../README.md) · [Beginner Tools](beginner-tools.md) · [Pipes & Modules](logistics-pipes-and-modules.md) · [Autocrafting](autocrafting.md) · [Storage Vault](storage-vault.md) · [Remote Storage](remote-storage.md) · [Power](power-distribution.md) · **Redstone**

---

# Redstone Distribution

LogiCraft lets you send redstone signals **through your pipes**, with no wires or repeater chains. One end reads a signal, the other end emits it, and a **Signal Key** says which channel they share.

![Redstone items](images/redstone_items.png)

## The basic idea

![A redstone channel](images/redstone_channel.png)

1. An **Input Redstone Link** reads the strongest redstone signal around it.
2. A blank **Signal Key** put into the Input is **stamped** with the Input's channel.
3. Put that key into an **Output Redstone Link**. The Output now **follows** the Input and emits the same level (0–15).

Signals travel through **conductive pipes**. Connection pipes, Routing pipes and every pipe built on them **always** conduct, with no upgrade needed. A link just has to sit against the pipe network. Channels reach up to 1,024 pipes, and a red conduit line animates along the pipes the signal takes.

> **Tip:** an Output drops back to 0 when nothing refreshes it for about 1¼ seconds. If you break or switch the Input, its Outputs go quiet.

---

## Redstone Link

One block, two modes. Open it and flip the **Input / Output** switch.

![Redstone Link recipe](images/recipe_redstone_link.png)

| Mode | Behaviour |
| --- | --- |
| **Input** | Reads the strongest signal around it and sends it on its channel. It also hands the signal on to blocks beside it. The key slot takes a **blank** key (or its own) and stamps it. |
| **Output** | Holds a **stamped** key and emits the level of that channel as redstone, the way a lever or repeater would. |

- The screen shows the current **signal level**, the **channel**, how many **Outputs** an Input drives, and whether an Output is **receiving**.
- You **can't flip the switch while a key is inside**. Take the key out first, since its channel wouldn't fit the other mode.
- Picking an Input up and placing it again keeps its channel, so keys you already made keep working.

---

## Signal Keys

![Signal Key recipe](images/recipe_signal_key.png)

| Key | What it is |
| --- | --- |
| **Signal Key** | Blank until it goes into an Input Link, which stamps it. A stamped key shows *"Channel …"*. |
| **Paired Signal Key** | Comes in **pairs** on one fresh channel. Put one in an Output Link and the other in a [Logistics Tablet](remote-storage.md). |

Make a Paired Signal Key with **two blank Signal Keys with an Ender Pearl between them**, in a row or a column. You get 2 keys. The craft is special, since each craft needs its own new channel.

![Paired Signal Key recipe](images/recipe_paired_signal_key.png)

**Dye a key** in a crafting grid, like leather armour, to colour the laser it draws. Dyed keys keep their colour when paired.

---

## Redstone Pipe

A pipe that talks to redstone on **every side**. Each side is **Off**, **Input** or **Output**:

- **Input**: reads the redstone next to that side. That includes any block that powers it, and the comparator reading of containers. It sends the level on a channel of its own. A blank Signal Key in that side's slot is stamped with it.
- **Output**: holds a stamped key and powers the block on that side with that channel's level.

It is a conductive pipe itself, so channels travel on through it like any other signal. It is a good way to read a chest's fullness with a comparator reading and send it across the base.

![Redstone Pipe recipe](images/recipe_redstone_pipe.png)

---

## Redstone Module

For a [Modular Pipe](logistics-pipes-and-modules.md#modular-pipes-and-modules). It combines **up to four channels** into one. It runs on the pipe itself, and no attached block is needed.

![Redstone Module recipe](images/recipe_redstone_module.png)

The screen has two tabs.

**Simple** passes a signal on. Put a Signal Key in the slot, then choose which sides of the pipe to power (Down, Up, North, South, West, East). The blocks touching those sides get the same redstone level the module hears on the key (0–15), with no gate and no threshold. Like a Redstone Pipe output, but from a module. A silent key counts as 0.

**Advanced** is the logic:

| Setting | Meaning |
| --- | --- |
| **Inputs** (4) | A Signal Key for each channel to listen to. Each has a **threshold** (the level at which it counts as on) and a **NOT** flag. |
| **Gate** | **AND**, **OR** or **XOR** over the inputs. XOR means exactly one input is satisfied. |
| **NOT out** | Inverts the result. |
| **Output level** | The level sent while the result is true. |
| **Output key** | A blank key in the output slot is stamped with the module's own channel. Output Links holding it follow the result. |

With no input keys the result is always off, even with NOT out.

---

## Redstone Logic Card & Mask Card

The **Redstone Logic Card** is a module that works on signal **levels** instead of just on or off. It uses **Mask Cards**, which switch each of the 16 levels (0–15) on or off.

![Redstone Logic Card recipe](images/recipe_redstone_logic_card.png)
![Mask Card recipe](images/recipe_mask_card.png)

Right-click a Mask Card to choose its levels. The screen has **All off** and **Invert** buttons.

The Logic Card has two modes, each with **4 rows**:

| Mode | What it does |
| --- | --- |
| **Combine** | Each row pairs an input key with a Mask Card. A row is on while its key's level is one of the mask's levels. With no mask, any level above 0 counts. The rows are joined by AND / OR / XOR (optionally NOT) into **one output key**. |
| **Split** | One input channel (row 1's key) is sorted by each row's mask into **four separate output channels**. For example, levels 1–3 go to channel A, 4–7 to B and so on. |

---

## Autocrafter Redstone Upgrade

An Autocrafter with a **Redstone Upgrade** reports what it is doing as a redstone level.

![Redstone Upgrade recipe](images/recipe_redstone_upgrade.png)

| State | Meaning | Default level |
| --- | --- | --- |
| **Crafting** | The crafting animation is running. | 1 |
| **Missing** | The grid is locked but some ingredients are missing. | 2 |
| **Output full** | The output slot still holds an item. | 4 |
| **Ready** | The grid is complete and waiting to craft. | 8 |

The levels of all active states are **OR-ed together**, so with the defaults one signal tells you exactly which states are true. You can change each level in the screen.

Put a Signal Key in the upgrade's key slot to **send the level through pipes** on that key's channel.

---

## Remote signals

A [Logistics Tablet](remote-storage.md) holding a **Paired Signal Key** can send a signal on its channel from anywhere, even from another dimension. An Output Link holding the other key follows it. The Output's chunk is loaded for a short moment when the level changes. Put a **Chunk Rod** powered by redstone beside it to keep it loaded.

![Chunk Rod recipe](images/recipe_chunk_rod.png)

---

## Related

- [Pipes & Modules](logistics-pipes-and-modules.md)
- [Remote Storage](remote-storage.md)
- [Power Distribution](power-distribution.md)
