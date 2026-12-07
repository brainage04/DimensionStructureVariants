package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.brainage04.dimensionstructurevariants.ShipIceGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.IcebergFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * An iceberg writes nothing into the box of an End city's ship ({@link ShipIceGuard}). Every block
 * it sets goes through {@code Feature.setBlock}: the body ({@code setIcebergBlock}), the smoothing
 * that turns hanging ice into air and clears the block above it ({@code smooth}), the cut-out
 * ({@code carve}) and the floating snow ({@code removeFloatingSnowLayer}).
 */
@Mixin(IcebergFeature.class)
abstract class IcebergFeatureMixin {
    @WrapMethod(method = "place")
    private boolean dimensionstructurevariants$guardShips(
            WorldGenLevel level,
            ChunkGenerator generator,
            RandomSource random,
            BlockPos origin,
            Operation<Boolean> original) {
        ShipIceGuard.Placement previous = ShipIceGuard.push(level, origin);
        try {
            return original.call(level, generator, random, origin);
        } finally {
            ShipIceGuard.restore(previous);
        }
    }

    @WrapOperation(
            method = {"setIcebergBlock", "smooth", "carve", "removeFloatingSnowLayer"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/levelgen/feature/IcebergFeature;"
                                            + "setBlock(Lnet/minecraft/world/level/LevelWriter;"
                                            + "Lnet/minecraft/core/BlockPos;"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void dimensionstructurevariants$skipShips(
            IcebergFeature instance,
            LevelWriter level,
            BlockPos pos,
            BlockState state,
            Operation<Void> original) {
        if (ShipIceGuard.blocks(pos)) return;
        original.call(instance, level, pos, state);
    }
}
