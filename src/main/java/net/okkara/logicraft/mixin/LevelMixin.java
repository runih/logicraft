package net.okkara.logicraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.okkara.logicraft.profiling.ChunkProfiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets {@link ChunkProfiler} time the block entities in watched chunks. */
@Mixin(Level.class)
public abstract class LevelMixin {

    @WrapOperation(method = "tickBlockEntities",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/TickingBlockEntity;tick()V"))
    private void logicraft$timeBlockEntity(TickingBlockEntity ticking, Operation<Void> original) {
        Level level = (Level) (Object) this;
        if (level.isClientSide || !ChunkProfiler.active()
                || !ChunkProfiler.isWatched(level, net.minecraft.world.level.ChunkPos.asLong(ticking.getPos()))) {
            original.call(ticking);
            return;
        }
        long start = System.nanoTime();
        try {
            original.call(ticking);
        } finally {
            ChunkProfiler.record(level, ticking.getPos(), ticking.getType(), true, System.nanoTime() - start);
        }
    }
}
