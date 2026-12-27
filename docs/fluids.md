[← Back to README](../README.md) · [Pipes & Modules](logistics-pipes-and-modules.md) · [Remote Storage](remote-storage.md) · **Fluids & Gases**

---

# Fluids & Gases

Pipes never carry liquid directly. A Fluid Extractor seals 1000 mB of a fluid (or a Mekanism gas, if Mekanism is installed) into a **Fluid Capsule** or **Chemical Capsule**. The capsule then travels through the network like any item, and a Fluid Outlet empties it into a tank. Capsules never stack and cost RF to move like everything else.

Capsules only travel to Fluid Outlets, never to ordinary inventories. An empty capsule is consumed when it is poured out. Breaking a pipe that holds a capsule drops the capsule, so no fluid is lost.

## Contents

- [Pipes and modules](#pipes-and-modules)
- [Choosing the tank side](#choosing-the-tank-side)
- [Filtering fluids](#filtering-fluids)
- [Fluid Supply](#fluid-supply)
- [Capsules in chests](#capsules-in-chests)

## Pipes and modules

| Item | What it does |
|---|---|
| **Fluid Extractor** (pipe or module) | Pulls fluid or gas out of the tank it touches and sends it as capsules. |
| **Fluid Outlet** (pipe or module) | Pours arriving capsules into the tank it touches. |
| **Fluid Provider** (module) | Offers a tank's contents to the network. Outlets and Supplies pull capsules from providers on demand. |
| **Fluid Supply** (module) | Keeps a target amount of each selected fluid in a tank, or a target number of capsules in a chest. |

The modules go in a Modular Pipe. Each module moves 1, 2, 4 or 8 capsules per cycle in a Mk. I, II, III or IV pipe (the Fluid Extractor and Outlet pipes always move 1). Right-click a Modular Pipe, or use the module screen, to configure them.

## Choosing the tank side

Machines such as Mekanism tanks only allow some sides to be extracted from or filled. The face picker in a fluid module's screen lets you choose the side of the tank block to use. **Auto** tries the side touching the pipe first, then every other side that has a tank. Fluid Providers always try every side to find one that allows extraction.

## Filtering fluids

Fluid modules use a **whitelist only** (no blacklist). The filter is a searchable list of every fluid and gas in the game. Type in the search field to narrow it, and click an entry to select it. Selected entries are highlighted, and gases are marked **Gas**. With nothing selected, every fluid is allowed.

## Fluid Supply

The Fluid Supply module lists only the fluids that Fluid Providers on the network currently hold, so you always pick something that can be delivered. For each selected fluid, set the target with the `-` / `+` buttons (hold Shift for steps of 10 000 mB; 1000 mB up to 1 000 000 mB).

- **Next to a tank:** the module orders capsules until the tank holds the target amount. Targets are rounded down to whole buckets.
- **Next to a chest:** the target is the number of capsules the chest should hold, one per 1000 mB. Capsules already on their way count towards the target.

## Capsules in chests

Capsules in a chest are ordinary items. An Extractor on the chest sends them back into the network, and they are delivered to any Fluid Outlet with room. A capsule that nobody can take stays in the chest.
