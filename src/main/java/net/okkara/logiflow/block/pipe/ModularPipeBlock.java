package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.PipeBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logiflow.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logiflow.item.module.ModuleType;
import net.okkara.logiflow.item.module.PipeModuleItem;

import javax.annotation.Nullable;

/**
 * One tier of Modular Pipe — a pipe with {@code moduleSlotCount} slots, each independently
 * running whatever {@link PipeModuleItem} is plugged into it, so a single block can combine
 * several basic pipe types' jobs at once (e.g. a Request module and a Supply module together).
 * Right-clicking with a module in hand plugs it into the first empty slot; right-clicking with an
 * empty hand (or anything that isn't a module) opens the management GUI instead. The socket facade
 * and per-arm link-diode are block-entity-driven, not blockstate properties — see {@link
 * net.okkara.logiflow.client.PowerConduitRenderer} — to avoid multiplying this block's state count
 * across all four mk tiers. {@link #POWERED} is the one cheap boolean kept in blockstate, purely
 * because light emission can only ever read blockstate.
 */
public class ModularPipeBlock extends RoutingPipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    private final int moduleSlotCount;
    private final String facadeModelPrefix;

    public ModularPipeBlock(BlockBehaviour.Properties properties, int moduleSlotCount, String facadeModelPrefix) {
        super(properties);
        this.moduleSlotCount = moduleSlotCount;
        this.facadeModelPrefix = facadeModelPrefix;
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    public int moduleSlotCount() {
        return moduleSlotCount;
    }

    @Override
    public String facadeModelPrefix() {
        return facadeModelPrefix;
    }

    /** Bypasses Connection/Routing's own rendering-only properties — see {@link PipeBlock#addCoreStateProperties}. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        addCoreStateProperties(builder);
        builder.add(POWERED);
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

    @Override
    protected boolean linksToPowerConverter() {
        return true;
    }

    @Override
    public boolean supportsPriority() {
        return true;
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
    public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (supportsPriority() && player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
            if (!level.isClientSide) {
                int newPriority = pipeBE.cyclePriority();
                player.displayClientMessage(Component.translatable("gui.logiflow.pipe.priority", newPriority), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe)
                || !(player instanceof ServerPlayer)) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(stack.getItem() instanceof PipeModuleItem)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (pipe.insertModule(stack)) {
            if (!player.isCreative()) {
                stack.shrink(1);
            }
        } else {
            player.displayClientMessage(Component.translatable("gui.logiflow.modular_pipe.no_empty_slot"), true);
        }
        return ItemInteractionResult.sidedSuccess(false);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe)
                || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        serverPlayer.openMenu(pipe, buf -> {
            buf.writeBlockPos(pos);
            buf.writeBoolean(pipe.hasModule(ModuleType.WITHDRAW));
        });
        return InteractionResult.sidedSuccess(false);
    }
}
