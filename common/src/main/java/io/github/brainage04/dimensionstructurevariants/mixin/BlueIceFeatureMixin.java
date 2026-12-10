package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.brainage04.dimensionstructurevariants.ShipIceGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.BlueIceFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Blue ice writes nothing into the box of an End city's ship ({@link ShipIceGuard}). It spreads
 * into air next to blue ice ({@code BlueIceFeature.java:45-64}), which the box is full of.
 */
@Mixin(BlueIceFeature.class)
abstract class BlueIceFeatureMixin {
    @WrapMethod(method = "place")
    private boolean place$guardShips(
            final WorldGenLevel level,
            final ChunkGenerator generator,
            final RandomSource random,
            final BlockPos origin,
            final Operation<Boolean> original) {
        final ShipIceGuard.Placement previous = ShipIceGuard.push(level, origin);
        try {
            return original.call(level, generator, random, origin);
        } finally {
            ShipIceGuard.restore(previous);
        }
    }

    @WrapOperation(
            method = "place",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/WorldGenLevel;"
                                            + "setBlock(Lnet/minecraft/core/BlockPos;"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean place$skipShips(
            final WorldGenLevel level,
            final BlockPos pos,
            final BlockState state,
            final int flags,
            final Operation<Boolean> original) {
        return !ShipIceGuard.blocks(pos) && original.call(level, pos, state, flags);
    }
}
