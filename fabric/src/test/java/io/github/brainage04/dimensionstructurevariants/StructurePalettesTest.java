package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Lifecycle;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.jqwik.api.Example;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.data.worldgen.biome.NetherBiomes;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

class StructurePalettesTest {
    private static final ResourceKey<Biome> DATAPACK_NETHER_BIOME =
            ResourceKey.create(
                    Registries.BIOME, Identifier.fromNamespaceAndPath("dsvtest", "ashen_wastes"));

    private static final Registry<Biome> BIOMES;

    static {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BIOMES = biomes();
    }

    /**
     * A bastion that started in an ocean but whose centre lies on a beach keeps the ocean palette
     * instead of its vanilla blackstone and lava.
     */
    @Example
    void aBastionCentredOnABeachKeepsAPalette() {
        final StructurePalettes.Palette beach = palette("bastion_overworld", Biomes.BEACH);
        assertNotNull(beach);
        assertSame(palette("bastion_overworld", Biomes.OCEAN), beach);
    }

    @Example
    void anEndCityCentredInAWarmOceanKeepsAPalette() {
        final StructurePalettes.Palette warm = palette("end_city_overworld", Biomes.WARM_OCEAN);
        assertNotNull(warm);
        assertSame(palette("end_city_overworld", Biomes.OCEAN), warm);
    }

    /**
     * A biome a datapack adds to {@code #minecraft:is_nether}, which the village's rules never
     * name.
     */
    @Example
    void aNetherVillageInADatapackBiomeKeepsAPalette() {
        final StructurePalettes.Palette datapack = palette("village_nether", DATAPACK_NETHER_BIOME);
        assertNotNull(datapack);
        assertSame(palette("village_nether", Biomes.NETHER_WASTES), datapack);
    }

    @Example
    void defaultsAndVanillaStructuresHaveNoRule() {
        assertFalse(hasRule("village_nether", DATAPACK_NETHER_BIOME));
        assertFalse(hasRule("bastion_overworld", Biomes.BEACH));
        assertFalse(
                StructurePalettes.hasRule(
                        Identifier.withDefaultNamespace("bastion_remnant"),
                        BIOMES.getOrThrow(Biomes.NETHER_WASTES)));
    }

    @Example
    void aMisspelledBlockFailsTheTable() {
        final IllegalStateException failure =
                assertThrows(
                        IllegalStateException.class,
                        () -> StructurePalettes.parse(table("minecraft:stone_brickz", true)));
        assertTrue(
                failure.getMessage().startsWith("Unknown block minecraft:stone_brickz "),
                failure.getMessage());
    }

    /**
     * A piece accent naming a piece the game does not know fails the table, so a misspelled id
     * cannot quietly leave a part of the structure in the main block.
     */
    @Example
    void aMisspelledAccentPieceFailsTheTable() {
        final IllegalStateException failure =
                assertThrows(
                        IllegalStateException.class,
                        () -> StructurePalettes.parse(misspelledAccentTable()));
        assertTrue(
                failure.getMessage().startsWith("Palette stone names the unknown piece "),
                failure.getMessage());
    }

    private static JsonObject misspelledAccentTable() {
        return JsonParser.parseString(
                        """
                        {
                          "role_sets": {"fortress": {"minecraft:nether_bricks": "wall"}},
                          "palettes": {
                            "stone": {
                              "blocks": {"wall": "minecraft:stone_bricks"},
                              "piece_accent": {
                                "blocks": {"wall": "minecraft:blue_ice"},
                                "pieces": ["minecraft:nebc"]
                              }
                            }
                          },
                          "structures": {
                            "fortress_test": {
                              "roles": "fortress",
                              "default": "stone",
                              "biomes": []
                            }
                          }
                        }
                        """)
                .getAsJsonObject();
    }

    @Example
    void aStructureWithoutADefaultPaletteFailsTheTable() {
        final IllegalStateException failure =
                assertThrows(
                        IllegalStateException.class,
                        () -> StructurePalettes.parse(table("minecraft:stone_bricks", false)));
        assertEquals("fortress_test names no default palette", failure.getMessage());
    }

    /** A vine chance of 0 or less, or above 1, is no chance. */
    @Example
    void aVinesChanceOutsideZeroToOneFailsTheTable() {
        for (String chance : List.of("0", "-0.5", "1.5")) {
            assertThrows(
                    IllegalStateException.class,
                    () -> StructurePalettes.parse(paletteWith("\"vines\": " + chance)));
        }
        assertNotNull(StructurePalettes.parse(paletteWith("\"vines\": 0.03")));
    }

    @Example
    void aMalformedLootTableIdFailsTheTable() {
        assertThrows(
                RuntimeException.class,
                () -> StructurePalettes.parse(paletteWith("\"loot\": \"Not An Id\"")));
        assertNotNull(StructurePalettes.parse(paletteWith("\"loot\": \"dsvtest:chests/stone\"")));
    }

    /** A biome that takes the default palette takes its loot table with it. */
    @Example
    void aDatapackNetherBiomeGetsTheDefaultPalettesLootTable() {
        assertEquals(
                DimensionStructureVariants.of("chests/village_nether"),
                palette("village_nether", DATAPACK_NETHER_BIOME).lootTable().identifier());
        assertEquals(
                DimensionStructureVariants.of("chests/village_nether_crimson"),
                palette("village_nether", Biomes.CRIMSON_FOREST).lootTable().identifier());
    }

    @Example
    void lamppostCapUsesTheStrippedTimberRole() {
        for (ResourceKey<Biome> biome :
                List.of(Biomes.NETHER_WASTES, Biomes.CRIMSON_FOREST, Biomes.WARPED_FOREST)) {
            final StructurePalettes.Palette palette = palette("village_nether", biome);
            final BlockState cap = Blocks.STRIPPED_OAK_WOOD.defaultBlockState();
            assertEquals(
                    palette.remap(Blocks.STRIPPED_OAK_LOG.defaultBlockState(), BlockPos.ZERO),
                    palette.remap(cap, BlockPos.ZERO));
            assertFalse(palette.remap(cap, BlockPos.ZERO).is(Blocks.STRIPPED_OAK_WOOD));
        }
    }

    @Example
    void frozenOceansContainNoPrismarine() {
        for (String variant :
                List.of("fortress_overworld", "bastion_overworld", "end_city_overworld")) {
            for (BlockState target : palette(variant, Biomes.FROZEN_OCEAN).targets()) {
                assertFalse(
                        BuiltInRegistries.BLOCK
                                .getKey(target.getBlock())
                                .getPath()
                                .contains("prismarine"),
                        variant + " must not use prismarine in a frozen ocean");
            }
        }
    }

    @Example
    void oceanWallChoicesNeverContainDarkPrismarine() {
        for (Map.Entry<String, BlockState> entry :
                Map.of(
                                "fortress_overworld", Blocks.NETHER_BRICKS.defaultBlockState(),
                                "bastion_overworld", Blocks.POLISHED_BLACKSTONE.defaultBlockState(),
                                "end_city_overworld", Blocks.PURPUR_BLOCK.defaultBlockState())
                        .entrySet()) {
            final StructurePalettes.Choice choice =
                    palette(entry.getKey(), Biomes.OCEAN).choiceFor(entry.getValue());
            assertNotNull(choice);
            for (BlockState target : choice.states()) {
                assertTrue(target.is(Blocks.PRISMARINE) || target.is(Blocks.PRISMARINE_BRICKS));
            }
        }
    }

    @Example
    void fortressOceanUsesOnlyPrismarineAndPrismarineBricks() {
        final StructurePalettes.Palette ocean = palette("fortress_overworld", Biomes.OCEAN);
        assertTrue(ocean.walkSurfaces().isEmpty());
        for (BlockState target : ocean.targets()) {
            final String path = BuiltInRegistries.BLOCK.getKey(target.getBlock()).getPath();
            assertFalse(
                    path.contains("dark_prismarine"),
                    "The ocean fortress must use no dark prismarine, found " + path);
        }
        assertTrue(ocean.targets().contains(Blocks.PRISMARINE.defaultBlockState()));
        assertTrue(ocean.targets().contains(Blocks.PRISMARINE_BRICKS.defaultBlockState()));
        assertTrue(ocean.targets().contains(Blocks.PRISMARINE_STAIRS.defaultBlockState()));
        assertTrue(ocean.targets().contains(Blocks.PRISMARINE_SLAB.defaultBlockState()));
    }

    @Example
    void mushroomFortressesChooseBetweenWhiteAndRedPalettes() {
        final List<StructurePalettes.Palette> palettes =
                palettes("fortress_overworld", Biomes.MUSHROOM_FIELDS);
        assertEquals(
                List.of("fortress_mushroom_white", "fortress_mushroom_red"),
                palettes.stream().map(StructurePalettes.Palette::name).toList());
        final StructurePalettes.Palette white = palettes.getFirst();
        final StructurePalettes.Palette red = palettes.getLast();

        assertTrue(white.targets().contains(Blocks.MUSHROOM_STEM.defaultBlockState()));
        assertTrue(white.targets().contains(Blocks.PALE_OAK_STAIRS.defaultBlockState()));
        assertTrue(white.targets().contains(Blocks.PALE_OAK_SLAB.defaultBlockState()));
        assertFalse(white.targets().contains(Blocks.RED_MUSHROOM_BLOCK.defaultBlockState()));
        assertFalse(white.targets().contains(Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState()));
        assertFalse(white.targets().contains(Blocks.RED_NETHER_BRICKS.defaultBlockState()));
        assertFalse(white.targets().contains(Blocks.RED_NETHER_BRICK_STAIRS.defaultBlockState()));
        assertFalse(white.targets().contains(Blocks.RED_NETHER_BRICK_SLAB.defaultBlockState()));
        assertFalse(white.targets().contains(Blocks.STAINED_GLASS_PANE.red().defaultBlockState()));

        assertTrue(red.targets().contains(Blocks.RED_MUSHROOM_BLOCK.defaultBlockState()));
        assertTrue(red.targets().contains(Blocks.RED_NETHER_BRICKS.defaultBlockState()));
        assertFalse(red.targets().contains(Blocks.MUSHROOM_STEM.defaultBlockState()));
        assertFalse(red.targets().contains(Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState()));
        assertFalse(red.targets().contains(Blocks.STAINED_GLASS_PANE.white().defaultBlockState()));
        assertFalse(
                red.targets().stream()
                        .anyMatch(
                                state ->
                                        BuiltInRegistries.BLOCK
                                                .getKey(state.getBlock())
                                                .getPath()
                                                .startsWith("pale_")));

        assertEquals(
                Blocks.STAINED_GLASS_PANE.white().defaultBlockState(),
                white.remap(Blocks.NETHER_BRICK_FENCE.defaultBlockState(), BlockPos.ZERO));
        assertEquals(
                Blocks.STAINED_GLASS_PANE.red().defaultBlockState(),
                red.remap(Blocks.NETHER_BRICK_FENCE.defaultBlockState(), BlockPos.ZERO));
    }

    @Example
    void mushroomFortressPaletteSelectionIsDeterministicAndReachesBoth() {
        final Set<String> seen = new HashSet<>();
        for (long seed = 0; seed < 256; seed++) {
            final StructurePalettes.Palette first =
                    StructurePalettes.palette(
                            DimensionStructureVariants.of("fortress_overworld"),
                            BIOMES.getOrThrow(Biomes.MUSHROOM_FIELDS),
                            seed);
            final StructurePalettes.Palette second =
                    StructurePalettes.palette(
                            DimensionStructureVariants.of("fortress_overworld"),
                            BIOMES.getOrThrow(Biomes.MUSHROOM_FIELDS),
                            seed);
            assertEquals(first, second);
            seen.add(first.name());
        }
        assertEquals(Set.of("fortress_mushroom_white", "fortress_mushroom_red"), seen);
    }

    @Example
    void paletteChoicesRejectUnknownNamesAndWeights() {
        assertNotNull(
                StructurePalettes.parse(tableWithPaletteChoice("{\"stone\": 1, \"mossy\": 1}")));
        assertThrows(
                IllegalStateException.class,
                () -> StructurePalettes.parse(tableWithPaletteChoice("{\"stone\": 0}")));
        final IllegalStateException unknown =
                assertThrows(
                        IllegalStateException.class,
                        () -> StructurePalettes.parse(tableWithPaletteChoice("{\"missing\": 1}")));
        assertTrue(unknown.getMessage().contains("unknown palette missing"), unknown.getMessage());
        assertThrows(
                IllegalStateException.class,
                () -> StructurePalettes.parse(tableWithPaletteChoice("{}")));
    }

    @Example
    void fortressWindowsUseNonflammableBars() {
        for (ResourceKey<Biome> biome : List.of(Biomes.BADLANDS, Biomes.JUNGLE, Biomes.SWAMP)) {
            assertTrue(
                    palette("fortress_overworld", biome)
                            .remap(Blocks.NETHER_BRICK_FENCE.defaultBlockState(), BlockPos.ZERO)
                            .is(Blocks.IRON_BARS));
        }
    }

    @Example
    void endCityBannersFollowThePaletteAndKeepTheirFacing() {
        final BlockState source =
                BuiltInRegistries.BLOCK
                        .getValue(Identifier.withDefaultNamespace("magenta_wall_banner"))
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
        for (Map.Entry<ResourceKey<Biome>, String> entry :
                Map.of(
                                Biomes.OCEAN, "light_blue_wall_banner",
                                Biomes.FROZEN_OCEAN, "cyan_wall_banner",
                                Biomes.NETHER_WASTES, "red_wall_banner",
                                Biomes.WARPED_FOREST, "cyan_wall_banner")
                        .entrySet()) {
            final BlockState target =
                    palette(
                                    entry.getKey() == Biomes.NETHER_WASTES
                                                    || entry.getKey() == Biomes.WARPED_FOREST
                                            ? "end_city_nether"
                                            : "end_city_overworld",
                                    entry.getKey())
                            .remap(source, BlockPos.ZERO);
            assertEquals(
                    Identifier.withDefaultNamespace(entry.getValue()),
                    BuiltInRegistries.BLOCK.getKey(target.getBlock()));
            assertEquals(Direction.WEST, target.getValue(BlockStateProperties.HORIZONTAL_FACING));
        }
    }

    private static JsonObject paletteWith(final String member) {
        return JsonParser.parseString(
                        """
                        {
                          "role_sets": {"fortress": {"minecraft:nether_bricks": "wall"}},
                          "palettes": {"stone": {%s, "blocks": {"wall": "minecraft:stone_bricks"}}},
                          "structures": {
                            "fortress_test": {"roles": "fortress", "default": "stone", "biomes": []}
                          }
                        }
                        """
                                .formatted(member))
                .getAsJsonObject();
    }

    /**
     * A floor on the east edge of a chunk, half of it a template that reaches into the next chunk,
     * converts the same whether or not that chunk has generated, so the blocks the neighbouring
     * chunk holds never decide a floor.
     */
    @Example
    void anOceanFloorAtAChunkEdgeIgnoresTheNeighbouringChunk() {
        assertEquals(
                floorAtChunkEdge(false),
                floorAtChunkEdge(true),
                "The floor must not depend on which chunk generated first");
        assertEquals(Blocks.DARK_PRISMARINE.defaultBlockState(), floorAtChunkEdge(true));
    }

    /** The allocation-free placed position equals the vanilla one for every rotation and mirror. */
    @Example
    void aTemplateBlockLandsWhereVanillaPutsIt() {
        final BlockPos origin = new BlockPos(-37, 70, 101);
        final BlockPos block = new BlockPos(3, 5, -7);
        final BlockPos.MutableBlockPos out = new BlockPos.MutableBlockPos();
        for (Rotation rotation : Rotation.values()) {
            for (Mirror mirror : Mirror.values()) {
                final StructurePlaceSettings settings =
                        new StructurePlaceSettings()
                                .setRotation(rotation)
                                .setMirror(mirror)
                                .setRotationPivot(new BlockPos(2, 0, 4));
                StructurePalettes.placedPosition(settings, block, origin, out);
                assertEquals(
                        StructureTemplate.calculateRelativePosition(settings, block).offset(origin),
                        out.immutable(),
                        rotation + " " + mirror);
            }
        }
    }

    private static final BlockPos EDGE_FLOOR = new BlockPos(15, 64, 5);

    /**
     * The block at the chunk's east edge after chunk 0 places a 2x2 purpur floor that straddles x
     * 15..16, when the world holds a ceiling above the other chunk's half or does not.
     */
    private static BlockState floorAtChunkEdge(final boolean neighbourGenerated) {
        final StructurePalettes.Palette palette = palette("end_city_overworld", Biomes.OCEAN);
        final Map<Long, BlockState> world = new HashMap<>();
        final WorldGenLevel level = worldOver(world);
        final BlockState purpur = Blocks.PURPUR_BLOCK.defaultBlockState();
        final List<StructureTemplate.StructureBlockInfo> infos = new ArrayList<>();
        for (int x = 0; x <= 1; x++) {
            for (int z = 0; z <= 1; z++) {
                infos.add(
                        new StructureTemplate.StructureBlockInfo(
                                new BlockPos(x, 0, z), purpur, null));
            }
        }
        if (neighbourGenerated) {
            for (int z = 0; z <= 1; z++) {
                world.put(EDGE_FLOOR.offset(1, 1, z).asLong(), Blocks.STONE.defaultBlockState());
            }
        }
        final StructurePalettes.Palette previous = StructurePalettes.push(palette);
        final StructurePalettes.SurfaceWrites previousSurfaces =
                StructurePalettes.pushSurfaceWrites(palette, ChunkPos.containing(EDGE_FLOOR));
        try {
            StructurePalettes.prepareTemplateSurfaces(
                    level, EDGE_FLOOR, new StructurePlaceSettings(), infos);
            for (int z = 0; z <= 1; z++) {
                final BlockPos pos = EDGE_FLOOR.offset(0, 0, z);
                world.put(pos.asLong(), StructurePalettes.remap(purpur, pos));
            }
            palette.finishSurfaces(level);
        } finally {
            StructurePalettes.restoreSurfaceWrites(previousSurfaces);
            StructurePalettes.restore(previous);
        }
        return world.get(EDGE_FLOOR.asLong());
    }

    /** A level that answers {@code getBlockState} and {@code setBlock} from {@code world}. */
    private static WorldGenLevel worldOver(final Map<Long, BlockState> world) {
        return (WorldGenLevel)
                Proxy.newProxyInstance(
                        StructurePalettesTest.class.getClassLoader(),
                        new Class<?>[] {WorldGenLevel.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "getBlockState":
                                    return world.getOrDefault(
                                            ((BlockPos) args[0]).asLong(),
                                            Blocks.AIR.defaultBlockState());
                                case "setBlock":
                                    world.put(((BlockPos) args[0]).asLong(), (BlockState) args[1]);
                                    return true;
                                default:
                                    throw new UnsupportedOperationException(method.toString());
                            }
                        });
    }

    private static StructurePalettes.Palette palette(
            final String variant, final ResourceKey<Biome> biome) {
        return StructurePalettes.palette(
                DimensionStructureVariants.of(variant), BIOMES.getOrThrow(biome));
    }

    private static List<StructurePalettes.Palette> palettes(
            final String variant, final ResourceKey<Biome> biome) {
        return StructurePalettes.palettes(
                DimensionStructureVariants.of(variant), BIOMES.getOrThrow(biome));
    }

    private static boolean hasRule(final String variant, final ResourceKey<Biome> biome) {
        return StructurePalettes.hasRule(
                DimensionStructureVariants.of(variant), BIOMES.getOrThrow(biome));
    }

    private static JsonObject tableWithPaletteChoice(final String choices) {
        return JsonParser.parseString(
                        """
                        {
                          "role_sets": {"fortress": {"minecraft:nether_bricks": "wall"}},
                          "palettes": {
                            "stone": {"blocks": {"wall": "minecraft:stone_bricks"}},
                            "mossy": {"blocks": {"wall": "minecraft:mossy_cobblestone"}}
                          },
                          "structures": {
                            "fortress_test": {
                              "roles": "fortress",
                              "default": "stone",
                              "biomes": [
                                {"match": ["minecraft:plains"], "palette": %s}
                              ]
                            }
                          }
                        }
                        """
                                .formatted(choices))
                .getAsJsonObject();
    }

    private static JsonObject table(final String brick, final boolean withDefault) {
        final String fallback = withDefault ? "\"default\": \"stone\"," : "";
        return JsonParser.parseString(
                        """
                        {
                          "role_sets": {"fortress": {"minecraft:nether_bricks": "wall"}},
                          "palettes": {"stone": {"blocks": {"wall": "%s"}}},
                          "structures": {
                            "fortress_test": {"roles": "fortress", %s "biomes": []}
                          }
                        }
                        """
                                .formatted(brick, fallback))
                .getAsJsonObject();
    }

    private static Registry<Biome> biomes() {
        final HolderLookup.Provider vanilla = VanillaRegistries.createWorldLookup();
        final MappedRegistry<Biome> registry =
                new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        vanilla.lookupOrThrow(Registries.BIOME)
                .listElements()
                .forEach(
                        biome ->
                                registry.register(
                                        biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
        final Holder<Biome> datapack =
                registry.register(
                        DATAPACK_NETHER_BIOME,
                        NetherBiomes.netherWastes(
                                vanilla.lookupOrThrow(Registries.PLACED_FEATURE),
                                vanilla.lookupOrThrow(Registries.CARVER)),
                        RegistrationInfo.BUILT_IN);
        registry.bindTags(
                Map.of(
                        BiomeTags.IS_OCEAN,
                        List.of(
                                registry.getOrThrow(Biomes.OCEAN),
                                registry.getOrThrow(Biomes.WARM_OCEAN)),
                        BiomeTags.IS_NETHER,
                        List.of(registry.getOrThrow(Biomes.NETHER_WASTES), datapack)));
        return registry.freeze();
    }
}
