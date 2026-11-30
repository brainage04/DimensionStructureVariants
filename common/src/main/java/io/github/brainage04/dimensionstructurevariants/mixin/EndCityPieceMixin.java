package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.dimensionstructurevariants.ShipIceGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import org.spongepowered.asm.mixin.Mixin;

/**
 * An End city piece's data marker is a structure block, which the placement skips, so the cell
 * keeps what the terrain held there ({@code EndCityPieces.java:385-386,406-427}): air in the End,
 * and ice where the surface rule of a frozen ocean built an iceberg through the ship's box. Ice in
 * a marker cell becomes air before the marker acts, so a shulker or an item frame stands in air.
 */
@Mixin(EndCityPieces.EndCityPiece.class)
abstract class EndCityPieceMixin {
    @WrapMethod(method = "handleDataMarker")
    private void dimensionstructurevariants$clearIce(
            String markerId,
            BlockPos position,
            ServerLevelAccessor level,
            RandomSource random,
            BoundingBox chunkBB,
            Operation<Void> original) {
        if (chunkBB.isInside(position)
                && ShipIceGuard.isVanillaIce(level.getBlockState(position))) {
            level.setBlock(position, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        original.call(markerId, position, level, random, chunkBB);
    }
}
