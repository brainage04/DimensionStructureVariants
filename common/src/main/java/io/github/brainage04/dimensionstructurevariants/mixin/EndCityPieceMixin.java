package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.dimensionstructurevariants.EndShipMooring;
import io.github.brainage04.dimensionstructurevariants.ShipIceGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import org.spongepowered.asm.mixin.Mixin;

// Placement skips structure-block markers (EndCityPieces.java:385-386,406-427), leaving
// frozen-ocean ice in ship marker cells.
@Mixin(EndCityPieces.EndCityPiece.class)
abstract class EndCityPieceMixin {
    @WrapMethod(method = "handleDataMarker")
    private void handleDataMarker$clearIce(
            final String markerId,
            final BlockPos position,
            final ServerLevelAccessor level,
            final RandomSource random,
            final BoundingBox chunkBB,
            final Operation<Void> original) {
        if (EndShipMooring.isShip((StructurePiece) (Object) this)
                && chunkBB.isInside(position)
                && ShipIceGuard.isVanillaIce(level.getBlockState(position))) {
            level.setBlock(position, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        original.call(markerId, position, level, random, chunkBB);
    }
}
