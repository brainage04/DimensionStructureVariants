package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.brainage04.dimensionstructurevariants.StructurePalettes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StructurePiece.class)
abstract class StructurePieceMixin {
    @ModifyExpressionValue(
            method = "placeBlock",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/levelgen/structure/StructurePiece;"
                                            + "getWorldPos(III)Lnet/minecraft/core/BlockPos$MutableBlockPos;"))
    private BlockPos.MutableBlockPos dimensionstructurevariants$surfaceSupport(
            BlockPos.MutableBlockPos pos, @Local(argsOnly = true) BlockState state) {
        StructurePalettes.recordSurfaceSupport(state, pos);
        return pos;
    }
}
