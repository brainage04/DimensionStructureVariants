package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.gametest.ServerGameTest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

/**
 * The loot and the mobs a moved structure places come from its dimension: its chests carry a DSV
 * table per structure and biome group, and the mobs its pieces place come from the biome's own
 * monster list ({@code ChunkGenerator.getMobsAt}, {@code ChunkGenerator.java:473-497}).
 */
public final class LootAndMobGameTests {
    /** A variant in a biome, and the palette, hence the loot table, the biome gives it. */
    private record Case(String variant, ResourceKey<Biome> biome, String palette) {}

    /** Every palette the table names, reached through a biome its rules give it. */
    private static final List<Case> CASES =
            List.of(
                    new Case("fortress_overworld", Biomes.PLAINS, "fortress_grass"),
                    new Case("fortress_overworld", Biomes.DESERT, "fortress_desert"),
                    new Case("fortress_overworld", Biomes.BADLANDS, "fortress_badlands"),
                    new Case("fortress_overworld", Biomes.JUNGLE, "fortress_jungle"),
                    new Case("fortress_overworld", Biomes.SWAMP, "fortress_swamp"),
                    new Case("fortress_overworld", Biomes.SNOWY_PLAINS, "fortress_snowy"),
                    new Case(
                            "fortress_overworld",
                            Biomes.MUSHROOM_FIELDS,
                            "fortress_mushroom_white"),
                    new Case("fortress_overworld", Biomes.MUSHROOM_FIELDS, "fortress_mushroom_red"),
                    new Case("fortress_overworld", Biomes.OCEAN, "fortress_ocean"),
                    new Case("fortress_overworld", Biomes.WARM_OCEAN, "fortress_ocean"),
                    new Case("fortress_overworld", Biomes.FROZEN_OCEAN, "fortress_frozen_ocean"),
                    new Case("fortress_end", Biomes.END_HIGHLANDS, "fortress_end"),
                    new Case("bastion_overworld", Biomes.OCEAN, "bastion_ocean"),
                    new Case("bastion_overworld", Biomes.WARM_OCEAN, "bastion_warm_ocean"),
                    new Case("bastion_overworld", Biomes.FROZEN_OCEAN, "bastion_frozen_ocean"),
                    new Case("bastion_end", Biomes.END_HIGHLANDS, "bastion_end"),
                    new Case("end_city_overworld", Biomes.OCEAN, "end_city_ocean"),
                    new Case("end_city_overworld", Biomes.FROZEN_OCEAN, "end_city_frozen_ocean"),
                    new Case("end_city_nether", Biomes.NETHER_WASTES, "end_city_nether_wastes"),
                    new Case("end_city_nether", Biomes.CRIMSON_FOREST, "end_city_nether_crimson"),
                    new Case("end_city_nether", Biomes.WARPED_FOREST, "end_city_nether_warped"),
                    new Case("end_city_nether", Biomes.SOUL_SAND_VALLEY, "end_city_nether_soul"),
                    new Case("end_city_nether", Biomes.BASALT_DELTAS, "end_city_nether_basalt"),
                    new Case("village_nether", Biomes.NETHER_WASTES, "village_nether"),
                    new Case("village_nether", Biomes.CRIMSON_FOREST, "village_nether_crimson"),
                    new Case("village_nether", Biomes.WARPED_FOREST, "village_nether_warped"),
                    new Case("village_nether", Biomes.SOUL_SAND_VALLEY, "village_nether_soul"),
                    new Case("village_nether", Biomes.BASALT_DELTAS, "village_nether_basalt"),
                    new Case("village_end", Biomes.END_HIGHLANDS, "village_end"));

    /** Where each placement test starts; tests are 100 chunks apart so no two share a chunk. */
    private static final int CHUNK_SPACING = 100;

    /** The surface the flat test world offers an End city: well above its floor. */
    private static final int END_CITY_Y = 64;

    /** Blocks between the templates a test places side by side. */
    private static final int TEMPLATE_SPACING = 4;

    /** Blocks around a test position that are loaded and given the test's biome. */
    private static final int PREPARED_RADIUS = 48;

    /** Rows of the bastion mob test keep apart so no row's biome fill reaches another's slots. */
    private static final int MOB_ROW_SPACING = 2 * PREPARED_RADIUS + 16;

    /** Natural starts to try for one variant before a start without a chest fails the test. */
    private static final int START_ATTEMPTS = 10;

    /**
     * Ticks a freshly loaded chunk needs to become accessible to entity queries; an entity added
     * before that is not found.
     */
    private static final int CHUNK_PROMOTION_TICKS = 10;

    private static final List<EntityType<?>> NETHER_MOBS =
            List.of(
                    EntityTypes.PIGLIN,
                    EntityTypes.PIGLIN_BRUTE,
                    EntityTypes.HOGLIN,
                    EntityTypes.BLAZE,
                    EntityTypes.MAGMA_CUBE,
                    EntityTypes.WITHER_SKELETON);

    private LootAndMobGameTests() {}

    private static ResourceKey<LootTable> expectedTable(final String palette) {
        return ResourceKey.create(
                Registries.LOOT_TABLE, DimensionStructureVariants.of("chests/" + palette));
    }

    /**
     * Every biome group of every moved structure names its own table, and the table is one of the
     * mod's data files rather than a name that loads as an empty table.
     */
    @ServerGameTest
    public static void everyMovedStructureNamesItsOwnLootTable(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        final Set<ResourceKey<LootTable>> seen = new HashSet<>();
        for (Case each : CASES) {
            final StructurePalettes.Palette palette =
                    StructurePalettes.palettes(
                                    DimensionStructureVariants.of(each.variant()),
                                    biomes.getOrThrow(each.biome()))
                            .stream()
                            .filter(candidate -> candidate.name().equals(each.palette()))
                            .findFirst()
                            .orElse(null);
            helper.assertTrue(
                    palette != null,
                    each.variant() + " has no palette " + each.palette() + " in " + each.biome());
            final ResourceKey<LootTable> expected = expectedTable(each.palette());
            helper.assertTrue(
                    expected.equals(palette.lootTable()),
                    each.variant()
                            + " in "
                            + each.biome().identifier()
                            + " ("
                            + each.palette()
                            + ") must carry "
                            + expected.identifier()
                            + ", got "
                            + palette.lootTable());
            helper.assertTrue(
                    level.getServer().reloadableRegistries().getLootTable(expected)
                            != LootTable.EMPTY,
                    "The loot table " + expected.identifier() + " must be a data file of the mod");
            seen.add(expected);
        }
        helper.assertTrue(
                seen.size() == CASES.stream().map(Case::palette).distinct().count(),
                "Every palette must name a table of its own");
        helper.succeed();
    }

    /**
     * Places a natural start of each moved structure in a biome of its dimension and reads every
     * chest the pieces wrote: each carries the variant's table, not the table its piece or its
     * template names.
     */
    @ServerGameTest(maxTicks = 200)
    public static void movedStructuresPlaceTheirOwnLoot(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        int row = 0;
        for (Case each : CASES) {
            // One placement per variant: the first case of the variant is its representative.
            if (CASES.stream().filter(c -> c.variant().equals(each.variant())).findFirst().get()
                    != each) {
                continue;
            }
            int chests = 0;
            for (int attempt = 0; attempt < START_ATTEMPTS && chests == 0; attempt++) {
                final ChunkPos chunk =
                        new ChunkPos(2000 + row * CHUNK_SPACING, 2000 + attempt * 40);
                chests += placeAndCheckChests(helper, level, each, chunk);
            }
            helper.assertTrue(
                    chests > 0,
                    each.variant() + " placed no chest in " + START_ATTEMPTS + " natural starts");
            row++;
        }
        helper.succeed();
    }

    /** Places the start, checks its chests, and returns how many it found. */
    private static int placeAndCheckChests(
            final GameTestHelper helper,
            final ServerLevel level,
            final Case each,
            final ChunkPos chunk) {
        final StructureStart start = startOf(helper, level, each.variant(), chunk);
        final BoundingBox box = start.getBoundingBox();
        final List<ChunkPos> chunks = PaletteGameTests.chunks(box);
        for (ChunkPos c : chunks) {
            level.setChunkForced(c.x(), c.z(), true);
            level.getChunk(c.x(), c.z());
        }
        PaletteGameTests.fillBiome(helper, level, box, each.biome());
        for (ChunkPos c : chunks) {
            PaletteGameTests.place(level, start, c);
        }
        final ResourceKey<LootTable> expected = expectedTable(each.palette());
        int chests = 0;
        for (BlockPos pos :
                BlockPos.betweenClosed(
                        box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                chests++;
                helper.assertTrue(
                        expected.equals(chest.getLootTable()),
                        each.variant()
                                + " in "
                                + each.biome().identifier()
                                + ": the chest at "
                                + pos
                                + " must carry "
                                + expected.identifier()
                                + ", got "
                                + chest.getLootTable());
            }
        }
        for (ChunkPos c : chunks) {
            level.setChunkForced(c.x(), c.z(), false);
        }
        return chests;
    }

    /**
     * A natural start of {@code id}. An End city start refuses a surface under y 60 ({@code
     * EndCityStructure.java:34-35}) and the flat test world's is lower, so its pieces are built as
     * the structure builds them ({@code EndCityStructure.java:43}), from the surface of that world.
     */
    static StructureStart startOf(
            final GameTestHelper helper,
            final ServerLevel level,
            final String id,
            final ChunkPos chunk) {
        if (!id.startsWith("end_city")) {
            return PaletteGameTests.start(helper, level, id, chunk);
        }
        final List<StructurePiece> pieces = new ArrayList<>();
        EndCityPieces.startHouseTower(
                level.getStructureTemplateManager(),
                new BlockPos(chunk.getBlockX(7), END_CITY_Y, chunk.getBlockZ(7)),
                Rotation.NONE,
                pieces,
                RandomSource.create(chunk.pack()));
        return new StructureStart(
                level.registryAccess()
                        .lookupOrThrow(Registries.STRUCTURE)
                        .getValue(DimensionStructureVariants.of(id)),
                chunk,
                0,
                new PiecesContainer(pieces));
    }

    /** The monsters a biome spawns naturally, read as the game reads them. */
    private static List<EntityType<?>> monsters(final ServerLevel level, final BlockPos pos) {
        final MobSpawnSettings settings =
                level.environmentAttributes()
                        .getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, pos);
        final List<EntityType<?>> types = new ArrayList<>();
        for (Weighted<MobSpawnSettings.SpawnerData> each :
                settings.getMobsToSpawn(MobCategory.MONSTER).unwrap()) {
            types.add(each.value().type());
        }
        return types;
    }

    private static Holder<Biome> biome(final ServerLevel level, final ResourceKey<Biome> key) {
        return level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(key);
    }

    /** Fills a cube around {@code pos} with {@code biome} and loads its chunks. */
    private static void prepare(
            final GameTestHelper helper,
            final ServerLevel level,
            final BlockPos pos,
            final ResourceKey<Biome> biome) {
        final BoundingBox box = new BoundingBox(pos).inflatedBy(PREPARED_RADIUS);
        for (ChunkPos c : PaletteGameTests.chunks(box)) {
            level.setChunkForced(c.x(), c.z(), true);
            level.getChunk(c.x(), c.z());
        }
        PaletteGameTests.fillBiome(helper, level, box, biome);
    }

    /**
     * The mobs a structure placed in {@code area}. A mob that carries another is no placed mob: it
     * is a jockey's mount, which vanilla's mob adds when it finalizes (a zombie nautilus under a
     * Drowned with a trident, {@code Drowned.java:118-131}, a chicken under a baby zombie).
     */
    private static List<Mob> placedMobs(final ServerLevel level, final AABB area) {
        final List<Mob> mobs = new ArrayList<>(level.getEntitiesOfClass(Mob.class, area));
        mobs.removeIf(Mob::isVehicle);
        return mobs;
    }

    /** Generating a chunk spawns its animals; the tests count only the mobs a structure places. */
    private static void discardMobs(final ServerLevel level, final BoundingBox box) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, AABB.of(box).inflate(1.0D))) {
            mob.discard();
        }
    }

    private static String spawnerEntity(final ServerLevel level, final SpawnerBlockEntity spawner) {
        return spawner.saveWithoutMetadata(level.registryAccess())
                .getCompoundOrEmpty("SpawnData")
                .getCompoundOrEmpty("entity")
                .getStringOr("id", "");
    }

    /**
     * The fortress's throne room puts a monster of the biome in its spawner instead of a blaze, and
     * in a biome with no monster it places no spawner.
     */
    @ServerGameTest(maxTicks = 200)
    public static void fortressThroneSpawnerTakesAMonsterOfItsBiome(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        int row = 0;
        final List<Case> cases =
                List.of(
                        new Case("fortress_overworld", Biomes.PLAINS, ""),
                        new Case("fortress_overworld", Biomes.DESERT, ""),
                        new Case("fortress_overworld", Biomes.SNOWY_PLAINS, ""),
                        new Case("fortress_overworld", Biomes.OCEAN, ""),
                        new Case("fortress_end", Biomes.END_HIGHLANDS, ""),
                        new Case("fortress_overworld", Biomes.MUSHROOM_FIELDS, ""));
        for (Case each : cases) {
            final BlockPos origin = new BlockPos(3000 + row * 64, 70, 3000);
            row++;
            prepare(helper, level, origin, each.biome());
            final BoundingBox box =
                    BoundingBox.orientBox(
                            origin.getX(),
                            origin.getY(),
                            origin.getZ(),
                            -2,
                            0,
                            0,
                            7,
                            8,
                            9,
                            Direction.NORTH);
            final NetherFortressPieces.MonsterThrone throne =
                    new NetherFortressPieces.MonsterThrone(0, box, Direction.NORTH);
            final StructurePalettes.Palette previous =
                    StructurePalettes.push(
                            StructurePalettes.palette(
                                    DimensionStructureVariants.of(each.variant()),
                                    biome(level, each.biome())));
            try {
                throne.postProcess(
                        level,
                        level.structureManager(),
                        level.getChunkSource().getGenerator(),
                        RandomSource.create(row),
                        box.inflatedBy(16),
                        ChunkPos.containing(origin),
                        origin);
            } finally {
                StructurePalettes.restore(previous);
            }
            final List<EntityType<?>> monsters = monsters(level, origin);
            SpawnerBlockEntity spawner = null;
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            box.minX(),
                            box.minY(),
                            box.minZ(),
                            box.maxX(),
                            box.maxY(),
                            box.maxZ())) {
                if (level.getBlockEntity(pos) instanceof SpawnerBlockEntity found) {
                    spawner = found;
                }
            }
            final String where = each.variant() + " in " + each.biome().identifier();
            if (monsters.isEmpty()) {
                helper.assertTrue(
                        spawner == null,
                        where + " has no monster, so its throne room must place no spawner");
                continue;
            }
            helper.assertTrue(spawner != null, where + " must place the throne room's spawner");
            final Identifier id = Identifier.parse(spawnerEntity(level, spawner));
            helper.assertTrue(
                    monsters.stream()
                            .anyMatch(
                                    type -> BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(id)),
                    where + ": the spawner's mob " + id + " must be one of " + monsters);
        }
        helper.succeed();
    }

    /**
     * The bastion's own mobs (piglins, brutes and hoglins) and the magma cube spawner of its lava
     * basin become monsters of the biome; in a biome with no monster none is placed.
     */
    @ServerGameTest(maxTicks = 200)
    public static void bastionMobsAreTheBiomesMonsters(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final List<Case> cases =
                List.of(
                        new Case("bastion_overworld", Biomes.OCEAN, ""),
                        new Case("bastion_overworld", Biomes.FROZEN_OCEAN, ""),
                        new Case("bastion_end", Biomes.END_HIGHLANDS, ""),
                        new Case("bastion_overworld", Biomes.MUSHROOM_FIELDS, ""));
        for (int row = 0; row < cases.size(); row++) {
            prepare(helper, level, mobOrigin(row), cases.get(row).biome());
        }
        helper.runAfterDelay(CHUNK_PROMOTION_TICKS, () -> checkBastionMobs(helper, level, cases));
    }

    private static BlockPos mobOrigin(final int row) {
        return new BlockPos(4000 + row * MOB_ROW_SPACING, 70, 4000);
    }

    private static void checkBastionMobs(
            final GameTestHelper helper, final ServerLevel level, final List<Case> cases) {
        int row = 0;
        for (Case each : cases) {
            final BlockPos origin = mobOrigin(row);
            row++;
            discardMobs(level, new BoundingBox(origin).inflatedBy(PREPARED_RADIUS));
            final List<EntityType<?>> monsters = monsters(level, origin);
            final String where = each.variant() + " in " + each.biome().identifier();
            final StructurePalettes.Palette previous =
                    StructurePalettes.push(
                            StructurePalettes.palette(
                                    DimensionStructureVariants.of(each.variant()),
                                    biome(level, each.biome())));
            try {
                int slot = 0;
                for (String name :
                        List.of(
                                "mobs/sword_piglin",
                                "mobs/crossbow_piglin",
                                "mobs/melee_piglin",
                                "mobs/melee_piglin_always",
                                "mobs/hoglin",
                                "treasure/bases/lava_basin")) {
                    final StructureTemplate template =
                            level.getStructureTemplateManager()
                                    .get(Identifier.withDefaultNamespace("bastion/" + name))
                                    .orElseThrow();
                    final BlockPos at = origin.offset(slot++ * TEMPLATE_SPACING, 0, 0);
                    helper.assertTrue(
                            level.getBiome(at).is(each.biome()),
                            where
                                    + ": the slot at "
                                    + at
                                    + " lies in "
                                    + level.getBiome(at).unwrapKey());
                    template.placeInWorld(
                            level,
                            at,
                            at,
                            new StructurePlaceSettings().setFinalizeEntities(true),
                            RandomSource.create(row),
                            2);
                    final BoundingBox box =
                            BoundingBox.fromCorners(
                                    at, at.offset(template.getSize()).offset(-1, -1, -1));
                    final List<Mob> mobs = placedMobs(level, AABB.of(box).inflate(1.0D));
                    for (Mob mob : mobs) {
                        helper.assertTrue(
                                monsters.contains(mob.getType()),
                                where
                                        + ": "
                                        + name
                                        + " placed "
                                        + mob.getType()
                                        + ", not one of "
                                        + monsters);
                        mob.discard();
                    }
                    if (monsters.isEmpty()) {
                        helper.assertTrue(
                                mobs.isEmpty(),
                                where + ": " + name + " placed a mob in a biome with no monster");
                    } else if (name.startsWith("mobs/")) {
                        helper.assertTrue(
                                mobs.size() == 1,
                                where + ": " + name + " must place one mob, got " + mobs.size());
                    }
                    int spawners = 0;
                    for (BlockPos pos :
                            BlockPos.betweenClosed(
                                    box.minX(),
                                    box.minY(),
                                    box.minZ(),
                                    box.maxX(),
                                    box.maxY(),
                                    box.maxZ())) {
                        final BlockEntity entity = level.getBlockEntity(pos);
                        if (!(entity instanceof SpawnerBlockEntity spawner)) {
                            continue;
                        }
                        spawners++;
                        helper.assertTrue(
                                !monsters.isEmpty(),
                                where + " must place no spawner without a monster");
                        final var tag = spawner.saveWithoutMetadata(level.registryAccess());
                        final List<String> ids = new ArrayList<>();
                        ids.add(spawnerEntity(level, spawner));
                        tag.getListOrEmpty("SpawnPotentials")
                                .forEach(
                                        potential ->
                                                ids.add(
                                                        potential
                                                                .asCompound()
                                                                .orElseThrow()
                                                                .getCompoundOrEmpty("data")
                                                                .getCompoundOrEmpty("entity")
                                                                .getStringOr("id", "")));
                        for (String id : ids) {
                            helper.assertTrue(
                                    monsters.stream()
                                            .anyMatch(
                                                    type ->
                                                            BuiltInRegistries.ENTITY_TYPE
                                                                    .getKey(type)
                                                                    .toString()
                                                                    .equals(id)),
                                    where
                                            + ": the lava basin's spawner holds "
                                            + id
                                            + ", not one of "
                                            + monsters);
                        }
                    }
                    if (name.endsWith("lava_basin")) {
                        helper.assertTrue(
                                monsters.isEmpty() ? spawners == 0 : spawners > 0,
                                where
                                        + ": the lava basin must keep its spawner exactly when the biome"
                                        + " has a monster, got "
                                        + spawners);
                    }
                }
            } finally {
                StructurePalettes.restore(previous);
            }
        }
        helper.succeed();
    }

    /**
     * A template's mobs become monsters of the biome and every other entity stays as the template
     * has it: an item frame or a chest minecart in a template is not a mob.
     */
    @ServerGameTest(maxTicks = 200)
    public static void templateEntitiesThatAreNotMobsStayAsTheyAre(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos origin = new BlockPos(6000, 70, 6000);
        prepare(helper, level, origin, Biomes.OCEAN);
        helper.runAfterDelay(
                CHUNK_PROMOTION_TICKS,
                () -> {
                    discardMobs(level, new BoundingBox(origin).inflatedBy(PREPARED_RADIUS));
                    final StructureTemplate template =
                            StructureTemplate.load(
                                    level.registryAccess().lookupOrThrow(Registries.BLOCK),
                                    mobAndMinecartTemplate("minecraft:piglin"));
                    final StructurePalettes.Palette previous =
                            StructurePalettes.push(
                                    StructurePalettes.palette(
                                            DimensionStructureVariants.of("bastion_overworld"),
                                            biome(level, Biomes.OCEAN)));
                    try {
                        template.placeInWorld(
                                level,
                                origin,
                                origin,
                                new StructurePlaceSettings(),
                                RandomSource.create(1L),
                                2);
                    } finally {
                        StructurePalettes.restore(previous);
                    }
                    final AABB around = new AABB(origin).inflate(2.0D);
                    helper.assertTrue(
                            level.getEntitiesOfClass(
                                                    net.minecraft.world.entity.vehicle.minecart
                                                            .MinecartChest.class,
                                                    around)
                                            .size()
                                    == 1,
                            "The chest minecart of the template must stay");
                    final List<Mob> mobs = placedMobs(level, around);
                    final List<EntityType<?>> monsters = monsters(level, origin);
                    helper.assertTrue(
                            mobs.size() == 1 && monsters.contains(mobs.getFirst().getType()),
                            "The template's piglin must become one monster of the biome, got "
                                    + mobs);
                    helper.succeed();
                });
    }

    /**
     * A template's iron golem stays an iron golem, in a biome with monsters and in one without
     * (owner, 29 Nov 2026: no monster is a good replacement). It is a {@code Mob} of the {@code
     * MISC} category, which {@code StructureMobs.isMob} keeps; vanilla's template placement tests
     * {@code instanceof Mob} ({@code StructureTemplate.java:505-506}). The chest minecart beside it
     * stays too.
     */
    @ServerGameTest(maxTicks = 200)
    public static void templateIronGolemsStayAsTheTemplateHasThem(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final List<ResourceKey<Biome>> biomes = List.of(Biomes.OCEAN, Biomes.MUSHROOM_FIELDS);
        for (int row = 0; row < biomes.size(); row++) {
            prepare(helper, level, golemOrigin(row), biomes.get(row));
        }
        helper.runAfterDelay(
                CHUNK_PROMOTION_TICKS,
                () -> {
                    for (int row = 0; row < biomes.size(); row++) {
                        checkIronGolem(helper, level, golemOrigin(row), biomes.get(row));
                    }
                    helper.succeed();
                });
    }

    private static BlockPos golemOrigin(final int row) {
        return new BlockPos(8000 + row * MOB_ROW_SPACING, 70, 8000);
    }

    private static void checkIronGolem(
            final GameTestHelper helper,
            final ServerLevel level,
            final BlockPos origin,
            final ResourceKey<Biome> biome) {
        discardMobs(level, new BoundingBox(origin).inflatedBy(PREPARED_RADIUS));
        final StructureTemplate template =
                StructureTemplate.load(
                        level.registryAccess().lookupOrThrow(Registries.BLOCK),
                        mobAndMinecartTemplate("minecraft:iron_golem"));
        final StructurePalettes.Palette previous =
                StructurePalettes.push(
                        StructurePalettes.palette(
                                DimensionStructureVariants.of("bastion_overworld"),
                                biome(level, biome)));
        try {
            template.placeInWorld(
                    level,
                    origin,
                    origin,
                    new StructurePlaceSettings(),
                    RandomSource.create(1L),
                    2);
        } finally {
            StructurePalettes.restore(previous);
        }
        final AABB around = new AABB(origin).inflate(2.0D);
        final String where = "the template's iron golem in " + biome.identifier();
        helper.assertTrue(
                level.getEntitiesOfClass(
                                        net.minecraft.world.entity.vehicle.minecart.MinecartChest
                                                .class,
                                        around)
                                .size()
                        == 1,
                where + ": the chest minecart beside it must stay");
        final List<Mob> mobs = placedMobs(level, around);
        helper.assertTrue(
                mobs.size() == 1 && mobs.getFirst().getType() == EntityTypes.IRON_GOLEM,
                where + " must stay an iron golem, got " + mobs);
    }

    private static CompoundTag mobAndMinecartTemplate(final String mob) {
        final CompoundTag tag = new CompoundTag();
        final ListTag size = new ListTag();
        for (int i = 0; i < 3; i++) {
            size.add(IntTag.valueOf(1));
        }
        tag.put("size", size);
        final CompoundTag air = new CompoundTag();
        air.putString("Name", "minecraft:air");
        final ListTag palette = new ListTag();
        palette.add(air);
        tag.put("palette", palette);
        final CompoundTag block = new CompoundTag();
        final ListTag blockPos = new ListTag();
        for (int i = 0; i < 3; i++) {
            blockPos.add(IntTag.valueOf(0));
        }
        block.put("pos", blockPos);
        block.putInt("state", 0);
        final ListTag blocks = new ListTag();
        blocks.add(block);
        tag.put("blocks", blocks);
        final ListTag entities = new ListTag();
        for (String id : List.of(mob, "minecraft:chest_minecart")) {
            final CompoundTag entity = new CompoundTag();
            final ListTag pos = new ListTag();
            pos.add(DoubleTag.valueOf(0.5D));
            pos.add(DoubleTag.valueOf(0.0D));
            pos.add(DoubleTag.valueOf(0.5D));
            entity.put("pos", pos);
            final ListTag entityBlockPos = new ListTag();
            for (int i = 0; i < 3; i++) {
                entityBlockPos.add(IntTag.valueOf(0));
            }
            entity.put("blockPos", entityBlockPos);
            final CompoundTag nbt = new CompoundTag();
            nbt.putString("id", id);
            entity.put("nbt", nbt);
            entities.add(entity);
        }
        tag.put("entities", entities);
        tag.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        return tag;
    }

    /**
     * A bastion start placed in the ocean leaves no piglin, brute or hoglin, and every mob the
     * pieces placed is a monster of the biome.
     */
    @ServerGameTest(maxTicks = 200)
    public static void placedBastionsHoldNoNetherMob(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final List<Case> cases =
                List.of(
                        new Case("bastion_overworld", Biomes.OCEAN, ""),
                        new Case("bastion_end", Biomes.END_HIGHLANDS, ""));
        final List<List<StructureStart>> attempts = new ArrayList<>();
        for (int row = 0; row < cases.size(); row++) {
            final List<StructureStart> starts = new ArrayList<>();
            for (int attempt = 0; attempt < START_ATTEMPTS; attempt++) {
                final ChunkPos chunk =
                        new ChunkPos(5000 + row * CHUNK_SPACING, 5000 + attempt * 40);
                final StructureStart start =
                        PaletteGameTests.start(helper, level, cases.get(row).variant(), chunk);
                for (ChunkPos c : PaletteGameTests.chunks(start.getBoundingBox())) {
                    level.setChunkForced(c.x(), c.z(), true);
                    level.getChunk(c.x(), c.z());
                }
                PaletteGameTests.fillBiome(
                        helper, level, start.getBoundingBox(), cases.get(row).biome());
                starts.add(start);
            }
            attempts.add(starts);
        }
        helper.runAfterDelay(
                CHUNK_PROMOTION_TICKS, () -> checkPlacedBastions(helper, level, cases, attempts));
    }

    private static void checkPlacedBastions(
            final GameTestHelper helper,
            final ServerLevel level,
            final List<Case> cases,
            final List<List<StructureStart>> attempts) {
        for (int row = 0; row < cases.size(); row++) {
            final Case each = cases.get(row);
            int found = 0;
            for (StructureStart start : attempts.get(row)) {
                final BoundingBox box = start.getBoundingBox();
                discardMobs(level, box);
                for (ChunkPos c : PaletteGameTests.chunks(box)) {
                    PaletteGameTests.place(level, start, c);
                }
                for (Mob mob : placedMobs(level, AABB.of(box))) {
                    found++;
                    helper.assertTrue(
                            !NETHER_MOBS.contains(mob.getType()),
                            each.variant() + " placed the Nether mob " + mob.getType());
                    helper.assertTrue(
                            monsters(level, mob.blockPosition()).contains(mob.getType()),
                            each.variant()
                                    + " placed "
                                    + mob.getType()
                                    + ", not a monster of its biome");
                    mob.discard();
                }
                if (found > 0) {
                    break;
                }
            }
            helper.assertTrue(
                    found > 0,
                    each.variant() + " placed no mob in " + START_ATTEMPTS + " natural starts");
            for (StructureStart start : attempts.get(row)) {
                for (ChunkPos c : PaletteGameTests.chunks(start.getBoundingBox())) {
                    level.setChunkForced(c.x(), c.z(), false);
                }
            }
        }
        helper.succeed();
    }
}
