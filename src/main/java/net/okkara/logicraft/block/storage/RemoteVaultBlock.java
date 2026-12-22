package net.okkara.logicraft.block.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.storage.RemoteVaultBlockEntity;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;
import net.okkara.logicraft.menu.RemoteVaultMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.List;

/** A Storage Vault with a Remote Key Card slot: cards linked to it open it from a Remote Chest anywhere. Otherwise it behaves like any vault. */
public class RemoteVaultBlock extends StorageVaultBlock {

    public RemoteVaultBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RemoteVaultBlockEntity(pos, state);
    }

    @Override
    protected BlockEntityType<? extends StorageVaultBlockEntity> vaultType() {
        return ModBlockEntities.REMOTE_VAULT.get();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RemoteVaultBlockEntity vault && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(vault, (RegistryFriendlyByteBuf buf) -> RemoteVaultMenu.writeBlockData(buf, pos, vault.linkAccess().ownerName()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Purple flecks drift around inside the glass, like a nether portal's. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) != 0) {
            return;
        }
        double x = pos.getX() + 0.15 + random.nextDouble() * 0.7;
        double y = pos.getY() + 0.15 + random.nextDouble() * 0.65;
        double z = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
        level.addParticle(ParticleTypes.PORTAL, x, y, z,
                (random.nextDouble() - 0.5) * 0.3, (random.nextDouble() - 0.5) * 0.3, (random.nextDouble() - 0.5) * 0.3);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player && level.getBlockEntity(pos) instanceof RemoteVaultBlockEntity vault) {
            vault.linkAccess().claim(player);
            vault.setChanged();
        }
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof RemoteVaultBlockEntity vault && !vault.stampKey().isEmpty()) {
            drops.add(vault.stampKey().copy());
        }
        return drops;
    }
}
