package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.brainage04.dimensionstructurevariants.StructureGround;
import io.github.brainage04.dimensionstructurevariants.StructurePalettes;
import io.github.brainage04.dimensionstructurevariants.StructureVines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StructureStart.class)
abstract class StructureStartMixin {
    @Shadow
    public abstract Structure getStructure();

    @Shadow
    public abstract BoundingBox getBoundingBox();

    @Shadow
    public abstract java.util.List<StructurePiece> getPieces();

    @WrapMethod(method = "placeInChunk")
    private void placeInChunk$placeWithPalette(
            final WorldGenLevel level,
            final StructureManager structures,
            final ChunkGenerator generator,
            final RandomSource random,
            final BoundingBox bounds,
            final ChunkPos chunk,
            final Operation<Void> original) {
        // The start's own centre picks the biome, so every chunk of one structure gets one palette.
        final BlockPos centre = this.getBoundingBox().getCenter();
        final StructurePalettes.Palette palette =
                StructurePalettes.palette(level, this.getStructure(), centre);
        final StructurePalettes.Palette previous = StructurePalettes.push(palette);
        final StructurePalettes.SurfaceWrites previousSurfaces =
                StructurePalettes.pushSurfaceWrites(palette, chunk);
        try {
            if (palette != null) {
                StructureGround.lay(level, generator, palette, this.getPieces(), chunk);
            }
            original.call(level, structures, generator, random, bounds, chunk);
            if (palette != null) {
                palette.finishSurfaces(level);
            }
            if (palette != null) {
                StructureVines.grow(level, palette, this.getPieces(), chunk);
            }
        } finally {
            StructurePalettes.restoreSurfaceWrites(previousSurfaces);
            StructurePalettes.restore(previous);
        }
    }

    /**
     * Names the piece being placed, so a palette can give one role a different block in the pieces
     * it names. {@code placeInChunk} calls each piece's {@code postProcess} in turn ({@code
     * StructureStart.java:93-97}), which is where a piece writes its blocks.
     */
    @WrapOperation(
            method = "placeInChunk",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/levelgen/structure/StructurePiece;"
                                            + "postProcess(Lnet/minecraft/world/level/WorldGenLevel;"
                                            + "Lnet/minecraft/world/level/StructureManager;"
                                            + "Lnet/minecraft/world/level/chunk/ChunkGenerator;"
                                            + "Lnet/minecraft/util/RandomSource;"
                                            + "Lnet/minecraft/world/level/levelgen/structure/BoundingBox;"
                                            + "Lnet/minecraft/world/level/ChunkPos;"
                                            + "Lnet/minecraft/core/BlockPos;)V"))
    private void placeInChunk$placeWithPiece(
            final StructurePiece piece,
            final WorldGenLevel level,
            final StructureManager structures,
            final ChunkGenerator generator,
            final RandomSource random,
            final BoundingBox bounds,
            final ChunkPos chunk,
            final BlockPos pivot,
            final Operation<Void> original) {
        final Identifier id = BuiltInRegistries.STRUCTURE_PIECE.getKey(piece.getType());
        Identifier template = null;
        if (StructurePalettes.collectingSurfaces()) {
            if (piece instanceof TemplateStructurePiece) {
                template =
                        ((ITemplateStructurePieceAccess) piece)
                                .dimensionstructurevariants$templateLocation();
            } else if (piece instanceof PoolElementStructurePiece pool
                    && pool.getElement() instanceof SinglePoolElement single) {
                template =
                        ((ISinglePoolElementAccess) single)
                                .dimensionstructurevariants$template()
                                .left()
                                .orElse(null);
            }
        }
        final boolean previousRoof = StructurePalettes.pushRoofTemplate(template);
        final Identifier previous = StructurePalettes.pushPiece(id);
        try {
            original.call(piece, level, structures, generator, random, bounds, chunk, pivot);
        } finally {
            StructurePalettes.restoreRoofTemplate(previousRoof);
            StructurePalettes.restorePiece(previous);
        }
    }
}
