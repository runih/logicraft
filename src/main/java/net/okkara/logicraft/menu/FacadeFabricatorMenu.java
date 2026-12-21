package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorBlockEntity;
import net.okkara.logicraft.item.FacadeMode;
import net.okkara.logicraft.item.FacadeStyle;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModMenus;

/** One block slot, one Pipe Plug slot and an optional trim slot in, one facade slot out, with the build progress and RF gauge synced through {@link ContainerData}. */
public class FacadeFabricatorMenu extends AbstractContainerMenu {

    public static final int INPUT_X = 8;
    public static final int OUTPUT_X = 102;
    public static final int PLUG_X = 28;
    public static final int TRIM_X = 48;
    public static final int SLOT_Y = 68;
    public static final int INVENTORY_Y = 142;
    public static final int BUTTON_CREATE = 0;
    /** Button ids 1.. select the {@link FacadeMode} with ordinal {@code id - 1}. */
    public static final int BUTTON_MODE_BASE = 1;
    public static final int BUTTON_STYLE = 10;

    private static final int PROGRESS = 0;
    private static final int ENERGY = 1;
    private static final int MODE = 2;
    private static final int STYLE = 3;
    private static final int DATA_COUNT = 4;
    private static final int MACHINE_SLOTS = 4;

    private final ContainerData data;
    private final FacadeFabricatorBlockEntity fabricator;
    private final ContainerLevelAccess access;

    public FacadeFabricatorMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolve(playerInventory, extraData.readBlockPos()), new SimpleContainerData(DATA_COUNT));
    }

    public FacadeFabricatorMenu(int containerId, Inventory playerInventory, FacadeFabricatorBlockEntity fabricator) {
        this(containerId, playerInventory, fabricator, new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case PROGRESS -> fabricator.isCrafting() ? fabricator.craftElapsed() + 1 : 0;
                    case ENERGY -> fabricator.energyStored();
                    case STYLE -> fabricator.style().ordinal();
                    default -> fabricator.mode().ordinal();
                };
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        });
    }

    private FacadeFabricatorMenu(int containerId, Inventory playerInventory, FacadeFabricatorBlockEntity fabricator, ContainerData data) {
        super(ModMenus.FACADE_FABRICATOR.get(), containerId);
        this.data = data;
        this.fabricator = fabricator;
        this.access = ContainerLevelAccess.create(fabricator.getLevel(), fabricator.getBlockPos());
        addDataSlots(data);
        addSlot(new SlotItemHandler(fabricator.inputSlot(), 0, INPUT_X, SLOT_Y));
        addSlot(new SlotItemHandler(fabricator.plugSlot(), 0, PLUG_X, SLOT_Y));
        addSlot(new SlotItemHandler(fabricator.trimSlot(), 0, TRIM_X, SLOT_Y));
        addSlot(new SlotItemHandler(fabricator.outputSlot(), 0, OUTPUT_X, SLOT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, INVENTORY_Y + 58));
        }
    }

    private static FacadeFabricatorBlockEntity resolve(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof FacadeFabricatorBlockEntity fabricator) {
            return fabricator;
        }
        throw new IllegalStateException("No FacadeFabricatorBlockEntity at " + pos);
    }

    public int progress() {
        return Math.max(0, data.get(PROGRESS) - 1);
    }

    public boolean isCrafting() {
        return data.get(PROGRESS) > 0;
    }

    public FacadeStyle style() {
        return FacadeStyle.values()[Math.max(0, Math.min(FacadeStyle.values().length - 1, data.get(STYLE)))];
    }

    public FacadeMode mode() {
        return FacadeMode.values()[Math.max(0, Math.min(FacadeMode.values().length - 1, data.get(MODE)))];
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_CREATE) {
            return fabricator.startCraft();
        }
        if (id == BUTTON_STYLE) {
            fabricator.cycleStyle();
            return true;
        }
        int ordinal = id - BUTTON_MODE_BASE;
        if (ordinal >= 0 && ordinal < FacadeMode.values().length) {
            fabricator.setMode(FacadeMode.values()[ordinal]);
            return true;
        }
        return false;
    }

    public int energyStored() {
        return data.get(ENERGY);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < MACHINE_SLOTS) {
            if (!moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (FacadeFabricatorBlockEntity.isFacadeSource(stack)) {
            if (!moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (slots.get(1).mayPlace(stack)) {
            if (!moveItemStackTo(stack, 1, 2, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!slots.get(2).mayPlace(stack) || !moveItemStackTo(stack, 2, 3, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.FACADE_FABRICATOR.get());
    }
}
