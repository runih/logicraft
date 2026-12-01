package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logicraft.registry.ModMenus;

/**
 * Nine phantom filter slots (what/how much to request) on top of {@link FilterRowPipeMenu}. Each
 * filter slot is marked with the item at the exact count held (the request target). The toggle is
 * "drop to world" ({@link #BUTTON_TOGGLE_DROPS_TO_WORLD}).
 */
public class RequestPipeMenu extends FilterRowPipeMenu {

    public static final int BUTTON_TOGGLE_DROPS_TO_WORLD = 0;
    public static final int BUTTON_TOGGLE_PARTIAL = 1;
    public static final int BUTTON_TOGGLE_PER_SLOT = 2;

    private final RequestPipeBlockEntity pipe;

    public RequestPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public RequestPipeMenu(int containerId, Inventory playerInventory, RequestPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.REQUEST_PIPE.get(), containerId, playerInventory, pipeBlockEntity, pipeBlockEntity.filterSlots());
        this.pipe = pipeBlockEntity;

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.dropsToWorld() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setDropsToWorld(value != 0);
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.partial() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setPartial(value != 0);
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.perSlot() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setPerSlot(value != 0);
            }
        });
    }

    private static RequestPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof RequestPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No RequestPipeBlockEntity at " + pos);
    }

    public boolean dropsToWorld() {
        return pipe.dropsToWorld();
    }

    @Override
    public int toggleButtonId() {
        return BUTTON_TOGGLE_DROPS_TO_WORLD;
    }

    @Override
    public boolean toggleState() {
        return dropsToWorld();
    }

    @Override
    public int secondToggleButtonId() {
        return BUTTON_TOGGLE_PARTIAL;
    }

    @Override
    public boolean secondToggleState() {
        return pipe.partial();
    }

    @Override
    public int thirdToggleButtonId() {
        return BUTTON_TOGGLE_PER_SLOT;
    }

    @Override
    public boolean thirdToggleState() {
        return pipe.perSlot();
    }

    @Override
    protected ItemStack markerFor(ItemStack held) {
        return held.copy();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_DROPS_TO_WORLD) {
            pipe.setDropsToWorld(!pipe.dropsToWorld());
            return true;
        }
        if (id == BUTTON_TOGGLE_PARTIAL) {
            pipe.setPartial(!pipe.partial());
            return true;
        }
        if (id == BUTTON_TOGGLE_PER_SLOT) {
            pipe.setPerSlot(!pipe.perSlot());
            return true;
        }
        return false;
    }
}
