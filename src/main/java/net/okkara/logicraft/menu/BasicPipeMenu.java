package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.pipe.BasicPipeBlockEntity;
import net.okkara.logicraft.registry.ModMenus;

/**
 * A row of nine phantom slots (what this pipe is the default destination for) on top of {@link
 * FilterRowPipeMenu}. Filter markers are always a single item. The toggle is "accept everything"
 * ({@link #BUTTON_TOGGLE_ACCEPT_EVERYTHING}).
 */
public class BasicPipeMenu extends FilterRowPipeMenu {

    public static final int BUTTON_TOGGLE_ACCEPT_EVERYTHING = 0;

    private final BasicPipeBlockEntity pipe;

    public BasicPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public BasicPipeMenu(int containerId, Inventory playerInventory, BasicPipeBlockEntity pipeBlockEntity) {
        this(ModMenus.BASIC_PIPE.get(), containerId, playerInventory, pipeBlockEntity);
    }

    /** Lets the Terminus pipe's menu reuse this one's slots and toggle under its own menu type. */
    protected BasicPipeMenu(MenuType<?> type, int containerId, Inventory playerInventory, BasicPipeBlockEntity pipeBlockEntity) {
        super(type, containerId, playerInventory, pipeBlockEntity, pipeBlockEntity.filterSlots());
        this.pipe = pipeBlockEntity;

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.acceptsEverything() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setAcceptsEverything(value != 0);
            }
        });
    }

    protected static BasicPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof BasicPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No BasicPipeBlockEntity at " + pos);
    }

    public boolean acceptsEverything() {
        return pipe.acceptsEverything();
    }

    @Override
    public int toggleButtonId() {
        return BUTTON_TOGGLE_ACCEPT_EVERYTHING;
    }

    @Override
    public boolean toggleState() {
        return acceptsEverything();
    }

    @Override
    protected ItemStack markerFor(ItemStack held) {
        return held.copyWithCount(1);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_ACCEPT_EVERYTHING) {
            pipe.setAcceptsEverything(!pipe.acceptsEverything());
            return true;
        }
        return false;
    }
}
