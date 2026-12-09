package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Lifecycle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.jqwik.api.Example;
import net.minecraft.ReportedException;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The palette table and the palette lookup, against the bundled {@code palettes.json} and the
 * vanilla classes, without a server: the biomes and structures are registered here, with values the
 * lookup never reads.
 */
class StructurePalettesTest {
    private static final ResourceKey<Biome> DATAPACK_NETHER_BIOME =
            ResourceKey.create(
                    Registries.BIOME, Identifier.fromNamespaceAndPath("dsvtest", "ashen_wastes"));

    private static final Map<ResourceKey<Biome>, Holder<Biome>> BIOMES;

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
        StructurePalettes.Palette beach = palette("bastion_overworld", Biomes.BEACH);
        assertNotNull(beach);
        assertSame(palette("bastion_overworld", Biomes.OCEAN), beach);
    }

    @Example
    void anEndCityCentredInAWarmOceanKeepsAPalette() {
        StructurePalettes.Palette warm = palette("end_city_overworld", Biomes.WARM_OCEAN);
        assertNotNull(warm);
        assertSame(palette("end_city_overworld", Biomes.OCEAN), warm);
    }

    /**
     * A biome a datapack adds to {@code #minecraft:is_nether}, which the village's rules never
     * name.
     */
    @Example
    void aNetherVillageInADatapackBiomeKeepsAPalette() {
        StructurePalettes.Palette datapack = palette("village_nether", DATAPACK_NETHER_BIOME);
        assertNotNull(datapack);
        assertSame(palette("village_nether", Biomes.NETHER_WASTES), datapack);
    }

    /** A biome that takes the default has no rule; one a rule names has. */
    @Example
    void onlyABiomeARuleNamesHasARule() {
        assertTrue(hasRule("village_nether", Biomes.NETHER_WASTES));
        assertTrue(hasRule("bastion_overworld", Biomes.WARM_OCEAN));
        assertFalse(hasRule("village_nether", DATAPACK_NETHER_BIOME));
        assertFalse(hasRule("bastion_overworld", Biomes.BEACH));
        assertFalse(
                StructurePalettes.hasRule(
                        Identifier.withDefaultNamespace("bastion_remnant"),
                        BIOMES.get(Biomes.NETHER_WASTES)));
    }

    /**
     * During natural generation a start is placed through the FEATURES step's region, which throws
     * for a biome read more than one chunk from the chunk it decorates. A vanilla structure must
     * not read the biome at all, and a variant must read it from the generator's biome source.
     */
    @Example
    void structuresReadNoChunkTheFeaturesStepWithholds() throws Exception {
        MappedRegistry<Structure> structures =
                new MappedRegistry<>(Registries.STRUCTURE, Lifecycle.stable());
        Structure vanilla = allocate(NetherFortressStructure.class);
        Structure variant = allocate(NetherFortressStructure.class);
        structures.register(BuiltinStructures.FORTRESS, vanilla, RegistrationInfo.BUILT_IN);
        structures.register(
                ResourceKey.create(
                        Registries.STRUCTURE, DimensionStructureVariants.of("fortress_overworld")),
                variant,
                RegistrationInfo.BUILT_IN);
        structures.freeze();
        Holder<Biome> plains = BIOMES.get(Biomes.PLAINS);
        WorldGenRegion region =
                featuresRegion(
                        new RegistryAccess.ImmutableRegistryAccess(List.of(structures)),
                        (x, y, z) -> plains);
        BlockPos centre = new BlockPos(2 * 16 + 8, 64, 8);

        assertThrows(
                ReportedException.class,
                () ->
                        region.getNoiseBiome(
                                QuartPos.fromBlock(centre.getX()),
                                QuartPos.fromBlock(centre.getY()),
                                QuartPos.fromBlock(centre.getZ())));
        assertNull(StructurePalettes.palette(region, vanilla, centre));
        StructurePalettes.Palette placed = StructurePalettes.palette(region, variant, centre);
        assertNotNull(placed);
        assertSame(palette("fortress_overworld", Biomes.PLAINS), placed);
    }

    @Example
    void aMisspelledBlockFailsTheTable() {
        IllegalStateException failure =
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
        IllegalStateException failure =
                assertThrows(
                        IllegalStateException.class,
                        () -> StructurePalettes.parse(accentTable("minecraft:nebc")));
        assertTrue(
                failure.getMessage().startsWith("Palette stone names the unknown piece "),
                failure.getMessage());
    }

    @Example
    void aRealAccentPiecePassesTheTable() {
        assertNotNull(StructurePalettes.parse(accentTable("minecraft:nebcr")));
    }

    private static JsonObject accentTable(String piece) {
        return JsonParser.parseString(
                        """
                        {
                          "role_sets": {"fortress": {"minecraft:nether_bricks": "wall"}},
                          "palettes": {
                            "stone": {
                              "blocks": {"wall": "minecraft:stone_bricks"},
                              "piece_accent": {
                                "blocks": {"wall": "minecraft:blue_ice"},
                                "pieces": ["%s"]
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
                        """
                                .formatted(piece))
                .getAsJsonObject();
    }

    @Example
    void aStructureWithoutADefaultPaletteFailsTheTable() {
        IllegalStateException failure =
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
            StructurePalettes.Palette palette = palette("village_nether", biome);
            BlockState cap = Blocks.STRIPPED_OAK_WOOD.defaultBlockState();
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
            StructurePalettes.Choice choice =
                    palette(entry.getKey(), Biomes.OCEAN).choiceFor(entry.getValue());
            assertNotNull(choice);
            for (BlockState target : choice.states()) {
                assertTrue(target.is(Blocks.PRISMARINE) || target.is(Blocks.PRISMARINE_BRICKS));
            }
        }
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
        BlockState source =
                BuiltInRegistries.BLOCK
                        .getValue(Identifier.withDefaultNamespace("magenta_wall_banner"))
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
        for (Map.Entry<ResourceKey<Biome>, String> entry :
                Map.of(
                                Biomes.OCEAN, "light_blue_wall_banner",
                                Biomes.FROZEN_OCEAN, "light_blue_wall_banner",
                                Biomes.NETHER_WASTES, "red_wall_banner",
                                Biomes.WARPED_FOREST, "cyan_wall_banner")
                        .entrySet()) {
            BlockState target =
                    palette(
                                    entry.getKey() == Biomes.NETHER_WASTES
                                                    || entry.getKey() == Biomes.WARPED_FOREST
                                            ? "end_city_nether"
                                            : "end_city_overworld",
                                    entry.getKey())
                            .remap(source, BlockPos.ZERO);
            // The frozen end city mixes light blue and blue banners by position.
            Set<Identifier> accepted =
                    entry.getKey() == Biomes.FROZEN_OCEAN
                            ? Set.of(
                                    Identifier.withDefaultNamespace("light_blue_wall_banner"),
                                    Identifier.withDefaultNamespace("blue_wall_banner"))
                            : Set.of(Identifier.withDefaultNamespace(entry.getValue()));
            assertTrue(accepted.contains(BuiltInRegistries.BLOCK.getKey(target.getBlock())));
            assertEquals(Direction.WEST, target.getValue(BlockStateProperties.HORIZONTAL_FACING));
        }
    }

    private static JsonObject paletteWith(String member) {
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
        BlockPos origin = new BlockPos(-37, 70, 101);
        BlockPos block = new BlockPos(3, 5, -7);
        BlockPos.MutableBlockPos out = new BlockPos.MutableBlockPos();
        for (Rotation rotation : Rotation.values()) {
            for (Mirror mirror : Mirror.values()) {
                StructurePlaceSettings settings =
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
    private static BlockState floorAtChunkEdge(boolean neighbourGenerated) {
        StructurePalettes.Palette palette = palette("end_city_overworld", Biomes.OCEAN);
        Map<Long, BlockState> world = new HashMap<>();
        WorldGenLevel level = worldOver(world);
        BlockState purpur = Blocks.PURPUR_BLOCK.defaultBlockState();
        List<StructureTemplate.StructureBlockInfo> infos = new ArrayList<>();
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
        StructurePalettes.Palette previous = StructurePalettes.push(palette);
        StructurePalettes.SurfaceWrites previousSurfaces =
                StructurePalettes.pushSurfaceWrites(palette, ChunkPos.containing(EDGE_FLOOR));
        try {
            StructurePalettes.prepareTemplateSurfaces(
                    level, EDGE_FLOOR, new StructurePlaceSettings(), infos);
            for (int z = 0; z <= 1; z++) {
                BlockPos pos = EDGE_FLOOR.offset(0, 0, z);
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
    private static WorldGenLevel worldOver(Map<Long, BlockState> world) {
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

    private static StructurePalettes.Palette palette(String variant, ResourceKey<Biome> biome) {
        return StructurePalettes.palette(DimensionStructureVariants.of(variant), BIOMES.get(biome));
    }

    private static boolean hasRule(String variant, ResourceKey<Biome> biome) {
        return StructurePalettes.hasRule(DimensionStructureVariants.of(variant), BIOMES.get(biome));
    }

    private static JsonObject table(String brick, boolean withDefault) {
        String fallback = withDefault ? "\"default\": \"stone\"," : "";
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

    private static Map<ResourceKey<Biome>, Holder<Biome>> biomes() {
        MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        Map<ResourceKey<Biome>, Holder<Biome>> holders = new HashMap<>();
        for (ResourceKey<Biome> key :
                List.of(
                        Biomes.PLAINS,
                        Biomes.BEACH,
                        Biomes.OCEAN,
                        Biomes.WARM_OCEAN,
                        Biomes.FROZEN_OCEAN,
                        Biomes.BADLANDS,
                        Biomes.JUNGLE,
                        Biomes.SWAMP,
                        Biomes.WARPED_FOREST,
                        Biomes.NETHER_WASTES,
                        Biomes.CRIMSON_FOREST,
                        DATAPACK_NETHER_BIOME)) {
            holders.put(
                    key, registry.register(key, allocate(Biome.class), RegistrationInfo.BUILT_IN));
        }
        registry.bindTags(
                Map.of(
                        BiomeTags.IS_OCEAN,
                        List.of(holders.get(Biomes.OCEAN), holders.get(Biomes.WARM_OCEAN)),
                        BiomeTags.IS_NETHER,
                        List.of(
                                holders.get(Biomes.NETHER_WASTES),
                                holders.get(DATAPACK_NETHER_BIOME))));
        registry.freeze();
        return holders;
    }

    /**
     * The region the FEATURES step decorates chunk 0, 0 through, as {@code WorldGenRegion}'s
     * constructor would build it from a server level, with the chunks it holds left empty.
     */
    private static WorldGenRegion featuresRegion(RegistryAccess registries, BiomeResolver biomes)
            throws ReflectiveOperationException {
        ServerLevel level = allocate(ServerLevel.class);
        set(Level.class, level, "registryAccess", registries);
        ChunkStep step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES);
        StaticCache2D<ChunkAccess> cache =
                StaticCache2D.create(
                        0,
                        0,
                        step.directDependencies().size() - 1,
                        (x, z) -> chunk(new ChunkPos(x, z)));
        WorldGenRegion region = allocate(WorldGenRegion.class);
        set(WorldGenRegion.class, region, "level", level);
        set(WorldGenRegion.class, region, "center", chunk(ChunkPos.ZERO));
        set(WorldGenRegion.class, region, "generatingStep", step);
        set(WorldGenRegion.class, region, "cache", cache);
        set(WorldGenRegion.class, region, "uncachedBiomeResolver", biomes);
        return region;
    }

    private static ProtoChunk chunk(ChunkPos pos) {
        ProtoChunk chunk = allocate(ProtoChunk.class);
        try {
            set(ChunkAccess.class, chunk, "chunkPos", pos);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
        return chunk;
    }

    private static void set(Class<?> owner, Object target, String name, Object value)
            throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    /** An instance whose constructor never ran: the lookup reads none of its fields. */
    private static <T> T allocate(Class<T> type) {
        try {
            Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            Field field = unsafeClass.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            Method allocateInstance = unsafeClass.getMethod("allocateInstance", Class.class);
            return type.cast(allocateInstance.invoke(field.get(null), type));
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
