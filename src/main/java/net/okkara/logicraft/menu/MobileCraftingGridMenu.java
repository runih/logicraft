package net.okkara.logicraft.menu;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.item.MobileCraftingGridItem;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A plain 3x3 crafting window with three buffer slots stored on the item. Whenever crafting empties
 * a grid cell, the cell is refilled with one matching item from the buffers. Three recipe slots on the
 * side remember grid patterns; loading one pulls the ingredients from the buffers, then the inventory.
 */
public class MobileCraftingGridMenu extends AbstractContainerMenu implements DrawerMenu {

    public static final int GRID_X = 30;
    public static final int GRID_Y = 17;
    public static final int RESULT_X = 125;
    public static final int RESULT_Y = 36;
    public static final int BUFFER_X = 30;
    public static final int BUFFER_Y = 77;
    public static final int INVENTORY_Y = 112;
    public static final int HOTBAR_Y = 170;
    public static final int BUFFER_COUNT = 3;
    public static final int RECIPE_COUNT = 3;
    public static final int RECIPE_X = 182;
    public static final int RECIPE_Y = 17;
    public static final int SAVE_X = 182;
    public static final int SAVE_Y = 77;

    /** Button ids: recipe {@code n} is loaded with {@code BUTTON_LOAD_RECIPE + n}; likewise for save and delete. */
    public static final int BUTTON_TOGGLE_LOCK = 0;
    public static final int BUTTON_TOGGLE_DRAWER = BUTTON_TOGGLE_LOCK + 10;
    public static final int BUTTON_LOAD_RECIPE = 1;
    public static final int BUTTON_DELETE_RECIPE = BUTTON_LOAD_RECIPE + RECIPE_COUNT;
    public static final int BUTTON_SAVE_RECIPE = BUTTON_DELETE_RECIPE + RECIPE_COUNT;

    private static final String RECIPES_TAG = "MobileRecipes";
    /** The 3x3 grid is kept on the item so it is still filled the next time the window opens. */
    private static final String GRID_TAG = "MobileGrid";

    private static final int GRID_START = 1;
    private static final int BUFFER_START = GRID_START + 9;
    private static final int INVENTORY_START = BUFFER_START + BUFFER_COUNT;
    private static final int INVENTORY_END = INVENTORY_START + 36;
    public static final int RECIPE_SLOT_START = INVENTORY_END;

    private final Player player;
    @Nullable
    private final InteractionHand hand;
    private final CraftingContainer craftSlots = new TransientCraftingContainer(this, 3, 3);
    private final ResultContainer resultSlots = new ResultContainer();
    private final SimpleContainer buffers = new SimpleContainer(BUFFER_COUNT);
    /** Display-only: the crafting result of each saved recipe, synced to the client as ordinary slots. */
    private final SimpleContainer recipeIcons = new SimpleContainer(RECIPE_COUNT);
    private final List<List<ItemStack>> recipes = new ArrayList<>();
    /** While locked (the default each time the window opens) recipes can only be loaded, never changed. */
    private final DataSlot unlocked = DataSlot.standalone();
    private final DataSlot drawerOpen = DataSlot.standalone();
    private boolean drawerSlotsVisible = true;
    /** Set while the saved grid is put back, so the half-filled grid isn't written over the saved one. */
    private boolean loadingGrid;

    /** Client-side constructor; the server sends the slot contents. */
    public MobileCraftingGridMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, null);
    }

    public MobileCraftingGridMenu(int containerId, Inventory inventory, @Nullable InteractionHand hand) {
        super(ModMenus.MOBILE_CRAFTING_GRID.get(), containerId);
        this.player = inventory.player;
        this.hand = hand;

        for (int i = 0; i < RECIPE_COUNT; i++) {
            recipes.add(emptyPattern());
        }
        drawerOpen.set(hand == null || DrawerMenu.readOpen(player.getItemInHand(hand)) ? 1 : 0);
        if (hand != null) {
            loadRecipes(player.getItemInHand(hand));
            NonNullList<ItemStack> saved = NonNullList.withSize(BUFFER_COUNT, ItemStack.EMPTY);
            player.getItemInHand(hand).getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(saved);
            for (int i = 0; i < BUFFER_COUNT; i++) {
                buffers.setItem(i, saved.get(i));
            }
        }

        addSlot(new RefillResultSlot(player, craftSlots, resultSlots, RESULT_X, RESULT_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(craftSlots, col + row * 3, GRID_X + col * 18, GRID_Y + row * 18));
            }
        }
        for (int i = 0; i < BUFFER_COUNT; i++) {
            addSlot(new Slot(buffers, i, BUFFER_X + i * 18, BUFFER_Y));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        }
        for (int i = 0; i < RECIPE_COUNT; i++) {
            addSlot(new Slot(recipeIcons, i, RECIPE_X, RECIPE_Y + i * 18) {
                @Override
                public boolean isActive() {
                    return drawerSlotsVisible;
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean mayPickup(Player player) {
                    return false;
                }
            });
        }
        addDataSlot(unlocked);
        addDataSlot(drawerOpen);
        refreshRecipeIcons();
        if (hand != null) {
            loadGrid(player.getItemInHand(hand));
            if (player instanceof ServerPlayer serverPlayer) {
                resultSlots.setItem(0, computeResult(serverPlayer));
            }
        }

        buffers.addListener(container -> saveBuffers());
    }

    private void saveBuffers() {
        if (hand == null) {
            return;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof MobileCraftingGridItem) {
            held.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(buffers.getItems()));
        }
    }

    private void loadGrid(ItemStack held) {
        CustomData data = held.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(GRID_TAG)) {
            return;
        }
        ItemStackHandler handler = new ItemStackHandler(9);
        handler.deserializeNBT(player.level().registryAccess(), data.copyTag().getCompound(GRID_TAG));
        loadingGrid = true;
        for (int i = 0; i < 9; i++) {
            craftSlots.setItem(i, handler.getStackInSlot(i).copy());
        }
        loadingGrid = false;
    }

    /** Returns whether the grid was stored on the item; if not the caller has to hand the items back. */
    private boolean saveGrid() {
        if (hand == null) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof MobileCraftingGridItem)) {
            return false;
        }
        ItemStackHandler handler = new ItemStackHandler(9);
        for (int i = 0; i < 9; i++) {
            handler.setStackInSlot(i, craftSlots.getItem(i).copy());
        }
        var saved = handler.serializeNBT(player.level().registryAccess());
        held.update(DataComponents.CUSTOM_DATA, CustomData.EMPTY, data -> data.update(tag -> tag.put(GRID_TAG, saved)));
        return true;
    }

    private static List<ItemStack> emptyPattern() {
        List<ItemStack> pattern = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            pattern.add(ItemStack.EMPTY);
        }
        return pattern;
    }

    private void loadRecipes(ItemStack held) {
        CustomData data = held.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return;
        }
        ListTag list = data.copyTag().getList(RECIPES_TAG, Tag.TAG_COMPOUND);
        for (int i = 0; i < RECIPE_COUNT && i < list.size(); i++) {
            ItemStackHandler handler = new ItemStackHandler(9);
            handler.deserializeNBT(player.level().registryAccess(), list.getCompound(i));
            List<ItemStack> pattern = emptyPattern();
            for (int c = 0; c < 9; c++) {
                pattern.set(c, handler.getStackInSlot(c));
            }
            recipes.set(i, pattern);
        }
    }

    private void saveRecipes() {
        if (hand == null) {
            return;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof MobileCraftingGridItem)) {
            return;
        }
        ListTag list = new ListTag();
        for (List<ItemStack> pattern : recipes) {
            ItemStackHandler handler = new ItemStackHandler(9);
            for (int c = 0; c < 9; c++) {
                handler.setStackInSlot(c, pattern.get(c));
            }
            list.add(handler.serializeNBT(player.level().registryAccess()));
        }
        held.update(DataComponents.CUSTOM_DATA, CustomData.EMPTY, data -> data.update(tag -> tag.put(RECIPES_TAG, list)));
    }

    private static boolean isEmpty(List<ItemStack> pattern) {
        return pattern.stream().allMatch(ItemStack::isEmpty);
    }

    private void refreshRecipeIcons() {
        Level level = player.level();
        for (int i = 0; i < RECIPE_COUNT; i++) {
            ItemStack icon = ItemStack.EMPTY;
            List<ItemStack> pattern = recipes.get(i);
            if (!isEmpty(pattern)) {
                CraftingInput input = CraftingInput.of(3, 3, pattern);
                icon = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                        .map(holder -> holder.value().assemble(input, level.registryAccess()))
                        .orElse(ItemStack.EMPTY);
                if (icon.isEmpty()) {
                    icon = pattern.stream().filter(s -> !s.isEmpty()).findFirst().orElse(ItemStack.EMPTY).copy();
                }
            }
            recipeIcons.setItem(i, icon);
        }
    }

    public boolean isUnlocked() {
        return unlocked.get() != 0;
    }

    @Override
    public boolean isDrawerOpen() {
        return drawerOpen.get() != 0;
    }

    @Override
    public void setDrawerSlotsVisible(boolean visible) {
        drawerSlotsVisible = visible;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_LOCK) {
            unlocked.set(isUnlocked() ? 0 : 1);
            return true;
        }
        if (id == BUTTON_TOGGLE_DRAWER) {
            drawerOpen.set(isDrawerOpen() ? 0 : 1);
            if (hand != null && player.getItemInHand(hand).getItem() instanceof MobileCraftingGridItem) {
                DrawerMenu.writeOpen(player.getItemInHand(hand), isDrawerOpen());
            }
            return true;
        }
        int recipe = id - BUTTON_LOAD_RECIPE;
        if (recipe >= 0 && recipe < RECIPE_COUNT) {
            if (isUnlocked()) {
                return false;
            }
            loadRecipe(player, recipe);
            return true;
        }
        recipe = id - BUTTON_DELETE_RECIPE;
        if (recipe >= 0 && recipe < RECIPE_COUNT) {
            if (!isUnlocked()) {
                return false;
            }
            recipes.set(recipe, emptyPattern());
            saveRecipes();
            refreshRecipeIcons();
            return true;
        }
        recipe = id - BUTTON_SAVE_RECIPE;
        return recipe >= 0 && recipe < RECIPE_COUNT && isUnlocked() && saveRecipe(player, recipe);
    }

    private boolean saveRecipe(Player player, int index) {
        List<ItemStack> pattern = emptyPattern();
        for (int i = 0; i < 9; i++) {
            pattern.set(i, craftSlots.getItem(i).copyWithCount(1));
        }
        if (isEmpty(pattern)) {
            return false;
        }
        for (int i = 0; i < RECIPE_COUNT; i++) {
            if (i != index && samePattern(recipes.get(i), pattern)) {
                player.displayClientMessage(Component.translatable("gui.logicraft.mobile_crafting_grid.already_saved").withStyle(ChatFormatting.RED), true);
                return false;
            }
        }
        recipes.set(index, pattern);
        saveRecipes();
        refreshRecipeIcons();
        return true;
    }

    private static boolean samePattern(List<ItemStack> a, List<ItemStack> b) {
        for (int i = 0; i < 9; i++) {
            if (!ItemStack.isSameItemSameComponents(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    /** Empties the grid into the inventory, then fills it with one of each ingredient from the buffers, then the inventory. */
    private void loadRecipe(Player player, int index) {
        List<ItemStack> pattern = recipes.get(index);
        if (isEmpty(pattern)) {
            return;
        }
        // A cell that already holds the wanted item with the right count is left untouched so repeated clicks don't shuffle items.
        for (int i = 0; i < 9; i++) {
            ItemStack wanted = pattern.get(i);
            ItemStack current = craftSlots.getItem(i);
            if (!wanted.isEmpty() && ItemStack.isSameItemSameComponents(current, wanted)) {
                if (current.getCount() > 1) {
                    ItemStack extra = current.split(current.getCount() - 1);
                    player.getInventory().placeItemBackInInventory(extra);
                }
                continue;
            }
            ItemStack stack = craftSlots.removeItemNoUpdate(i);
            if (!stack.isEmpty()) {
                player.getInventory().placeItemBackInInventory(stack);
            }
        }
        for (int i = 0; i < 9; i++) {
            ItemStack wanted = pattern.get(i);
            if (!wanted.isEmpty() && craftSlots.getItem(i).isEmpty()) {
                craftSlots.setItem(i, takeOne(player, wanted));
            }
        }
        slotsChanged(craftSlots);
    }

    private ItemStack takeOne(Player player, ItemStack wanted) {
        for (int b = 0; b < buffers.getContainerSize(); b++) {
            if (ItemStack.isSameItemSameComponents(buffers.getItem(b), wanted)) {
                return buffers.removeItem(b, 1);
            }
        }
        Inventory inventory = player.getInventory();
        for (int s = 0; s < inventory.items.size(); s++) {
            if (ItemStack.isSameItemSameComponents(inventory.items.get(s), wanted)) {
                return inventory.items.get(s).split(1);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Mirrors {@code CraftingMenu#slotChangedCraftingGrid}, which is protected static on a class we don't extend. */
    @Override
    public void slotsChanged(Container container) {
        if (loadingGrid || container != craftSlots || !(player.level() instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ItemStack result = computeResult(serverPlayer);
        saveGrid();
        resultSlots.setItem(0, result);
        setRemoteSlot(0, result);
        serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), 0, result));
    }

    private ItemStack computeResult(ServerPlayer serverPlayer) {
        Level level = player.level();
        ItemStack result = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, craftSlots.asCraftInput(), level);
        if (match.isPresent()) {
            RecipeHolder<CraftingRecipe> recipe = match.get();
            if (resultSlots.setRecipeUsed(level, serverPlayer, recipe)) {
                ItemStack assembled = recipe.value().assemble(craftSlots.asCraftInput(), level.registryAccess());
                if (assembled.isItemEnabled(level.enabledFeatures())) {
                    result = assembled;
                }
            }
        }
        return result;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        resultSlots.clearContent();
        if (!player.level().isClientSide && !saveGrid()) {
            clearContainer(player, craftSlots);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return hand == null || player.getItemInHand(hand).getItem() instanceof MobileCraftingGridItem;
    }

    /** Shift-clicking the result crafts repeatedly, but never more than one stack of the result item. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId != 0 || clickType != ClickType.QUICK_MOVE) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        Slot result = slots.get(0);
        ItemStack first = result.getItem().copy();
        int crafted = 0;
        while (!first.isEmpty() && ItemStack.isSameItemSameComponents(result.getItem(), first)
                && crafted + result.getItem().getCount() <= first.getMaxStackSize()) {
            ItemStack moved = quickMoveStack(player, 0);
            if (moved.isEmpty()) {
                break;
            }
            crafted += moved.getCount();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (index >= RECIPE_SLOT_START) {
            return ItemStack.EMPTY;
        }
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            copy = stack.copy();
            if (index == 0) {
                stack.getItem().onCraftedBy(stack, player.level(), player);
                if (!moveItemStackTo(stack, INVENTORY_START, INVENTORY_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stack, copy);
            } else if (index >= INVENTORY_START) {
                if (!moveItemStackTo(stack, BUFFER_START, INVENTORY_START, false)) {
                    boolean hotbar = index >= INVENTORY_END - 9;
                    if (!moveItemStackTo(stack, hotbar ? INVENTORY_START : INVENTORY_END - 9, hotbar ? INVENTORY_END - 9 : INVENTORY_END, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            } else if (index < BUFFER_START && moveItemStackTo(stack, BUFFER_START, INVENTORY_START, false)) {
                // grid cell emptied into the buffers; anything left over falls through to the inventory below
                if (!stack.isEmpty() && !moveItemStackTo(stack, INVENTORY_START, INVENTORY_END, false)) {
                    slot.setChanged();
                }
            } else if (!stack.isEmpty() && !moveItemStackTo(stack, INVENTORY_START, INVENTORY_END, false)) {
                return ItemStack.EMPTY;
            }

            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == copy.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
            if (index == 0) {
                player.drop(stack, false);
            }
        }
        return copy;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != resultSlots && slot.container != recipeIcons && super.canTakeItemForPickAll(stack, slot);
    }

    /** The crafting result; once taken, any emptied grid cell is topped up from the buffers. */
    private final class RefillResultSlot extends ResultSlot {

        RefillResultSlot(Player player, CraftingContainer craftSlots, Container resultSlots, int x, int y) {
            super(player, craftSlots, resultSlots, 0, x, y);
        }

        @Override
        public void onTake(Player player, ItemStack stack) {
            ItemStack[] before = new ItemStack[craftSlots.getContainerSize()];
            for (int i = 0; i < before.length; i++) {
                before[i] = craftSlots.getItem(i).copyWithCount(1);
            }
            super.onTake(player, stack);
            for (int i = 0; i < before.length; i++) {
                if (before[i].isEmpty() || !craftSlots.getItem(i).isEmpty()) {
                    continue;
                }
                for (int b = 0; b < buffers.getContainerSize(); b++) {
                    if (ItemStack.isSameItemSameComponents(buffers.getItem(b), before[i])) {
                        craftSlots.setItem(i, buffers.removeItem(b, 1));
                        break;
                    }
                }
            }
        }
    }
}
