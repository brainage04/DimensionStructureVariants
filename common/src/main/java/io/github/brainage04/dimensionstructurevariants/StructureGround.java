package io.github.brainage04.dimensionstructurevariants;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

public final class StructureGround {
    private static final int ROLL_MASK = 0xFFFFFF;

    private static final int ROLL_RANGE = 0x1000000;

    private static final double EDGE = 4.0D;

    private static final double EDGE_WOBBLE = 3.0D;

    private static final double EDGE_SCALE = 9.0D;

    private static final double CLUMP = 4.0D;

    private static final double CLUMP_WARP = 3.0D;

    private static final double CLUMP_WARP_SCALE = 8.0D;

    private static final double FEATURE_CLEARANCE = 5.0D;

    private static final long FEATURE_SALT = 0x5D1C0FFEEL;

    private static final SimplexNoise NOISE = new SimplexNoise(new LegacyRandomSource(0x0D5BL));

    private static final int FLAGS =
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private StructureGround() {}

    public static void lay(
            final WorldGenLevel level,
            final ChunkGenerator generator,
            final StructurePalettes.Palette palette,
            final List<StructurePiece> pieces,
            final ChunkPos chunk) {
        final StructurePalettes.Choice ground = palette.ground();
        if (ground == null) {
            return;
        }
        final Holder<Feature> feature =
                palette.groundFeature() == null
                        ? null
                        : level.registryAccess()
                                .lookupOrThrow(Registries.FEATURE)
                                .get(palette.groundFeature())
                                .orElseThrow(
                                        () ->
                                                new IllegalStateException(
                                                        "Unknown ground feature "
                                                                + palette.groundFeature()));
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                double nearest = Double.MAX_VALUE;
                int nearestY = 0;
                boolean under = false;
                for (StructurePiece piece : pieces) {
                    final BoundingBox box = piece.getBoundingBox();
                    final int dx = Math.max(0, Math.max(box.minX() - x, x - box.maxX()));
                    final int dz = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
                    if (dx == 0 && dz == 0) {
                        under = true;
                        put(level, ground, cursor.set(x, box.minY(), z));
                        continue;
                    }
                    final double distance = Math.sqrt(dx * dx + dz * dz);
                    if (distance < nearest) {
                        nearest = distance;
                        nearestY = box.minY();
                    }
                }
                if (under || nearest > edge(x, z)) {
                    continue;
                }
                cursor.set(x, nearestY, z);
                if (!level.getBlockState(cursor).isAir()) {
                    continue;
                }
                if (level.getBlockState(cursor.below()).isAir()) {
                    continue;
                }
                put(level, ground, cursor);
                if (feature != null
                        && nearest >= FEATURE_CLEARANCE
                        && roll(x, nearestY, z) < palette.groundFeatureChance()) {
                    grow(level, generator, feature, cursor.above());
                }
            }
        }
    }

    private static void put(
            final WorldGenLevel level,
            final StructurePalettes.Choice ground,
            final BlockPos.MutableBlockPos pos) {
        if (!level.getBlockState(pos).isAir()) {
            return;
        }
        level.setBlock(pos, clump(ground, pos.getX(), pos.getY(), pos.getZ()), FLAGS);
    }

    private static double noise(final double x, final double z) {
        return Mth.clamp(NOISE.get(x, z), -1.0D, 1.0D);
    }

    private static double edge(final int x, final int z) {
        return EDGE + EDGE_WOBBLE * noise(x / EDGE_SCALE, z / EDGE_SCALE);
    }

    private static BlockState clump(
            final StructurePalettes.Choice ground, final int x, final int y, final int z) {
        final double warpedX = x + CLUMP_WARP * noise(x / CLUMP_WARP_SCALE, z / CLUMP_WARP_SCALE);
        final double warpedZ =
                z + CLUMP_WARP * noise((x + 517) / CLUMP_WARP_SCALE, (z - 389) / CLUMP_WARP_SCALE);
        return ground.pick(
                BlockPos.asLong(Mth.floor(warpedX / CLUMP), y, Mth.floor(warpedZ / CLUMP)));
    }

    private static float roll(final int x, final int y, final int z) {
        final long mixed = HashCommon.mix(BlockPos.asLong(x, y, z) ^ FEATURE_SALT);
        return (mixed & ROLL_MASK) / (float) ROLL_RANGE;
    }

    private static void grow(
            final WorldGenLevel level,
            final ChunkGenerator generator,
            final Holder<Feature> feature,
            final BlockPos pos) {
        final StructurePalettes.Palette previous = StructurePalettes.push(null);
        try {
            feature.value()
                    .place(
                            level,
                            generator,
                            RandomSource.create(HashCommon.mix(pos.asLong())),
                            pos);
        } finally {
            StructurePalettes.restore(previous);
        }
    }
}
