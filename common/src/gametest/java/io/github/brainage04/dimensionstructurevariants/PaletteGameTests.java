package io.github.brainage04.dimensionstructurevariants;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Runs the production palette tables and placement mixins on both loaders. */
public final class PaletteGameTests {
    private static final int SNOWY_SNOW_PERCENT = 5;
    private static final int SNOWY_BLUE_PERCENT = 5;
    private static final int SNOWY_PACKED_PERCENT = 100 - SNOWY_SNOW_PERCENT - SNOWY_BLUE_PERCENT;
    private static final int SNOWY_ACCENT_BLUE_PERCENT = 100 - SNOWY_SNOW_PERCENT;

    /** A bridge piece's wall blocks are mostly blue ice; its rails are packed ice. */
    private static final int ACCENT_PIECE_MIN_BLUE_PERCENT = 50;

    private static final int MIN_FORTRESS_WALL_VARIANTS = 3;

    /** Fewer vines than this on a whole jungle fortress would not be "here and there". */
    private static final int MIN_JUNGLE_VINES = 20;

    private PaletteGameTests() {}

    public static void fenceConnectionsSurviveWallConversion(GameTestHelper helper) {
        for (int mask = 0; mask < 16; mask++) {
            boolean north = (mask & 1) != 0;
            boolean east = (mask & 2) != 0;
            boolean south = (mask & 4) != 0;
            boolean west = (mask & 8) != 0;
            BlockState expected =
                    Blocks.IRON_BARS
                            .defaultBlockState()
                            .setValue(BlockStateProperties.NORTH, north)
                            .setValue(BlockStateProperties.EAST, east)
                            .setValue(BlockStateProperties.SOUTH, south)
                            .setValue(BlockStateProperties.WEST, west);
            BlockState fence =
                    Blocks.OAK_FENCE
                            .defaultBlockState()
                            .setValue(BlockStateProperties.NORTH, north)
                            .setValue(BlockStateProperties.EAST, east)
                            .setValue(BlockStateProperties.SOUTH, south)
                            .setValue(BlockStateProperties.WEST, west)
                            .setValue(BlockStateProperties.WATERLOGGED, true);
            assertRemap(
                    helper,
                    "village_end",
                    Biomes.END_HIGHLANDS,
                    fence,
                    expected.setValue(BlockStateProperties.WATERLOGGED, true));
            BlockState netherFence =
                    Blocks.NETHER_BRICK_FENCE
                            .defaultBlockState()
                            .setValue(BlockStateProperties.NORTH, north)
                            .setValue(BlockStateProperties.EAST, east)
                            .setValue(BlockStateProperties.SOUTH, south)
                            .setValue(BlockStateProperties.WEST, west);
            assertRemap(helper, "fortress_end", Biomes.END_HIGHLANDS, netherFence, expected);
        }
        helper.succeed();
    }

    private static final int WALL_SAMPLE_SIZE = 16;

    /**
     * Every palette of every variant, in every biome, turns each vanilla wall and fence into no
     * wall: a fence only where it matches the palette (nether brick fence where the bricks are
     * nether bricks, a wooden fence where the planks are the same wood) and iron bars or a block
     * that is neither wall nor fence elsewhere. Weighted roles are sampled over positions.
     */
    public static void noPaletteBlockIsAWall(GameTestHelper helper) {
        Registry<Biome> biomes = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        Registry<Structure> structures =
                helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE);
        Set<StructurePalettes.Palette> seen = new HashSet<>();
        List<String> problems = new ArrayList<>();
        int variants = 0;
        for (Identifier id : structures.keySet()) {
            if (!id.getNamespace().equals(DimensionStructureVariants.MOD_ID)) continue;
            variants++;
            for (Holder.Reference<Biome> biome : biomes.listElements().toList()) {
                StructurePalettes.Palette palette = StructurePalettes.palette(id, biome);
                if (palette == null || !seen.add(palette)) continue;
                String label = id + " in " + biome.key().identifier();
                checkWallsAndFences(label, palette, problems);
                for (Block wall : placedWalls(id.getPath())) {
                    if (palette.remap(wall.defaultBlockState(), BlockPos.ZERO).is(wall)) {
                        problems.add(label + ": the vanilla " + wall + " is not remapped");
                    }
                }
            }
        }
        helper.assertTrue(variants > 0, "No structure variant is registered");
        helper.assertTrue(
                problems.isEmpty(), "Palettes place walls or mismatched fences: " + problems);
        helper.succeed();
    }

    private static void checkWallsAndFences(
            String label, StructurePalettes.Palette palette, List<String> problems) {
        BlockPos origin = BlockPos.ZERO;
        BlockState planks = palette.remap(Blocks.OAK_PLANKS.defaultBlockState(), origin);
        String wood =
                planks.is(Blocks.OAK_PLANKS)
                        ? null
                        : BuiltInRegistries.BLOCK.getKey(planks.getBlock()).getPath();
        BlockState brick = palette.remap(Blocks.COBBLESTONE.defaultBlockState(), origin);
        if (brick.is(Blocks.COBBLESTONE)) {
            brick = palette.remap(Blocks.NETHER_BRICKS.defaultBlockState(), origin);
        }
        boolean netherBrick = brick.is(Blocks.NETHER_BRICKS);
        for (Block source : BuiltInRegistries.BLOCK) {
            BlockState sourceState = source.defaultBlockState();
            if (!sourceState.is(BlockTags.WALLS) && !sourceState.is(BlockTags.FENCES)) continue;
            for (BlockState state : source.getStateDefinition().getPossibleStates()) {
                for (int x = 0; x < WALL_SAMPLE_SIZE; x++) {
                    for (int z = 0; z < WALL_SAMPLE_SIZE; z++) {
                        BlockState result = palette.remap(state, new BlockPos(x, 0, z));
                        if (result == state) continue;
                        String problem = fenceProblem(result, wood, netherBrick);
                        if (problem != null) {
                            problems.add(label + ": " + state + " -> " + result + " " + problem);
                            return;
                        }
                    }
                }
            }
        }
    }

    /**
     * The vanilla walls the structure's templates place: the village's cobblestone walls and the
     * bastion's blackstone walls. A palette that does not map one leaves it standing.
     */
    private static List<Block> placedWalls(String variant) {
        if (variant.startsWith("village")) {
            return List.of(Blocks.COBBLESTONE_WALL, Blocks.MOSSY_COBBLESTONE_WALL);
        }
        if (variant.startsWith("bastion")) {
            return List.of(
                    Blocks.BLACKSTONE_WALL,
                    Blocks.POLISHED_BLACKSTONE_WALL,
                    Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
        }
        return List.of();
    }

    /** What is wrong with {@code result} standing for a wall or a fence, or null. */
    private static String fenceProblem(BlockState result, String wood, boolean netherBrick) {
        if (result.is(BlockTags.WALLS)) return "is a wall";
        if (!result.is(BlockTags.FENCES)) return null;
        if (result.is(Blocks.NETHER_BRICK_FENCE)) {
            return netherBrick
                    ? null
                    : "is a nether brick fence in a palette without nether bricks";
        }
        String path = BuiltInRegistries.BLOCK.getKey(result.getBlock()).getPath();
        boolean matches = wood != null && wood.equals(path.replace("_fence", "_planks"));
        return matches ? null : "is a fence that does not match the palette's wood";
    }

    /**
     * The frozen palettes use no stone bricks; the ocean palettes are 90 percent prismarine bricks;
     * the frozen end city's banners are blue; the ocean end city's roofs and stair rings are dark
     * prismarine; no bastion turns gold into sea lanterns.
     */
    public static void frostAndSeaPalettesFollowTheFeedback(GameTestHelper helper) {
        BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        for (String id : List.of("fortress_overworld", "bastion_overworld")) {
            BlockState source =
                    id.startsWith("fortress") ? brick : Blocks.BLACKSTONE.defaultBlockState();
            StructurePalettes.Palette frozen = palette(helper, id, Biomes.FROZEN_OCEAN);
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 15, 15, 15)) {
                Block block = frozen.remap(source, pos).getBlock();
                helper.assertTrue(
                        block == Blocks.ICE || block == Blocks.PACKED_ICE,
                        id + " in a frozen ocean must place ice or packed ice, got " + block);
            }
        }
        for (BlockPos pos : List.of(BlockPos.ZERO)) {
            for (ResourceKey<Biome> biome :
                    List.of(Biomes.OCEAN, Biomes.WARM_OCEAN, Biomes.FROZEN_OCEAN)) {
                assertRemap(
                        helper,
                        "bastion_overworld",
                        biome,
                        Blocks.GOLD_BLOCK.defaultBlockState(),
                        Blocks.GOLD_BLOCK.defaultBlockState());
            }
        }
        for (String id : List.of("fortress_overworld", "bastion_overworld", "end_city_overworld")) {
            StructurePalettes.Palette ocean = palette(helper, id, Biomes.OCEAN);
            BlockState source =
                    id.startsWith("fortress")
                            ? brick
                            : id.startsWith("end_city")
                                    ? Blocks.PURPUR_BLOCK.defaultBlockState()
                                    : Blocks.BLACKSTONE.defaultBlockState();
            int bricks = 0;
            int total = 0;
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 31, 31, 31)) {
                if (ocean.remap(source, pos).is(Blocks.PRISMARINE_BRICKS)) bricks++;
                total++;
            }
            int percent = 100 * bricks / total;
            helper.assertTrue(
                    percent >= 85 && percent <= 95,
                    id + " in an ocean must be about 90% prismarine bricks, got " + percent);
        }
        Set<Block> banners = new HashSet<>();
        StructurePalettes.Palette frozenCity =
                palette(helper, "end_city_overworld", Biomes.FROZEN_OCEAN);
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 15, 15, 15)) {
            banners.add(
                    frozenCity.remap(Blocks.BANNER.magenta().defaultBlockState(), pos).getBlock());
        }
        helper.assertTrue(
                banners.equals(Set.of(Blocks.BANNER.lightBlue(), Blocks.BANNER.blue())),
                "The frozen end city's banners must be light blue and blue, got " + banners);
        assertRemap(
                helper,
                "end_city_overworld",
                Biomes.OCEAN,
                Blocks.PURPUR_STAIRS.defaultBlockState(),
                Blocks.DARK_PRISMARINE_STAIRS.withPropertiesOf(
                        Blocks.PURPUR_STAIRS.defaultBlockState()));
        StructurePalettes.Palette previous =
                StructurePalettes.push(palette(helper, "end_city_overworld", Biomes.OCEAN));
        boolean roof =
                StructurePalettes.pushRoofTemplate(
                        Identifier.withDefaultNamespace("end_city/base_roof"));
        try {
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 7, 7, 7)) {
                BlockState result =
                        StructurePalettes.remap(Blocks.PURPUR_BLOCK.defaultBlockState(), pos);
                helper.assertTrue(
                        result.is(Blocks.DARK_PRISMARINE),
                        "An ocean end city's roof must be dark prismarine, got " + result);
            }
        } finally {
            StructurePalettes.restoreRoofTemplate(roof);
            StructurePalettes.restore(previous);
        }
        helper.succeed();
    }

    private static final int COLUMN_LENGTH = 16;
    private static final int COLUMN_DEPTH = 4;
    private static final int COLUMN_BASE_HEIGHT = 12;
    private static final int OVERWRITTEN_HEIGHT = 4;
    private static final int MAX_SNOW_DEPTH = 3;
    private static final int MIN_ICE_DEPTH = 3;
    private static final int MAX_ICE_DEPTH = 5;

    /**
     * In a frozen ocean fortress and bastion every column is laid out from its topmost block: 1 to
     * 3 snow blocks, then 3 to 5 ice, then ice and packed ice about half each, with the depths
     * varying by column and not by chunk order. The columns are placed by a real structure start.
     */
    public static void frozenColumnsAreLayeredFromTheTop(GameTestHelper helper) {
        for (String variant : List.of("fortress_overworld", "bastion_overworld")) {
            ServerLevel level = helper.getLevel();
            Block source =
                    variant.startsWith("fortress") ? Blocks.NETHER_BRICKS : Blocks.BLACKSTONE;
            ChunkPos chunk = ChunkPos.containing(helper.absolutePos(new BlockPos(80, 2, 1)));
            BlockPos origin =
                    new BlockPos(
                            chunk.getMinBlockX() + 8,
                            helper.absolutePos(new BlockPos(0, 2, 0)).getY(),
                            chunk.getMinBlockZ() + 1);
            Block stairs =
                    variant.startsWith("fortress")
                            ? Blocks.NETHER_BRICK_STAIRS
                            : Blocks.BLACKSTONE_STAIRS;
            ColumnsPiece piece = new ColumnsPiece(origin, source, stairs);
            BoundingBox box = piece.getBoundingBox();
            List<List<BlockState>> forward = null;
            for (boolean reverse : List.of(false, true)) {
                for (BlockPos pos :
                        BlockPos.betweenClosed(
                                box.minX(),
                                box.minY(),
                                box.minZ(),
                                box.maxX(),
                                box.maxY() + 2,
                                box.maxZ())) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                fillBiome(helper, level, box, Biomes.FROZEN_OCEAN);
                StructureStart start =
                        new StructureStart(
                                structure(helper, DimensionStructureVariants.of(variant)),
                                chunk,
                                0,
                                new PiecesContainer(List.of(piece)));
                List<ChunkPos> order = new ArrayList<>(chunks(box));
                if (reverse) java.util.Collections.reverse(order);
                for (ChunkPos each : order) place(level, start, each);
                List<List<BlockState>> columns = new ArrayList<>();
                Set<Integer> snowDepths = new HashSet<>();
                int nearSamples = 0;
                int nearPacked = 0;
                int farSamples = 0;
                int farPacked = 0;
                for (int dx = 0; dx < COLUMN_LENGTH; dx++) {
                    for (int dz = 0; dz < COLUMN_DEPTH; dz++) {
                        int height = columnHeight(dx, dz);
                        List<BlockState> column = new ArrayList<>();
                        for (int y = height - 1; y >= 0; y--) {
                            column.add(level.getBlockState(origin.offset(dx, y, dz)));
                        }
                        columns.add(column);
                        int snow = 0;
                        while (snow < column.size() && column.get(snow).is(Blocks.SNOW_BLOCK)) {
                            snow++;
                        }
                        String where = variant + " column " + dx + "," + dz;
                        helper.assertTrue(
                                snow >= 1 && snow <= MAX_SNOW_DEPTH,
                                where + " must start with 1 to 3 snow blocks, got " + snow);
                        snowDepths.add(snow);
                        for (int depth = snow; depth < snow + MIN_ICE_DEPTH; depth++) {
                            helper.assertTrue(
                                    column.get(depth).is(Blocks.ICE),
                                    where + " must have ice right under the snow, got " + column);
                        }
                        for (int depth = snow + MIN_ICE_DEPTH; depth < column.size(); depth++) {
                            BlockState state = column.get(depth);
                            helper.assertTrue(
                                    state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE),
                                    where + " must be ice or packed ice below, got " + column);
                            boolean packedHere = state.is(Blocks.PACKED_ICE);
                            if (depth < snow + MAX_ICE_DEPTH) {
                                nearSamples++;
                                if (packedHere) nearPacked++;
                            } else {
                                farSamples++;
                                if (packedHere) farPacked++;
                            }
                        }
                    }
                }
                BlockState cap =
                        level.getBlockState(origin.offset(0, OVERWRITTEN_HEIGHT - 1, COLUMN_DEPTH));
                helper.assertTrue(
                        !cap.is(Blocks.SNOW_BLOCK)
                                && !cap.is(Blocks.ICE)
                                && !cap.is(Blocks.PACKED_ICE),
                        variant + " must not layer a block a later write replaced, got " + cap);
                helper.assertTrue(
                        snowDepths.size() >= 2,
                        variant + " must vary the snow depth by column, got " + snowDepths);
                int nearPercent = 100 * nearPacked / nearSamples;
                int farPercent = 100 * farPacked / farSamples;
                helper.assertTrue(
                        farPercent >= 40 && farPercent <= 60,
                        variant
                                + " must split ice and packed ice about 50/50 from snow+5 on, got "
                                + farPercent
                                + "% packed");
                helper.assertTrue(
                        nearPercent >= 12 && nearPercent <= 38,
                        variant
                                + " must keep ice 3 to 5 deep (packed ice in 1 of 6 blocks at"
                                + " snow+3 and 1 of 3 at snow+4), got "
                                + nearPercent
                                + "% packed");
                if (forward == null) forward = columns;
                else
                    helper.assertTrue(
                            forward.equals(columns),
                            variant + " columns must not depend on chunk order");
            }
        }
        helper.succeed();
    }

    private static int columnHeight(int dx, int dz) {
        return COLUMN_BASE_HEIGHT + (dx * 7 + dz * 3) % 9;
    }

    /** A footprint of columns of different heights across a chunk border. */
    private static final class ColumnsPiece extends StructurePiece {
        private final BlockPos origin;
        private final Block block;
        private final Block stairs;

        private ColumnsPiece(BlockPos origin, Block block, Block stairs) {
            super(
                    StructurePieceType.NETHER_FORTRESS_BRIDGE_STRAIGHT,
                    0,
                    BoundingBox.fromCorners(
                            origin,
                            origin.offset(
                                    COLUMN_LENGTH - 1, COLUMN_BASE_HEIGHT + 8, COLUMN_DEPTH)));
            this.origin = origin;
            this.block = block;
            this.stairs = stairs;
        }

        @Override
        protected void addAdditionalSaveData(
                StructurePieceSerializationContext context, CompoundTag tag) {
            throw new UnsupportedOperationException("The column probe is never serialized");
        }

        @Override
        public void postProcess(
                WorldGenLevel level,
                StructureManager structures,
                ChunkGenerator generator,
                RandomSource random,
                BoundingBox bounds,
                ChunkPos chunk,
                BlockPos pivot) {
            for (int dx = 0; dx < COLUMN_LENGTH; dx++) {
                for (int dz = 0; dz < COLUMN_DEPTH; dz++) {
                    for (int y = 0; y < columnHeight(dx, dz); y++) {
                        BlockPos pos = origin.offset(dx, y, dz);
                        if (bounds.isInside(pos)) {
                            level.setBlock(pos, block.defaultBlockState(), 2);
                        }
                    }
                }
            }
            // A column that is written as the layered block and then overwritten by a stair, as
            // the vanilla fortress pieces do.
            for (int y = 0; y < OVERWRITTEN_HEIGHT; y++) {
                BlockPos pos = origin.offset(0, y, COLUMN_DEPTH);
                if (!bounds.isInside(pos)) continue;
                level.setBlock(pos, block.defaultBlockState(), 2);
            }
            BlockPos cap = origin.offset(0, OVERWRITTEN_HEIGHT - 1, COLUMN_DEPTH);
            if (bounds.isInside(cap)) level.setBlock(cap, stairs.defaultBlockState(), 2);
        }
    }

    /** A wall's low and tall sides become the connections of the bars or fence that replaces it. */
    public static void wallSidesBecomeBarsAndFenceConnections(GameTestHelper helper) {
        WallSide[] sides = {WallSide.LOW, WallSide.TALL, WallSide.NONE, WallSide.LOW};
        BlockState wall =
                Blocks.COBBLESTONE_WALL
                        .defaultBlockState()
                        .setValue(BlockStateProperties.NORTH_WALL, sides[0])
                        .setValue(BlockStateProperties.EAST_WALL, sides[1])
                        .setValue(BlockStateProperties.SOUTH_WALL, sides[2])
                        .setValue(BlockStateProperties.WEST_WALL, sides[3]);
        BlockState bars =
                Blocks.IRON_BARS
                        .defaultBlockState()
                        .setValue(BlockStateProperties.NORTH, true)
                        .setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.SOUTH, false)
                        .setValue(BlockStateProperties.WEST, true);
        assertRemap(helper, "village_end", Biomes.END_HIGHLANDS, wall, bars);
        BlockState fence =
                Blocks.NETHER_BRICK_FENCE
                        .defaultBlockState()
                        .setValue(BlockStateProperties.NORTH, true)
                        .setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.SOUTH, false)
                        .setValue(BlockStateProperties.WEST, true);
        assertRemap(helper, "village_nether", Biomes.NETHER_WASTES, wall, fence);
        helper.succeed();
    }

    public static void dimensionMaterialsAndProperties(GameTestHelper helper) {
        assertRemap(
                helper,
                "end_city_overworld",
                Biomes.FROZEN_OCEAN,
                Blocks.PURPUR_BLOCK.defaultBlockState(),
                Blocks.BLUE_ICE.defaultBlockState());
        assertRemap(
                helper,
                "bastion_overworld",
                Biomes.OCEAN,
                Blocks.LAVA.defaultBlockState().setValue(BlockStateProperties.LEVEL, 5),
                Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 5));
        assertRemap(
                helper,
                "bastion_end",
                Biomes.END_HIGHLANDS,
                Blocks.LAVA.defaultBlockState(),
                Blocks.PURPUR_BLOCK.defaultBlockState());
        assertRemap(
                helper,
                "fortress_end",
                Biomes.END_HIGHLANDS,
                Blocks.NETHER_BRICKS.defaultBlockState(),
                Blocks.END_STONE_BRICKS.defaultBlockState());
        assertRemap(
                helper,
                "village_end",
                Biomes.END_HIGHLANDS,
                Blocks.WALL_TORCH
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST),
                Blocks.END_ROD
                        .defaultBlockState()
                        .setValue(BlockStateProperties.FACING, Direction.WEST));
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.OAK_LOG
                        .defaultBlockState()
                        .setValue(BlockStateProperties.AXIS, Direction.Axis.X),
                Blocks.BASALT
                        .defaultBlockState()
                        .setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 8),
                Blocks.LAVA.defaultBlockState().setValue(BlockStateProperties.LEVEL, 8));
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.OAK_FENCE
                        .defaultBlockState()
                        .setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.WATERLOGGED, true),
                Blocks.NETHER_BRICK_FENCE
                        .defaultBlockState()
                        .setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.WATERLOGGED, false));
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.COMPOSTER.defaultBlockState(),
                Blocks.COMPOSTER.defaultBlockState());
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7),
                Blocks.SOUL_SAND.defaultBlockState());
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7),
                Blocks.NETHER_WART.defaultBlockState().setValue(BlockStateProperties.AGE_3, 3));
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.CARROTS.defaultBlockState(),
                Blocks.NETHER_WART.defaultBlockState());
        assertRemap(
                helper,
                "village_end",
                Biomes.END_HIGHLANDS,
                Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7),
                Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
        assertRemap(
                helper,
                "village_end",
                Biomes.END_HIGHLANDS,
                Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7),
                Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
        assertRemap(
                helper,
                "village_nether",
                Biomes.NETHER_WASTES,
                Blocks.BARREL.defaultBlockState(),
                Blocks.STRIPPED_CRIMSON_HYPHAE.defaultBlockState());
        assertRemap(
                helper,
                "village_end",
                Biomes.END_HIGHLANDS,
                Blocks.OAK_STAIRS
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                        .setValue(BlockStateProperties.HALF, Half.TOP)
                        .setValue(BlockStateProperties.WATERLOGGED, true),
                Blocks.PURPUR_STAIRS
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                        .setValue(BlockStateProperties.HALF, Half.TOP)
                        .setValue(BlockStateProperties.WATERLOGGED, true));
        for (StructureVariantCatalog.Variant variant : StructureVariantCatalog.VARIANTS) {
            assertRemap(
                    helper,
                    variant.structure().identifier().getPath(),
                    variant.targetBiome(),
                    Blocks.CHEST.defaultBlockState(),
                    Blocks.CHEST.defaultBlockState());
        }
        helper.succeed();
    }

    /**
     * Every variant that leaves its dimension wears the host biome's materials: the Overworld
     * fortress is no longer vanilla nether brick anywhere, and no two biome groups of one variant
     * share their palette.
     */
    public static void biomeGroupsGetTheirOwnPalette(GameTestHelper helper) {
        assertDistinctPalettes(
                helper,
                "fortress_overworld",
                List.of(
                        Biomes.PLAINS,
                        Biomes.DESERT,
                        Biomes.BADLANDS,
                        Biomes.JUNGLE,
                        Biomes.SWAMP,
                        Biomes.SNOWY_PLAINS,
                        Biomes.MUSHROOM_FIELDS,
                        Biomes.OCEAN,
                        Biomes.FROZEN_OCEAN));
        helper.assertTrue(
                palette(helper, "fortress_overworld", Biomes.WARM_OCEAN)
                        == palette(helper, "fortress_overworld", Biomes.OCEAN),
                "The warm ocean fortress must wear the bastion's ocean prismarine, like the"
                        + " temperate ocean fortress");
        assertDistinctPalettes(
                helper,
                "village_nether",
                List.of(
                        Biomes.NETHER_WASTES,
                        Biomes.CRIMSON_FOREST,
                        Biomes.WARPED_FOREST,
                        Biomes.SOUL_SAND_VALLEY,
                        Biomes.BASALT_DELTAS));
        assertDistinctPalettes(
                helper,
                "end_city_nether",
                List.of(
                        Biomes.NETHER_WASTES,
                        Biomes.CRIMSON_FOREST,
                        Biomes.WARPED_FOREST,
                        Biomes.SOUL_SAND_VALLEY,
                        Biomes.BASALT_DELTAS));
        for (ResourceKey<Biome> biome :
                List.<ResourceKey<Biome>>of(
                        Biomes.PLAINS,
                        Biomes.DESERT,
                        Biomes.BADLANDS,
                        Biomes.JUNGLE,
                        Biomes.SWAMP,
                        Biomes.SNOWY_PLAINS,
                        Biomes.MUSHROOM_FIELDS,
                        Biomes.WARM_OCEAN,
                        Biomes.OCEAN,
                        Biomes.FROZEN_OCEAN)) {
            helper.assertTrue(
                    !palette(helper, "fortress_overworld", biome)
                            .targets()
                            .contains(Blocks.NETHER_BRICKS.defaultBlockState()),
                    "The Overworld fortress must not keep vanilla nether brick in "
                            + biome.identifier());
        }
        assertMain(helper, "fortress_overworld", Biomes.PLAINS, Blocks.STONE_BRICKS);
        assertMain(helper, "fortress_overworld", Biomes.DESERT, Blocks.SANDSTONE);
        assertMain(helper, "fortress_overworld", Biomes.OCEAN, Blocks.PRISMARINE_BRICKS);
        helper.succeed();
    }

    /**
     * Every vanilla biome a variant can start in has a rule of its own. The default palette is for
     * what no rule foresees (a datapack's biome, or a centre outside the variant's biomes), so a
     * vanilla biome that reaches it, for example one a new game version adds to {@code
     * #minecraft:is_overworld}, needs a rule written for it.
     */
    public static void everyTargetedBiomeResolvesAPalette(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var structures = registries.lookupOrThrow(Registries.STRUCTURE);
        var biomes = registries.lookupOrThrow(Registries.BIOME);
        for (StructureVariantCatalog.Variant variant : StructureVariantCatalog.VARIANTS) {
            Identifier id = variant.structure().identifier();
            helper.assertTrue(
                    StructurePalettes.palette(id, biomes.getOrThrow(variant.targetBiome())) != null,
                    id + " has no palette");
            List<String> missing = new ArrayList<>();
            for (Holder<Biome> biome :
                    structures.getOrThrow(variant.structure()).value().biomes()) {
                Identifier biomeId = biome.unwrapKey().orElseThrow().identifier();
                if (biomeId.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
                        && !StructurePalettes.hasRule(id, biome)) {
                    missing.add(biomeId.toString());
                }
            }
            helper.assertTrue(missing.isEmpty(), id + " has no rule for " + missing);
        }
        helper.assertTrue(
                StructurePalettes.palette(
                                Identifier.withDefaultNamespace("bastion_remnant"),
                                biomes.getOrThrow(Biomes.NETHER_WASTES))
                        == null,
                "Vanilla structures must keep their vanilla blocks");
        assertGround(helper, "village_nether", Biomes.NETHER_WASTES, Blocks.NETHERRACK);
        assertGround(helper, "village_nether", Biomes.CRIMSON_FOREST, Blocks.CRIMSON_NYLIUM);
        assertGround(helper, "village_nether", Biomes.WARPED_FOREST, Blocks.WARPED_NYLIUM);
        assertGround(helper, "village_nether", Biomes.SOUL_SAND_VALLEY, Blocks.SOUL_SOIL);
        assertGround(helper, "village_nether", Biomes.BASALT_DELTAS, Blocks.BLACKSTONE);
        helper.assertTrue(
                StructurePalettes.palette(
                                        DimensionStructureVariants.of("fortress_overworld"),
                                        biomes.getOrThrow(Biomes.PLAINS))
                                .ground()
                        == null,
                "Only the Nether village lays a ground layer of its own");
        helper.succeed();
    }

    public static void placementRestoresContextAfterSuccessAndFailure(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(0, 2, 0));
        BoundingBox bounds = new BoundingBox(pos);
        Structure structure =
                structure(helper, DimensionStructureVariants.of("fortress_overworld"));
        for (boolean fail : new boolean[] {false, true}) {
            RuntimeException failure = new RuntimeException("Deliberate piece failure");
            StructureStart start =
                    new StructureStart(
                            structure,
                            ChunkPos.containing(pos),
                            0,
                            new PiecesContainer(
                                    List.of(new ProbePiece(pos, fail ? failure : null))));
            try {
                start.placeInChunk(
                        level,
                        level.structureManager(),
                        level.getChunkSource().getGenerator(),
                        RandomSource.create(0),
                        bounds,
                        ChunkPos.containing(pos));
                helper.assertTrue(!fail, "The failing piece must throw");
            } catch (RuntimeException exception) {
                if (exception != failure) throw exception;
            }
            helper.assertTrue(
                    brickChoice(helper).states().contains(level.getBlockState(pos)),
                    "Structure placement must apply the palette of the biome it stands in");
            level.setBlock(pos, Blocks.NETHER_BRICKS.defaultBlockState(), 2);
            helper.assertTrue(
                    level.getBlockState(pos).is(Blocks.NETHER_BRICKS),
                    "Later world writes must not inherit a structure palette");
        }
        helper.succeed();
    }

    public static void nestedAndWorkerContextsStayIsolated(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        StructurePalettes.Palette previous =
                StructurePalettes.push(
                        StructurePalettes.palette(
                                DimensionStructureVariants.of("fortress_overworld"),
                                biomes.getOrThrow(Biomes.PLAINS)));
        try {
            BlockState source = Blocks.NETHER_BRICKS.defaultBlockState();
            BlockPos pos = BlockPos.ZERO;
            AtomicReference<BlockState> workerResult = new AtomicReference<>();
            Thread worker =
                    Thread.ofPlatform()
                            .unstarted(
                                    () -> workerResult.set(StructurePalettes.remap(source, pos)));
            worker.start();
            try {
                worker.join();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while checking palette isolation", exception);
            }
            helper.assertTrue(
                    workerResult.get() == source,
                    "A worker must not inherit another thread's palette");
            StructurePalettes.Palette outer =
                    StructurePalettes.push(
                            StructurePalettes.palette(
                                    helper.getLevel(),
                                    structure(
                                            helper,
                                            Identifier.withDefaultNamespace("bastion_remnant")),
                                    BlockPos.ZERO));
            try {
                helper.assertTrue(
                        StructurePalettes.remap(source, pos) == source,
                        "Nested vanilla structures must retain vanilla blocks");
            } finally {
                StructurePalettes.restore(outer);
            }
            helper.assertTrue(
                    brickChoice(helper).states().contains(StructurePalettes.remap(source, pos)),
                    "The enclosing palette must resume after nested placement");
        } finally {
            StructurePalettes.restore(previous);
        }
        helper.succeed();
    }

    /** One biome per Overworld fortress palette. */
    private static final List<ResourceKey<Biome>> FORTRESS_BIOMES =
            List.of(
                    Biomes.PLAINS,
                    Biomes.DESERT,
                    Biomes.BADLANDS,
                    Biomes.JUNGLE,
                    Biomes.SWAMP,
                    Biomes.SNOWY_PLAINS,
                    Biomes.MUSHROOM_FIELDS,
                    Biomes.OCEAN,
                    Biomes.FROZEN_OCEAN);

    /**
     * The Overworld fortress palettes that texture their walls with several blocks, picked from the
     * position alone. The snowy and mushroom palettes are not among them: they follow the ocean
     * monument's design, one main block and one accent block in named pieces ({@code
     * OceanMonumentPieces.java:1417-1419}), which {@link #accentPiecesWearTheAccentBlock} checks.
     */
    private static final List<ResourceKey<Biome>> TEXTURED_FORTRESS_BIOMES =
            List.of(
                    Biomes.PLAINS,
                    Biomes.DESERT,
                    Biomes.BADLANDS,
                    Biomes.JUNGLE,
                    Biomes.SWAMP,
                    Biomes.OCEAN,
                    Biomes.FROZEN_OCEAN);

    /**
     * Every textured Overworld fortress palette textures its walls with several blocks, picked from
     * the position alone, and fills the windows the vanilla fortress fences with a block the eye
     * passes through.
     */
    public static void fortressWallsAreTexturedAndWindowsSeeThrough(GameTestHelper helper) {
        BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        BlockState fence =
                Blocks.NETHER_BRICK_FENCE
                        .defaultBlockState()
                        .setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.WEST, true);
        for (ResourceKey<Biome> biome : TEXTURED_FORTRESS_BIOMES) {
            StructurePalettes.Palette palette = palette(helper, "fortress_overworld", biome);
            Set<BlockState> walls = new HashSet<>();
            for (BlockPos pos : BlockPos.betweenClosed(0, 64, 0, 15, 67, 15)) {
                BlockState block = palette.remap(brick, pos);
                helper.assertTrue(
                        block == palette.remap(brick, pos.immutable()),
                        "fortress_overworld in "
                                + biome.identifier()
                                + " must pick the same block every time at "
                                + pos);
                walls.add(block);
            }
            helper.assertTrue(
                    walls.size()
                            >= (biome == Biomes.OCEAN || biome == Biomes.FROZEN_OCEAN
                                    ? 2
                                    : MIN_FORTRESS_WALL_VARIANTS),
                    "fortress_overworld in "
                            + biome.identifier()
                            + " must texture its walls with multiple blocks, got "
                            + walls);
        }
        for (ResourceKey<Biome> biome : FORTRESS_BIOMES) {
            StructurePalettes.Palette palette = palette(helper, "fortress_overworld", biome);
            BlockState window = palette.remap(fence, BlockPos.ZERO);
            helper.assertTrue(
                    !(window.getBlock() instanceof WallBlock) && !window.isSolidRender(),
                    "fortress_overworld in "
                            + biome.identifier()
                            + " must fill its windows with a see-through block, got "
                            + window);
        }
        helper.succeed();
    }

    /**
     * The snowy and mushroom fortresses follow the ocean monument's design: one main block for the
     * walls, and one accent block in the pieces the palette names. The monument gives its three
     * prismarines one role each ({@code OceanMonumentPieces.java:1417-1419}) and uses dark
     * prismarine as trim in about half its room types rather than in a share of every wall.
     */
    public static void accentPiecesWearTheAccentBlock(GameTestHelper helper) {
        BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        for (ResourceKey<Biome> biome : List.of(Biomes.SNOWY_PLAINS, Biomes.MUSHROOM_FIELDS)) {
            boolean snowy = biome == Biomes.SNOWY_PLAINS;
            Block expectedMain = snowy ? Blocks.PACKED_ICE : Blocks.RED_MUSHROOM_BLOCK;
            Block expectedAccent = snowy ? Blocks.BLUE_ICE : Blocks.MUSHROOM_STEM;
            StructurePalettes.Palette palette = palette(helper, "fortress_overworld", biome);
            StructurePalettes.Accent accent = palette.accent();
            helper.assertTrue(
                    accent != null,
                    "fortress_overworld in " + biome.identifier() + " must name an accent");
            BlockState main = palette.choiceFor(brick).main();
            helper.assertTrue(
                    main.is(expectedMain),
                    "fortress_overworld in "
                            + biome.identifier()
                            + " must build its walls of "
                            + expectedMain
                            + ", got "
                            + main);
            BlockState accentBlock = null;
            for (Identifier piece : accent.pieces()) {
                Identifier previous = StructurePalettes.pushPiece(piece);
                try {
                    BlockState block = palette.choiceFor(brick).main();
                    if (accentBlock == null) accentBlock = block;
                    helper.assertTrue(
                            block == accentBlock,
                            "fortress_overworld in "
                                    + biome.identifier()
                                    + " must give every accent piece the same block, got "
                                    + block
                                    + " in "
                                    + piece
                                    + " and "
                                    + accentBlock);
                } finally {
                    StructurePalettes.restorePiece(previous);
                }
            }
            helper.assertTrue(
                    accentBlock != null && accentBlock.is(expectedAccent),
                    "fortress_overworld in "
                            + biome.identifier()
                            + " must give its accent pieces "
                            + expectedAccent
                            + ", got "
                            + accentBlock);
            BlockState fence = Blocks.NETHER_BRICK_FENCE.defaultBlockState();
            Block expectedWindow = snowy ? Blocks.ICE : Blocks.STAINED_GLASS_PANE.red();
            Block expectedRail = snowy ? Blocks.PACKED_ICE : Blocks.STAINED_GLASS_PANE.white();
            helper.assertTrue(
                    palette.remap(fence, BlockPos.ZERO).is(expectedWindow),
                    "fortress_overworld in "
                            + biome.identifier()
                            + " must fill its windows with "
                            + expectedWindow);
            Identifier railPiece = accent.pieces().iterator().next();
            Identifier beforeRail = StructurePalettes.pushPiece(railPiece);
            try {
                helper.assertTrue(
                        palette.remap(fence, BlockPos.ZERO).is(expectedRail),
                        "fortress_overworld in "
                                + biome.identifier()
                                + " must put "
                                + expectedRail
                                + " in the rails of "
                                + railPiece);
            } finally {
                StructurePalettes.restorePiece(beforeRail);
            }
            Identifier previous =
                    StructurePalettes.pushPiece(Identifier.withDefaultNamespace("neccs"));
            try {
                helper.assertTrue(
                        palette.choiceFor(brick).main() == main,
                        "fortress_overworld in "
                                + biome.identifier()
                                + " must keep the main block in a piece it does not name");
            } finally {
                StructurePalettes.restorePiece(previous);
            }
        }
        helper.succeed();
    }

    public static void rareBlocksKeepTheirShare(GameTestHelper helper) {
        wallCornicesNeedOpenNeighbors(helper);
        StructurePalettes.Palette snowy =
                palette(helper, "fortress_overworld", Biomes.SNOWY_PLAINS);
        StructurePalettes.Palette ocean = palette(helper, "fortress_overworld", Biomes.OCEAN);
        BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        BlockState fill = Blocks.NETHERRACK.defaultBlockState();
        assertRareShare(helper, "snowy walls", snowy, brick, Blocks.SNOW_BLOCK, SNOWY_SNOW_PERCENT);
        assertRareShare(helper, "snowy fill", snowy, fill, Blocks.SNOW_BLOCK, SNOWY_SNOW_PERCENT);
        assertRareShare(helper, "snowy walls", snowy, brick, Blocks.BLUE_ICE, SNOWY_BLUE_PERCENT);
        assertRareShare(helper, "snowy fill", snowy, fill, Blocks.BLUE_ICE, SNOWY_BLUE_PERCENT);
        assertRareShare(
                helper, "snowy walls", snowy, brick, Blocks.PACKED_ICE, SNOWY_PACKED_PERCENT);
        assertRareShare(helper, "snowy fill", snowy, fill, Blocks.PACKED_ICE, SNOWY_PACKED_PERCENT);
        Identifier previous = StructurePalettes.pushPiece(Identifier.withDefaultNamespace("nebs"));
        try {
            assertRareShare(
                    helper, "snowy bridges", snowy, brick, Blocks.SNOW_BLOCK, SNOWY_SNOW_PERCENT);
            assertRareShare(
                    helper,
                    "snowy bridges",
                    snowy,
                    brick,
                    Blocks.BLUE_ICE,
                    SNOWY_ACCENT_BLUE_PERCENT);
        } finally {
            StructurePalettes.restorePiece(previous);
        }
        assertRareShare(helper, "ocean walls", ocean, brick, Blocks.DARK_PRISMARINE, 0);
        assertRareShare(
                helper,
                "ocean stairs",
                ocean,
                Blocks.NETHER_BRICK_STAIRS.defaultBlockState(),
                Blocks.DARK_PRISMARINE_STAIRS,
                0);
        assertRareShare(
                helper,
                "ocean slabs",
                ocean,
                Blocks.NETHER_BRICK_SLAB.defaultBlockState(),
                Blocks.DARK_PRISMARINE_SLAB,
                0);
        assertRareShare(helper, "ocean fill", ocean, fill, Blocks.DARK_PRISMARINE, 0);
        oceanFloorsFollowGeometry(helper);
        templateDetailsFollowPalettes(helper);
        templateSurfacesRespectRoofsAndChunkOrder(helper);
        fortressSurfacesFollowSourceGeometry(helper);
        bastionSurfacesRespectRoofTemplates(helper);
        helper.succeed();
    }

    private static void wallCornicesNeedOpenNeighbors(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(160, 2, 1));
        ChunkPos first = ChunkPos.containing(source.offset(16, 0, 0));
        BlockPos destination =
                new BlockPos(first.getMinBlockX() + 15, source.getY(), first.getMinBlockZ() + 1);
        Vec3i size = new Vec3i(6, 4, 4);
        BlockState topStair =
                Blocks.NETHER_BRICK_STAIRS
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HALF, Half.TOP)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        helper.assertTrue(
                topStair.isFaceSturdy(level, source, Direction.UP),
                "A top-half stair has a full supporting top face");
        for (BlockState cornice : List.of(Blocks.NETHER_BRICKS.defaultBlockState(), topStair)) {
            for (BlockPos pos : BlockPos.betweenClosed(source, source.offset(5, 3, 3))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int z = 0; z < size.getZ(); z++) {
                level.setBlock(source.offset(0, 0, z), cornice, 2);
                for (int y = 0; y < size.getY(); y++) {
                    level.setBlock(
                            source.offset(1, y, z), Blocks.NETHER_BRICKS.defaultBlockState(), 2);
                }
            }
            for (BlockPos pos :
                    BlockPos.betweenClosed(source.offset(4, 0, 0), source.offset(5, 0, 1))) {
                level.setBlock(pos, topStair, 2);
            }
            StructureTemplate template = new StructureTemplate();
            template.fillFromWorld(level, source, size, false, List.of());
            BoundingBox area = BoundingBox.fromCorners(destination, destination.offset(5, 3, 3));
            for (ChunkPos chunk : chunks(area)) level.getChunk(chunk.x(), chunk.z());
            List<BlockState> forward = null;
            for (boolean reverse : List.of(false, true)) {
                for (BlockPos pos :
                        BlockPos.betweenClosed(destination, destination.offset(5, 3, 3))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                List<ChunkPos> order = new ArrayList<>(chunks(area));
                if (reverse) java.util.Collections.reverse(order);
                for (ChunkPos chunk : order) {
                    StructurePalettes.Palette palette =
                            palette(helper, "fortress_overworld", Biomes.OCEAN);
                    StructurePalettes.Palette previous = StructurePalettes.push(palette);
                    StructurePalettes.SurfaceWrites previousSurfaces =
                            StructurePalettes.pushSurfaceWrites(palette, chunk);
                    try {
                        BoundingBox bounds =
                                new BoundingBox(
                                        chunk.getMinBlockX(),
                                        area.minY(),
                                        chunk.getMinBlockZ(),
                                        chunk.getMaxBlockX(),
                                        area.maxY(),
                                        chunk.getMaxBlockZ());
                        helper.assertTrue(
                                template.placeInWorld(
                                        level,
                                        destination,
                                        destination,
                                        new StructurePlaceSettings().setBoundingBox(bounds),
                                        RandomSource.create(0),
                                        2),
                                "The wall-cornice template must place");
                        palette.finishSurfaces(level);
                    } finally {
                        StructurePalettes.restoreSurfaceWrites(previousSurfaces);
                        StructurePalettes.restore(previous);
                    }
                }
                BlockState ledge = level.getBlockState(destination.offset(0, 0, 1));
                // The ocean fortress converts its stairs and bricks to dark prismarine only where
                // a floor can stand, so both cases show whether the floor logic is right.
                helper.assertTrue(
                        !ledge.is(Blocks.DARK_PRISMARINE)
                                && !ledge.is(Blocks.DARK_PRISMARINE_STAIRS),
                        "A one-block-wide cornice must not borrow buried wall blocks as walkable floor area");
                BlockState terrace = level.getBlockState(destination.offset(4, 0, 0));
                helper.assertTrue(
                        terrace.is(Blocks.DARK_PRISMARINE_STAIRS)
                                && terrace.getValue(BlockStateProperties.HALF) == Half.TOP,
                        "An open two-by-two top-stair terrace must remain an eligible floor");
                List<BlockState> result = new ArrayList<>();
                for (BlockPos pos :
                        BlockPos.betweenClosed(destination, destination.offset(5, 3, 3))) {
                    result.add(level.getBlockState(pos));
                }
                if (forward == null) forward = result;
                else
                    helper.assertTrue(
                            forward.equals(result),
                            "Cornices and terraces must not depend on chunk order");
            }
        }
    }

    private static void oceanFloorsFollowGeometry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 1));
        for (String variant :
                List.of("fortress_overworld", "bastion_overworld", "end_city_overworld")) {
            StructurePalettes.Palette palette = palette(helper, variant, Biomes.OCEAN);
            StructurePalettes.Palette previous = StructurePalettes.push(palette);
            StructurePalettes.SurfaceWrites previousSurfaces =
                    StructurePalettes.pushSurfaceWrites(palette, ChunkPos.containing(origin));
            try {
                for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(5, 5, 5))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(5, 0, 5))) {
                    level.setBlock(pos, Blocks.PRISMARINE_BRICKS.defaultBlockState(), 2);
                }
                for (BlockPos pos :
                        BlockPos.betweenClosed(origin.offset(0, 1, 0), origin.offset(0, 3, 5))) {
                    level.setBlock(pos, Blocks.PRISMARINE.defaultBlockState(), 2);
                }
                BlockState slab =
                        Blocks.PRISMARINE_SLAB
                                .defaultBlockState()
                                .setValue(BlockStateProperties.WATERLOGGED, true);
                for (BlockPos pos :
                        BlockPos.betweenClosed(origin.offset(3, 0, 3), origin.offset(4, 0, 4))) {
                    level.setBlock(pos, slab, 2);
                }
                BlockState stair =
                        Blocks.PRISMARINE_STAIRS
                                .defaultBlockState()
                                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
                for (BlockPos pos :
                        BlockPos.betweenClosed(origin.offset(3, 0, 1), origin.offset(4, 0, 2))) {
                    level.setBlock(pos, stair, 2);
                }
                palette.finishSurfaces(level);
                helper.assertTrue(
                        level.getBlockState(origin.offset(2, 0, 2)).is(Blocks.DARK_PRISMARINE),
                        variant + " must use dark prismarine for the geometric floor");
                helper.assertTrue(
                        level.getBlockState(origin.offset(0, 2, 2)).is(Blocks.PRISMARINE),
                        variant + " must keep walls light");
                helper.assertTrue(
                        level.getBlockState(origin.offset(0, 3, 2)).is(Blocks.PRISMARINE),
                        variant + " must not treat a narrow wall top as a floor");
                helper.assertTrue(
                        level.getBlockState(origin.offset(3, 0, 3))
                                == Blocks.DARK_PRISMARINE_SLAB.withPropertiesOf(slab),
                        variant + " must preserve floor slab height and waterlogging");
                helper.assertTrue(
                        level.getBlockState(origin.offset(3, 0, 1))
                                == Blocks.DARK_PRISMARINE_STAIRS.withPropertiesOf(stair),
                        variant + " must preserve floor stair facing");
                helper.assertTrue(
                        level.getBlockState(origin.offset(0, 0, 2)).is(Blocks.PRISMARINE_BRICKS),
                        variant + " must keep buried support blocks light");
            } finally {
                StructurePalettes.restoreSurfaceWrites(previousSurfaces);
                StructurePalettes.restore(previous);
            }
        }
    }

    private static void templateDetailsFollowPalettes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos lampPos = helper.absolutePos(new BlockPos(12, 2, 1));
        StructureTemplate lamp =
                level.getServer()
                        .getStructureTemplateManager()
                        .get(Identifier.withDefaultNamespace("village/plains/plains_lamp_1"))
                        .orElseThrow();
        StructurePalettes.Palette previous =
                StructurePalettes.push(palette(helper, "village_end", Biomes.END_HIGHLANDS));
        try {
            helper.assertTrue(
                    lamp.placeInWorld(
                            level,
                            lampPos,
                            lampPos,
                            new StructurePlaceSettings(),
                            RandomSource.create(0),
                            2),
                    "The vanilla village lamp template must place");
        } finally {
            StructurePalettes.restore(previous);
        }
        helper.assertTrue(
                level.getBlockState(lampPos.offset(1, 3, 1)).is(Blocks.PURPUR_PILLAR),
                "The vanilla lamp's stripped oak wood cap must use the village palette");

        BlockPos towerPos = helper.absolutePos(new BlockPos(20, 2, 1));
        StructureTemplate tower =
                level.getServer()
                        .getStructureTemplateManager()
                        .get(Identifier.withDefaultNamespace("end_city/tower_top"))
                        .orElseThrow();
        previous = StructurePalettes.push(palette(helper, "end_city_overworld", Biomes.OCEAN));
        try {
            helper.assertTrue(
                    tower.placeInWorld(
                            level,
                            towerPos,
                            towerPos,
                            new StructurePlaceSettings(),
                            RandomSource.create(0),
                            2),
                    "The vanilla End-city tower template must place");
        } finally {
            StructurePalettes.restore(previous);
        }
        BlockPos bannerPos = towerPos.offset(0, 0, 2);
        helper.assertTrue(
                level.getBlockEntity(bannerPos) instanceof BannerBlockEntity,
                "The palette banner must retain its block entity");
        BannerBlockEntity banner = (BannerBlockEntity) level.getBlockEntity(bannerPos);
        helper.assertTrue(
                banner.getBaseColor() == DyeColor.LIGHT_BLUE,
                "The End-city banner base must follow the ocean palette");
        helper.assertTrue(
                banner.getPatterns().layers().size() == 2
                        && banner.getPatterns().layers().stream()
                                .allMatch(layer -> layer.color() == DyeColor.BLACK),
                "The End-city banner must retain its two neutral black patterns");
    }

    private static void templateSurfacesRespectRoofsAndChunkOrder(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = ChunkPos.containing(helper.absolutePos(new BlockPos(40, 2, 1)));
        BlockPos origin =
                new BlockPos(
                        chunk.getMinBlockX() + 15,
                        helper.absolutePos(new BlockPos(0, 2, 0)).getY(),
                        chunk.getMinBlockZ() + 1);
        for (String name : List.of("bridge_piece", "base_roof")) {
            List<BlockState> forward = null;
            for (boolean reverse : List.of(false, true)) {
                EndCityPieces.EndCityPiece piece =
                        new EndCityPieces.EndCityPiece(
                                level.getServer().getStructureTemplateManager(),
                                name,
                                origin,
                                Rotation.NONE,
                                true);
                BoundingBox box = piece.getBoundingBox();
                for (BlockPos pos :
                        BlockPos.betweenClosed(
                                box.minX(),
                                box.minY(),
                                box.minZ(),
                                box.maxX(),
                                box.maxY() + 2,
                                box.maxZ())) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                fillBiome(helper, level, box, Biomes.OCEAN);
                StructureStart start =
                        new StructureStart(
                                structure(
                                        helper,
                                        DimensionStructureVariants.of("end_city_overworld")),
                                chunk,
                                0,
                                new PiecesContainer(List.of(piece)));
                List<ChunkPos> order = new ArrayList<>(chunks(box));
                if (reverse) java.util.Collections.reverse(order);
                for (ChunkPos each : order) place(level, start, each);
                List<BlockState> result = new ArrayList<>();
                for (BlockPos pos :
                        BlockPos.betweenClosed(
                                box.minX(),
                                box.minY(),
                                box.minZ(),
                                box.maxX(),
                                box.maxY(),
                                box.maxZ())) {
                    result.add(level.getBlockState(pos));
                }
                if (forward == null) forward = result;
                else
                    helper.assertTrue(
                            forward.equals(result),
                            name + " must not depend on chunk placement order");
                if (name.equals("base_roof")) {
                    helper.assertTrue(
                            result.stream().anyMatch(state -> state.is(Blocks.DARK_PRISMARINE))
                                    && result.stream()
                                            .noneMatch(
                                                    state ->
                                                            state.is(Blocks.PRISMARINE)
                                                                    || state.is(
                                                                            Blocks
                                                                                    .PRISMARINE_BRICKS)),
                            "An ocean end city's roof template must be dark prismarine");
                } else {
                    helper.assertTrue(
                            level.getBlockState(origin.offset(1, 1, 1)).is(Blocks.DARK_PRISMARINE),
                            "The source bridge deck must use dark prismarine across a chunk boundary");
                }
            }
        }
    }

    private static void fortressSurfacesFollowSourceGeometry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(64, 2, 1));
        BoundingBox box = BoundingBox.fromCorners(origin, origin.offset(4, 9, 18));
        for (ChunkPos chunk : chunks(box)) level.getChunk(chunk.x(), chunk.z());
        fillBiome(helper, level, box, Biomes.OCEAN);
        List<BlockState> forward = null;
        for (boolean reverse : List.of(false, true)) {
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            box.minX(),
                            box.minY(),
                            box.minZ(),
                            box.maxX(),
                            box.maxY(),
                            box.maxZ())) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            NetherFortressPieces.BridgeStraight piece =
                    new NetherFortressPieces.BridgeStraight(
                            0, RandomSource.create(0), box, Direction.SOUTH);
            StructureStart start =
                    new StructureStart(
                            structure(helper, DimensionStructureVariants.of("fortress_overworld")),
                            ChunkPos.containing(origin),
                            0,
                            new PiecesContainer(List.of(piece)));
            List<ChunkPos> order = new ArrayList<>(chunks(box));
            if (reverse) java.util.Collections.reverse(order);
            for (ChunkPos each : order) place(level, start, each);
            List<BlockState> result = new ArrayList<>();
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            box.minX(),
                            box.minY(),
                            box.minZ(),
                            box.maxX(),
                            box.maxY(),
                            box.maxZ())) {
                result.add(level.getBlockState(pos));
            }
            if (forward == null) forward = result;
            else
                helper.assertTrue(
                        forward.equals(result), "Fortress floors must not depend on chunk order");
            helper.assertTrue(
                    level.getBlockState(origin.offset(2, 4, 8)).is(Blocks.DARK_PRISMARINE),
                    "The fortress bridge's actual nether-brick deck must become dark prismarine");
            helper.assertTrue(
                    !level.getBlockState(origin.offset(0, 5, 8)).is(Blocks.DARK_PRISMARINE),
                    "The fortress bridge's raised rail must stay light");
            helper.assertTrue(
                    !level.getBlockState(origin.offset(2, 3, 8)).is(Blocks.DARK_PRISMARINE),
                    "The fortress bridge's buried supports must stay light");
        }
    }

    private static void bastionSurfacesRespectRoofTemplates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(96, 2, 1));
        for (String path :
                List.of(
                        "bastion/treasure/extensions/large_bridge_0",
                        "bastion/treasure/roofs/center_roof")) {
            SinglePoolElement element =
                    StructurePoolElement.single("minecraft:" + path)
                            .apply(StructureTemplatePool.Projection.RIGID);
            BoundingBox box =
                    element.getBoundingBox(
                            level.getServer().getStructureTemplateManager(), origin, Rotation.NONE);
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            box.minX(),
                            box.minY(),
                            box.minZ(),
                            box.maxX(),
                            box.maxY() + 2,
                            box.maxZ())) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            fillBiome(helper, level, box, Biomes.OCEAN);
            PoolElementStructurePiece piece =
                    new PoolElementStructurePiece(
                            level.getServer().getStructureTemplateManager(),
                            element,
                            origin,
                            0,
                            Rotation.NONE,
                            box,
                            LiquidSettings.IGNORE_WATERLOGGING);
            StructureStart start =
                    new StructureStart(
                            structure(helper, DimensionStructureVariants.of("bastion_overworld")),
                            ChunkPos.containing(origin),
                            0,
                            new PiecesContainer(List.of(piece)));
            for (ChunkPos each : chunks(box)) place(level, start, each);
            boolean darkFloor = false;
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            box.minX(),
                            box.minY(),
                            box.minZ(),
                            box.maxX(),
                            box.maxY(),
                            box.maxZ())) {
                darkFloor |= level.getBlockState(pos).is(Blocks.DARK_PRISMARINE);
            }
            helper.assertTrue(
                    darkFloor == path.contains("/extensions/"),
                    path + " must distinguish the bastion's walk deck from its explicit roof");
        }
    }

    private static void assertRareShare(
            GameTestHelper helper,
            String what,
            StructurePalettes.Palette palette,
            BlockState source,
            Block rare,
            int percent) {
        int hits = 0;
        int sampled = 0;
        for (BlockPos pos : BlockPos.betweenClosed(0, 64, 0, 63, 67, 63)) {
            sampled++;
            if (palette.remap(source, pos).is(rare)) hits++;
        }
        if (percent == 0) {
            helper.assertTrue(hits == 0, what + " must never contain " + rare);
            return;
        }
        helper.assertTrue(
                hits * 100 >= sampled * (percent - 1) && hits * 100 <= sampled * (percent + 1),
                what
                        + " must hold "
                        + rare
                        + " in about "
                        + percent
                        + " blocks in 100, got "
                        + hits
                        + " of "
                        + sampled);
    }

    /**
     * The snowy fortress builds its walls of packed ice, its bridges of blue ice, and puts about
     * {@link #SNOWY_SNOW_PERCENT} blocks in 100 of snow among them (and some blue ice among the
     * packed ice of its walls); its windows are ice, the one of the four that the game draws
     * translucent (its texture has an alpha of 190, the others 255; {@code SpriteContents.java:82},
     * {@code BakedQuad.java:76}). The counts come from a fortress placed in a snowy plains, not
     * from the palette alone.
     */
    public static void snowyFortressWeightsBlocksByStrength(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(1200, 1200);
        StructureStart start = start(helper, level, "fortress_overworld", chunk);
        BoundingBox box = start.getBoundingBox();
        List<ChunkPos> chunks = chunks(box);
        for (ChunkPos each : chunks) {
            level.setChunkForced(each.x(), each.z(), true);
            level.getChunk(each.x(), each.z());
        }
        fillBiome(helper, level, box, Biomes.SNOWY_PLAINS);
        for (ChunkPos each : chunks) place(level, start, each);
        Map<Block, Integer> counts = new LinkedHashMap<>();
        for (StructurePiece piece : start.getPieces()) {
            BoundingBox pieceBox = piece.getBoundingBox();
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            pieceBox.minX(),
                            pieceBox.minY(),
                            pieceBox.minZ(),
                            pieceBox.maxX(),
                            pieceBox.maxY(),
                            pieceBox.maxZ())) {
                BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.PACKED_ICE)
                        || state.is(Blocks.BLUE_ICE)
                        || state.is(Blocks.ICE)
                        || state.is(Blocks.SNOW_BLOCK)
                        || state.is(Blocks.GLASS_PANE)) {
                    counts.merge(state.getBlock(), 1, Integer::sum);
                }
            }
        }
        for (ChunkPos each : chunks) level.setChunkForced(each.x(), each.z(), false);
        int packed = counts.getOrDefault(Blocks.PACKED_ICE, 0);
        int blue = counts.getOrDefault(Blocks.BLUE_ICE, 0);
        int ice = counts.getOrDefault(Blocks.ICE, 0);
        int snow = counts.getOrDefault(Blocks.SNOW_BLOCK, 0);
        int walls = packed + blue + snow;
        System.out.println(
                "[DSV] Snowy fortress: "
                        + packed
                        + " packed ice, "
                        + blue
                        + " blue ice, "
                        + ice
                        + " ice, "
                        + snow
                        + " snow of "
                        + walls
                        + " wall blocks");
        helper.assertTrue(walls > 100, "The snowy fortress must build walls, got " + counts);
        helper.assertTrue(
                packed > 0 && blue > 0,
                "The snowy fortress must hold packed ice and blue ice, got " + counts);
        helper.assertTrue(
                snow * 100 >= walls * (SNOWY_SNOW_PERCENT - 1)
                        && snow * 100 <= walls * (SNOWY_SNOW_PERCENT + 1),
                "Snow must stay at about "
                        + SNOWY_SNOW_PERCENT
                        + " blocks in 100 of the snowy fortress, got "
                        + snow
                        + " of "
                        + walls
                        + " wall blocks");
        helper.assertTrue(
                ice > 0, "The snowy fortress must fill its windows with ice, got " + counts);
        helper.assertTrue(
                !counts.containsKey(Blocks.GLASS_PANE),
                "The snowy fortress must hold no glass pane, got " + counts);
        helper.succeed();
    }

    /**
     * A placed snowy fortress wears the accent in the pieces the palette names: blue ice is most of
     * each named piece's wall blocks, and elsewhere it stays at its {@link #SNOWY_BLUE_PERCENT}
     * blocks in 100 of the main mix. The test reads the world, not the palette, so a piece id the
     * game does not know, or a mixin that names the wrong piece, fails here.
     */
    public static void placedFortressWearsTheAccentInItsPieces(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(1300, 1300);
        StructureStart start = start(helper, level, "fortress_overworld", chunk);
        BoundingBox box = start.getBoundingBox();
        List<ChunkPos> chunks = chunks(box);
        for (ChunkPos each : chunks) {
            level.setChunkForced(each.x(), each.z(), true);
            level.getChunk(each.x(), each.z());
        }
        fillBiome(helper, level, box, Biomes.SNOWY_PLAINS);
        for (ChunkPos each : chunks) place(level, start, each);
        StructurePalettes.Palette palette =
                palette(helper, "fortress_overworld", Biomes.SNOWY_PLAINS);
        StructurePalettes.Accent accent = palette.accent();
        helper.assertTrue(accent != null, "The snowy fortress must name an accent");
        Set<Identifier> named = accent.pieces();
        Map<Identifier, Integer> blueIn = new LinkedHashMap<>();
        Map<Identifier, Integer> wallsIn = new LinkedHashMap<>();
        int blueOut = 0;
        int wallsOut = 0;
        for (StructurePiece piece : start.getPieces()) {
            Identifier id = BuiltInRegistries.STRUCTURE_PIECE.getKey(piece.getType());
            BoundingBox pieceBox = piece.getBoundingBox();
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            pieceBox.minX(),
                            pieceBox.minY(),
                            pieceBox.minZ(),
                            pieceBox.maxX(),
                            pieceBox.maxY(),
                            pieceBox.maxZ())) {
                BlockState state = level.getBlockState(pos);
                boolean blue = state.is(Blocks.BLUE_ICE);
                if (!blue && !state.is(Blocks.PACKED_ICE) && !state.is(Blocks.SNOW_BLOCK)) {
                    continue;
                }
                if (named.contains(id)) {
                    wallsIn.merge(id, 1, Integer::sum);
                    if (blue) blueIn.merge(id, 1, Integer::sum);
                } else {
                    wallsOut++;
                    if (blue) blueOut++;
                }
            }
        }
        for (ChunkPos each : chunks) level.setChunkForced(each.x(), each.z(), false);
        System.out.println(
                "[DSV] Snowy fortress accent: blue ice "
                        + blueIn
                        + " of "
                        + wallsIn
                        + " wall blocks in the named pieces, "
                        + blueOut
                        + " of "
                        + wallsOut
                        + " elsewhere");
        helper.assertTrue(
                wallsOut > 0
                        && blueOut * 100 >= wallsOut * (SNOWY_BLUE_PERCENT - 1)
                        && blueOut * 100 <= wallsOut * (SNOWY_BLUE_PERCENT + 1),
                "Blue ice must stay at about "
                        + SNOWY_BLUE_PERCENT
                        + " blocks in 100 outside the pieces the palette names, got "
                        + blueOut
                        + " of "
                        + wallsOut);
        for (Identifier id : named) {
            int walls = wallsIn.getOrDefault(id, 0);
            int blue = blueIn.getOrDefault(id, 0);
            helper.assertTrue(
                    walls > 0 && blue * 100 >= walls * ACCENT_PIECE_MIN_BLUE_PERCENT,
                    "The accent piece "
                            + id
                            + " must wear the accent, found "
                            + blue
                            + " blue ice of "
                            + walls
                            + " wall blocks");
        }
        helper.succeed();
    }

    /**
     * The badlands fortress builds of the red sandstone family alone, as the desert fortress builds
     * of sandstone: terracotta of any colour would add a second colour to the walls (owner, 28 Nov
     * 2026).
     */
    public static void badlandsFortressUsesNoTerracotta(GameTestHelper helper) {
        StructurePalettes.Palette palette = palette(helper, "fortress_overworld", Biomes.BADLANDS);
        for (BlockState target : palette.targets()) {
            helper.assertTrue(
                    !target.is(BlockTags.TERRACOTTA),
                    "The badlands fortress must place no terracotta, found " + target);
        }
        StructurePalettes.Choice walls =
                palette.choiceFor(Blocks.NETHER_BRICKS.defaultBlockState());
        for (BlockState wall : walls.states()) {
            helper.assertTrue(
                    BuiltInRegistries.BLOCK.getKey(wall.getBlock()).getPath().contains("sandstone"),
                    "The badlands fortress must build its walls of sandstone, found " + wall);
        }
        helper.succeed();
    }

    /**
     * The soul sand valley village lays soul soil and soul sand and no bone block, and the basalt
     * deltas village lays no gilded blackstone, among the blocks its ground still mixes (owner, 28
     * Nov 2026).
     */
    public static void villageGroundHoldsNoBoneOrGildedBlocks(GameTestHelper helper) {
        assertGroundBlocks(
                helper,
                Biomes.SOUL_SAND_VALLEY,
                List.of(Blocks.SOUL_SOIL, Blocks.SOUL_SAND),
                List.of(Blocks.BONE_BLOCK));
        assertGroundBlocks(
                helper,
                Biomes.BASALT_DELTAS,
                List.of(Blocks.BLACKSTONE, Blocks.BASALT),
                List.of(Blocks.GILDED_BLACKSTONE));
        helper.succeed();
    }

    private static void assertGroundBlocks(
            GameTestHelper helper,
            ResourceKey<Biome> biome,
            List<Block> expected,
            List<Block> forbidden) {
        StructurePalettes.Palette palette = palette(helper, "village_nether", biome);
        Set<BlockState> placed = new HashSet<>(palette.targets());
        placed.addAll(palette.ground().states());
        for (Block block : expected) {
            helper.assertTrue(
                    palette.ground().states().contains(block.defaultBlockState()),
                    "The village in " + biome.identifier() + " must lay " + block);
        }
        for (Block block : forbidden) {
            helper.assertTrue(
                    placed.stream().noneMatch(state -> state.is(block)),
                    "The village in " + biome.identifier() + " must place no " + block);
        }
    }

    /**
     * A fortress placed in a jungle grows vines on its walls, each one supported where the game's
     * own vine rule keeps it; the swamp and plains fortresses grow none (owner, 28 Nov 2026: "just
     * for the jungle ones").
     */
    public static void jungleFortressesGrowVines(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int x = 1500;
        for (ResourceKey<Biome> biome :
                List.<ResourceKey<Biome>>of(
                        Biomes.JUNGLE, Biomes.SWAMP, Biomes.PLAINS, Biomes.BADLANDS)) {
            ChunkPos chunk = new ChunkPos(x, 1500);
            x += 40;
            StructureStart start = start(helper, level, "fortress_overworld", chunk);
            BoundingBox box = start.getBoundingBox().inflatedBy(1);
            List<ChunkPos> chunks = chunks(box);
            for (ChunkPos each : chunks) {
                level.setChunkForced(each.x(), each.z(), true);
                level.getChunk(each.x(), each.z());
            }
            fillBiome(helper, level, box, biome);
            for (ChunkPos each : chunks) place(level, start, each);
            int vines = 0;
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            box.minX(),
                            box.minY(),
                            box.minZ(),
                            box.maxX(),
                            box.maxY(),
                            box.maxZ())) {
                BlockState state = level.getBlockState(pos);
                if (!state.is(Blocks.VINE)) continue;
                vines++;
                helper.assertTrue(
                        state.canSurvive(level, pos), "The vine at " + pos + " must stay attached");
            }
            for (ChunkPos each : chunks) level.setChunkForced(each.x(), each.z(), false);
            System.out.println("[DSV] Fortress vines in " + biome.identifier() + ": " + vines);
            if (biome == Biomes.JUNGLE) {
                helper.assertTrue(
                        vines >= MIN_JUNGLE_VINES,
                        "The jungle fortress must grow at least "
                                + MIN_JUNGLE_VINES
                                + " vines, got "
                                + vines);
            } else {
                helper.assertTrue(
                        vines == 0,
                        "The fortress in "
                                + biome.identifier()
                                + " must grow no vines, got "
                                + vines);
            }
        }
        helper.succeed();
    }

    /**
     * A start of variant {@code id} in {@code chunk}, assembled as {@code Structure.generate} does
     * ({@code Structure.java:99-107}) without the island check of {@link SolidGround}, which a flat
     * test world cannot satisfy.
     */
    static StructureStart start(
            GameTestHelper helper, ServerLevel level, String id, ChunkPos chunk) {
        Structure structure =
                level.registryAccess()
                        .lookupOrThrow(Registries.STRUCTURE)
                        .getOrThrow(
                                ResourceKey.create(
                                        Registries.STRUCTURE, DimensionStructureVariants.of(id)))
                        .value();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        Structure.GenerationContext context =
                new Structure.GenerationContext(
                        level.registryAccess(),
                        generator,
                        generator.getBiomeSource(),
                        randomState.createClimateSampler(
                                SamplerContext.builder().enableCaches().build()),
                        randomState,
                        level.getStructureTemplateManager(),
                        level.getSeed(),
                        chunk,
                        level,
                        biome -> true);
        StructureStart start =
                structure
                        .findValidGenerationPoint(context)
                        .map(
                                stub ->
                                        new StructureStart(
                                                structure,
                                                chunk,
                                                0,
                                                stub.getPiecesBuilder().build()))
                        .orElse(StructureStart.INVALID_START);
        helper.assertTrue(start.isValid(), id + " generated no pieces");
        return start;
    }

    /**
     * Fills the biome of {@code box} with {@code biome}, so the palette picks it. The command
     * refuses a volume above the {@code max_block_modifications} game rule ({@code
     * FillBiomeCommand.java:127-130}) and rounds each corner down to a quart boundary ({@code
     * :83-89}), so the box goes in cubes small enough to stay under the limit once rounded.
     */
    static void fillBiome(
            GameTestHelper helper, ServerLevel level, BoundingBox box, ResourceKey<Biome> biome) {
        Holder<Biome> holder =
                level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        int limit = level.getGameRules().get(GameRules.MAX_BLOCK_MODIFICATIONS);
        int side = 1;
        while ((side + 3) * (side + 3) * (side + 3) <= limit) side++;
        side--;
        for (int x = box.minX(); x <= box.maxX(); x += side) {
            for (int y = box.minY(); y <= box.maxY(); y += side) {
                for (int z = box.minZ(); z <= box.maxZ(); z += side) {
                    var result =
                            FillBiomeCommand.fill(
                                    level,
                                    new BlockPos(x, y, z),
                                    new BlockPos(
                                            Math.min(box.maxX(), x + side - 1),
                                            Math.min(box.maxY(), y + side - 1),
                                            Math.min(box.maxZ(), z + side - 1)),
                                    holder);
                    result.ifRight(
                            error -> {
                                if (error.getType() == FillBiomeCommand.ERROR_NO_BIOMES_SET) {
                                    return;
                                }
                                throw new AssertionError("Could not fill the biome", error);
                            });
                }
            }
        }
    }

    static List<ChunkPos> chunks(BoundingBox box) {
        List<ChunkPos> chunks = new ArrayList<>();
        ChunkPos.rangeClosed(
                        ChunkPos.containing(new BlockPos(box.minX(), 0, box.minZ())),
                        ChunkPos.containing(new BlockPos(box.maxX(), 0, box.maxZ())))
                .forEach(chunks::add);
        return chunks;
    }

    static void place(ServerLevel level, StructureStart start, ChunkPos chunk) {
        start.placeInChunk(
                level,
                level.structureManager(),
                level.getChunkSource().getGenerator(),
                level.getRandom(),
                new BoundingBox(
                        chunk.getMinBlockX(),
                        level.getMinY(),
                        chunk.getMinBlockZ(),
                        chunk.getMaxBlockX(),
                        level.getMaxY() + 1,
                        chunk.getMaxBlockZ()),
                chunk);
    }

    /**
     * A Nether village lays its biome's ground as a patch whose edge wanders around the pieces,
     * mixes the biome's blocks in it, covers every column under the pieces, and lays the same patch
     * at the same place every time.
     */
    public static void villageGroundIsANaturalPatch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StructurePalettes.Palette palette =
                palette(helper, "village_nether", Biomes.CRIMSON_FOREST);
        BlockPos corner = helper.absolutePos(BlockPos.ZERO).offset(4096, 0, 4096);
        int y = 200;
        BoundingBox pieceBox =
                new BoundingBox(
                        corner.getX(),
                        y,
                        corner.getZ(),
                        corner.getX() + 15,
                        y + 3,
                        corner.getZ() + 8);
        BoundingBox area = pieceBox.inflatedBy(16, 0, 16);
        List<StructurePiece> pieces = List.of(new BoxPiece(pieceBox));
        List<BlockState> first = layGround(level, palette, pieces, area, y);
        List<BlockState> second = layGround(level, palette, pieces, area, y);
        clearGround(level, area, y);
        helper.assertTrue(first.equals(second), "The village must lay the same ground every time");

        Set<BlockState> blocks = new HashSet<>();
        int outside = 0;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        int index = 0;
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int z = area.minZ(); z <= area.maxZ(); z++) {
                BlockState ground = first.get(index++);
                boolean under = pieceBox.isInside(new BlockPos(x, y, z));
                if (ground.isAir()) {
                    helper.assertTrue(!under, "No ground under the piece at " + x + " " + z);
                    continue;
                }
                blocks.add(ground);
                if (!under) outside++;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        int laid = (int) first.stream().filter(state -> !state.isAir()).count();
        helper.assertTrue(outside > 0, "The ground must reach past the pieces");
        helper.assertTrue(
                laid < (maxX - minX + 1) * (maxZ - minZ + 1),
                "The ground must not fill a rectangle");
        helper.assertTrue(
                blocks.contains(Blocks.CRIMSON_NYLIUM.defaultBlockState())
                        && blocks.contains(Blocks.NETHERRACK.defaultBlockState()),
                "Crimson forest ground must mix nylium and netherrack, got " + blocks);
        helper.succeed();
    }

    /** Lays the ground over a stone floor in {@code area} and returns the ground row, x then z. */
    private static List<BlockState> layGround(
            ServerLevel level,
            StructurePalettes.Palette palette,
            List<StructurePiece> pieces,
            BoundingBox area,
            int y) {
        clearGround(level, area, y);
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int z = area.minZ(); z <= area.maxZ(); z++) {
                level.setBlock(new BlockPos(x, y - 1, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        ChunkPos.rangeClosed(
                        ChunkPos.containing(new BlockPos(area.minX(), y, area.minZ())),
                        ChunkPos.containing(new BlockPos(area.maxX(), y, area.maxZ())))
                .forEach(
                        chunk ->
                                StructureGround.lay(
                                        level,
                                        level.getChunkSource().getGenerator(),
                                        palette,
                                        pieces,
                                        chunk));
        List<BlockState> row = new ArrayList<>();
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int z = area.minZ(); z <= area.maxZ(); z++) {
                row.add(level.getBlockState(new BlockPos(x, y, z)));
            }
        }
        return row;
    }

    /** Clears the floor, the ground and anything grown on it, chunk margin included. */
    private static void clearGround(ServerLevel level, BoundingBox area, int y) {
        BoundingBox chunks =
                new BoundingBox(
                        SectionPos.blockToSectionCoord(area.minX()) * 16 - 16,
                        y - 1,
                        SectionPos.blockToSectionCoord(area.minZ()) * 16 - 16,
                        SectionPos.blockToSectionCoord(area.maxX()) * 16 + 31,
                        y + 32,
                        SectionPos.blockToSectionCoord(area.maxZ()) * 16 + 31);
        for (BlockPos pos :
                BlockPos.betweenClosed(
                        chunks.minX(),
                        chunks.minY(),
                        chunks.minZ(),
                        chunks.maxX(),
                        chunks.maxY(),
                        chunks.maxZ())) {
            if (!level.getBlockState(pos).isAir()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
    }

    /** The main block the fortress puts in place of nether bricks in this biome. */
    private static void assertMain(
            GameTestHelper helper, String id, ResourceKey<Biome> biome, Block expected) {
        StructurePalettes.Choice choice =
                palette(helper, id, biome).choiceFor(Blocks.NETHER_BRICKS.defaultBlockState());
        helper.assertTrue(
                choice != null && choice.main().is(expected),
                id + " in " + biome.identifier() + " must build mainly of " + expected);
    }

    /** What the plains fortress puts in place of nether bricks. */
    private static StructurePalettes.Choice brickChoice(GameTestHelper helper) {
        return palette(helper, "fortress_overworld", Biomes.PLAINS)
                .choiceFor(Blocks.NETHER_BRICKS.defaultBlockState());
    }

    /** Asserts the ground block the variant lays under its footprint in this biome. */
    private static void assertGround(
            GameTestHelper helper, String id, ResourceKey<Biome> biome, Block expected) {
        var biomes = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        StructurePalettes.Choice ground =
                StructurePalettes.palette(
                                DimensionStructureVariants.of(id), biomes.getOrThrow(biome))
                        .ground();
        helper.assertTrue(
                ground != null && ground.main().is(expected),
                id + " must lay " + expected + " as the ground in " + biome.identifier());
    }

    /** Asserts that every named biome answers with a palette of its own. */
    private static void assertDistinctPalettes(
            GameTestHelper helper, String id, List<ResourceKey<Biome>> biomes) {
        Set<Set<BlockState>> seen = new HashSet<>();
        for (ResourceKey<Biome> biome : biomes) {
            Set<BlockState> targets = palette(helper, id, biome).targets();
            helper.assertTrue(
                    seen.add(targets),
                    id
                            + " uses the same palette in "
                            + biome.identifier()
                            + " as in another biome");
        }
    }

    private static BlockState remap(
            GameTestHelper helper, String id, ResourceKey<Biome> biome, BlockState source) {
        StructurePalettes.Palette previous = StructurePalettes.push(palette(helper, id, biome));
        try {
            return StructurePalettes.remap(source, BlockPos.ZERO);
        } finally {
            StructurePalettes.restore(previous);
        }
    }

    private static void assertRemap(
            GameTestHelper helper,
            String id,
            ResourceKey<Biome> biome,
            BlockState source,
            BlockState expected) {
        BlockState actual = remap(helper, id, biome, source);
        helper.assertTrue(
                actual == expected,
                id
                        + " in "
                        + biome.identifier()
                        + ": expected "
                        + expected
                        + " for "
                        + source
                        + ", got "
                        + actual);
    }

    private static StructurePalettes.Palette palette(
            GameTestHelper helper, String id, ResourceKey<Biome> biome) {
        Holder<Biome> holder =
                helper.getLevel()
                        .registryAccess()
                        .lookupOrThrow(Registries.BIOME)
                        .getOrThrow(biome);
        StructurePalettes.Palette palette =
                StructurePalettes.palette(DimensionStructureVariants.of(id), holder);
        helper.assertTrue(palette != null, id + " has no palette in " + biome.identifier());
        return palette;
    }

    private static Structure structure(GameTestHelper helper, Identifier id) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(id);
    }

    /**
     * Minimal real piece: its write passes through StructureStart and Level, not a mock remapper.
     */
    private static final class ProbePiece extends StructurePiece {
        private final BlockPos pos;
        private final RuntimeException failure;

        private ProbePiece(BlockPos pos, RuntimeException failure) {
            super(StructurePieceType.NETHER_FORTRESS_BRIDGE_STRAIGHT, 0, new BoundingBox(pos));
            this.pos = pos;
            this.failure = failure;
        }

        @Override
        protected void addAdditionalSaveData(
                StructurePieceSerializationContext context, CompoundTag tag) {
            throw new UnsupportedOperationException("The placement probe is never serialized");
        }

        @Override
        public void postProcess(
                WorldGenLevel level,
                StructureManager structures,
                ChunkGenerator generator,
                RandomSource random,
                BoundingBox bounds,
                ChunkPos chunk,
                BlockPos pivot) {
            level.setBlock(pos, Blocks.NETHER_BRICKS.defaultBlockState(), 2);
            if (failure != null) throw failure;
        }
    }

    /** A piece that only has a footprint, for the ground around it. */
    private static final class BoxPiece extends StructurePiece {
        private BoxPiece(BoundingBox box) {
            super(StructurePieceType.NETHER_FORTRESS_BRIDGE_STRAIGHT, 0, box);
        }

        @Override
        protected void addAdditionalSaveData(
                StructurePieceSerializationContext context, CompoundTag tag) {
            throw new UnsupportedOperationException("The ground probe is never serialized");
        }

        @Override
        public void postProcess(
                WorldGenLevel level,
                StructureManager structures,
                ChunkGenerator generator,
                RandomSource random,
                BoundingBox bounds,
                ChunkPos chunk,
                BlockPos pivot) {}
    }
}
