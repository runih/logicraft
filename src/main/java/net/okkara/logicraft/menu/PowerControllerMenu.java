package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.registry.ModMenus;

import java.util.List;

/**
 * No functional slots of its own — just the two gauges (buffered RF, and the attached network's
 * free item-storage capacity) synced via vanilla's {@link ContainerData}, the standard mechanism
 * for "a handful of ints a GUI needs live" (same one a furnace uses for its burn time), rather
 * than a bespoke packet.
 */
public class PowerControllerMenu extends AbstractContainerMenu {

    private static final int ENERGY_STORED = 0;
    private static final int ENERGY_CAPACITY = 1;
    private static final int FREE_STORAGE = 2;
    private static final int TOTAL_STORAGE = 3;

    private final PowerControllerBlockEntity controller;
    private final ContainerData data;
    private List<TransitInfo> transits = List.of();
    private List<PendingRequestInfo> pendingRequests = List.of();

    public PowerControllerMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolveController(playerInventory, extraData.readBlockPos()), new SimpleContainerData(4));
    }

    public PowerControllerMenu(int containerId, Inventory playerInventory, PowerControllerBlockEntity controller) {
        this(containerId, playerInventory, controller, new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case ENERGY_STORED -> controller.getEnergyStored();
                    case ENERGY_CAPACITY -> controller.getCapacity();
                    case FREE_STORAGE -> controller.freeStorage();
                    case TOTAL_STORAGE -> controller.totalStorage();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return 4;
            }
        });
    }

    private PowerControllerMenu(int containerId, Inventory playerInventory, PowerControllerBlockEntity controller, ContainerData data) {
        super(ModMenus.POWER_CONTROLLER.get(), containerId);
        this.controller = controller;
        this.data = data;
        addDataSlots(data);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 124 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 182));
        }
    }

    private static PowerControllerBlockEntity resolveController(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof PowerControllerBlockEntity controller) {
            return controller;
        }
        throw new IllegalStateException("No PowerControllerBlockEntity at " + pos);
    }

    public int energyStored() {
        return data.get(ENERGY_STORED);
    }

    public int energyCapacity() {
        return data.get(ENERGY_CAPACITY);
    }

    public int freeStorage() {
        return data.get(FREE_STORAGE);
    }

    public int totalStorage() {
        return data.get(TOTAL_STORAGE);
    }

    public BlockPos controllerPos() {
        return controller.getBlockPos();
    }

    /** Called client-side when a fresh requests snapshot arrives (see {@code ControllerRequestsPacket}). */
    public void setRequestsSnapshot(List<TransitInfo> transits, List<PendingRequestInfo> pendingRequests) {
        this.transits = transits;
        this.pendingRequests = pendingRequests;
    }

    public List<TransitInfo> transits() {
        return transits;
    }

    public List<PendingRequestInfo> pendingRequests() {
        return pendingRequests;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(controller.getLevel(), controller.getBlockPos()),
                player, controller.getBlockState().getBlock());
    }
}
