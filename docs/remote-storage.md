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

### Mirroring a vault

Put a **Key Card linked to another Remote Vault** in a Remote Vault's **Storage Card slot** instead of a Storage Card. That vault becomes a **mirror**: it shows and uses the **same inventory** as the main vault, so pipes, the screen and the sort button all work on the main vault's items, and it needs no Storage Card of its own.

- Only the owner of the main vault can link a mirror to it.
- A mirror is **one level deep**: a vault holding a mirror's card cannot itself be a mirror.
- While the main vault is unloaded, removed or has its key regenerated, the mirror shows **empty** until it is reachable again.
- Take the Key Card out and put in a Storage Card to make it a normal vault again.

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

While you are connected, the vault shows a snapshot of your surroundings inside its glass, so someone standing at the vault can see where you are. The status panel shows **STABLE** or **NO SIGNAL**.

---

## Good to know

- **The vault must be loaded.** The vault's chunk has to be loaded for the link to work. If it isn't, the tablet shows *"Vault not loaded or removed"*. Keep the chunk loaded with a **Chunk Rod** powered by redstone, or stay near the vault.

  ![Chunk Rod recipe](images/recipe_chunk_rod.png)

- **Cross-dimension.** The linked vault or grid can be in another dimension, once you have a [dimension link](#dimension-link) between the two dimensions.
- **Cards are per vault.** One blank card links to one vault.

---

## Dimension link

Using the tablet across dimensions needs a link made of **Chunk Rods**. The rods don't load any more chunks than they do today. They only stand for the communication path, and they need RF.

1. **Master.** Right-click a Chunk Rod in your home dimension to open its window. There, press **Master** and put a blank card in the slot. It is stamped with the master's key. You can only be the master's owner once you use it, and only you can take cards out.
2. **Satellites.** Take the stamped card to a Chunk Rod in another dimension, open it the same way, press **Satellite** and put the card in the slot. Do the same in each other dimension.
3. **Power.** Every rod needs its own RF in its own dimension, for example from a Power Converter or any cable that carries RF. A rod holds 20,000 RF and uses none while you are not using the tablet. The link only needs some RF in the rod to be up. Every item a tablet moves **between dimensions** costs **4 RF** from the rod at each end. Using the tablet in the same dimension as the grid costs the link nothing.
4. **Using it.** While the master and the rods at both ends are loaded and powered, your tablet opens any linked vault or grid in those dimensions, just as if you stood there. Nether to Twilight goes through the master, so all three must be powered. If something is missing, the tablet says what.

Good to know:

- Every player needs their own master. A link only works for the player who owns the master.
- The rods must be loaded. Keep them loaded with a redstone-powered Chunk Rod, as usual.
- The role can only be changed while the card slot is empty. **New key** on the master cuts off every satellite set up so far.
- Paired Signal Keys keep working across dimensions without a link.

---

## Security: the Link section

Both linkable blocks have a **Link** section showing the **owner** and a short **key ID**. Only the owner (or an operator) sees it.

- The player who **places** the block is its owner. Only the owner (or an operator) can put a card in the Link slot, take it out, or regenerate the key. Anyone else can open the block, but the Link section stays hidden and they can't link a card to it.
- **Regenerate key** (click twice to confirm) gives the block a new secret key. **Every card linked so far stops working** (they show *offline*). The card sitting in the Link slot is relinked right away.
- Cards carry no owner. Whoever holds a linked card can use the block, so hand a card to a friend to share access, then regenerate the key to take it back.
- Blocks placed before this feature have no owner. The first player to link or regenerate becomes the owner.
- A grid opened from the tablet has no network panel. Use the block itself for that.

---

## Remote signal toggle

A **Remote Key Card** can carry a **Paired Signal Key**. Right-click the card in your hand: besides its **name** the screen has a slot for the key and **-** / **+** buttons for the **redstone strength (1-15)** it sends. A card with a key shows a **toggle under its name** in the Logistics Tablet that switches the signal **ON** or **OFF** (a red frame means it is on). While on, and while you carry the tablet, it sends that strength on the key's channel. An **Output Redstone Link** holding the other key of the pair then emits that signal. Taking the key out of the card, or the card out of the tablet, switches it off.

**Reset link** (click twice to confirm) on the same screen unlinks the card from its vault or grid, so it is blank again and can be stamped elsewhere. It only unlinks this one card. Use **Regenerate key** to cut off every card at once.

You can use it as a wireless lever, for example to open a door at home from anywhere.

![Paired Signal Key recipe](images/recipe_paired_signal_key.png)

See [Redstone Distribution](redstone-distribution.md) for how links and keys work.
