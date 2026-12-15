<p align="center"><img src="images/banner_storage.png" alt="Storage Vault" width="720"></p>

[← Back to README](../README.md) · [Beginner Tools](beginner-tools.md) · [Pipes & Modules](logistics-pipes-and-modules.md) · [Autocrafting](autocrafting.md) · **Storage Vault** · [Remote Storage](remote-storage.md) · [Power](power-distribution.md) · [Redstone](redstone-distribution.md)

---

# Storage Vault

The **Storage Vault** is a modular chest. On its own it holds nothing. A **Storage Card** slotted into it decides how many item slots it has. Because the items belong to the **card** and not the block, you can move a card to another vault and its contents come with it.

![Install a card](images/vault_install.png)

## Recipe

![Storage Vault recipe](images/recipe_storage_vault.png)

---

## Storage Cards

There are five card tiers. Mk. I equals a double chest, and every tier after it **doubles** the capacity.

![Storage cards](images/storage_cards.png)

| Card | Slots | Recipe |
| --- | --- | --- |
| **Mk. I** | 54 | ![](images/recipe_storage_card_mk1.png) |
| **Mk. II** | 108 | ![](images/recipe_storage_card_mk2.png) |
| **Mk. III** | 216 | ![](images/recipe_storage_card_mk3.png) |
| **Mk. IV** | 432 | ![](images/recipe_storage_card_mk4.png) |
| **Mk. V** | 864 | ![](images/recipe_storage_card_mk5.png) |

To upgrade, craft the next card with the previous one in the middle. The card you upgrade from **must be empty**. A card holding items can't be used as an ingredient, so you can't lose its contents by accident.

---

## Using a vault

| Action | How |
| --- | --- |
| **Install a card** | Right-click the vault while holding a Storage Card. |
| **Swap a card** | Right-click with another card. The old card, with its items, is handed back to you. A swap is refused if the new card is too small for what is stored. |
| **Open the vault** | Right-click it with an empty hand. |
| **Break the vault** | It drops itself and its card. The items stay on the card. |

Without a card the vault shows *"No Storage Card inserted"* and stores nothing.

### In the screen

- A header shows the card tier, how many slots are used and the percentage full.
- **Search** box: type to filter. Start a word with `@` to match a **mod** (for example `@create`).
- **Sort** button: merges stacks and sorts by **name**, **amount** or **mod**. Left-click goes to the next order, right-click to the previous one.

### At a glance

The block shows its state from the outside:

- Its **fill level** is shown on the block itself.
- The **card tier** is shown on the block too.
- When you look at it, an overlay shows the slots used and the most plentiful item.

### Walls of vaults

Vaults placed **against each other join into one big wall**. The glass, posts and plates between neighbours disappear, so a stack of vaults looks like a single large cabinet. Each vault still has its own card and its own contents.

---

## Vaults on a pipe network

A Storage Vault is an inventory like any other. Put a pipe against it and it joins the [logistics network](logistics-pipes-and-modules.md):

- A **Supply** pipe on a vault offers its contents to the network, and an **Extractor** pipe pushes them out.
- A **Basic** pipe next to a vault gives items a home in it.
- A **Basic Module** copies a vault's item types into its filter. Sneak + right-click the vault with the module. The vault needs a card, and the module's filter must be empty.
- The **Withdraw Pipe** terminal shows everything stored across your vaults in one searchable list.

The [Power Controller](power-distribution.md) also shows how much free storage space your network has left.

---

## Related

- [Remote Storage](remote-storage.md): a Storage Vault you can open from anywhere.
- [Pipes & Modules](logistics-pipes-and-modules.md)
