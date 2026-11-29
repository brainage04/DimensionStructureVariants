package io.github.brainage04.dimensionstructurevariants;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Floats an End city's ship at the water surface instead of at the height of the bridge that
 * carries it, ported from FloodedEnd's {@code EndShipMooring}. A ship that no mooring in reach can
 * float is not left at the bridge's height: the city is refused.
 */
final class EndShipMooring {
    static final Identifier SHIP_TEMPLATE = Identifier.withDefaultNamespace("end_city/ship");

    /** How far under the topmost water block the ship's lowest layer lies (FloodedEnd's value). */
    static final int SHIP_DRAFT = 3;

    /**
     * How far a ship may move to find water deep enough (FloodedEnd measured moorings that need 1
     * to 14 blocks). A small reach also keeps a moored ship inside the neighbourhood its city's
     * structure start was saved with.
     */
    private static final int MOORING_REACH = 48;

    private static final int MOORING_STEP = 8;

    /** Blocks of water between the seabed and the ship's keel. */
    private static final int MOORING_CLEARANCE = 2;

    /**
     * How far an iceberg's blocks lie from the origin it is placed at, in x and z: its columns run
     * from -a up to a - 1 with a at most 11 ({@code IcebergFeature.java:31,42-44}).
     */
    static final int ICEBERG_REACH = 11;

    /**
     * A block reads the biome of one of the four quart columns around it: {@code
     * BiomeManager.getBiome} starts at the quart of the block shifted by this many blocks and takes
     * that quart or the next ({@code BiomeManager.java:36-41}).
     */
    private static final int BIOME_BLEND_SHIFT = 2;

    /**
     * Where the surface rule builds the ice of a frozen ocean it reads the biome one block above
     * the topmost block ({@code MaterialSystem.java:143-145}).
     */
    private static final int SURFACE_BIOME_ABOVE_TOP = 1;

    private EndShipMooring() {}

    static boolean isShip(StructurePiece piece, StructureTemplate ship) {
        return piece instanceof TemplateStructurePiece template && template.template() == ship;
    }

    /**
     * Moves the city's ship to float at {@code waterSurfaceY}.
     *
     * @return whether every ship of the city found a mooring; when it did not, the ship still lies
     *     at the height of its bridge and the city must not be generated
     */
    static boolean moor(
            Structure.GenerationContext context, List<StructurePiece> pieces, int waterSurfaceY) {
        StructureTemplate ship = context.structureTemplateManager().getOrCreate(SHIP_TEMPLATE);
        int keelY = waterSurfaceY - SHIP_DRAFT;
        for (StructurePiece piece : pieces) {
            if (!isShip(piece, ship)) continue;
            TemplateStructurePiece template = (TemplateStructurePiece) piece;
            BlockPos current = template.templatePosition();
            Optional<BlockPos> mooring = findMooring(context, template, waterSurfaceY, keelY);
            if (mooring.isEmpty()) return false;
            BlockPos target = mooring.get();
            piece.move(
                    target.getX() - current.getX(),
                    target.getY() - current.getY(),
                    target.getZ() - current.getZ());
        }
        return true;
    }

    /**
     * Where a moved ship may end up. A chunk only places the pieces of a structure start within
     * {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks of it, so a ship pushed further than that
     * would be placed only as far as the radius reaches and stand in the world half built.
     */
    private static BoundingBox placeableArea(Structure.GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int distance = SectionPos.sectionToBlockCoord(ChunkStatus.MAX_STRUCTURE_DISTANCE);
        return new BoundingBox(
                chunk.getMinBlockX() - distance,
                context.heightAccessor().getMinY(),
                chunk.getMinBlockZ() - distance,
                chunk.getMaxBlockX() + distance,
                context.heightAccessor().getMaxY(),
                chunk.getMaxBlockZ() + distance);
    }

    private static boolean inside(BoundingBox area, BoundingBox box) {
        return box.minX() >= area.minX()
                && box.maxX() <= area.maxX()
                && box.minZ() >= area.minZ()
                && box.maxZ() <= area.maxZ();
    }

    private static Optional<BlockPos> findMooring(
            Structure.GenerationContext context,
            TemplateStructurePiece ship,
            int waterSurfaceY,
            int keelY) {
        BlockPos origin = ship.templatePosition();
        BoundingBox hull = ship.getBoundingBox();
        BoundingBox area = placeableArea(context);
        Long2IntOpenHashMap seabed = new Long2IntOpenHashMap();
        seabed.defaultReturnValue(Integer.MIN_VALUE);
        FrozenOceans frozenOceans = new FrozenOceans(context.biomeResolver(), waterSurfaceY);
        for (int reach = 0; reach <= MOORING_REACH; reach += MOORING_STEP) {
            for (int dz = -reach; dz <= reach; dz += MOORING_STEP) {
                for (int dx = -reach; dx <= reach; dx += MOORING_STEP) {
                    if (reach > 0 && Math.abs(dx) != reach && Math.abs(dz) != reach) continue;
                    BoundingBox moved = hull.moved(dx, 0, dz);
                    if (inside(area, moved)
                            && floats(context, seabed, moved, keelY)
                            && !frozenOceans.touches(moved)) {
                        return Optional.of(origin.offset(dx, keelY - origin.getY(), dz));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean floats(
            Structure.GenerationContext context,
            Long2IntOpenHashMap seabed,
            BoundingBox hull,
            int keelY) {
        for (int x = hull.minX(); x <= hull.maxX(); x++) {
            for (int z = hull.minZ(); z <= hull.maxZ(); z++) {
                if (seabed(context, seabed, x, z) > keelY - MOORING_CLEARANCE) return false;
            }
        }
        return true;
    }

    private static int seabed(
            Structure.GenerationContext context, Long2IntOpenHashMap seabed, int x, int z) {
        long key = BlockPos.asLong(x, 0, z);
        int height = seabed.get(key);
        if (height == Integer.MIN_VALUE) {
            height =
                    context.chunkGenerator()
                            .getFirstOccupiedHeight(
                                    x,
                                    z,
                                    Heightmap.Types.OCEAN_FLOOR_WG,
                                    context.heightAccessor(),
                                    context.randomState());
            seabed.put(key, height);
        }
        return height;
    }

    /**
     * Whether ice of a frozen ocean can lie in a hull's box. The surface rule replaces water and
     * air in the columns of a frozen ocean with packed ice where its iceberg noise says so ({@code
     * MaterialSystem.java:193-194,305-320}), and the iceberg feature, which vanilla's frozen oceans
     * carry and which runs before the city is placed, builds an iceberg that reaches {@link
     * #ICEBERG_REACH} blocks from its origin ({@code OverworldBiomes.java:442}). A ship template
     * overwrites what is in its box, so a hull there would stand cut into ice. A hull whose box,
     * grown by that reach, reads no frozen ocean biome has no ice in it.
     */
    private static final class FrozenOceans {
        private final BiomeResolver biomes;
        private final int lowerQuartY;
        private final Long2BooleanOpenHashMap frozenByQuart = new Long2BooleanOpenHashMap();

        FrozenOceans(BiomeResolver biomes, int waterSurfaceY) {
            this.biomes = biomes;
            int surfaceBiomeY = waterSurfaceY + SURFACE_BIOME_ABOVE_TOP;
            this.lowerQuartY = QuartPos.fromBlock(surfaceBiomeY - BIOME_BLEND_SHIFT);
        }

        boolean touches(BoundingBox hull) {
            int minQuartX = QuartPos.fromBlock(hull.minX() - ICEBERG_REACH - BIOME_BLEND_SHIFT);
            int maxQuartX = QuartPos.fromBlock(hull.maxX() + ICEBERG_REACH - BIOME_BLEND_SHIFT) + 1;
            int minQuartZ = QuartPos.fromBlock(hull.minZ() - ICEBERG_REACH - BIOME_BLEND_SHIFT);
            int maxQuartZ = QuartPos.fromBlock(hull.maxZ() + ICEBERG_REACH - BIOME_BLEND_SHIFT) + 1;
            for (int quartZ = minQuartZ; quartZ <= maxQuartZ; quartZ++) {
                for (int quartX = minQuartX; quartX <= maxQuartX; quartX++) {
                    if (isFrozen(quartX, lowerQuartY, quartZ)
                            || isFrozen(quartX, lowerQuartY + 1, quartZ)) {
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean isFrozen(int quartX, int quartY, int quartZ) {
            long key = BlockPos.asLong(quartX, quartY, quartZ);
            if (frozenByQuart.containsKey(key)) return frozenByQuart.get(key);
            var biome = biomes.getNoiseBiome(quartX, quartY, quartZ);
            boolean frozen = biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN);
            frozenByQuart.put(key, frozen);
            return frozen;
        }
    }
}
