<p align="center"><img src="images/banner_remote.png" alt="Remote Storage" width="720"></p>

[← Back to README](../README.md) · [Beginner Tools](beginner-tools.md) · [Pipes & Modules](logistics-pipes-and-modules.md) · [Autocrafting](autocrafting.md) · [Storage Vault](storage-vault.md) · **Remote Storage** · [Power](power-distribution.md) · [Redstone](redstone-distribution.md)

---

# Remote Storage

Remote Storage lets you open a [Storage Vault](storage-vault.md) from **anywhere**, even from another dimension. It is made of three parts. The same cards also link to an **Improved Crafting Grid**, so the tablet can open your crafting grid from anywhere:

| Part | Role |
| --- | --- |
| **Remote Vault** / **Improved Crafting Grid** | Blocks with a *Link* section for stamping Key Cards. |
| **Remote Key Card** | A card linked to one specific Remote Vault or Improved Crafting Grid. |
| **Logistics Tablet** | A portable item that holds up to **5** linked Key Cards and opens the vault or grid of the active one. It replaces the old Logistics Tablet, and old Logistics Tablets still work. |

![Remote storage setup](images/remote_setup.png)

![Remote storage items](images/remote_items.png)

---

## Recipes

| Item | Recipe |
| --- | --- |
| **Remote Vault** | ![](images/recipe_remote_vault.png) |
| **Remote Key Card** (shapeless) | ![](images/recipe_remote_key_card.png) |
| **Logistics Tablet** (Module Fabricator) | ![](images/recipe_logistics_tablet.png) |

The Logistics Tablet is an upgrade of the Mobile Crafting Grid. See [Logistics Pipes and Modules](logistics-pipes-and-modules.md).

---

## Setting it up

1. **Place a Remote Vault** and install a Storage Card in it, like any vault. It behaves like a normal [Storage Vault](storage-vault.md), so your pipes can fill it too.
2. **Link a Key Card.** Put a **blank Remote Key Card** in the *Link* slot of the vault (or of an Improved Crafting Grid). It is stamped with that vault's ID and location, and the tooltip then reads *"Linked to x, y, z (dimension)"*.
3. **Load the Logistics Tablet.** Open the Logistics Tablet and put the linked card in one of its 5 card slots.
4. **Right-click the Logistics Tablet** anywhere. The card dock is always on the right; the left side shows the vault or the crafting grid of the **active** card, with a short uplink animation while it connects. Selecting another card switches the left side.

You can link several Remote Vaults. Put one card for each in the tablet and choose which is active.

### The screen

Both the Remote Vault and the Logistics Tablet open the **full Storage Vault window**, with the same search box, `@mod` search and sort button. A **dock of card slots** sits beside it.

| Opened from | The card dock shows |
| --- | --- |
| **The Remote Vault block** | One slot. A blank card placed in it is **stamped** and linked to this vault. |
| **The Logistics Tablet** | The tablet's **5 card slots**. The **active** card is lit. Click another linked card to make it the active one. |

Right-clicking the tablet opens the **active** card's vault, or the first card that can reach one. If the active card is blank or its vault is out of reach, the window shows **offline**. You can still move the cards around.

A Remote Vault block can only be opened in person from a short distance (about 8 blocks).

### Naming cards

**Right-click a Key Card** in the air to give it a name, or **right-click its row** in the tablet's card window. The name shows in the card dock and in the tablet's tooltip. Leave the name empty to clear it.

### What you see

While you are connected, the vault shows a snapshot of your surroundings inside its glass, so someone standing at the vault can see where you are. The status panel shows **LINK STABLE** or **NO SIGNAL**.

---

## Good to know

- **The vault must be loaded.** The vault's chunk has to be loaded for the link to work. If it isn't, the tablet shows *"Vault not loaded or removed"*. Keep the chunk loaded with a **Chunk Rod** powered by redstone, or stay near the vault.

  ![Chunk Rod recipe](images/recipe_chunk_rod.png)

- **Cross-dimension.** The linked vault can be in another dimension.
- **Cards are per vault.** One blank card links to one vault.

---

## Security: the Link section

Both linkable blocks have a **Link** section showing the **owner** and a short **key ID**.

- The player who **places** the block is its owner. Only the owner (or an operator) can put a card in the Link slot, take it out, or regenerate the key. Anyone else can open the block but can't link a card to it.
- **Regenerate key** (click twice to confirm) gives the block a new secret key. **Every card linked so far stops working** (they show *offline*). The card sitting in the Link slot is relinked right away.
- Cards carry no owner. Whoever holds a linked card can use the block, so hand a card to a friend to share access, then regenerate the key to take it back.
- Blocks placed before this feature have no owner. The first player to link or regenerate becomes the owner.
- A grid opened from the tablet has no network panel. Use the block itself for that.

---

## Remote signal toggle

A Logistics Tablet has **three signal slots** for **Paired Signal Keys**, so you can carry several independent signals. Right-click a Paired Signal Key in your hand to open its screen: give it a **name** and set the **redstone strength (1-15)** it sends. In the tablet each key shows its name with a toggle under it that switches it **ON** or **OFF** (right-click a key's row to rename it). While on, and while you carry the tablet, it sends that key's strength on its channel. An **Output Redstone Link** holding the other key of the pair then emits that signal. Taking a key out of the tablet switches it off.

You can use it as a wireless lever, for example to open a door at home from anywhere.

![Paired Signal Key recipe](images/recipe_paired_signal_key.png)

See [Redstone Distribution](redstone-distribution.md) for how links and keys work.
