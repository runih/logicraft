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
import net.okkara.logicraft.blockentity.converter.PowerConverterBlockEntity;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModMenus;

import java.util.UUID;

/**
 * One pairing slot — a Power module (stamped with this converter's link id) or a dye (used up to colour
 * the converter) — four upgrade slots for Power Upgrades, plus live gauges,
 * synced through {@link ContainerData}. Stored RF doesn't fit in the 16 bits each data slot
 * carries, so it's split across two.
 */
public class PowerConverterMenu extends AbstractContainerMenu {

    private static final int ENERGY_LOW = 0;
    private static final int ENERGY_HIGH = 1;
    private static final int DELIVERED = 2;
    private static final int RECEIVERS = 3;
    private static final int COLOR_LOW = 4;
    private static final int COLOR_HIGH = 5;
    private static final int RATE = 6;
    private static final int CAPACITY_LOW = 7;
    private static final int CAPACITY_HIGH = 8;
    private static final int DATA_COUNT = 9;

    private static final int CONVERTER_SLOTS = 1 + PowerConverterBlockEntity.UPGRADE_SLOTS + 1;
    public static final int CHARGE_SLOT_INDEX = 1 + PowerConverterBlockEntity.UPGRADE_SLOTS;

    public static final int MODULE_SLOT_X = 8;
    public static final int MODULE_SLOT_Y = 50;
    public static final int UPGRADE_SLOT_X = 134;
    public static final int UPGRADE_SLOT_Y = 48;
    public static final int UPGRADE_SLOT_STEP = 18;
    public static final int CHARGE_SLOT_X = 8;
    public static final int CHARGE_SLOT_Y = 68;

    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final UUID linkId;

    public PowerConverterMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolve(playerInventory, extraData.readBlockPos()), extraData.readUUID(), new SimpleContainerData(DATA_COUNT));
    }

    public PowerConverterMenu(int containerId, Inventory playerInventory, PowerConverterBlockEntity converter) {
        this(containerId, playerInventory, converter, converter.linkId(), new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case ENERGY_LOW -> converter.getEnergyStored() & 0xFFFF;
                    case ENERGY_HIGH -> converter.getEnergyStored() >>> 16;
                    case DELIVERED -> converter.lastDelivered();
                    case RECEIVERS -> converter.receiverCount();
                    case COLOR_LOW -> converter.colorRgb() & 0xFFFF;
                    case COLOR_HIGH -> converter.colorRgb() >>> 16;
                    case RATE -> converter.maxRate();
                    case CAPACITY_LOW -> converter.capacity() & 0xFFFF;
                    case CAPACITY_HIGH -> converter.capacity() >>> 16;
                    default -> 0;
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

    private PowerConverterMenu(int containerId, Inventory playerInventory, PowerConverterBlockEntity converter, UUID linkId, ContainerData data) {
        super(ModMenus.POWER_CONVERTER.get(), containerId);
        this.data = data;
        this.linkId = linkId;
        this.access = ContainerLevelAccess.create(converter.getLevel(), converter.getBlockPos());
        addDataSlots(data);

        addSlot(new SlotItemHandler(converter.moduleSlot(), 0, MODULE_SLOT_X + 1, MODULE_SLOT_Y + 1));
        for (int i = 0; i < PowerConverterBlockEntity.UPGRADE_SLOTS; i++) {
            addSlot(new SlotItemHandler(converter.upgradeSlots(), i,
                    UPGRADE_SLOT_X + 1 + (i % 2) * UPGRADE_SLOT_STEP, UPGRADE_SLOT_Y + 1 + (i / 2) * UPGRADE_SLOT_STEP));
        }
        addSlot(new SlotItemHandler(converter.chargeSlot(), 0, CHARGE_SLOT_X + 1, CHARGE_SLOT_Y + 1));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 104 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 162));
        }
    }

    private static PowerConverterBlockEntity resolve(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof PowerConverterBlockEntity converter) {
            return converter;
        }
        throw new IllegalStateException("No PowerConverterBlockEntity at " + pos);
    }

    public UUID linkId() {
        return linkId;
    }

    public int energyStored() {
        return (data.get(ENERGY_HIGH) << 16) | (data.get(ENERGY_LOW) & 0xFFFF);
    }

    public int energyCapacity() {
        return (data.get(CAPACITY_HIGH) << 16) | (data.get(CAPACITY_LOW) & 0xFFFF);
    }

    public int maxRate() {
        return data.get(RATE);
    }

    public int colorRgb() {
        return (data.get(COLOR_HIGH) << 16) | (data.get(COLOR_LOW) & 0xFFFF);
    }

    public int delivered() {
        return data.get(DELIVERED);
    }

    public int receivers() {
        return data.get(RECEIVERS);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < CONVERTER_SLOTS) {
            if (!moveItemStackTo(stack, CONVERTER_SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, CONVERTER_SLOTS, false)) {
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
        return stillValid(access, player, ModBlocks.POWER_CONVERTER.get());
    }
}
