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
import org.spongepowered.asm.mixin.Unique;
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
            method = "setIcebergBlock",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/levelgen/feature/IcebergFeature;"
                                            + "setBlock(Lnet/minecraft/world/level/LevelWriter;"
                                            + "Lnet/minecraft/core/BlockPos;"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void setIcebergBlock$skipShips(
            final IcebergFeature instance,
            final LevelWriter level,
            final BlockPos pos,
            final BlockState state,
            final Operation<Void> original) {
        this.dimensionstructurevariants$skipShips(instance, level, pos, state, original);
    }

    @WrapOperation(
            method = "smooth",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/levelgen/feature/IcebergFeature;"
                                            + "setBlock(Lnet/minecraft/world/level/LevelWriter;"
                                            + "Lnet/minecraft/core/BlockPos;"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void smooth$skipShips(
            final IcebergFeature instance,
            final LevelWriter level,
            final BlockPos pos,
            final BlockState state,
            final Operation<Void> original) {
        this.dimensionstructurevariants$skipShips(instance, level, pos, state, original);
    }

    @WrapOperation(
            method = "carve",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/levelgen/feature/IcebergFeature;"
                                            + "setBlock(Lnet/minecraft/world/level/LevelWriter;"
                                            + "Lnet/minecraft/core/BlockPos;"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void carve$skipShips(
            final IcebergFeature instance,
            final LevelWriter level,
            final BlockPos pos,
            final BlockState state,
            final Operation<Void> original) {
        this.dimensionstructurevariants$skipShips(instance, level, pos, state, original);
    }

    @WrapOperation(
            method = "removeFloatingSnowLayer",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/levelgen/feature/IcebergFeature;"
                                            + "setBlock(Lnet/minecraft/world/level/LevelWriter;"
                                            + "Lnet/minecraft/core/BlockPos;"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void removeFloatingSnowLayer$skipShips(
            final IcebergFeature instance,
            final LevelWriter level,
            final BlockPos pos,
            final BlockState state,
            final Operation<Void> original) {
        this.dimensionstructurevariants$skipShips(instance, level, pos, state, original);
    }

    @Unique
    private void dimensionstructurevariants$skipShips(
            final IcebergFeature instance,
            final LevelWriter level,
            final BlockPos pos,
            final BlockState state,
            final Operation<Void> original) {
        if (ShipIceGuard.blocks(pos)) {
            return;
        }
        original.call(instance, level, pos, state);
    }
}
