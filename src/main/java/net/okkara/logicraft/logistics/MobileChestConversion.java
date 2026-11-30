package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.registry.ModItems;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The animation that turns a Crafting Table into a Mobile Crafting Grid: two glowing strands spiral up, then the table bursts. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class MobileChestConversion {

    private static final int DURATION = 36;
    private static final List<Conversion> ACTIVE = new ArrayList<>();

    private MobileChestConversion() {
    }

    private static final class Conversion {
        final ResourceKey<Level> dimension;
        final BlockPos pos;
        int age;

        Conversion(ResourceKey<Level> dimension, BlockPos pos) {
            this.dimension = dimension;
            this.pos = pos;
        }
    }

    public static boolean isActive(Level level, BlockPos pos) {
        return ACTIVE.stream().anyMatch(c -> c.dimension == level.dimension() && c.pos.equals(pos));
    }

    public static void start(ServerLevel level, BlockPos pos) {
        ACTIVE.add(new Conversion(level.dimension(), pos.immutable()));
        level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (Iterator<Conversion> it = ACTIVE.iterator(); it.hasNext(); ) {
            Conversion conversion = it.next();
            ServerLevel level = event.getServer().getLevel(conversion.dimension);
            if (level == null) {
                it.remove();
                continue;
            }
            if (conversion.age++ >= DURATION) {
                finish(level, conversion.pos);
                it.remove();
            } else {
                step(level, conversion.pos, conversion.age);
            }
        }
    }

    private static void step(ServerLevel level, BlockPos pos, int age) {
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        double progress = age / (double) DURATION;
        double radius = 1.1 - 0.6 * progress;
        double angle = age * 0.55;
        double y = pos.getY() + progress * 1.6;
        for (int strand = 0; strand < 2; strand++) {
            double a = angle + strand * Math.PI;
            level.sendParticles(ParticleTypes.END_ROD, cx + Math.cos(a) * radius, y, cz + Math.sin(a) * radius, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(ParticleTypes.ENCHANT, cx + Math.cos(a) * radius, y + 0.2, cz + Math.sin(a) * radius, 2, 0.1, 0.1, 0.1, 0.0);
        }
        level.sendParticles(ParticleTypes.ENCHANT, cx, pos.getY() + 1.6, cz, 3, 0.4, 0.2, 0.4, 0.8);
        if (age % 6 == 0) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, (float) (0.7 + progress * 0.9));
        }
    }

    private static void finish(ServerLevel level, BlockPos pos) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.6;
        double cz = pos.getZ() + 0.5;
        if (level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) {
            level.destroyBlock(pos, false);
        }
        level.sendParticles(ParticleTypes.FLASH, cx, cy, cz, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.FIREWORK, cx, cy, cz, 40, 0.1, 0.1, 0.1, 0.25);
        level.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, 25, 0.1, 0.1, 0.1, 0.18);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, cx, cy, cz, 12, 0.4, 0.3, 0.4, 0.0);
        level.playSound(null, pos, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 1.0F, 1.1F);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6F, 1.3F);
        ItemEntity drop = new ItemEntity(level, cx, cy, cz, new ItemStack(ModItems.MOBILE_CRAFTING_GRID.get()));
        drop.setDeltaMovement(0.0, 0.3, 0.0);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
    }
}
