package net.okkara.logiflow.block.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;

import javax.annotation.Nullable;

/**
 * A small persistent chest (the "buffer") plus a 3x3 crafting grid that survives closing the
 * screen — unlike a vanilla Crafting Table, whose grid is thrown away the moment you close it.
 * Attaching a Withdraw pipe to it (same single-inventory-side mechanism as any other pipe) feeds
 * withdrawn items straight into the buffer, and also surfaces that pipe's search/withdraw UI
 * directly inside this block's own screen — see {@code ImprovedCraftingGridMenu}.
 */
public class ImprovedCraftingGridBlock extends Block implements EntityBlock {

    public ImprovedCraftingGridBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ImprovedCraftingGridBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ImprovedCraftingGridBlockEntity terminal
                && player instanceof ServerPlayer serverPlayer) {
            BlockPos withdrawPipePos = terminal.findAttachedWithdrawPipe();
            NetworkHooks.openScreen(serverPlayer, terminal, buf -> {
                buf.writeBlockPos(pos);
                buf.writeNullable(withdrawPipePos, (b, p) -> b.writeBlockPos(p));
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * The grid and buffer hold real player items (unlike a plain pipe), so breaking this block
     * must drop them explicitly — there's no {@link net.minecraft.world.Container} backing both
     * at once for vanilla's usual single drop-contents call to handle.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof ImprovedCraftingGridBlockEntity terminal) {
                Containers.dropContents(level, pos, terminal.craftingGrid());
                for (int slot = 0; slot < terminal.buffer().getSlots(); slot++) {
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), terminal.buffer().getStackInSlot(slot));
                }
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), terminal.insertSlot().getStackInSlot(0));
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }
}
