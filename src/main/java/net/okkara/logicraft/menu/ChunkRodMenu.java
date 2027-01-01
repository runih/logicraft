package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.ChunkRodBlockEntity;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.registry.ModMenus;

/** The Chunk Rod's dimension link: its role (master or satellite), the card slot and its RF. The roles are set with the buttons, while the slot is empty. */
public class ChunkRodMenu extends AbstractContainerMenu {

    public static final int BUTTON_ROLE_OFF = 0;
    public static final int BUTTON_ROLE_MASTER = 1;
    public static final int BUTTON_ROLE_SATELLITE = 2;
    public static final int BUTTON_NEW_KEY = 3;
    public static final int BUTTON_MODE = 4;
    public static final int BUTTON_SIDE = 5;
    public static final int CARD_X = 8;
    public static final int CARD_Y = 48;
    public static final int INVENTORY_Y = 124;

    private static final int DATA_ROLE = 0;
    private static final int DATA_ENERGY = 1;
    private static final int DATA_MANAGE = 2;
    private static final int DATA_KEY = 3;
    private static final int DATA_MODE = 4;
    private static final int DATA_SIDE = 5;
    private static final int DATA_COUNT = 6;

    private final ChunkRodBlockEntity rod;
    private final ContainerData data;

    public ChunkRodMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolve(playerInventory, extraData.readBlockPos()), new SimpleContainerData(DATA_COUNT));
    }

    public ChunkRodMenu(int containerId, Inventory playerInventory, ChunkRodBlockEntity rod) {
        this(containerId, playerInventory, rod, new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case DATA_ROLE -> rod.role();
                    case DATA_ENERGY -> rod.energy();
                    case DATA_MANAGE -> rod.linkAccess().canManage(playerInventory.player) ? 1 : 0;
                    case DATA_KEY -> rod.linkAccess().shortId();
                    case DATA_MODE -> rod.mode();
                    case DATA_SIDE -> rod.panelSide();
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

    private ChunkRodMenu(int containerId, Inventory playerInventory, ChunkRodBlockEntity rod, ContainerData data) {
        super(ModMenus.CHUNK_ROD.get(), containerId);
        this.rod = rod;
        this.data = data;
        addDataSlots(data);
        addSlot(new SlotItemHandler(rod.keySlot(), 0, CARD_X, CARD_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                if (!(stack.getItem() instanceof RemoteKeyCardItem) || !manage(playerInventory.player)) {
                    return false;
                }
                RemoteLink.Link link = RemoteLink.get(stack);
                return switch (rod.role()) {
                    case ChunkRodBlockEntity.ROLE_MASTER -> link == null || link.id().equals(rod.linkAccess().id());
                    case ChunkRodBlockEntity.ROLE_SATELLITE -> link != null && !link.id().equals(rod.linkAccess().id());
                    default -> false;
                };
            }

            @Override
            public boolean mayPickup(Player player) {
                return manage(player);
            }

            @Override
            public void setChanged() {
                super.setChanged();
                if (!playerInventory.player.level().isClientSide && hasItem()) {
                    rod.linkAccess().claim(playerInventory.player);
                }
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

    private boolean manage(Player player) {
        return player.level().isClientSide ? data.get(DATA_MANAGE) == 1 : rod.linkAccess().canManage(player);
    }

    private static ChunkRodBlockEntity resolve(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof ChunkRodBlockEntity rod) {
            return rod;
        }
        throw new IllegalStateException("No Chunk Rod at " + pos);
    }

    public int role() {
        return data.get(DATA_ROLE);
    }

    public int energy() {
        return data.get(DATA_ENERGY);
    }

    public boolean canManage() {
        return data.get(DATA_MANAGE) == 1;
    }

    public int shortId() {
        return data.get(DATA_KEY);
    }

    public int mode() {
        return data.get(DATA_MODE);
    }

    public int panelSide() {
        return data.get(DATA_SIDE);
    }

    public boolean hasCard() {
        return slots.get(0).hasItem();
    }

    @Override
    public boolean clickMenuButton(Player clicker, int id) {
        if (id == BUTTON_MODE) {
            rod.cycleMode();
            return true;
        }
        if (id == BUTTON_SIDE) {
            rod.cyclePanelSide();
            return true;
        }
        if (!rod.linkAccess().canManage(clicker)) {
            return false;
        }
        if (id == BUTTON_NEW_KEY) {
            if (rod.role() != ChunkRodBlockEntity.ROLE_MASTER) {
                return false;
            }
            rod.regenerateKey();
            return true;
        }
        if (id < BUTTON_ROLE_OFF || id > BUTTON_ROLE_SATELLITE) {
            return false;
        }
        boolean changed = rod.setRole(id);
        if (changed && id != ChunkRodBlockEntity.ROLE_OFF) {
            rod.linkAccess().claim(clicker);
        }
        return changed;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!slots.get(0).mayPlace(stack) || slots.get(0).hasItem() || !moveItemStackTo(stack.split(1), 0, 1, false)) {
            return ItemStack.EMPTY;
        }
        slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return !rod.isRemoved() && player.distanceToSqr(rod.getBlockPos().getX() + 0.5, rod.getBlockPos().getY() + 0.5, rod.getBlockPos().getZ() + 0.5) <= 64;
    }
}
