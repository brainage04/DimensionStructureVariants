package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.gametest.ServerGameTest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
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
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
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

    private static final int FIRST_PALETTE_CHUNK_X = 3000;
    private static final int PALETTE_CHUNK_Z = 3000;

    /** Wider than any of the structures, so none is placed over another. */
    private static final int PALETTE_CHUNK_SPACING = 40;

    private PaletteGameTests() {}

    @ServerGameTest
    public static void fenceConnectionsSurviveWallConversion(final GameTestHelper helper) {
        for (int mask = 0; mask < 16; mask++) {
            final boolean north = (mask & 1) != 0;
            final boolean east = (mask & 2) != 0;
            final boolean south = (mask & 4) != 0;
            final boolean west = (mask & 8) != 0;
            final BlockState expected =
                    Blocks.END_STONE_BRICK_WALL
                            .defaultBlockState()
                            .setValue(
                                    BlockStateProperties.NORTH_WALL,
                                    north ? WallSide.LOW : WallSide.NONE)
                            .setValue(
                                    BlockStateProperties.EAST_WALL,
                                    east ? WallSide.LOW : WallSide.NONE)
                            .setValue(
                                    BlockStateProperties.SOUTH_WALL,
                                    south ? WallSide.LOW : WallSide.NONE)
                            .setValue(
                                    BlockStateProperties.WEST_WALL,
                                    west ? WallSide.LOW : WallSide.NONE);
            final BlockState fence =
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
            final BlockState netherFence =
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

    @ServerGameTest
    public static void dimensionMaterialsAndProperties(final GameTestHelper helper) {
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
    @ServerGameTest
    public static void biomeGroupsGetTheirOwnPalette(final GameTestHelper helper) {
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
            for (StructurePalettes.Palette palette :
                    palettes(helper, "fortress_overworld", biome)) {
                helper.assertTrue(
                        !palette.targets().contains(Blocks.NETHER_BRICKS.defaultBlockState()),
                        "The Overworld fortress must not keep vanilla nether brick in "
                                + biome.identifier());
            }
        }
        assertMain(helper, "fortress_overworld", Biomes.PLAINS, Blocks.STONE_BRICKS);
        assertMain(helper, "fortress_overworld", Biomes.DESERT, Blocks.SANDSTONE);
        assertMain(helper, "fortress_overworld", Biomes.OCEAN, Blocks.PRISMARINE_BRICKS);
        assertMain(
                helper,
                "fortress_overworld",
                Biomes.MUSHROOM_FIELDS,
                "fortress_mushroom_white",
                Blocks.MUSHROOM_STEM);
        assertMain(
                helper,
                "fortress_overworld",
                Biomes.MUSHROOM_FIELDS,
                "fortress_mushroom_red",
                Blocks.RED_MUSHROOM_BLOCK);
        helper.succeed();
    }

    /**
     * Every vanilla biome a variant can start in has a rule of its own. The default palette is for
     * what no rule foresees (a datapack's biome, or a centre outside the variant's biomes), so a
     * vanilla biome that reaches it, for example one a new game version adds to {@code
     * #minecraft:is_overworld}, needs a rule written for it.
     */
    @ServerGameTest
    public static void everyTargetedBiomeResolvesAPalette(final GameTestHelper helper) {
        final var registries = helper.getLevel().registryAccess();
        final var structures = registries.lookupOrThrow(Registries.STRUCTURE);
        final var biomes = registries.lookupOrThrow(Registries.BIOME);
        for (StructureVariantCatalog.Variant variant : StructureVariantCatalog.VARIANTS) {
            final Identifier id = variant.structure().identifier();
            helper.assertTrue(
                    StructurePalettes.palette(id, biomes.getOrThrow(variant.targetBiome())) != null,
                    id + " has no palette");
            final List<String> missing = new ArrayList<>();
            for (Holder<Biome> biome :
                    structures.getOrThrow(variant.structure()).value().biomes()) {
                final Identifier biomeId = biome.unwrapKey().orElseThrow().identifier();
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

    @ServerGameTest
    public static void placementRestoresContextAfterSuccessAndFailure(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 2, 0));
        final BoundingBox bounds = new BoundingBox(pos);
        final Structure structure =
                structure(helper, DimensionStructureVariants.of("fortress_overworld"));
        for (boolean fail : new boolean[] {false, true}) {
            final RuntimeException failure = new RuntimeException("Deliberate piece failure");
            final StructureStart start =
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
                if (exception != failure) {
                    throw exception;
                }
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

    @ServerGameTest
    public static void nestedAndWorkerContextsStayIsolated(final GameTestHelper helper) {
        final var biomes = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        final StructurePalettes.Palette previous =
                StructurePalettes.push(
                        StructurePalettes.palette(
                                DimensionStructureVariants.of("fortress_overworld"),
                                biomes.getOrThrow(Biomes.PLAINS)));
        try {
            final BlockState source = Blocks.NETHER_BRICKS.defaultBlockState();
            final BlockPos pos = BlockPos.ZERO;
            final AtomicReference<BlockState> workerResult = new AtomicReference<>();
            final Thread worker =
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
            final StructurePalettes.Palette outer =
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
    @ServerGameTest
    public static void fortressWallsAreTexturedAndWindowsSeeThrough(final GameTestHelper helper) {
        final BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        final BlockState fence =
                Blocks.NETHER_BRICK_FENCE
                        .defaultBlockState()
                        .setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.WEST, true);
        for (ResourceKey<Biome> biome : TEXTURED_FORTRESS_BIOMES) {
            final StructurePalettes.Palette palette = palette(helper, "fortress_overworld", biome);
            final Set<BlockState> walls = new HashSet<>();
            for (BlockPos pos : BlockPos.betweenClosed(0, 64, 0, 15, 67, 15)) {
                final BlockState block = palette.remap(brick, pos);
                helper.assertTrue(
                        block == palette.remap(brick, pos.immutable()),
                        "fortress_overworld in "
                                + biome.identifier()
                                + " must pick the same block every time at "
                                + pos);
                walls.add(block);
            }
            helper.assertTrue(
                    walls.size() >= (biome == Biomes.OCEAN ? 2 : MIN_FORTRESS_WALL_VARIANTS),
                    "fortress_overworld in "
                            + biome.identifier()
                            + " must texture its walls with multiple blocks, got "
                            + walls);
        }
        for (ResourceKey<Biome> biome : FORTRESS_BIOMES) {
            for (StructurePalettes.Palette palette :
                    palettes(helper, "fortress_overworld", biome)) {
                final BlockState window = palette.remap(fence, BlockPos.ZERO);
                helper.assertTrue(
                        !(window.getBlock() instanceof WallBlock) && !window.isSolidRender(),
                        "fortress_overworld in "
                                + biome.identifier()
                                + " ("
                                + palette.name()
                                + ") must fill its windows with a see-through block, got "
                                + window);
            }
        }
        helper.succeed();
    }

    /**
     * The snowy fortress follows the ocean monument's design: one main block for the walls, and one
     * accent block in the pieces the palette names. The monument gives its three prismarines one
     * role each ({@code OceanMonumentPieces.java:1417-1419}) and uses dark prismarine as trim in
     * about half its room types rather than in a share of every wall.
     */
    @ServerGameTest
    public static void accentPiecesWearTheAccentBlock(final GameTestHelper helper) {
        final BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        final Block expectedMain = Blocks.PACKED_ICE;
        final Block expectedAccent = Blocks.BLUE_ICE;
        final ResourceKey<Biome> biome = Biomes.SNOWY_PLAINS;
        final StructurePalettes.Palette palette = palette(helper, "fortress_overworld", biome);
        final StructurePalettes.Accent accent = palette.accent();
        helper.assertTrue(
                accent != null,
                "fortress_overworld in " + biome.identifier() + " must name an accent");
        final BlockState main = palette.choiceFor(brick).main();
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
            final Identifier previous = StructurePalettes.pushPiece(piece);
            try {
                final BlockState block = palette.choiceFor(brick).main();
                if (accentBlock == null) {
                    accentBlock = block;
                }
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
        final BlockState fence = Blocks.NETHER_BRICK_FENCE.defaultBlockState();
        final Block expectedWindow = Blocks.ICE;
        final Block expectedRail = Blocks.PACKED_ICE;
        helper.assertTrue(
                palette.remap(fence, BlockPos.ZERO).is(expectedWindow),
                "fortress_overworld in "
                        + biome.identifier()
                        + " must fill its windows with "
                        + expectedWindow);
        final Identifier railPiece = accent.pieces().iterator().next();
        final Identifier beforeRail = StructurePalettes.pushPiece(railPiece);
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
        final Identifier previous =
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
        helper.succeed();
    }

    /**
     * The mushroom fields pick one of two whole palettes per fortress: all pale, with mushroom-stem
     * walls and pale oak trim, or all red, with red mushroom-block walls and red nether-brick trim.
     * Neither mixes red with white or brown mushroom blocks.
     */
    @ServerGameTest
    public static void mushroomFortressesKeepTheirColours(final GameTestHelper helper) {
        final List<StructurePalettes.Palette> mushroom =
                palettes(helper, "fortress_overworld", Biomes.MUSHROOM_FIELDS);
        helper.assertTrue(
                mushroom.stream()
                        .map(StructurePalettes.Palette::name)
                        .toList()
                        .equals(List.of("fortress_mushroom_white", "fortress_mushroom_red")),
                "The mushroom fields must offer a white and a red fortress palette, got "
                        + mushroom.stream().map(StructurePalettes.Palette::name).toList());
        final StructurePalettes.Palette white = mushroom.getFirst();
        final StructurePalettes.Palette red = mushroom.getLast();
        final BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        final BlockState fence = Blocks.NETHER_BRICK_FENCE.defaultBlockState();
        final BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
        helper.assertTrue(
                white.choiceFor(brick).main().is(Blocks.MUSHROOM_STEM),
                "The white mushroom fortress must build of mushroom stems");
        helper.assertTrue(
                white.choiceFor(Blocks.NETHER_BRICK_STAIRS.defaultBlockState())
                        .main()
                        .is(Blocks.PALE_OAK_STAIRS),
                "The white mushroom fortress must use pale oak stairs");
        helper.assertTrue(
                white.choiceFor(Blocks.NETHER_BRICK_SLAB.defaultBlockState())
                        .main()
                        .is(Blocks.PALE_OAK_SLAB),
                "The white mushroom fortress must use pale oak slabs");
        helper.assertTrue(
                white.choiceFor(magma).main().is(Blocks.PALE_OAK_PLANKS),
                "The white mushroom fortress must use pale oak trim");
        helper.assertTrue(
                white.remap(fence, BlockPos.ZERO).is(Blocks.STAINED_GLASS_PANE.white()),
                "The white mushroom fortress must fill its windows with white stained glass panes");
        helper.assertTrue(
                red.choiceFor(brick).main().is(Blocks.RED_MUSHROOM_BLOCK),
                "The red mushroom fortress must build of red mushroom blocks");
        helper.assertTrue(
                red.choiceFor(Blocks.NETHER_BRICK_STAIRS.defaultBlockState())
                        .main()
                        .is(Blocks.RED_NETHER_BRICK_STAIRS),
                "The red mushroom fortress must use red nether brick stairs");
        helper.assertTrue(
                red.choiceFor(Blocks.NETHER_BRICK_SLAB.defaultBlockState())
                        .main()
                        .is(Blocks.RED_NETHER_BRICK_SLAB),
                "The red mushroom fortress must use red nether brick slabs");
        helper.assertTrue(
                red.choiceFor(magma).main().is(Blocks.RED_NETHER_BRICKS),
                "The red mushroom fortress must use red nether brick trim");
        helper.assertTrue(
                red.remap(fence, BlockPos.ZERO).is(Blocks.STAINED_GLASS_PANE.red()),
                "The red mushroom fortress must fill its windows with red stained glass panes");
        for (BlockState target : white.targets()) {
            final String path = BuiltInRegistries.BLOCK.getKey(target.getBlock()).getPath();
            helper.assertTrue(
                    !path.contains("red_mushroom")
                            && !path.contains("red_nether_brick")
                            && !path.startsWith("red_stained_glass")
                            && !path.equals("brown_mushroom_block"),
                    "The white mushroom fortress must use no red or brown mushroom block, got "
                            + path);
        }
        for (BlockState target : red.targets()) {
            final String path = BuiltInRegistries.BLOCK.getKey(target.getBlock()).getPath();
            helper.assertTrue(
                    !path.equals("mushroom_stem")
                            && !path.equals("brown_mushroom_block")
                            && !path.equals("brown_mushroom")
                            && !path.startsWith("white_stained_glass")
                            && !path.startsWith("pale_"),
                    "The red mushroom fortress must use no white, brown or pale block, got "
                            + path);
        }
        final Holder<Biome> biome =
                helper.getLevel()
                        .registryAccess()
                        .lookupOrThrow(Registries.BIOME)
                        .getOrThrow(Biomes.MUSHROOM_FIELDS);
        final Set<String> selected = new HashSet<>();
        for (long seed = 0; seed < 128; seed++) {
            selected.add(
                    StructurePalettes.palette(
                                    DimensionStructureVariants.of("fortress_overworld"),
                                    biome,
                                    seed)
                            .name());
        }
        helper.assertTrue(
                selected.equals(Set.of("fortress_mushroom_white", "fortress_mushroom_red")),
                "Both mushroom fortress palettes must be selectable, got " + selected);
        helper.succeed();
    }

    @ServerGameTest
    public static void rareBlocksKeepTheirShare(final GameTestHelper helper) {
        wallCornicesNeedOpenNeighbors(helper);
        final StructurePalettes.Palette snowy =
                palette(helper, "fortress_overworld", Biomes.SNOWY_PLAINS);
        final StructurePalettes.Palette ocean = palette(helper, "fortress_overworld", Biomes.OCEAN);
        final BlockState brick = Blocks.NETHER_BRICKS.defaultBlockState();
        final BlockState fill = Blocks.NETHERRACK.defaultBlockState();
        assertRareShare(helper, "snowy walls", snowy, brick, Blocks.SNOW_BLOCK, SNOWY_SNOW_PERCENT);
        assertRareShare(helper, "snowy fill", snowy, fill, Blocks.SNOW_BLOCK, SNOWY_SNOW_PERCENT);
        assertRareShare(helper, "snowy walls", snowy, brick, Blocks.BLUE_ICE, SNOWY_BLUE_PERCENT);
        assertRareShare(helper, "snowy fill", snowy, fill, Blocks.BLUE_ICE, SNOWY_BLUE_PERCENT);
        assertRareShare(
                helper, "snowy walls", snowy, brick, Blocks.PACKED_ICE, SNOWY_PACKED_PERCENT);
        assertRareShare(helper, "snowy fill", snowy, fill, Blocks.PACKED_ICE, SNOWY_PACKED_PERCENT);
        final Identifier previous =
                StructurePalettes.pushPiece(Identifier.withDefaultNamespace("nebs"));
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
        for (BlockState target : ocean.targets()) {
            helper.assertTrue(
                    !BuiltInRegistries.BLOCK
                            .getKey(target.getBlock())
                            .getPath()
                            .contains("dark_prismarine"),
                    "The ocean fortress must use no dark prismarine, got " + target);
        }
        oceanFloorsFollowGeometry(helper);
        templateDetailsFollowPalettes(helper);
        templateSurfacesRespectRoofsAndChunkOrder(helper);
        fortressSurfacesFollowSourceGeometry(helper);
        bastionSurfacesRespectRoofTemplates(helper);
        helper.succeed();
    }

    private static void wallCornicesNeedOpenNeighbors(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos source = helper.absolutePos(new BlockPos(160, 2, 1));
        final ChunkPos first = ChunkPos.containing(source.offset(16, 0, 0));
        final BlockPos destination =
                new BlockPos(first.getMinBlockX() + 15, source.getY(), first.getMinBlockZ() + 1);
        final Vec3i size = new Vec3i(6, 4, 4);
        final BlockState topStair =
                Blocks.PURPUR_STAIRS
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HALF, Half.TOP)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        helper.assertTrue(
                topStair.isFaceSturdy(level, source, Direction.UP),
                "A top-half stair has a full supporting top face");
        for (BlockState cornice : List.of(Blocks.PURPUR_BLOCK.defaultBlockState(), topStair)) {
            for (BlockPos pos : BlockPos.betweenClosed(source, source.offset(5, 3, 3))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (int z = 0; z < size.getZ(); z++) {
                level.setBlock(source.offset(0, 0, z), cornice, 2);
                for (int y = 0; y < size.getY(); y++) {
                    level.setBlock(
                            source.offset(1, y, z), Blocks.PURPUR_BLOCK.defaultBlockState(), 2);
                }
            }
            for (BlockPos pos :
                    BlockPos.betweenClosed(source.offset(4, 0, 0), source.offset(5, 0, 1))) {
                level.setBlock(pos, topStair, 2);
            }
            final StructureTemplate template = new StructureTemplate();
            template.fillFromWorld(level, source, size, false, List.of());
            final BoundingBox area =
                    BoundingBox.fromCorners(destination, destination.offset(5, 3, 3));
            for (ChunkPos chunk : chunks(area)) {
                level.getChunk(chunk.x(), chunk.z());
            }
            List<BlockState> forward = null;
            for (boolean reverse : List.of(false, true)) {
                for (BlockPos pos :
                        BlockPos.betweenClosed(destination, destination.offset(5, 3, 3))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                final List<ChunkPos> order = new ArrayList<>(chunks(area));
                if (reverse) {
                    java.util.Collections.reverse(order);
                }
                for (ChunkPos chunk : order) {
                    final StructurePalettes.Palette palette =
                            palette(helper, "end_city_overworld", Biomes.OCEAN);
                    final StructurePalettes.Palette previous = StructurePalettes.push(palette);
                    final StructurePalettes.SurfaceWrites previousSurfaces =
                            StructurePalettes.pushSurfaceWrites(palette, chunk);
                    try {
                        final BoundingBox bounds =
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
                final BlockState ledge = level.getBlockState(destination.offset(0, 0, 1));
                helper.assertTrue(
                        !ledge.is(Blocks.DARK_PRISMARINE)
                                && !ledge.is(Blocks.DARK_PRISMARINE_STAIRS),
                        "A one-block-wide cornice must not borrow buried wall blocks as walkable floor area");
                final BlockState terrace = level.getBlockState(destination.offset(4, 0, 0));
                helper.assertTrue(
                        terrace.is(Blocks.DARK_PRISMARINE_STAIRS)
                                && terrace.getValue(BlockStateProperties.HALF) == Half.TOP,
                        "An open two-by-two top-stair terrace must remain an eligible floor");
                final List<BlockState> result = new ArrayList<>();
                for (BlockPos pos :
                        BlockPos.betweenClosed(destination, destination.offset(5, 3, 3))) {
                    result.add(level.getBlockState(pos));
                }
                if (forward == null) {
                    forward = result;
                } else {
                    helper.assertTrue(
                            forward.equals(result),
                            "Cornices and terraces must not depend on chunk order");
                }
            }
        }
    }

    private static void oceanFloorsFollowGeometry(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 1));
        for (String variant : List.of("bastion_overworld", "end_city_overworld")) {
            final StructurePalettes.Palette palette = palette(helper, variant, Biomes.OCEAN);
            final StructurePalettes.Palette previous = StructurePalettes.push(palette);
            final StructurePalettes.SurfaceWrites previousSurfaces =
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
                final BlockState slab =
                        Blocks.PRISMARINE_SLAB
                                .defaultBlockState()
                                .setValue(BlockStateProperties.WATERLOGGED, true);
                for (BlockPos pos :
                        BlockPos.betweenClosed(origin.offset(3, 0, 3), origin.offset(4, 0, 4))) {
                    level.setBlock(pos, slab, 2);
                }
                final BlockState stair =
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

    private static void templateDetailsFollowPalettes(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos lampPos = helper.absolutePos(new BlockPos(12, 2, 1));
        final StructureTemplate lamp =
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

        final BlockPos towerPos = helper.absolutePos(new BlockPos(20, 2, 1));
        final StructureTemplate tower =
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
        final BlockPos bannerPos = towerPos.offset(0, 0, 2);
        helper.assertTrue(
                level.getBlockEntity(bannerPos) instanceof BannerBlockEntity,
                "The palette banner must retain its block entity");
        final BannerBlockEntity banner = (BannerBlockEntity) level.getBlockEntity(bannerPos);
        helper.assertTrue(
                banner.getBaseColor() == DyeColor.LIGHT_BLUE,
                "The End-city banner base must follow the ocean palette");
        helper.assertTrue(
                banner.getPatterns().layers().size() == 2
                        && banner.getPatterns().layers().stream()
                                .allMatch(layer -> layer.color() == DyeColor.BLACK),
                "The End-city banner must retain its two neutral black patterns");
    }

    private static void templateSurfacesRespectRoofsAndChunkOrder(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ChunkPos chunk = ChunkPos.containing(helper.absolutePos(new BlockPos(40, 2, 1)));
        final BlockPos origin =
                new BlockPos(
                        chunk.getMinBlockX() + 15,
                        helper.absolutePos(new BlockPos(0, 2, 0)).getY(),
                        chunk.getMinBlockZ() + 1);
        for (String name : List.of("bridge_piece", "base_roof")) {
            List<BlockState> forward = null;
            for (boolean reverse : List.of(false, true)) {
                final EndCityPieces.EndCityPiece piece =
                        new EndCityPieces.EndCityPiece(
                                level.getServer().getStructureTemplateManager(),
                                name,
                                origin,
                                Rotation.NONE,
                                true);
                final BoundingBox box = piece.getBoundingBox();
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
                final StructureStart start =
                        new StructureStart(
                                structure(
                                        helper,
                                        DimensionStructureVariants.of("end_city_overworld")),
                                chunk,
                                0,
                                new PiecesContainer(List.of(piece)));
                final List<ChunkPos> order = new ArrayList<>(chunks(box));
                if (reverse) {
                    java.util.Collections.reverse(order);
                }
                for (ChunkPos each : order) {
                    place(level, start, each);
                }
                final List<BlockState> result = new ArrayList<>();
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
                if (forward == null) {
                    forward = result;
                } else {
                    helper.assertTrue(
                            forward.equals(result),
                            name + " must not depend on chunk placement order");
                }
                if (name.equals("base_roof")) {
                    helper.assertTrue(
                            result.stream()
                                    .noneMatch(
                                            state ->
                                                    state.is(Blocks.DARK_PRISMARINE)
                                                            || state.is(
                                                                    Blocks.DARK_PRISMARINE_STAIRS)
                                                            || state.is(
                                                                    Blocks.DARK_PRISMARINE_SLAB)),
                            "An explicit roof template must stay light");
                } else {
                    helper.assertTrue(
                            level.getBlockState(origin.offset(1, 1, 1)).is(Blocks.DARK_PRISMARINE),
                            "The source bridge deck must use dark prismarine across a chunk boundary");
                }
            }
        }
    }

    private static void fortressSurfacesFollowSourceGeometry(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos origin = helper.absolutePos(new BlockPos(64, 2, 1));
        final BoundingBox box = BoundingBox.fromCorners(origin, origin.offset(4, 9, 18));
        for (ChunkPos chunk : chunks(box)) {
            level.getChunk(chunk.x(), chunk.z());
        }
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
            final NetherFortressPieces.BridgeStraight piece =
                    new NetherFortressPieces.BridgeStraight(
                            0, RandomSource.create(0), box, Direction.SOUTH);
            final StructureStart start =
                    new StructureStart(
                            structure(helper, DimensionStructureVariants.of("fortress_overworld")),
                            ChunkPos.containing(origin),
                            0,
                            new PiecesContainer(List.of(piece)));
            final List<ChunkPos> order = new ArrayList<>(chunks(box));
            if (reverse) {
                java.util.Collections.reverse(order);
            }
            for (ChunkPos each : order) {
                place(level, start, each);
            }
            final List<BlockState> result = new ArrayList<>();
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
            if (forward == null) {
                forward = result;
            } else {
                helper.assertTrue(
                        forward.equals(result), "Fortress floors must not depend on chunk order");
            }
            final BlockState deck = level.getBlockState(origin.offset(2, 4, 8));
            helper.assertTrue(
                    deck.is(Blocks.PRISMARINE) || deck.is(Blocks.PRISMARINE_BRICKS),
                    "The fortress bridge's actual nether-brick deck must become prismarine or"
                            + " prismarine bricks, got "
                            + deck);
            helper.assertTrue(
                    result.stream()
                            .noneMatch(
                                    state ->
                                            state.is(Blocks.DARK_PRISMARINE)
                                                    || state.is(Blocks.DARK_PRISMARINE_STAIRS)
                                                    || state.is(Blocks.DARK_PRISMARINE_SLAB)),
                    "The prismarine fortress must place no dark prismarine");
        }
    }

    private static void bastionSurfacesRespectRoofTemplates(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos origin = helper.absolutePos(new BlockPos(96, 2, 1));
        for (String path :
                List.of(
                        "bastion/treasure/extensions/large_bridge_0",
                        "bastion/treasure/roofs/center_roof")) {
            final SinglePoolElement element =
                    StructurePoolElement.single("minecraft:" + path)
                            .apply(StructureTemplatePool.Projection.RIGID);
            final BoundingBox box =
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
            final PoolElementStructurePiece piece =
                    new PoolElementStructurePiece(
                            level.getServer().getStructureTemplateManager(),
                            element,
                            origin,
                            0,
                            Rotation.NONE,
                            box,
                            LiquidSettings.IGNORE_WATERLOGGING);
            final StructureStart start =
                    new StructureStart(
                            structure(helper, DimensionStructureVariants.of("bastion_overworld")),
                            ChunkPos.containing(origin),
                            0,
                            new PiecesContainer(List.of(piece)));
            for (ChunkPos each : chunks(box)) {
                place(level, start, each);
            }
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
            final GameTestHelper helper,
            final String what,
            final StructurePalettes.Palette palette,
            final BlockState source,
            final Block rare,
            final int percent) {
        int hits = 0;
        int sampled = 0;
        for (BlockPos pos : BlockPos.betweenClosed(0, 64, 0, 63, 67, 63)) {
            sampled++;
            if (palette.remap(source, pos).is(rare)) {
                hits++;
            }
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
    @ServerGameTest
    public static void snowyFortressWeightsBlocksByStrength(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ChunkPos chunk = new ChunkPos(1200, 1200);
        final StructureStart start = start(helper, level, "fortress_overworld", chunk);
        final BoundingBox box = start.getBoundingBox();
        final List<ChunkPos> chunks = chunks(box);
        for (ChunkPos each : chunks) {
            level.setChunkForced(each.x(), each.z(), true);
            level.getChunk(each.x(), each.z());
        }
        fillBiome(helper, level, box, Biomes.SNOWY_PLAINS);
        for (ChunkPos each : chunks) {
            place(level, start, each);
        }
        final Map<Block, Integer> counts = new LinkedHashMap<>();
        for (StructurePiece piece : start.getPieces()) {
            final BoundingBox pieceBox = piece.getBoundingBox();
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            pieceBox.minX(),
                            pieceBox.minY(),
                            pieceBox.minZ(),
                            pieceBox.maxX(),
                            pieceBox.maxY(),
                            pieceBox.maxZ())) {
                final BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.PACKED_ICE)
                        || state.is(Blocks.BLUE_ICE)
                        || state.is(Blocks.ICE)
                        || state.is(Blocks.SNOW_BLOCK)
                        || state.is(Blocks.GLASS_PANE)) {
                    counts.merge(state.getBlock(), 1, Integer::sum);
                }
            }
        }
        for (ChunkPos each : chunks) {
            level.setChunkForced(each.x(), each.z(), false);
        }
        final int packed = counts.getOrDefault(Blocks.PACKED_ICE, 0);
        final int blue = counts.getOrDefault(Blocks.BLUE_ICE, 0);
        final int ice = counts.getOrDefault(Blocks.ICE, 0);
        final int snow = counts.getOrDefault(Blocks.SNOW_BLOCK, 0);
        final int walls = packed + blue + snow;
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
    @ServerGameTest(maxTicks = 200)
    public static void placedFortressWearsTheAccentInItsPieces(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ChunkPos chunk = new ChunkPos(1300, 1300);
        final StructureStart start = start(helper, level, "fortress_overworld", chunk);
        final BoundingBox box = start.getBoundingBox();
        final List<ChunkPos> chunks = chunks(box);
        for (ChunkPos each : chunks) {
            level.setChunkForced(each.x(), each.z(), true);
            level.getChunk(each.x(), each.z());
        }
        fillBiome(helper, level, box, Biomes.SNOWY_PLAINS);
        for (ChunkPos each : chunks) {
            place(level, start, each);
        }
        final StructurePalettes.Palette palette =
                palette(helper, "fortress_overworld", Biomes.SNOWY_PLAINS);
        final StructurePalettes.Accent accent = palette.accent();
        helper.assertTrue(accent != null, "The snowy fortress must name an accent");
        final Set<Identifier> named = accent.pieces();
        final Map<Identifier, Integer> blueIn = new LinkedHashMap<>();
        final Map<Identifier, Integer> wallsIn = new LinkedHashMap<>();
        int blueOut = 0;
        int wallsOut = 0;
        for (StructurePiece piece : start.getPieces()) {
            final Identifier id = BuiltInRegistries.STRUCTURE_PIECE.getKey(piece.getType());
            final BoundingBox pieceBox = piece.getBoundingBox();
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            pieceBox.minX(),
                            pieceBox.minY(),
                            pieceBox.minZ(),
                            pieceBox.maxX(),
                            pieceBox.maxY(),
                            pieceBox.maxZ())) {
                final BlockState state = level.getBlockState(pos);
                final boolean blue = state.is(Blocks.BLUE_ICE);
                if (!blue && !state.is(Blocks.PACKED_ICE) && !state.is(Blocks.SNOW_BLOCK)) {
                    continue;
                }
                if (named.contains(id)) {
                    wallsIn.merge(id, 1, Integer::sum);
                    if (blue) {
                        blueIn.merge(id, 1, Integer::sum);
                    }
                } else {
                    wallsOut++;
                    if (blue) {
                        blueOut++;
                    }
                }
            }
        }
        for (ChunkPos each : chunks) {
            level.setChunkForced(each.x(), each.z(), false);
        }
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
            final int walls = wallsIn.getOrDefault(id, 0);
            final int blue = blueIn.getOrDefault(id, 0);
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
    @ServerGameTest
    public static void badlandsFortressUsesNoTerracotta(final GameTestHelper helper) {
        final StructurePalettes.Palette palette =
                palette(helper, "fortress_overworld", Biomes.BADLANDS);
        for (BlockState target : palette.targets()) {
            helper.assertTrue(
                    !target.is(BlockTags.TERRACOTTA),
                    "The badlands fortress must place no terracotta, found " + target);
        }
        final StructurePalettes.Choice walls =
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
    @ServerGameTest
    public static void villageGroundHoldsNoBoneOrGildedBlocks(final GameTestHelper helper) {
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
            final GameTestHelper helper,
            final ResourceKey<Biome> biome,
            final List<Block> expected,
            final List<Block> forbidden) {
        final StructurePalettes.Palette palette = palette(helper, "village_nether", biome);
        final Set<BlockState> placed = new HashSet<>(palette.targets());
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

    @ServerGameTest(maxTicks = 200)
    public static void everyPaletteShowsInThePlacedStructure(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        int x = FIRST_PALETTE_CHUNK_X;
        for (StructureVariantCatalog.Variant variant : StructureVariantCatalog.VARIANTS) {
            final Identifier id = variant.structure().identifier();
            final Structure structure = structures.getOrThrow(variant.structure()).value();
            final Set<StructurePalettes.Palette> palettes = new HashSet<>();
            final List<Holder<Biome>> biomes = new ArrayList<>();
            for (Holder<Biome> biome : structure.biomes()) {
                biomes.add(biome);
                palettes.addAll(StructurePalettes.palettes(id, biome));
            }
            final Set<StructurePalettes.Palette> placed = new HashSet<>();
            for (Holder<Biome> biome : biomes) {
                for (StructurePalettes.Palette palette : StructurePalettes.palettes(id, biome)) {
                    if (!placed.add(palette)) {
                        continue;
                    }
                    StructureStart start = null;
                    for (int attempt = 0; attempt < 64 && start == null; attempt++) {
                        final StructureStart candidate =
                                LootAndMobGameTests.startOf(
                                        helper,
                                        level,
                                        id.getPath(),
                                        new ChunkPos(x, PALETTE_CHUNK_Z));
                        x += PALETTE_CHUNK_SPACING;
                        if (StructurePalettes.palette(
                                        id, biome, candidate.getBoundingBox().getCenter().asLong())
                                == palette) {
                            start = candidate;
                        }
                    }
                    helper.assertTrue(
                            start != null,
                            id
                                    + " in "
                                    + biome.getRegisteredName()
                                    + " cannot select palette "
                                    + palette.name());
                    final StructureStart vanilla =
                            new StructureStart(
                                    structures.getOrThrow(vanillaStructure(id.getPath())).value(),
                                    start.getChunkPos(),
                                    0,
                                    new PiecesContainer(start.getPieces()));
                    final BoundingBox box = start.getBoundingBox();
                    final List<ChunkPos> chunks = chunks(box);
                    for (ChunkPos chunk : chunks) {
                        level.setChunkForced(chunk.x(), chunk.z(), true);
                        level.getChunk(chunk.x(), chunk.z());
                    }
                    fillBiome(helper, level, box, biome.unwrapKey().orElseThrow());
                    for (ChunkPos chunk : chunks) {
                        place(level, vanilla, chunk);
                    }
                    final Map<BlockPos, BlockState> replaced = replacedBlocks(level, box, palette);
                    helper.assertTrue(
                            StructurePalettes.palette(level, structure, box.getCenter()) == palette,
                            id
                                    + " in "
                                    + biome.getRegisteredName()
                                    + " gets another palette than "
                                    + palette.name());
                    for (ChunkPos chunk : chunks) {
                        place(level, start, chunk);
                    }
                    final Map<StructurePalettes.Palette, Integer> matches =
                            matches(level, palettes, replaced);
                    final int own = matches.getOrDefault(palette, 0);
                    helper.assertTrue(
                            own > 0,
                            id
                                    + " in "
                                    + biome.getRegisteredName()
                                    + " looks like the vanilla one");
                    for (StructurePalettes.Palette other : palettes) {
                        helper.assertTrue(
                                other.states().equals(palette.states())
                                        || matches.getOrDefault(other, 0) < own,
                                id + " in " + biome.getRegisteredName() + " wears " + other.name());
                    }
                    for (ChunkPos chunk : chunks) {
                        level.setChunkForced(chunk.x(), chunk.z(), false);
                    }
                }
            }
        }
        helper.succeed();
    }

    private static Map<BlockPos, BlockState> replacedBlocks(
            final ServerLevel level,
            final BoundingBox box,
            final StructurePalettes.Palette palette) {
        final Map<BlockPos, BlockState> replaced = new LinkedHashMap<>();
        for (BlockPos pos :
                BlockPos.betweenClosed(
                        box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            final BlockState state = level.getBlockState(pos);
            if (palette.choiceFor(state) != null) {
                replaced.put(pos.immutable(), state);
            }
        }
        return replaced;
    }

    private static Map<StructurePalettes.Palette, Integer> matches(
            final ServerLevel level,
            final Collection<StructurePalettes.Palette> palettes,
            final Map<BlockPos, BlockState> replaced) {
        final Map<StructurePalettes.Palette, Integer> matches = new IdentityHashMap<>();
        replaced.forEach(
                (pos, vanilla) -> {
                    final BlockState placed = level.getBlockState(pos);
                    if (placed.equals(vanilla)) {
                        return;
                    }
                    for (StructurePalettes.Palette palette : palettes) {
                        if (placed.equals(palette.remap(vanilla, pos))) {
                            matches.merge(palette, 1, Integer::sum);
                        }
                    }
                });
        return matches;
    }

    private static ResourceKey<Structure> vanillaStructure(final String variant) {
        return switch (variant.substring(0, variant.lastIndexOf('_'))) {
            case "village" -> BuiltinStructures.VILLAGE_PLAINS;
            case "fortress" -> BuiltinStructures.FORTRESS;
            case "bastion" -> BuiltinStructures.BASTION_REMNANT;
            case "end_city" -> BuiltinStructures.END_CITY;
            default -> throw new AssertionError("No vanilla structure for " + variant);
        };
    }

    /**
     * A fortress placed in a jungle grows vines on its walls, each one supported where the game's
     * own vine rule keeps it; the swamp and plains fortresses grow none (owner, 28 Nov 2026: "just
     * for the jungle ones").
     */
    @ServerGameTest(maxTicks = 200)
    public static void jungleFortressesGrowVines(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        int x = 1500;
        for (ResourceKey<Biome> biome :
                List.<ResourceKey<Biome>>of(
                        Biomes.JUNGLE, Biomes.SWAMP, Biomes.PLAINS, Biomes.BADLANDS)) {
            final ChunkPos chunk = new ChunkPos(x, 1500);
            x += 40;
            final StructureStart start = start(helper, level, "fortress_overworld", chunk);
            final BoundingBox box = start.getBoundingBox().inflatedBy(1);
            final List<ChunkPos> chunks = chunks(box);
            for (ChunkPos each : chunks) {
                level.setChunkForced(each.x(), each.z(), true);
                level.getChunk(each.x(), each.z());
            }
            fillBiome(helper, level, box, biome);
            for (ChunkPos each : chunks) {
                place(level, start, each);
            }
            int vines = 0;
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            box.minX(),
                            box.minY(),
                            box.minZ(),
                            box.maxX(),
                            box.maxY(),
                            box.maxZ())) {
                final BlockState state = level.getBlockState(pos);
                if (!state.is(Blocks.VINE)) {
                    continue;
                }
                vines++;
                helper.assertTrue(
                        state.canSurvive(level, pos), "The vine at " + pos + " must stay attached");
            }
            for (ChunkPos each : chunks) {
                level.setChunkForced(each.x(), each.z(), false);
            }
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
            final GameTestHelper helper,
            final ServerLevel level,
            final String id,
            final ChunkPos chunk) {
        final Structure structure =
                level.registryAccess()
                        .lookupOrThrow(Registries.STRUCTURE)
                        .getOrThrow(
                                ResourceKey.create(
                                        Registries.STRUCTURE, DimensionStructureVariants.of(id)))
                        .value();
        final ChunkGenerator generator = level.getChunkSource().getGenerator();
        final var randomState = level.getChunkSource().randomState();
        final Structure.GenerationContext context =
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
        final StructureStart start =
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
            final GameTestHelper helper,
            final ServerLevel level,
            final BoundingBox box,
            final ResourceKey<Biome> biome) {
        final Holder<Biome> holder =
                level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        final int limit = level.getGameRules().get(GameRules.MAX_BLOCK_MODIFICATIONS);
        int side = 1;
        while ((side + 3) * (side + 3) * (side + 3) <= limit) {
            side++;
        }
        side--;
        for (int x = box.minX(); x <= box.maxX(); x += side) {
            for (int y = box.minY(); y <= box.maxY(); y += side) {
                for (int z = box.minZ(); z <= box.maxZ(); z += side) {
                    final var result =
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

    static List<ChunkPos> chunks(final BoundingBox box) {
        final List<ChunkPos> chunks = new ArrayList<>();
        ChunkPos.rangeClosed(
                        ChunkPos.containing(new BlockPos(box.minX(), 0, box.minZ())),
                        ChunkPos.containing(new BlockPos(box.maxX(), 0, box.maxZ())))
                .forEach(chunks::add);
        return chunks;
    }

    static void place(final ServerLevel level, final StructureStart start, final ChunkPos chunk) {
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
    @ServerGameTest
    public static void villageGroundIsANaturalPatch(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final StructurePalettes.Palette palette =
                palette(helper, "village_nether", Biomes.CRIMSON_FOREST);
        final BlockPos corner = helper.absolutePos(BlockPos.ZERO).offset(4096, 0, 4096);
        final int y = 200;
        final BoundingBox pieceBox =
                new BoundingBox(
                        corner.getX(),
                        y,
                        corner.getZ(),
                        corner.getX() + 15,
                        y + 3,
                        corner.getZ() + 8);
        final BoundingBox area = pieceBox.inflatedBy(16, 0, 16);
        final List<StructurePiece> pieces = List.of(new BoxPiece(pieceBox));
        final List<BlockState> first = layGround(level, palette, pieces, area, y);
        final List<BlockState> second = layGround(level, palette, pieces, area, y);
        clearGround(level, area, y);
        helper.assertTrue(first.equals(second), "The village must lay the same ground every time");

        final Set<BlockState> blocks = new HashSet<>();
        int outside = 0;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        int index = 0;
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int z = area.minZ(); z <= area.maxZ(); z++) {
                final BlockState ground = first.get(index++);
                final boolean under = pieceBox.isInside(new BlockPos(x, y, z));
                if (ground.isAir()) {
                    helper.assertTrue(!under, "No ground under the piece at " + x + " " + z);
                    continue;
                }
                blocks.add(ground);
                if (!under) {
                    outside++;
                }
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        final int laid = (int) first.stream().filter(state -> !state.isAir()).count();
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
            final ServerLevel level,
            final StructurePalettes.Palette palette,
            final List<StructurePiece> pieces,
            final BoundingBox area,
            final int y) {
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
        final List<BlockState> row = new ArrayList<>();
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int z = area.minZ(); z <= area.maxZ(); z++) {
                row.add(level.getBlockState(new BlockPos(x, y, z)));
            }
        }
        return row;
    }

    /** Clears the floor, the ground and anything grown on it, chunk margin included. */
    private static void clearGround(final ServerLevel level, final BoundingBox area, final int y) {
        final BoundingBox chunks =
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
            final GameTestHelper helper,
            final String id,
            final ResourceKey<Biome> biome,
            final Block expected) {
        assertMain(helper, id, biome, null, expected);
    }

    private static void assertMain(
            final GameTestHelper helper,
            final String id,
            final ResourceKey<Biome> biome,
            final String paletteName,
            final Block expected) {
        final StructurePalettes.Palette palette =
                paletteName == null
                        ? palette(helper, id, biome)
                        : palette(helper, id, biome, paletteName);
        final StructurePalettes.Choice choice =
                palette.choiceFor(Blocks.NETHER_BRICKS.defaultBlockState());
        helper.assertTrue(
                choice != null && choice.main().is(expected),
                id
                        + " in "
                        + biome.identifier()
                        + (paletteName == null ? "" : " (" + paletteName + ")")
                        + " must build mainly of "
                        + expected);
    }

    /** What the plains fortress puts in place of nether bricks. */
    private static StructurePalettes.Choice brickChoice(final GameTestHelper helper) {
        return palette(helper, "fortress_overworld", Biomes.PLAINS)
                .choiceFor(Blocks.NETHER_BRICKS.defaultBlockState());
    }

    /** Asserts the ground block the variant lays under its footprint in this biome. */
    private static void assertGround(
            final GameTestHelper helper,
            final String id,
            final ResourceKey<Biome> biome,
            final Block expected) {
        final var biomes = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        final StructurePalettes.Choice ground =
                StructurePalettes.palette(
                                DimensionStructureVariants.of(id), biomes.getOrThrow(biome))
                        .ground();
        helper.assertTrue(
                ground != null && ground.main().is(expected),
                id + " must lay " + expected + " as the ground in " + biome.identifier());
    }

    /** Asserts that every named biome answers with palettes of its own. */
    private static void assertDistinctPalettes(
            final GameTestHelper helper, final String id, final List<ResourceKey<Biome>> biomes) {
        final Set<Set<BlockState>> seen = new HashSet<>();
        for (ResourceKey<Biome> biome : biomes) {
            for (StructurePalettes.Palette palette : palettes(helper, id, biome)) {
                final Set<BlockState> targets = palette.targets();
                helper.assertTrue(
                        seen.add(targets),
                        id
                                + " uses the same palette in "
                                + biome.identifier()
                                + " as in another biome");
            }
        }
    }

    private static BlockState remap(
            final GameTestHelper helper,
            final String id,
            final ResourceKey<Biome> biome,
            final BlockState source) {
        final StructurePalettes.Palette previous =
                StructurePalettes.push(palette(helper, id, biome));
        try {
            return StructurePalettes.remap(source, BlockPos.ZERO);
        } finally {
            StructurePalettes.restore(previous);
        }
    }

    private static void assertRemap(
            final GameTestHelper helper,
            final String id,
            final ResourceKey<Biome> biome,
            final BlockState source,
            final BlockState expected) {
        final BlockState actual = remap(helper, id, biome, source);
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
            final GameTestHelper helper, final String id, final ResourceKey<Biome> biome) {
        final Holder<Biome> holder =
                helper.getLevel()
                        .registryAccess()
                        .lookupOrThrow(Registries.BIOME)
                        .getOrThrow(biome);
        final StructurePalettes.Palette palette =
                StructurePalettes.palette(DimensionStructureVariants.of(id), holder);
        helper.assertTrue(palette != null, id + " has no palette in " + biome.identifier());
        return palette;
    }

    private static StructurePalettes.Palette palette(
            final GameTestHelper helper,
            final String id,
            final ResourceKey<Biome> biome,
            final String name) {
        return palettes(helper, id, biome).stream()
                .filter(candidate -> candidate.name().equals(name))
                .findFirst()
                .orElseThrow(
                        () ->
                                new AssertionError(
                                        id
                                                + " has no palette "
                                                + name
                                                + " in "
                                                + biome.identifier()));
    }

    private static List<StructurePalettes.Palette> palettes(
            final GameTestHelper helper, final String id, final ResourceKey<Biome> biome) {
        final Holder<Biome> holder =
                helper.getLevel()
                        .registryAccess()
                        .lookupOrThrow(Registries.BIOME)
                        .getOrThrow(biome);
        return StructurePalettes.palettes(DimensionStructureVariants.of(id), holder);
    }

    private static Structure structure(final GameTestHelper helper, final Identifier id) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(id);
    }

    /**
     * Minimal real piece: its write passes through StructureStart and Level, not a mock remapper.
     */
    private static final class ProbePiece extends StructurePiece {
        private final BlockPos pos;
        private final RuntimeException failure;

        private ProbePiece(final BlockPos pos, final RuntimeException failure) {
            super(StructurePieceType.NETHER_FORTRESS_BRIDGE_STRAIGHT, 0, new BoundingBox(pos));
            this.pos = pos;
            this.failure = failure;
        }

        @Override
        protected void addAdditionalSaveData(
                final StructurePieceSerializationContext context, final CompoundTag tag) {
            throw new UnsupportedOperationException("The placement probe is never serialized");
        }

        @Override
        public void postProcess(
                final WorldGenLevel level,
                final StructureManager structures,
                final ChunkGenerator generator,
                final RandomSource random,
                final BoundingBox bounds,
                final ChunkPos chunk,
                final BlockPos pivot) {
            level.setBlock(this.pos, Blocks.NETHER_BRICKS.defaultBlockState(), 2);
            if (this.failure != null) {
                throw this.failure;
            }
        }
    }

    /** A piece that only has a footprint, for the ground around it. */
    private static final class BoxPiece extends StructurePiece {
        private BoxPiece(final BoundingBox box) {
            super(StructurePieceType.NETHER_FORTRESS_BRIDGE_STRAIGHT, 0, box);
        }

        @Override
        protected void addAdditionalSaveData(
                final StructurePieceSerializationContext context, final CompoundTag tag) {
            throw new UnsupportedOperationException("The ground probe is never serialized");
        }

        @Override
        public void postProcess(
                final WorldGenLevel level,
                final StructureManager structures,
                final ChunkGenerator generator,
                final RandomSource random,
                final BoundingBox bounds,
                final ChunkPos chunk,
                final BlockPos pivot) {}
    }
}
