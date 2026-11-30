package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.pipe.ExtractorPipeBlockEntity;
import net.okkara.logicraft.registry.ModMenus;

/**
 * A row of nine phantom slots (what this pipe extracts, or with the toggle on, never extracts) on
 * top of {@link FilterRowPipeMenu}. Filter markers are always a single item. The toggle is
 * "blacklist" ({@link #BUTTON_TOGGLE_BLACKLIST}).
 */
public class ExtractorPipeMenu extends FilterRowPipeMenu {

    public static final int BUTTON_TOGGLE_BLACKLIST = 0;

    private final ExtractorPipeBlockEntity pipe;

    public ExtractorPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public ExtractorPipeMenu(int containerId, Inventory playerInventory, ExtractorPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.EXTRACTOR_PIPE.get(), containerId, playerInventory, pipeBlockEntity, pipeBlockEntity.filterSlots());
        this.pipe = pipeBlockEntity;

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.isBlacklist() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setBlacklist(value != 0);
            }
        });
    }

    private static ExtractorPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof ExtractorPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No ExtractorPipeBlockEntity at " + pos);
    }

    public boolean isBlacklist() {
        return pipe.isBlacklist();
    }

    @Override
    public int toggleButtonId() {
        return BUTTON_TOGGLE_BLACKLIST;
    }

    @Override
    public boolean toggleState() {
        return isBlacklist();
    }

    @Override
    protected ItemStack markerFor(ItemStack held) {
        return held.copyWithCount(1);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_BLACKLIST) {
            pipe.setBlacklist(!pipe.isBlacklist());
            return true;
        }
        return false;
    }
}
