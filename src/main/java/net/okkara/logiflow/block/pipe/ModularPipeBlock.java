package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;
import net.okkara.logiflow.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logiflow.item.module.ModuleType;
import net.okkara.logiflow.item.module.PipeModuleItem;

import javax.annotation.Nullable;

/**
 * One tier of Modular Pipe — a pipe with {@code moduleSlotCount} slots, each independently
 * running whatever {@link PipeModuleItem} is plugged into it, so a single block can combine
 * several basic pipe types' jobs at once (e.g. a Request module and a Supply module together).
 * Right-clicking with a module in hand plugs it into the first empty slot; right-clicking with an
 * empty hand (or anything that isn't a module) opens the management GUI instead.
 */
public class ModularPipeBlock extends PipeBlock {

    private final int moduleSlotCount;

    public ModularPipeBlock(BlockBehaviour.Properties properties, int moduleSlotCount) {
        super(properties);
        this.moduleSlotCount = moduleSlotCount;
        registerDefaultState(defaultBlockState()
                .setValue(CONNECTION_STATUS, 0).setValue(SOCKET, Socket.NONE).setValue(SOCKET_EXTENDED, false));
    }

    public int moduleSlotCount() {
        return moduleSlotCount;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONNECTION_STATUS, SOCKET, SOCKET_EXTENDED);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    /**
     * No direct Power Controller attachment — adding the power-socket pair of properties
     * multiplies a pipe's blockstate permutation count 14x (confirmed the hard way: baking four
     * tiers' worth of models at Supply Pipe's property count on top of the existing blocks ran the
     * client out of heap during the very first resource reload). A network still needs at least
     * one Supply Pipe or other controller-capable block to bring power in; a Modular Pipe can carry
     * a Supply module to act as a supply endpoint once power is already in the network, just not
     * be the entry point for it.
     */
    @Override
    public boolean supportsControllerAttachment() {
        return false;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ModularPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return (lvl, pos, st, be) -> {
            if (be instanceof ModularPipeBlockEntity modular) {
                modular.tick();
            }
        };
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult priorityResult = super.use(state, level, pos, player, hand, hit);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe)
                || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof PipeModuleItem) {
            if (pipe.insertModule(held)) {
                if (!player.isCreative()) {
                    held.shrink(1);
                }
            } else {
                player.displayClientMessage(Component.translatable("gui.logiflow.modular_pipe.no_empty_slot"), true);
            }
            return InteractionResult.sidedSuccess(false);
        }

        NetworkHooks.openScreen(serverPlayer, pipe, buf -> {
            buf.writeBlockPos(pos);
            buf.writeBoolean(pipe.hasModule(ModuleType.WITHDRAW));
        });
        return InteractionResult.sidedSuccess(false);
    }
}
