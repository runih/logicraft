<p align="center"><img src="images/banner_power.png" alt="Power" width="720"></p>

[← Back to README](../README.md) · [Beginner Tools](beginner-tools.md) · [Pipes & Modules](logistics-pipes-and-modules.md) · [Autocrafting](autocrafting.md) · [Storage Vault](storage-vault.md) · [Remote Storage](remote-storage.md) · **Power** · [Redstone](redstone-distribution.md)

---

# Power Distribution

LogiCraft uses **RF** (Forge Energy) in two separate ways. Both are worth understanding, because they use different blocks:

| | Powering the **network** | Powering **machines** |
| --- | --- | --- |
| **Purpose** | Lets pipes move items, run requests and craft | Delivers RF over pipes to any RF-using block |
| **Key block** | **Power Controller** | **Power Converter** |
| **Pipe side** | Any pipe next to an RF source | **Power module** in a Modular Pipe |

---

## 1. Powering the network

Every item transfer costs RF. By default, **20 RF** is drawn from the network for each pull, push or request. Without power, pipes sit idle and a Request pipe shows **"Out of power"**.

![Powering a network](images/power_network.png)

### Sources

Any block that exposes RF works: a Mekanism generator, a battery, or the **LogiDynamo**.

**LogiDynamo** (needs the Create mod) turns rotation into RF:

- It generates **2 RF per RPM** by default (`rfPerRpm` in the config).
- It has an 8,000 RF buffer.
- A Create goggles overlay shows its generation and buffer.
- Craft it with a Create **Shaft** in the centre, surrounded by iron ingots, copper ingots and redstone dust (`I C I` / `R S R` / `I C I`). The recipe only exists when Create is loaded.

### Power Controller

The **Power Controller** is the recommended power hub for a network.

![Power Controller recipe](images/recipe_power_controller.png)

- It **actively pulls** RF from every block touching any of its 6 faces, so you don't need to push power into it.
- It buffers **8,000 RF** and transfers up to **500 RF/t**.
- Two bars on the block show **energy** and **free item storage** across the network.
- Its screen shows energy and used storage, and lists **in-transit** and **pending requests**. You can cancel one request or use **Reset Everything**.

### How far power reaches

Power doesn't pass through pipes forever:

- Any pipe touching an RF source counts as powered.
- Power spreads through up to **8 plain Connection pipes** in a row (`maxConnectionPipeRun` in the config).
- Any **non-Connection pipe** (Routing, Request, Modular and so on) that is itself in range **resets the count**, like a redstone repeater. A chain of Routing pipes can extend power as far as you like.
- A router with a **Power Upgrade** resets the count to a higher value: **8 / 16 / 32 / 64** Connection pipes for an Iron / Gold / Diamond / Emerald upgrade. See [Transit speed, RF cost and reach](logistics-pipes-and-modules.md#transit-speed-rf-cost-and-reach).

If a far-away pipe is dark, add a Routing pipe along the run, or put another source nearer.

---

## 2. Powering machines: Power Converter

A **Power Converter** takes RF from adjacent sources and sends it **through your pipes** to machines. Machines can be anywhere on the pipe run, with no cables needed.

![Power distribution](images/power_distribution.png)

![Power Converter recipe](images/recipe_power_converter.png)

### How it works

1. Put RF sources against the **Power Converter**.
2. Make a **Power module** in the Module Fabricator and put it into the converter's slot. This **pairs** it with that converter. It is then stamped with the converter's link, and the tooltip reads *"Linked to converter …"*.
3. Place the paired module in a **Modular Pipe**.
4. Put that Modular Pipe **against a machine** that accepts RF. The pipe delivers power into it.
5. Connect the converter to the Modular Pipe with **conductive pipes**.

![Power Module recipe](images/recipe_power_module.png)

A converter can feed **many** machines. It splits power between everything that is drawing, and it retries so RF isn't stranded if one machine is full. Lines of power animate along the pipes and only run to machines that are actually taking RF.

### Charging a Logistics Tablet

The Power Converter has a **charging slot** below the module slot. Put a **Logistics Tablet** there and it charges from the converter's buffer, at the converter's rate. Any other charger that speaks RF works as well. The tablet holds 100,000 RF.

Browsing is free: the tablet only spends power on items it moves, 10 RF per item, whether you order them from the network or put them back, so a full charge moves about ten thousand items. A tablet with no charge is offline: its window shows *No signal* and reaches no network, and a network or crafting grid window closes when the charge runs out. You can still open it to take out or swap key cards. Charge it in a Power Converter. A bar under the item and in the card dock shows the charge.

### Which pipes conduct power

| Pipe | Conducts power? |
| --- | --- |
| Connection Pipe | **Always** |
| Modular Pipe | **Always** |
| Routing Pipe and the pipes built on it (Request, Supply, Request, Extractor, Crafting, …) | Only with a **Power Upgrade** in the Routing slot |

A Routing pipe with a Power Upgrade passes on up to **2,000 / 4,000 / 8,000 / 16,000 RF/t** (Iron / Gold / Diamond / Emerald).

### Converter stats

| Stat | Value |
| --- | --- |
| Base rate | **500 RF/t** in and out |
| Base buffer | **100,000 RF** |
| Upgrade slots | **4** |
| Buffer per upgrade | **+50 RF of buffer for each +1 RF/t** of rate |
| Range | Up to 1,024 pipes are searched for paired modules |

The converter's slot also takes a **dye**, which is used up to colour the converter. The power lines in your pipes take that colour. Without a dye, a converter is **cyan**.

---

## Energy Cells: RF as an item

An **Energy Charger** turns RF into an **Energy Cell**, an item that travels through the network like any other, can sit in a chest or a Remote Vault, and is used up by an **Energy Discharger**. It works like [Fluid Capsules](fluids.md): carry power to another base by parking cells in a Remote Vault.

![Energy Charger recipe](images/recipe_energy_charger_module.png)
![Energy Discharger recipe](images/recipe_energy_discharger_module.png)
![Energy Supply recipe](images/recipe_energy_supply_module.png)

| Module | What it does |
| --- | --- |
| **Energy Charger** | Drains RF from the block it touches (a battery, a generator, a Mekanism cube) into a new cell and sends it to an Energy Discharger with room. |
| **Energy Discharger** | Pours arriving cells into the RF block it touches. The cell is used up. |
| **Energy Supply** | Put it on a chest, a Remote Vault or any inventory and Chargers fill it with cells until it is full. It takes nothing but charged cells. |

All three go in a Modular Pipe and are made in the Module Fabricator. The Charger and Discharger pick the side that has RF on their own.

The Charger and the Supply have a settings screen (the cog in the pipe) with a limit:

- **Charger:** only charges while the source stays at or above the chosen percent of its capacity, so it never drains a battery below that. 0 means no limit.
- **Supply:** stops taking cells once the chest holds the chosen amount of RF (in steps of 1,000 RF, up to 32,000,000). It can end up one cell over the amount. 0 fills the chest.

- **Cell size** depends on the Modular Pipe: a Charger in a Mk. I, II, III or IV pipe fills cells with 4,000 / 16,000 / 64,000 / 256,000 RF before the loss.
- **Loss:** 5% of the RF is lost sealing it into the cell.
- **Throughput:** like the fluid modules, a Mk. I, II, III or IV pipe makes 1, 2, 4 or 8 cells per cycle.
- **Cost:** moving a cell costs RF like any other item.
- **Routing:** cells only go to Energy Dischargers and Energy Supplies, and a Discharger only gets one when the machine behind it can take the whole charge. A Charger picks the nearest by pipe priority, so give the Supply a lower priority if cells should reach Dischargers first. A Charger only makes a cell when its source holds a full cell's worth.
- **Breaking a pipe** that holds a cell drops the cell with its RF, and right-clicking a pipe with a cell puts it back into the network.

---

## Power Upgrades

Power Upgrades raise the rate of a **Power Converter** (4 slots) and of a **Power module** (4 slots). The same upgrades go in a **Routing pipe** or **Modular Pipe** to let it carry RF, and they also set that pipe's [transit speed, RF cost and reach](logistics-pipes-and-modules.md#transit-speed-rf-cost-and-reach).

![Power upgrades](images/power_upgrades.png)

| Upgrade | + RF/t in a Converter or Power module | RF/t through a Routing pipe |
| --- | --- | --- |
| Iron | +750 | 2,000 |
| Gold | +1,500 | 4,000 |
| Diamond | +2,500 | 8,000 |
| Emerald | +3,875 | 16,000 |

The base is **500 RF/t**, so four Emerald upgrades reach **16,000 RF/t** (500 + 4 × 3,875).

### Recipes

![Iron Power Upgrade recipe](images/recipe_power_upgrade.png)
![Gold Power Upgrade recipe](images/recipe_gold_power_upgrade.png)

Iron is crafted by hand. The next tiers are made in the **Module Fabricator** by upgrading the previous one: Gold with 2 Gold Ingots, Diamond with 1 Diamond, Emerald with 1 Emerald.

---

## Config

In `config/logicraft-common.toml`:

| Option | Default | Meaning |
| --- | --- | --- |
| `transferCostRF` | 20 | RF drawn per item transfer |
| `maxConnectionPipeRun` | 8 | Plain Connection pipes power can cross before a relay |
| `rfPerRpm` | 2.0 | RF per RPM for the LogiDynamo |

---

## Related

- [Pipes & Modules](logistics-pipes-and-modules.md): the Power module and Modular Pipes.
- [Storage Vault](storage-vault.md)
