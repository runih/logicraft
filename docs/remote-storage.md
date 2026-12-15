<p align="center"><img src="images/banner_remote.png" alt="Remote Storage" width="720"></p>

[← Back to README](../README.md) · [Beginner Tools](beginner-tools.md) · [Pipes & Modules](logistics-pipes-and-modules.md) · [Autocrafting](autocrafting.md) · [Storage Vault](storage-vault.md) · **Remote Storage** · [Power](power-distribution.md) · [Redstone](redstone-distribution.md)

---

# Remote Storage

Remote Storage lets you open a [Storage Vault](storage-vault.md) from **anywhere**, even from another dimension. It is made of three parts:

| Part | Role |
| --- | --- |
| **Remote Vault** | A Storage Vault with an extra slot for stamping Key Cards. |
| **Remote Key Card** | A card linked to one specific Remote Vault. |
| **Remote Chest** | A portable item that holds up to **5** linked Key Cards and opens the vault of the active one. |

![Remote storage setup](images/remote_setup.png)

![Remote storage items](images/remote_items.png)

---

## Recipes

| Item | Recipe |
| --- | --- |
| **Remote Vault** | ![](images/recipe_remote_vault.png) |
| **Remote Key Card** (shapeless) | ![](images/recipe_remote_key_card.png) |
| **Remote Chest** | ![](images/recipe_remote_chest.png) |

The Remote Chest uses a **Storage Card Mk. I** in its recipe. See [Storage Vault](storage-vault.md).

---

## Setting it up

1. **Place a Remote Vault** and install a Storage Card in it, like any vault. It behaves like a normal [Storage Vault](storage-vault.md), so your pipes can fill it too.
2. **Link a Key Card.** Put a **blank Remote Key Card** in the vault's *key card* slot. It is stamped with that vault's ID and location, and the tooltip then reads *"Linked to x, y, z (dimension)"*.
3. **Load the Remote Chest.** Open the Remote Chest and put the linked card in one of its 5 card slots.
4. **Right-click the Remote Chest** anywhere to open the vault of the **active** card.

You can link several Remote Vaults. Put one card for each in the chest and choose which is active.

### The screen

Both the Remote Vault and the Remote Chest open the **full Storage Vault window**, with the same search box, `@mod` search and sort button. A **dock of card slots** sits beside it.

| Opened from | The card dock shows |
| --- | --- |
| **The Remote Vault block** | One slot. A blank card placed in it is **stamped** and linked to this vault. |
| **The Remote Chest** | The chest's **5 card slots**. The **active** card is lit. Click another linked card to make it the active one. |

Right-clicking the chest opens the **active** card's vault, or the first card that can reach one. If the active card is blank or its vault is out of reach, the window shows **offline**. You can still move the cards around.

A Remote Vault block can only be opened in person from a short distance (about 8 blocks).

### What you see

While you are connected, the vault shows a snapshot of your surroundings inside its glass, so someone standing at the vault can see where you are. The status panel shows **LINK STABLE** or **NO SIGNAL**.

---

## Good to know

- **The vault must be loaded.** The vault's chunk has to be loaded for the link to work. If it isn't, the chest shows *"Vault not loaded or removed"*. Keep the chunk loaded with a **Chunk Rod** powered by redstone, or stay near the vault.

  ![Chunk Rod recipe](images/recipe_chunk_rod.png)

- **Cross-dimension.** The linked vault can be in another dimension.
- **Cards are per vault.** One blank card links to one vault.

---

## Remote signal toggle

A Remote Chest also has a **signal slot** for a **Paired Signal Key**. A toggle in the screen switches the chest between **SIGNAL ON** and **SIGNAL OFF**. While on, and while you carry the chest, it sends a full-strength (**15**) redstone signal on the key's channel. An **Output Redstone Link** holding the other key of the pair then emits that signal.

You can use it as a wireless lever, for example to open a door at home from anywhere.

![Paired Signal Key recipe](images/recipe_paired_signal_key.png)

See [Redstone Distribution](redstone-distribution.md) for how links and keys work.
