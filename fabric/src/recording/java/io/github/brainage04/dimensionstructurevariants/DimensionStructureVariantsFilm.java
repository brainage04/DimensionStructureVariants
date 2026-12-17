package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.recording.StageBiome;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecordingHud;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.GameCapture;
import io.github.brainage04.minecraftmodconventions.PerformanceOverlayPlacement;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

@SuppressWarnings("UnstableApiUsage")
public final class DimensionStructureVariantsFilm {
    private static final int CHECK_INTERVAL = 4;

    private static final int MAX_SHOT_TICKS = 140;

    private static final int CAPTURE_SETTLE_TICKS = 4;

    private static final int MIN_PIECE_BLOCKS = 40;

    private static final int STAGE_PADDING = 2;

    private static final int OCEAN_STAGE_PADDING = 5;

    private static final double END_CAMERA_ELEVATION_DEGREES = 35.0D;
    private static final int START_DISTANCE = STAGE_PADDING;
    private static final int MIN_RENDER_DISTANCE = STAGE_PADDING;
    private static final int SIMULATION_DISTANCE = STAGE_PADDING;

    private static final int MAX_REHEARSALS = 6;

    private static final int STABLE_TICKS = 20;

    private static final int FOUNDATION_DEPTH = 8;

    private static final int MAX_SHIP_LAYOUTS = 256;

    private static final int SEA_DEPTH = 96;
    private static final int SHALLOW_PREVIEW_DEPTH = 16;
    private static final int DEEP_PREVIEW_DEPTH = 40;
    private static final double SEA_CAMERA_CLEARANCE = 0.5D;
    private static final int FLOOD_PADDING = STAGE_PADDING;

    private static final int PADDING_TICKET_RADIUS = 1;

    private static final int LOAD_TIMEOUT_TICKS = 6000;

    private static final double REQUIRED_CLEARANCE = 10.0D;

    private static final double DETAIL_DISTANCE_BLOCKS = 12.0D;
    private static final double DETAIL_EYE_HEIGHT = 1.5D;
    private static final double DETAIL_MIN_DISTANCE_BLOCKS = 2.0D;
    private static final double DETAIL_DISTANCE_STEP_BLOCKS = 2.0D;

    private static final int CHUNK_BATCH = 8;

    private static final int SHOWCASE_FOV = 90;

    private static final long NOON = 6000L;
    private static final long MIDNIGHT = 18000L;
    private static final long DAY = 24000L;

    private static final int DAY_SPAWN_TICKS = 400;

    private static final int NIGHT_SPAWN_TICKS = 200;

    private static final int SPAWNER_TICKS = 240;

    private static final int ORBIT_ROUNDS = 16;

    private static final int BASTION_SPAWN_BUDGET = 180;

    private static final int WATCH_HEIGHT = 30;

    private static final int OVERWORLD_SPACING = 4096;

    private static final int NETHER_SPACING = 2048;
    private static final int END_SPACING = 1600;

    private static final List<String> PROBLEMS = new ArrayList<>();

    private static final Set<UUID> MOB_DROPS = new HashSet<>();

    private static final List<Entity> PLACED_AGAIN = new ArrayList<>();

    private static boolean placingVanilla;

    private static final List<ItemEntity> NEW_ITEMS = new ArrayList<>();

    private static final String SMOKE_PROFILE = "smoke";

    private static final String PALETTE_OFF = "Palette off: the structure's vanilla blocks";

    private static final String PALETTE_ON = "Palette on: the blocks of this biome";

    private static final String PALETTE_HALF = "/on";

    private static volatile ChunkRange stageWindow;
    private static volatile ChunkTrackingView trackingWindow;

    public static ChunkTrackingView trackingWindow() {
        return trackingWindow;
    }

    public interface IStageChunkTracking {
        void dimensionstructurevariants$updateTracking(ServerPlayer player);

        Stream<ChunkHolder> dimensionstructurevariants$fullChunks(ChunkStatus status);
    }

    public interface IStageTickets {
        void dimensionstructurevariants$forEachTicket(BiConsumer<ChunkPos, Ticket> consumer);
    }

    private record StageTrackingView(ChunkRange range, List<ChunkPos> positions)
            implements ChunkTrackingView {
        @Override
        public boolean contains(final int x, final int z, final boolean includeNeighbors) {
            return x >= this.range.minX()
                    && x <= this.range.maxX()
                    && z >= this.range.minZ()
                    && z <= this.range.maxZ();
        }

        @Override
        public void forEach(final Consumer<ChunkPos> consumer) {
            this.positions.forEach(consumer);
        }
    }

    private static void setStageWindow(final ChunkRange range) {
        stageWindow = range;
    }

    private static int stagePadding(final Stage stage) {
        return stage.variant().equals("end_city_overworld") ? OCEAN_STAGE_PADDING : STAGE_PADDING;
    }

    private static final int SWITCH_FLAGS =
            Block.UPDATE_CLIENTS
                    | Block.UPDATE_KNOWN_SHAPE
                    | Block.UPDATE_SUPPRESS_DROPS
                    | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

    private static final int SWITCH_ARRIVAL_TICKS = 4;

    private enum EnumDimension {
        OVERWORLD(Level.OVERWORLD, BiomeTags.IS_OVERWORLD, "Overworld"),
        NETHER(Level.NETHER, BiomeTags.IS_NETHER, "Nether"),
        END(Level.END, BiomeTags.IS_END, "End");

        final ResourceKey<Level> level;
        final TagKey<Biome> biomes;
        final String label;

        EnumDimension(
                final ResourceKey<Level> level, final TagKey<Biome> biomes, final String label) {
            this.level = level;
            this.biomes = biomes;
            this.label = label;
        }
    }

    private enum EnumGround {
        NATURAL(null, null),
        SAND(Blocks.SAND, null),
        RED_SAND(Blocks.RED_SAND, null),
        SNOW(Blocks.SNOW_BLOCK, null),
        MYCELIUM(Blocks.MYCELIUM, null),
        WARM_SEA(Blocks.WATER, Blocks.SAND),
        SEA(Blocks.WATER, Blocks.GRAVEL),
        ICE(Blocks.ICE, Blocks.GRAVEL);

        final Block top;
        final Block below;

        EnumGround(final Block top, final Block below) {
            this.top = top;
            this.below = below;
        }
    }

    private record Group(String id, EnumGround ground, List<String> biomes) {}

    private static final List<Group> OVERWORLD_GROUPS =
            List.of(
                    new Group(
                            "plains",
                            EnumGround.NATURAL,
                            List.of(
                                    "plains",
                                    "sunflower_plains",
                                    "meadow",
                                    "forest",
                                    "flower_forest",
                                    "birch_forest",
                                    "old_growth_birch_forest",
                                    "dappled_forest",
                                    "dark_forest",
                                    "pale_garden",
                                    "cherry_grove",
                                    "taiga",
                                    "old_growth_pine_taiga",
                                    "old_growth_spruce_taiga",
                                    "savanna",
                                    "savanna_plateau",
                                    "windswept_savanna",
                                    "windswept_hills",
                                    "windswept_gravelly_hills",
                                    "windswept_forest",
                                    "stony_peaks",
                                    "river",
                                    "beach",
                                    "stony_shore",
                                    "dripstone_caves",
                                    "lush_caves",
                                    "deep_dark",
                                    "sulfur_caves")),
                    new Group("desert", EnumGround.SAND, List.of("desert")),
                    new Group(
                            "badlands",
                            EnumGround.RED_SAND,
                            List.of("badlands", "eroded_badlands", "wooded_badlands")),
                    new Group(
                            "jungle",
                            EnumGround.NATURAL,
                            List.of("jungle", "sparse_jungle", "bamboo_jungle")),
                    new Group("swamp", EnumGround.NATURAL, List.of("swamp", "mangrove_swamp")),
                    new Group(
                            "snowy",
                            EnumGround.SNOW,
                            List.of(
                                    "snowy_plains",
                                    "ice_spikes",
                                    "snowy_taiga",
                                    "snowy_slopes",
                                    "grove",
                                    "frozen_peaks",
                                    "jagged_peaks",
                                    "frozen_river",
                                    "snowy_beach")),
                    new Group("mushroom", EnumGround.MYCELIUM, List.of("mushroom_fields")),
                    new Group(
                            "warm_ocean",
                            EnumGround.WARM_SEA,
                            List.of("warm_ocean", "lukewarm_ocean", "deep_lukewarm_ocean")),
                    new Group(
                            "ocean",
                            EnumGround.SEA,
                            List.of("ocean", "deep_ocean", "cold_ocean", "deep_cold_ocean")),
                    new Group(
                            "frozen_ocean",
                            EnumGround.ICE,
                            List.of("frozen_ocean", "deep_frozen_ocean")));

    private static final Map<String, String> FILMED_OCEAN =
            Map.of(
                    "bastion_overworld", "ocean",
                    "end_city_overworld", "ocean",
                    "fortress_overworld", "ocean");

    private static final Set<String> OCEAN_GROUPS = Set.of("warm_ocean", "ocean", "frozen_ocean");

    private static final List<String> NETHER_BIOMES =
            List.of(
                    "nether_wastes",
                    "crimson_forest",
                    "warped_forest",
                    "soul_sand_valley",
                    "basalt_deltas");

    private static final List<String> END_BIOMES =
            List.of("the_end", "end_highlands", "end_midlands", "end_barrens", "small_end_islands");

    private record Stage(
            String id,
            String variant,
            EnumDimension dimension,
            String group,
            ResourceKey<Biome> biome,
            List<ResourceKey<Biome>> members,
            EnumGround ground,
            int ordinal,
            int turn) {
        String title() {
            return structureName(this.variant) + " in the " + this.dimension.label;
        }

        String subtitle() {
            return "Biome: " + biomeName(this.biome);
        }

        boolean bastion() {
            return this.variant.startsWith("bastion");
        }

        boolean hasGround() {
            return this.dimension != EnumDimension.END;
        }
    }

    private DimensionStructureVariantsFilm() {}

    public static void run(
            final ClientGameTestContext context, final List<ResourceKey<Structure>> variants) {
        trackMobDrops();
        final Properties serverProperties = ClientGameTestServers.flatServerProperties();
        serverProperties.setProperty("view-distance", Integer.toString(START_DISTANCE));
        serverProperties.setProperty("max-tick-time", "-1");
        serverProperties.setProperty("simulation-distance", Integer.toString(SIMULATION_DISTANCE));
        serverProperties.setProperty("entity-broadcast-range-percentage", "500");
        ClientGameTestServers.withDedicatedServer(
                context,
                serverProperties,
                "DimensionStructureVariants visual GameTest",
                server -> {
                    server.runOnServer(
                            minecraftServer -> {
                                for (String command :
                                        List.of(
                                                "gamerule advance_time false",
                                                "gamerule advance_weather false",
                                                "gamerule send_command_feedback false",
                                                "gamerule show_advancement_messages false",
                                                "gamerule spectators_generate_chunks false",
                                                "weather clear",
                                                "gamerule max_block_modifications 2147483647",
                                                "gamerule spawn_mobs true",
                                                "gamerule spawn_monsters true",
                                                "gamerule spawner_blocks_work true",
                                                "gamerule block_drops false")) {
                                    run(minecraftServer, command);
                                }
                                minecraftServer.updateMobSpawningFlags();
                                setDayTime(minecraftServer, NOON);
                                System.out.println(
                                        "[DSV] difficulty="
                                                + minecraftServer.getWorldData().getDifficulty()
                                                + " seed="
                                                + minecraftServer.overworld().getSeed());
                            });
                    ClientGameTestStages.allowSettingForTake(
                            context,
                            "renderDistance",
                            "Load and retain each structure's complete chunk window");
                    ClientGameTestStages.allowSettingForTake(
                            context,
                            "entityDistanceScaling",
                            "Keep the structure's inhabitants visible in wide shots");
                    ClientGameTestStages.allowSettingForTake(
                            context,
                            "fov",
                            "Frame complete fortresses within the client's supported render distance");
                    context.runOnClient(
                            client -> {
                                StageCaptionPanel.register();
                                client.smartCull = false;
                                client.options.entityDistanceScaling().set(5.0D);
                                client.options.fov().set(SHOWCASE_FOV);
                            });
                },
                server -> {
                    ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                    server.runOnServer(
                            minecraftServer -> {
                                final ServerPlayer player = player(minecraftServer);
                                player.setGameMode(GameType.SPECTATOR);
                                trackingWindow = ChunkTrackingView.EMPTY;
                                ((IStageChunkTracking)
                                                (Object) player.level().getChunkSource().chunkMap)
                                        .dimensionstructurevariants$updateTracking(player);
                                player.addEffect(
                                        new MobEffectInstance(
                                                MobEffects.NIGHT_VISION,
                                                MobEffectInstance.INFINITE_DURATION,
                                                0,
                                                false,
                                                false,
                                                false));
                            });
                    final List<Stage> stages =
                            server.computeOnServer(
                                    minecraftServer -> activeStages(minecraftServer, variants));
                    System.out.println("[DSV] " + stages.size() + " stages:");
                    for (Stage stage : stages) {
                        System.out.println("[DSV]   " + stage.id() + " " + stage.members());
                    }
                    final List<BlockPos> endStages = new ArrayList<>();
                    for (Stage stage : stages) {
                        final Prepared prepared = prepareStage(context, server, stage, endStages);
                        filmStage(context, server, stage, prepared);
                        release(server, stage, prepared);
                    }
                });
        if (!PROBLEMS.isEmpty()) {
            throw new AssertionError(String.join("\n", PROBLEMS));
        }
    }

    private static void trackMobDrops() {
        ServerEntityEvents.ENTITY_LOAD.register(
                (entity, level) -> {
                    if (entity instanceof ItemEntity item) {
                        NEW_ITEMS.add(item);
                    }
                    if (placingVanilla) {
                        PLACED_AGAIN.add(entity);
                    }
                });
        ServerLivingEntityEvents.AFTER_DEATH.register(
                (entity, source) -> {
                    final AABB around = entity.getBoundingBox().inflate(2.0D);
                    for (ItemEntity item : NEW_ITEMS) {
                        if (item.level() == entity.level() && around.contains(item.position())) {
                            MOB_DROPS.add(item.getUUID());
                        }
                    }
                });
        ServerTickEvents.END_SERVER_TICK.register(minecraftServer -> NEW_ITEMS.clear());
    }

    private static List<Stage> activeStages(
            final MinecraftServer server, final List<ResourceKey<Structure>> variants) {
        final List<Stage> all = allStages(server, variants);
        final String only = System.getenv("DSV_STAGES");
        final List<Stage> selected;
        if (only == null || only.isBlank()) {
            selected =
                    SMOKE_PROFILE.equals(System.getenv("CLIENT_GAMETEST_PROFILE"))
                            ? smokeStages(all)
                            : all;
        } else {
            final Set<String> wanted = Set.of(only.split(","));
            selected =
                    all.stream()
                            .filter(
                                    stage ->
                                            wanted.contains(stage.id())
                                                    || wanted.contains(stage.variant()))
                            .toList();
        }
        return grouped(selected);
    }

    private static List<Stage> grouped(final List<Stage> stages) {
        final Map<String, List<Stage>> byStructure = new LinkedHashMap<>();
        for (Stage stage : stages) {
            byStructure.computeIfAbsent(structureOf(stage), key -> new ArrayList<>()).add(stage);
        }
        final List<Stage> ordered = new ArrayList<>();
        int turn = 0;
        for (List<Stage> group : byStructure.values()) {
            for (Stage stage : group) {
                ordered.add(
                        new Stage(
                                stage.id(),
                                stage.variant(),
                                stage.dimension(),
                                stage.group(),
                                stage.biome(),
                                stage.members(),
                                stage.ground(),
                                stage.ordinal(),
                                turn++));
            }
        }
        return List.copyOf(ordered);
    }

    private static List<Stage> smokeStages(final List<Stage> all) {
        final Set<String> structures = new HashSet<>();
        final Set<EnumDimension> dimensions = EnumSet.noneOf(EnumDimension.class);
        final Set<Stage> picked = new HashSet<>();
        for (Stage stage : all) {
            final String structure = structureOf(stage);
            if (!structures.contains(structure) && dimensions.add(stage.dimension())) {
                structures.add(structure);
                picked.add(stage);
            }
        }
        for (Stage stage : all) {
            if (structures.add(structureOf(stage))) {
                picked.add(stage);
            }
        }
        return all.stream().filter(picked::contains).toList();
    }

    private static String structureOf(final Stage stage) {
        return stage.variant().substring(0, stage.variant().lastIndexOf('_'));
    }

    private static List<Stage> allStages(
            final MinecraftServer server, final List<ResourceKey<Structure>> variants) {
        final var structures = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        record Key(EnumDimension dimension, String variant, int groupIndex) {}
        final TreeMap<Key, List<ResourceKey<Biome>>> byGroup =
                new TreeMap<>(
                        Comparator.comparing(Key::dimension)
                                .thenComparing(Key::variant)
                                .thenComparingInt(Key::groupIndex));
        for (ResourceKey<Structure> variant : variants) {
            final Structure structure = structures.getOrThrow(variant).value();
            final String id = variant.identifier().getPath();
            for (Holder<Biome> biome : structure.biomes()) {
                final ResourceKey<Biome> key = biome.unwrapKey().orElseThrow();
                EnumDimension dimension = null;
                for (EnumDimension candidate : EnumDimension.values()) {
                    if (biome.is(candidate.biomes)) {
                        dimension = candidate;
                    }
                }
                if (dimension == null) {
                    throw new AssertionError(id + " lists " + key + ", which is in no dimension");
                }
                final int group = groupIndex(dimension, key);
                byGroup.computeIfAbsent(new Key(dimension, id, group), k -> new ArrayList<>())
                        .add(key);
            }
        }
        final List<Stage> stages = new ArrayList<>();
        final Map<EnumDimension, Integer> ordinals = new HashMap<>();
        final Set<String> filmedEnd = new HashSet<>();
        for (Map.Entry<Key, List<ResourceKey<Biome>>> entry : byGroup.entrySet()) {
            final Key key = entry.getKey();
            final List<ResourceKey<Biome>> members = new ArrayList<>(entry.getValue());
            members.sort(
                    Comparator.comparingInt(
                            biome -> memberIndex(key.dimension(), biome.identifier().getPath())));
            final String group;
            final EnumGround ground;
            if (key.dimension() == EnumDimension.OVERWORLD) {
                final Group definition = OVERWORLD_GROUPS.get(key.groupIndex());
                group = definition.id();
                ground = definition.ground();
                if (System.getenv("DSV_GALLERY") == null
                        && OCEAN_GROUPS.contains(group)
                        && !group.equals(FILMED_OCEAN.get(key.variant()))) {
                    continue;
                }
            } else {
                if (key.dimension() == EnumDimension.END && !filmedEnd.add(key.variant())) {
                    continue;
                }
                group = members.getFirst().identifier().getPath();
                ground = EnumGround.NATURAL;
            }
            final int ordinal = ordinals.merge(key.dimension(), 1, Integer::sum) - 1;
            stages.add(
                    new Stage(
                            key.variant() + "/" + group,
                            key.variant(),
                            key.dimension(),
                            group,
                            members.getFirst(),
                            List.copyOf(members),
                            ground,
                            ordinal,
                            0));
        }
        return stages;
    }

    private static int groupIndex(final EnumDimension dimension, final ResourceKey<Biome> biome) {
        final String path = biome.identifier().getPath();
        if (!"minecraft".equals(biome.identifier().getNamespace())) {
            throw new AssertionError("No biome group for " + biome);
        }
        final int index =
                switch (dimension) {
                    case OVERWORLD -> {
                        for (int i = 0; i < OVERWORLD_GROUPS.size(); i++) {
                            if (OVERWORLD_GROUPS.get(i).biomes().contains(path)) {
                                yield i;
                            }
                        }
                        yield -1;
                    }
                    case NETHER -> NETHER_BIOMES.indexOf(path);
                    case END -> END_BIOMES.indexOf(path);
                };
        if (index < 0) {
            throw new AssertionError("No biome group for " + biome);
        }
        return index;
    }

    private static int memberIndex(final EnumDimension dimension, final String path) {
        return switch (dimension) {
            case OVERWORLD -> {
                for (Group group : OVERWORLD_GROUPS) {
                    final int index = group.biomes().indexOf(path);
                    if (index >= 0) {
                        yield index;
                    }
                }
                yield Integer.MAX_VALUE;
            }
            case NETHER -> NETHER_BIOMES.indexOf(path);
            case END -> END_BIOMES.indexOf(path);
        };
    }

    private static List<String> sharingBiomes(final MinecraftServer server, final Stage stage) {
        final Identifier id = DimensionStructureVariants.of(stage.variant());
        final Structure structure =
                server.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(id);
        final var biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
        final StructurePalettes.Palette shown =
                StructurePalettes.palette(id, biomes.getOrThrow(stage.biome()));
        final List<ResourceKey<Biome>> sharing = new ArrayList<>();
        for (Holder<Biome> biome : structure.biomes()) {
            if (StructurePalettes.palette(id, biome) == shown) {
                sharing.add(biome.unwrapKey().orElseThrow());
            }
        }
        sharing.sort(
                Comparator.<ResourceKey<Biome>>comparingInt(
                                biome -> groupIndex(stage.dimension(), biome))
                        .thenComparingInt(
                                biome ->
                                        memberIndex(
                                                stage.dimension(), biome.identifier().getPath())));
        return sharing.stream().map(DimensionStructureVariantsFilm::biomeName).toList();
    }

    private static String structureName(final String variant) {
        if (variant.startsWith("fortress")) {
            return "Nether fortress";
        }
        if (variant.startsWith("bastion")) {
            return "Bastion remnant";
        }
        if (variant.startsWith("end_city")) {
            return "End city";
        }
        if (variant.startsWith("village")) {
            return "Plains village";
        }
        return variant;
    }

    private static String biomeName(final ResourceKey<Biome> biome) {
        final StringBuilder name = new StringBuilder();
        for (String word : biome.identifier().getPath().split("_")) {
            if (!name.isEmpty()) {
                name.append(' ');
            }
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.toString();
    }

    private record Prepared(
            BoundingBox occupied,
            int groundY,
            ChunkRange padded,
            Region region,
            List<ChunkPos> forced,
            ShowcaseCamera.Orbit orbit,
            ShowcaseCamera.Pose[] samples,
            int renderDistance,
            int cacheRadius,
            BlockPos watch,
            Swap swap) {}

    private record Swap(
            BoundingBox box,
            BlockState[] palette,
            Map<BlockPos, BlockState> foundations,
            List<BlockPos> windows,
            List<BlockPos> endRods,
            List<BlockPos> ladders) {}

    private static final class Build {
        ServerLevel level;
        Holder.Reference<Structure> structure;
        StructureStart start;
        BoundingBox startBox;
        BoundingBox pieces;
        BoundingBox occupied;
        int groundY;
        ChunkRange padded;

        ChunkRange flooded;

        int seaY;

        final List<ChunkPos> forced = new ArrayList<>();
    }

    private static Prepared prepareStage(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final List<BlockPos> endStages) {
        final long began = System.currentTimeMillis();
        final CameraPlan.Framing[] framing = new CameraPlan.Framing[1];
        final double[] halfFov = new double[1];
        context.runOnClient(
                client -> {
                    final double degrees =
                            client.options.fov().get()
                                            * (client.getCameraEntity()
                                                            instanceof AbstractClientPlayer player
                                                    ? player.getFieldOfViewModifier(
                                                            client.options
                                                                    .getCameraType()
                                                                    .isFirstPerson(),
                                                            client.options
                                                                    .fovEffectScale()
                                                                    .get()
                                                                    .floatValue())
                                                    : 1.0F)
                                            / 2.0D
                                    - 2.0D;
                    halfFov[0] = degrees;
                    final double aspect =
                            client.getWindow().getWidth() / (double) client.getWindow().getHeight();
                    framing[0] =
                            CameraPlan.Framing.of(
                                    Math.toRadians(degrees), aspect, CameraPlan.FRAMING_MARGIN);
                });
        final Build build = new Build();
        server.runOnServer(
                minecraftServer -> {
                    minecraftServer.tickRateManager().setFrozen(true);
                    build.level = minecraftServer.getLevel(stage.dimension().level);
                    if (build.level == null) {
                        throw new AssertionError("Expected dimension " + stage.dimension());
                    }
                    build.structure =
                            build.level
                                    .registryAccess()
                                    .lookupOrThrow(Registries.STRUCTURE)
                                    .getOrThrow(
                                            ResourceKey.create(
                                                    Registries.STRUCTURE,
                                                    DimensionStructureVariants.of(
                                                            stage.variant())));
                    final ChunkPos chunk = location(build, stage, endStages);
                    build.start = start(build, stage, chunk);
                    build.startBox = build.start.getBoundingBox();
                    if (stage.dimension() == EnumDimension.END) {
                        giveStartToTerrain(build);
                    }
                    build.pieces =
                            BoundingBox.encapsulatingBoxes(
                                            build.start.getPieces().stream()
                                                    .map(StructurePiece::getBoundingBox)
                                                    .toList())
                                    .orElseThrow();
                });
        setStageWindow(chunkRange(build.startBox, stagePadding(stage)));
        loadChunks(context, server, build, chunks(stageWindow));
        server.runOnServer(
                minecraftServer -> {
                    fillBiome(
                            build.level, chunkRange(build.startBox, 1), stage.biome(), stage.id());
                    if (stage.variant().equals("end_city_overworld")) {
                        build.flooded = chunkRange(build.startBox, FLOOD_PADDING);
                        build.seaY = groundHeight(build.level, chunkRange(build.startBox, 1));
                    }
                });
        server.runOnServer(minecraftServer -> place(build, stage, halfFov[0]));

        final Prepared[] plan = new Prepared[1];
        final int maxRenderDistance =
                context.computeOnClient(
                        client ->
                                ((OptionInstance.IntRangeBase)
                                                client.options.renderDistance().values())
                                        .maxInclusive());
        server.runOnServer(minecraftServer -> plan[0] = basePlan(build, stage));
        Prepared prepared = plan[0];

        final ChunkRange filled = chunkRange(build.occupied, stagePadding(stage));
        setStageWindow(filled);
        final List<ChunkPos> held = new ArrayList<>();
        for (ChunkPos chunk : chunks(filled)) {
            if (!build.forced.contains(chunk)) {
                held.add(chunk);
            }
        }
        loadChunks(context, server, build, held);
        server.runOnServer(
                minecraftServer -> {
                    build.forced.removeIf(
                            chunk -> {
                                if (filled.contains(chunk.x(), chunk.z())) {
                                    return false;
                                }
                                releaseLease(build.level, chunk);
                                return true;
                            });
                    final int tickingHalo =
                            ChunkLevel.byStatus(ChunkStatus.FULL) - ChunkMap.FORCED_TICKET_LEVEL;
                    if (tickingHalo > stagePadding(stage)) {
                        throw new AssertionError(
                                "The platform's ticking halo exceeds stage padding");
                    }
                    final ChunkRange occupied = chunkRange(build.occupied, 0);
                    for (ChunkPos chunk : build.forced) {
                        if (occupied.contains(chunk.x(), chunk.z())) {
                            build.level.setChunkForced(chunk.x(), chunk.z(), true);
                            build.level
                                    .getChunkSource()
                                    .removeTicketWithRadius(TicketType.FORCED, chunk, 0);
                        } else {
                            build.level
                                    .getChunkSource()
                                    .addTicketWithRadius(
                                            TicketType.FORCED, chunk, PADDING_TICKET_RADIUS);
                            build.level
                                    .getChunkSource()
                                    .removeTicketWithRadius(TicketType.FORCED, chunk, 0);
                        }
                    }
                });
        prepared = withForced(prepared, build.forced);
        final int verticalFloor =
                server.computeOnServer(
                        minecraftServer ->
                                verticalFloor(build.level, stage, build.occupied, build.groundY));
        final int cleared =
                server.computeOnServer(
                        minecraftServer -> {
                            fillBiome(build.level, filled, stage.biome(), stage.id());
                            return verticalFloor > build.level.getMinY()
                                    ? clearBelow(build.level, filled, verticalFloor)
                                    : 0;
                        });
        if (stage.dimension() != EnumDimension.OVERWORLD) {
            DimensionStructureVariants.LOGGER.info(
                    "[DSV] {} vertical bound keeps y >= {}, cleared {} blocks",
                    stage.id(),
                    verticalFloor,
                    cleared);
        }
        if (stage.ground() != EnumGround.NATURAL) {
            final List<ChunkPos> ground = chunks(filled);
            for (int from = 0; from < ground.size(); from += CHUNK_BATCH) {
                final List<ChunkPos> batch =
                        ground.subList(from, Math.min(ground.size(), from + CHUNK_BATCH));
                server.runOnServer(
                        minecraftServer -> {
                            if (build.flooded != null) {
                                floodSea(build.level, batch, null, build.groundY);
                            }
                            convertGround(build.level, stage, build.groundY, batch);
                        });
                context.waitTick();
            }
        }
        waitForServerLight(context, server, stage);
        final Prepared populated = prepared;
        populate(context, server, stage, build, populated);
        final Swap swap = server.computeOnServer(minecraftServer -> showVanilla(build, stage));
        final Prepared shown = withSwap(populated, swap);
        final Prepared ready =
                server.computeOnServer(
                        minecraftServer ->
                                finalizePlan(build, stage, shown, framing[0], maxRenderDistance));
        waitForServerLight(context, server, stage);
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " prepared in "
                        + (System.currentTimeMillis() - began) / 1000
                        + " s");
        return ready;
    }

    private static Prepared withForced(final Prepared prepared, final List<ChunkPos> forced) {
        return new Prepared(
                prepared.occupied(),
                prepared.groundY(),
                prepared.padded(),
                prepared.region(),
                List.copyOf(forced),
                prepared.orbit(),
                prepared.samples(),
                prepared.renderDistance(),
                prepared.cacheRadius(),
                prepared.watch(),
                prepared.swap());
    }

    private static Prepared withSwap(final Prepared prepared, final Swap swap) {
        return new Prepared(
                prepared.occupied(),
                prepared.groundY(),
                prepared.padded(),
                prepared.region(),
                prepared.forced(),
                prepared.orbit(),
                prepared.samples(),
                prepared.renderDistance(),
                prepared.cacheRadius(),
                prepared.watch(),
                swap);
    }

    private static ChunkPos location(
            final Build build, final Stage stage, final List<BlockPos> endStages) {
        return switch (stage.dimension()) {
            case OVERWORLD ->
                    ChunkPos.containing(
                            new BlockPos(OVERWORLD_SPACING * (stage.ordinal() + 1), 0, 0));
            case NETHER ->
                    ChunkPos.containing(new BlockPos(NETHER_SPACING * (stage.ordinal() + 1), 0, 0));
            case END -> endLocation(build, stage, endStages);
        };
    }

    private static ChunkPos endLocation(
            final Build build, final Stage stage, final List<BlockPos> endStages) {
        final ServerLevel level = build.level;
        final var generator = level.getChunkSource().getGenerator();
        final BiomeResolver biomes =
                generator
                        .getBiomeSource()
                        .createUncachedResolver(level.getChunkSource().randomState());
        final boolean mainIsland = stage.biome().identifier().getPath().equals("the_end");
        final int[] radii = mainIsland ? new int[] {44, 40, 48, 52} : radii(70, 600, 5);
        for (int radius : radii) {
            for (int step = 0; step < 64; step++) {
                final double angle = Math.PI * 2.0D * step / 64.0D;
                final ChunkPos chunk =
                        new ChunkPos(
                                (int) Math.round(Math.cos(angle) * radius),
                                (int) Math.round(Math.sin(angle) * radius));
                final BlockPos middle = new BlockPos(chunk.getBlockX(8), 64, chunk.getBlockZ(8));
                boolean free = true;
                for (BlockPos other : endStages) {
                    if (other.distSqr(middle) < (double) END_SPACING * END_SPACING) {
                        free = false;
                    }
                }
                if (!free) {
                    continue;
                }
                if (!biomes.getNoiseBiome(
                                QuartPos.fromBlock(middle.getX()),
                                QuartPos.fromBlock(64),
                                QuartPos.fromBlock(middle.getZ()))
                        .is(stage.biome())) {
                    continue;
                }
                if (!generate(build, chunk, biome -> biome.is(stage.biome())).isValid()) {
                    continue;
                }
                endStages.add(middle);
                System.out.println("[DSV] " + stage.id() + " stands in the End at chunk " + chunk);
                return chunk;
            }
        }
        throw new AssertionError("Found no place in the End for " + stage.id());
    }

    // Register End starts before terrain generation so Beardifier builds terrain under pieces
    // (NoiseBasedChunkGenerator.java:102, Beardifier.java:46-70).
    private static void giveStartToTerrain(final Build build) {
        final ChunkPos origin = build.start.getChunkPos();
        final ChunkAccess chunk =
                build.level
                        .getChunkSource()
                        .getChunk(origin.x(), origin.z(), ChunkStatus.STRUCTURE_STARTS, true);
        if (chunk == null || chunk.getPersistedStatus() != ChunkStatus.STRUCTURE_STARTS) {
            throw new AssertionError(
                    "The terrain at " + origin + " generated before its structure's start");
        }
        chunk.setStartForStructure(build.structure.value(), build.start);
    }

    static Identifier vanillaStructure(final String variant) {
        if (variant.startsWith("fortress")) {
            return Identifier.withDefaultNamespace("fortress");
        }
        if (variant.startsWith("bastion")) {
            return Identifier.withDefaultNamespace("bastion_remnant");
        }
        if (variant.startsWith("end_city")) {
            return Identifier.withDefaultNamespace("end_city");
        }
        if (variant.startsWith("village")) {
            return Identifier.withDefaultNamespace("village_plains");
        }
        throw new AssertionError("No vanilla structure for " + variant);
    }

    static BoundingBox swapBox(
            final ServerLevel level,
            final boolean hasGround,
            final BoundingBox around,
            final int groundY) {
        final int minY =
                Math.max(
                        level.getMinY(),
                        hasGround ? Math.max(groundY, around.minY()) : around.minY() - 4);
        final int maxY = Math.min(level.getMaxY(), around.maxY() + 32);
        return new BoundingBox(
                around.minX() - 8,
                minY,
                around.minZ() - 8,
                around.maxX() + 8,
                maxY,
                around.maxZ() + 8);
    }

    private static Swap showVanilla(final Build build, final Stage stage) {
        final ServerLevel level = build.level;
        final BoundingBox around =
                BoundingBox.encapsulatingBoxes(List.of(build.startBox, build.occupied))
                        .orElseThrow();
        final BoundingBox box = swapBox(level, stage.hasGround(), around, build.groundY);
        final BlockState[] palette = read(level, box);
        final int removal =
                Block.UPDATE_CLIENTS
                        | Block.UPDATE_KNOWN_SHAPE
                        | Block.UPDATE_SUPPRESS_DROPS
                        | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
        if (stage.dimension() == EnumDimension.NETHER) {
            final int from =
                    stage.hasGround() ? Math.max(box.minY(), build.groundY + 1) : box.minY();
            final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int y = from; y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    for (int x = box.minX(); x <= box.maxX(); x++) {
                        if (level.getBlockState(cursor.set(x, y, z)).isAir()) {
                            continue;
                        }
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), removal);
                    }
                }
            }
        }
        final Map<BlockPos, BlockState> foundations =
                clearFoundations(level, build, stage, removal);
        final Structure vanilla =
                level.registryAccess()
                        .lookupOrThrow(Registries.STRUCTURE)
                        .getValue(vanillaStructure(stage.variant()));
        final StructureStart start =
                new StructureStart(
                        vanilla,
                        build.start.getChunkPos(),
                        0,
                        new PiecesContainer(build.start.getPieces()));
        PLACED_AGAIN.clear();
        placingVanilla = true;
        ChunkPos.rangeClosed(
                        ChunkPos.containing(new BlockPos(box.minX(), 0, box.minZ())),
                        ChunkPos.containing(new BlockPos(box.maxX(), 0, box.maxZ())))
                .forEach(
                        chunk ->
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
                                        chunk));
        placingVanilla = false;
        final int again = PLACED_AGAIN.size();
        for (Entity entity : PLACED_AGAIN) {
            entity.discard();
        }
        PLACED_AGAIN.clear();
        if (build.flooded != null) {
            floodAirInBox(level, box, build.seaY, build.seaY + SEA_DEPTH, removal);
            assertSettledSea(level, build.padded, build.seaY, build.seaY + SEA_DEPTH, stage.id());
        }
        final BlockState[] shown = read(level, box);
        int differing = 0;
        final List<BlockPos> windows = new ArrayList<>();
        final List<BlockPos> endRods = new ArrayList<>();
        final List<BlockPos> ladders = new ArrayList<>();
        for (int i = 0; i < shown.length; i++) {
            if (shown[i] != palette[i]) {
                differing++;
            }
            if (System.getenv("DSV_GALLERY") != null) {
                final List<BlockPos> positions =
                        shown[i].is(Blocks.NETHER_BRICK_FENCE)
                                ? windows
                                : shown[i].is(Blocks.END_ROD)
                                        ? endRods
                                        : shown[i].is(Blocks.LADDER) ? ladders : null;
                if (positions != null) {
                    final int x = i % box.getXSpan();
                    final int z = (i / box.getXSpan()) % box.getZSpan();
                    final int y = i / (box.getXSpan() * box.getZSpan());
                    positions.add(new BlockPos(box.minX() + x, box.minY() + y, box.minZ() + z));
                }
            }
        }
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " opens on the vanilla "
                        + vanillaStructure(stage.variant())
                        + ": "
                        + differing
                        + " blocks differ from the palette in "
                        + box
                        + ", "
                        + again
                        + " entities the vanilla pieces placed again removed");
        if (differing == 0) {
            throw new AssertionError(stage.id() + " looks the same with and without its palette");
        }
        return new Swap(
                box,
                palette,
                foundations,
                List.copyOf(windows),
                List.copyOf(endRods),
                List.copyOf(ladders));
    }

    private static Map<BlockPos, BlockState> clearFoundations(
            final ServerLevel level, final Build build, final Stage stage, final int flags) {
        final Map<BlockPos, BlockState> cleared = new HashMap<>();
        final StructurePalettes.Palette palette =
                StructurePalettes.palette(
                        level, build.structure.value(), build.start.getBoundingBox().getCenter());
        final StructurePalettes.Choice bricks =
                palette == null
                        ? null
                        : palette.choiceFor(Blocks.NETHER_BRICKS.defaultBlockState());
        if (bricks == null) {
            return cleared;
        }
        final Set<Block> columns = new HashSet<>();
        for (BlockState state : bricks.states()) {
            columns.add(state.getBlock());
        }
        final StructurePalettes.Accent accent = palette.accent();
        if (accent != null) {
            for (StructurePalettes.Choice choice : accent.states().values()) {
                for (BlockState state : choice.states()) {
                    columns.add(state.getBlock());
                }
            }
        }
        final int ground = stage.ground().top == Blocks.WATER ? build.groundY - 1 : build.groundY;
        final int bottom = Math.max(ground, level.getMinY() + 1);
        final int waterTop = build.seaY + SEA_DEPTH;
        final boolean flooded = build.flooded != null;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (StructurePiece piece : build.start.getPieces()) {
            final BoundingBox box = piece.getBoundingBox();
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    for (int y = box.minY() - 1; y > bottom; y--) {
                        final BlockState state = level.getBlockState(cursor.set(x, y, z));
                        if (!columns.contains(state.getBlock())) {
                            break;
                        }
                        cleared.put(cursor.immutable(), state);
                        final BlockState replacement =
                                flooded && y <= waterTop
                                        ? Blocks.WATER.defaultBlockState()
                                        : Blocks.AIR.defaultBlockState();
                        level.setBlock(cursor, replacement, flags);
                    }
                }
            }
        }
        return cleared;
    }

    private static void assertSettledSea(
            final ServerLevel level,
            final ChunkRange range,
            final int waterBottom,
            final int waterTop,
            final String label) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int air = 0;
        int flowing = 0;
        long sample = 0L;
        for (ChunkPos chunk : chunks(range)) {
            for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
                for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                    for (int y = waterBottom; y <= waterTop; y++) {
                        final BlockState state = level.getBlockState(cursor.set(x, y, z));
                        if (state.isAir()) {
                            if (air == 0) {
                                sample = cursor.asLong();
                            }
                            air++;
                        } else if (!state.getFluidState().isEmpty()
                                && !state.getFluidState().isSource()) {
                            flowing++;
                        }
                    }
                }
            }
        }
        if (air != 0 || flowing != 0) {
            throw new AssertionError(
                    label
                            + " sea not settled between y="
                            + waterBottom
                            + " and "
                            + waterTop
                            + ": "
                            + air
                            + " air blocks, "
                            + flowing
                            + " flowing fluid blocks, first at "
                            + (air == 0 ? "none" : BlockPos.of(sample)));
        }
    }

    private static void floodAirInBox(
            final ServerLevel level,
            final BoundingBox box,
            final int waterBottom,
            final int waterTop,
            final int flags) {
        final BlockState water = Blocks.WATER.defaultBlockState();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = Math.max(box.minY(), waterBottom); y <= Math.min(box.maxY(), waterTop); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    if (level.getBlockState(cursor.set(x, y, z)).isAir()) {
                        level.setBlock(cursor, water, flags);
                    }
                }
            }
        }
    }

    private static int showPalette(final ServerLevel level, final Swap swap) {
        final int flags = SWITCH_FLAGS;
        int changed = writeBack(level, swap.box(), swap.palette());
        for (Map.Entry<BlockPos, BlockState> entry : swap.foundations().entrySet()) {
            if (level.getBlockState(entry.getKey()) == entry.getValue()) {
                continue;
            }
            level.setBlock(entry.getKey(), entry.getValue(), flags);
            changed++;
        }
        return changed;
    }

    // Clear vanilla fluids before writing palette states so lava beside water does not form
    // obsidian (LiquidBlock.shouldSpreadLiquid).
    static int writeBack(
            final ServerLevel level, final BoundingBox box, final BlockState[] states) {
        final int flags = SWITCH_FLAGS;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final BlockState air = Blocks.AIR.defaultBlockState();
        int index = 0;
        int changed = 0;
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    final BlockState wanted = states[index++];
                    final BlockState current = level.getBlockState(cursor.set(x, y, z));
                    if (current == wanted) {
                        continue;
                    }
                    changed++;
                    if (!current.getFluidState().isEmpty()) {
                        level.setBlock(cursor, air, flags);
                    }
                }
            }
        }
        index = 0;
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    final BlockState wanted = states[index++];
                    if (level.getBlockState(cursor.set(x, y, z)) == wanted) {
                        continue;
                    }
                    level.setBlock(cursor, wanted, flags);
                }
            }
        }
        return changed;
    }

    private static BlockState[] read(final ServerLevel level, final BoundingBox box) {
        final BlockState[] states =
                new BlockState[box.getXSpan() * box.getYSpan() * box.getZSpan()];
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int index = 0;
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    states[index++] = level.getBlockState(cursor.set(x, y, z));
                }
            }
        }
        return states;
    }

    private static int[] radii(final int from, final int to, final int step) {
        final int[] radii = new int[(to - from) / step + 1];
        for (int i = 0; i < radii.length; i++) {
            radii[i] = from + i * step;
        }
        return radii;
    }

    private static StructureStart generate(
            final Build build,
            final ChunkPos chunk,
            final java.util.function.Predicate<Holder<Biome>> validBiome) {
        final ServerLevel level = build.level;
        final var generator = level.getChunkSource().getGenerator();
        final var randomState = level.getChunkSource().randomState();
        return build.structure
                .value()
                .generate(
                        build.structure,
                        level.dimension(),
                        level.registryAccess(),
                        generator,
                        generator.getBiomeSource(),
                        randomState.createClimateSampler(
                                SamplerContext.builder().enableCaches().build()),
                        randomState,
                        level.getStructureTemplateManager(),
                        level.getSeed(),
                        chunk,
                        0,
                        level,
                        validBiome);
    }

    private static StructureStart start(
            final Build build, final Stage stage, final ChunkPos chunk) {
        if (stage.variant().equals("end_city_overworld")) {
            final int surface =
                    build.level
                            .getChunkSource()
                            .getGenerator()
                            .getFirstOccupiedHeight(
                                    chunk.getBlockX(7),
                                    chunk.getBlockZ(7),
                                    net.minecraft.world.level.levelgen.Heightmap.Types
                                            .WORLD_SURFACE_WG,
                                    build.level,
                                    build.level.getChunkSource().randomState());
            final Structure.GenerationContext sea = seaContext(build, chunk, surface, SEA_DEPTH);
            for (long salt = 0; salt < MAX_SHIP_LAYOUTS; salt++) {
                final WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
                random.setLargeFeatureSeed(build.level.getSeed() + salt, chunk.x(), chunk.z());
                final Rotation rotation = Rotation.getRandom(random);
                final List<StructurePiece> pieces = new ArrayList<>();
                EndCityPieces.startHouseTower(
                        build.level.getStructureTemplateManager(),
                        new BlockPos(chunk.getBlockX(7), surface, chunk.getBlockZ(7)),
                        rotation,
                        pieces,
                        random);
                if (pieces.stream().noneMatch(EndShipMooring::isShip)) {
                    continue;
                }
                final int bottom =
                        pieces.stream()
                                .mapToInt(piece -> piece.getBoundingBox().minY())
                                .min()
                                .orElseThrow();
                final int keel =
                        pieces.stream()
                                .filter(EndShipMooring::isShip)
                                .mapToInt(piece -> piece.getBoundingBox().minY())
                                .min()
                                .orElseThrow();
                final int requiredDepth = EndShipMooring.SHIP_DRAFT + keel - bottom;
                if (requiredDepth <= DEEP_PREVIEW_DEPTH) {
                    continue;
                }
                for (int depth : new int[] {DEEP_PREVIEW_DEPTH, SHALLOW_PREVIEW_DEPTH}) {
                    final Structure.GenerationContext shallow =
                            seaContext(build, chunk, surface + SEA_DEPTH - depth, depth);
                    if (EndShipMooring.moor(shallow, pieces, surface + SEA_DEPTH).isPresent()) {
                        throw new AssertionError(
                                "Expected the aligned city to refuse a " + depth + "-block sea");
                    }
                }
                if (EndShipMooring.moor(sea, pieces, surface + SEA_DEPTH).isEmpty()) {
                    continue;
                }
                return new StructureStart(
                        build.structure.value(), chunk, 0, new PiecesContainer(pieces));
            }
            throw new AssertionError(
                    "No aligned floating ship fits this stage after "
                            + MAX_SHIP_LAYOUTS
                            + " layouts: "
                            + stage.id());
        }
        final StructureStart start =
                stage.dimension() == EnumDimension.END
                        ? generate(build, chunk, biome -> biome.is(stage.biome()))
                        : generate(build, chunk, biome -> true);
        if (!start.isValid()) {
            throw new AssertionError("Expected a valid structure start for " + stage.id());
        }
        return start;
    }

    private static Structure.GenerationContext seaContext(
            final Build build, final ChunkPos chunk, final int floor, final int depth) {
        final NoiseGeneratorSettings overworld =
                build.level
                        .registryAccess()
                        .lookupOrThrow(Registries.NOISE_SETTINGS)
                        .getOrThrow(NoiseGeneratorSettings.OVERWORLD)
                        .value();
        final NoiseRouter router = overworld.noiseRouter();
        // deprecated-api: Preserve the required noise flag (NoiseGeneratorSettings.java:32).
        @SuppressWarnings("deprecation")
        final NoiseGeneratorSettings settings =
                new NoiseGeneratorSettings(
                        overworld.noiseSettings(),
                        overworld.defaultBlock(),
                        Blocks.WATER.defaultBlockState(),
                        new NoiseRouter(
                                router.temperature(),
                                router.vegetation(),
                                router.continents(),
                                router.erosion(),
                                router.depth(),
                                router.ridges(),
                                router.chunkSurfaceLevel(),
                                DensityFunctions.yClampedGradient(floor, floor + 1, 1.0F, -1.0F)),
                        overworld.materialRule(),
                        overworld.spawnTarget(),
                        floor + depth + 1,
                        overworld.disableMobGeneration(),
                        java.util.Optional.empty(),
                        overworld.useLegacyRandomSource(),
                        overworld.debugFunctions());
        final NoiseBasedChunkGenerator generator =
                new NoiseBasedChunkGenerator(
                        build.level.getChunkSource().getGenerator().getBiomeSource(),
                        Holder.direct(settings));
        final RandomState randomState =
                RandomState.create(
                        build.level.registryAccess().lookupOrThrow(Registries.NOISE),
                        build.level.getSeed(),
                        settings);
        return new Structure.GenerationContext(
                build.level.registryAccess(),
                generator,
                generator.getBiomeSource(),
                randomState.createClimateSampler(SamplerContext.builder().enableCaches().build()),
                randomState,
                build.level.getStructureTemplateManager(),
                build.level.getSeed(),
                chunk,
                build.level,
                biome -> true);
    }

    private static void place(final Build build, final Stage stage, final double halfFov) {
        final ServerLevel level = build.level;
        final BoundingBox box = build.startBox;
        final int features =
                stage.hasGround()
                        ? clearStrayFeatures(
                                level,
                                build.pieces,
                                groundHeight(level, chunkRange(box, 1)),
                                halfFov)
                        : 0;
        ChunkPos.rangeClosed(
                        ChunkPos.containing(new BlockPos(box.minX(), 0, box.minZ())),
                        ChunkPos.containing(new BlockPos(box.maxX(), 0, box.maxZ())))
                .forEach(
                        chunk ->
                                build.start.placeInChunk(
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
                                        chunk));
        if (stage.dimension() == EnumDimension.OVERWORLD) {
            final int dy = dropToGround(level, stage, box);
            if (dy != 0) {
                for (StructurePiece piece : build.start.getPieces()) {
                    piece.move(0, dy, 0);
                }
            }
            build.startBox = box.moved(0, dy, 0);
            build.pieces = build.pieces.moved(0, dy, 0);
        }
        final StructureStart registered =
                new StructureStart(
                        build.structure.value(),
                        build.start.getChunkPos(),
                        0,
                        new PiecesContainer(build.start.getPieces()));
        final ChunkPos origin = registered.getChunkPos();
        level.getChunk(origin.x(), origin.z())
                .setStartForStructure(build.structure.value(), registered);
        final BoundingBox registeredBox = registered.getBoundingBox();
        ChunkPos.rangeClosed(
                        ChunkPos.containing(
                                new BlockPos(registeredBox.minX(), 0, registeredBox.minZ())),
                        ChunkPos.containing(
                                new BlockPos(registeredBox.maxX(), 0, registeredBox.maxZ())))
                .forEach(
                        chunk ->
                                level.getChunk(chunk.x(), chunk.z())
                                        .addReferenceForStructure(
                                                build.structure.value(), origin.pack()));
        final int strays = stage.hasGround() ? removeStrays(level, stage, build.startBox) : 0;
        build.groundY =
                stage.hasGround()
                        ? groundHeight(level, chunkRange(build.startBox, 1))
                        : level.getMinY() - 1;
        build.occupied = occupiedBounds(level, build.pieces, build.groundY);
        build.padded = chunkRange(build.occupied, stagePadding(stage));
        if (stage.hasGround()) {
            assertGround(level, stage, build.padded, build.groundY);
        }
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " placed: start="
                        + build.startBox
                        + " occupied="
                        + build.occupied
                        + " ground="
                        + build.groundY
                        + " strays="
                        + strays
                        + " stray features="
                        + features
                        + " first piece "
                        + build.start.getPieces().getFirst().getBoundingBox()
                        + " villagers "
                        + villagers(level, AABB.of(build.startBox).inflate(64.0D)));
    }

    private static String villagers(final ServerLevel level, final AABB area) {
        final List<Villager> villagers = level.getEntitiesOfClass(Villager.class, area);
        final StringBuilder text = new StringBuilder().append(villagers.size());
        for (Villager villager : villagers) {
            final BlockPos pos = villager.blockPosition();
            text.append(" [")
                    .append(pos.getX())
                    .append(' ')
                    .append(pos.getY())
                    .append(' ')
                    .append(pos.getZ())
                    .append(villager.isInWall() ? " in wall" : "")
                    .append(villager.isSleeping() ? " asleep" : "")
                    .append(" health ")
                    .append((int) villager.getHealth())
                    .append(']');
        }
        return text.toString();
    }

    private static Prepared basePlan(final Build build, final Stage stage) {
        final ServerLevel level = build.level;
        final ChunkRange padded = build.padded;
        final int lowestSection =
                SectionPos.blockToSectionCoord(
                        verticalFloor(level, stage, build.occupied, build.groundY));
        final int highestSection = SectionPos.blockToSectionCoord(build.occupied.maxY());
        final Region region = new Region(padded, lowestSection, highestSection);
        final double centreX = (build.occupied.minX() + build.occupied.maxX() + 1) / 2.0D;
        final double centreZ = (build.occupied.minZ() + build.occupied.maxZ() + 1) / 2.0D;
        final int watchY =
                (int) Math.min(level.getMaxY() - 4, build.occupied.maxY() + WATCH_HEIGHT);
        final BlockPos watch = BlockPos.containing(centreX, watchY, centreZ);
        return new Prepared(
                build.occupied,
                build.groundY,
                padded,
                region,
                List.of(),
                null,
                null,
                0,
                0,
                watch,
                null);
    }

    private static Prepared finalizePlan(
            final Build build,
            final Stage stage,
            final Prepared prepared,
            final CameraPlan.Framing framing,
            final int maxRenderDistance) {
        final ServerLevel level = build.level;
        final double[] points = framingPoints(level, prepared.occupied(), prepared.swap());
        final ShowcaseCamera.Orbit orbit =
                planOrbit(level, stage, prepared.occupied(), prepared.groundY(), framing, points);
        final ShowcaseCamera.Pose[] samples = new ShowcaseCamera.Pose[CameraPlan.SHOT_FRAMES];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = orbit.atFrame(i);
        }
        if (!CameraPlan.fits(orbit.plan(), points, framing)) {
            throw new AssertionError(
                    stage.id() + ": fitted orbit leaves staged blocks outside frame");
        }
        final String blocked = blockedSky(level, samples, stage.id());
        if (blocked != null) {
            PROBLEMS.add(blocked);
        }
        final ChunkRange padded = prepared.padded();
        final int renderDistance = Math.max(MIN_RENDER_DISTANCE, requiredDistance(padded, samples));
        final ShowcaseCamera.Pose watchPose =
                new ShowcaseCamera.Pose(
                        prepared.watch().getX(),
                        prepared.watch().getY(),
                        prepared.watch().getZ(),
                        0,
                        0);
        final int cacheRadius =
                Math.max(
                        renderDistance,
                        requiredDistance(padded, new ShowcaseCamera.Pose[] {watchPose}));
        if (cacheRadius > maxRenderDistance) {
            throw new AssertionError(
                    "The whole structure exceeds the client's supported chunk range "
                            + maxRenderDistance
                            + ": "
                            + stage.id());
        }
        System.out.println(
                String.format(
                        Locale.ROOT,
                        "[DSV] %s camera: centre=(%.1f, %.1f, %.1f) radius %.1f, height"
                                + " %.1f -> %.1f, final up angle %.1f, final pitch %.1f, render %d,"
                                + " cache %d",
                        stage.id(),
                        orbit.centreX(),
                        orbit.centreY(),
                        orbit.centreZ(),
                        orbit.radius(),
                        orbit.startY(),
                        orbit.endY(),
                        orbit.finalUpAngle(),
                        orbit.finalPitch(),
                        renderDistance,
                        cacheRadius));
        final ShowcaseCamera.Pose end = orbit.atFrame(CameraPlan.SHOT_FRAMES - 1);
        final String submerged = submergedEnd(level, end, stage.id());
        if (submerged != null) {
            PROBLEMS.add(submerged);
        }
        return new Prepared(
                prepared.occupied(),
                prepared.groundY(),
                padded,
                prepared.region(),
                prepared.forced(),
                orbit,
                samples,
                renderDistance,
                cacheRadius,
                prepared.watch(),
                prepared.swap());
    }

    private static double[] framingPoints(
            final ServerLevel level, final BoundingBox box, final Swap swap) {
        final int cell = 8;
        final Map<Long, int[]> cells = new HashMap<>();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    final BlockState state = level.getBlockState(cursor.set(x, y, z));
                    if (isFramingBlock(state)) {
                        addFramingCell(cells, x, y, z, cell);
                    }
                }
            }
        }
        if (swap != null) {
            final BoundingBox arrayBox = swap.box();
            final BlockState[] states = swap.palette();
            final int xSpan = arrayBox.getXSpan();
            final int zSpan = arrayBox.getZSpan();
            for (int x = arrayBox.minX(); x <= arrayBox.maxX(); x++) {
                for (int z = arrayBox.minZ(); z <= arrayBox.maxZ(); z++) {
                    for (int y = arrayBox.minY(); y <= arrayBox.maxY(); y++) {
                        final int index =
                                ((y - arrayBox.minY()) * zSpan + (z - arrayBox.minZ())) * xSpan
                                        + (x - arrayBox.minX());
                        final BlockState paletteState = states[index];
                        if (isFramingBlock(paletteState)
                                && paletteState != level.getBlockState(cursor.set(x, y, z))) {
                            addFramingCell(cells, x, y, z, cell);
                        }
                    }
                }
            }
        }
        final double[] points = new double[cells.size() * 24];
        int index = 0;
        for (int[] bounds : cells.values()) {
            for (int x : new int[] {bounds[0], bounds[3] + 1}) {
                for (int y : new int[] {bounds[1], bounds[4] + 1}) {
                    for (int z : new int[] {bounds[2], bounds[5] + 1}) {
                        points[index++] = x;
                        points[index++] = y;
                        points[index++] = z;
                    }
                }
            }
        }
        return index == points.length ? points : java.util.Arrays.copyOf(points, index);
    }

    private static boolean isFramingBlock(final BlockState state) {
        return !state.isAir()
                && !state.is(Blocks.LIGHT)
                && !state.is(Blocks.STRUCTURE_VOID)
                && !state.is(Blocks.WATER)
                && !state.is(Blocks.LAVA);
    }

    private static void addFramingCell(
            final Map<Long, int[]> cells, final int x, final int y, final int z, final int cell) {
        final long key =
                BlockPos.asLong(
                        Math.floorDiv(x, cell), Math.floorDiv(y, cell), Math.floorDiv(z, cell));
        final int[] bounds = cells.get(key);
        if (bounds == null) {
            cells.put(key, new int[] {x, y, z, x, y, z});
        } else {
            bounds[0] = Math.min(bounds[0], x);
            bounds[1] = Math.min(bounds[1], y);
            bounds[2] = Math.min(bounds[2], z);
            bounds[3] = Math.max(bounds[3], x);
            bounds[4] = Math.max(bounds[4], y);
            bounds[5] = Math.max(bounds[5], z);
        }
    }

    private static void loadChunks(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Build build,
            final List<ChunkPos> chunks) {
        for (int from = 0; from < chunks.size(); from += CHUNK_BATCH) {
            final List<ChunkPos> batch =
                    chunks.subList(from, Math.min(chunks.size(), from + CHUNK_BATCH));
            server.runOnServer(
                    minecraftServer -> {
                        for (ChunkPos chunk : batch) {
                            build.level
                                    .getChunkSource()
                                    .addTicketWithRadius(TicketType.FORCED, chunk, 0);
                        }
                        for (ChunkPos chunk : batch) {
                            build.level.getChunk(chunk.x(), chunk.z());
                        }
                    });
            build.forced.addAll(batch);
            context.waitTick();
        }
    }

    private static void releaseLease(final ServerLevel level, final ChunkPos chunk) {
        level.setChunkForced(chunk.x(), chunk.z(), false);
        level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, chunk, 0);
        level.getChunkSource()
                .removeTicketWithRadius(TicketType.FORCED, chunk, PADDING_TICKET_RADIUS);
    }

    private static List<ChunkPos> chunks(final ChunkRange range) {
        final List<ChunkPos> chunks = new ArrayList<>();
        for (int chunkX = range.minX(); chunkX <= range.maxX(); chunkX++) {
            for (int chunkZ = range.minZ(); chunkZ <= range.maxZ(); chunkZ++) {
                chunks.add(new ChunkPos(chunkX, chunkZ));
            }
        }
        return chunks;
    }

    private static void convertGround(
            final ServerLevel level,
            final Stage stage,
            final int groundY,
            final List<ChunkPos> chunks) {
        final BlockState top = stage.ground().top.defaultBlockState();
        final BlockState below =
                stage.ground().below == null ? null : stage.ground().below.defaultBlockState();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (ChunkPos chunk : chunks) {
            for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
                for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                    if (!level.getBlockState(cursor.set(x, groundY, z)).is(Blocks.GRASS_BLOCK)) {
                        continue;
                    }
                    if (!level.getBlockState(cursor.set(x, groundY + 1, z)).isAir()) {
                        continue;
                    }
                    if (below != null) {
                        level.setBlock(cursor.set(x, groundY - 1, z), below, Block.UPDATE_CLIENTS);
                    }
                    level.setBlock(cursor.set(x, groundY, z), top, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static void populate(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Build build,
            final Prepared prepared) {
        final List<BlockPos> spawners =
                server.computeOnServer(minecraftServer -> spawners(build.level, prepared.padded()));
        assertPopulationWindow(prepared.padded(), prepared.watch(), stage.id());
        for (BlockPos spawner : spawners) {
            assertPopulationWindow(prepared.padded(), spawner.above(), stage.id());
        }
        server.runOnServer(
                minecraftServer -> {
                    if (minecraftServer.getPlayerList().getViewDistance() != START_DISTANCE) {
                        throw new AssertionError(
                                "Population loading distance changed: " + stage.id());
                    }
                });
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer player = player(minecraftServer);
                    watch(player, build.level, prepared.watch());
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
        final int budget = stage.bastion() ? BASTION_SPAWN_BUDGET : Integer.MAX_VALUE;
        int used = 0;
        final boolean overworld = stage.dimension() == EnumDimension.OVERWORLD;
        if (overworld && !stage.bastion()) {
            server.runOnServer(minecraftServer -> setDayTime(minecraftServer, NOON));
            sprint(context, server, DAY_SPAWN_TICKS);
            used += DAY_SPAWN_TICKS;
        }
        server.runOnServer(
                minecraftServer -> setDayTime(minecraftServer, overworld ? MIDNIGHT : NOON));
        for (BlockPos spawner : spawners) {
            if (used + SPAWNER_TICKS > budget) {
                break;
            }
            server.runOnServer(
                    minecraftServer ->
                            watch(player(minecraftServer), build.level, spawner.above()));
            sprint(context, server, SPAWNER_TICKS);
            used += SPAWNER_TICKS;
        }
        server.runOnServer(
                minecraftServer -> watch(player(minecraftServer), build.level, prepared.watch()));
        final int last = Math.min(overworld ? NIGHT_SPAWN_TICKS : DAY_SPAWN_TICKS, budget - used);
        sprint(context, server, last);
        used += last;
        final int total = used;
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer player = player(minecraftServer);
                    player.setGameMode(GameType.SPECTATOR);
                    watch(player, build.level, prepared.watch());
                    build.level.getChunkSource().move(player);
                    setDayTime(minecraftServer, NOON);
                    System.out.println(
                            "[DSV] "
                                    + stage.id()
                                    + " populated for "
                                    + total
                                    + " ticks, spawners "
                                    + spawners
                                    + ", mobs "
                                    + mobs(build.level, prepared)
                                    + ", villagers "
                                    + villagers(
                                            build.level, AABB.of(build.startBox).inflate(64.0D)));
                });
    }

    private static List<BlockPos> spawners(final ServerLevel level, final ChunkRange range) {
        final List<BlockPos> spawners = new ArrayList<>();
        for (ChunkPos chunk : chunks(range)) {
            for (BlockEntity entity :
                    level.getChunk(chunk.x(), chunk.z()).getBlockEntities().values()) {
                if (entity instanceof SpawnerBlockEntity) {
                    spawners.add(entity.getBlockPos());
                }
            }
        }
        return spawners;
    }

    private static void sprint(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final int ticks) {
        if (ticks <= 0) {
            return;
        }
        server.runOnServer(
                minecraftServer -> minecraftServer.tickRateManager().requestGameToSprint(ticks));
        for (int tick = 0; tick < LOAD_TIMEOUT_TICKS; tick++) {
            context.waitTick();
            if (!server.computeOnServer(
                    minecraftServer -> minecraftServer.tickRateManager().isSprinting())) {
                return;
            }
        }
        throw new AssertionError("The sprint of " + ticks + " ticks did not end");
    }

    private static ServerPlayer player(final MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void watch(
            final ServerPlayer player, final ServerLevel level, final BlockPos at) {
        player.teleportTo(
                level, at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D, Set.of(), 0.0F, 90.0F, false);
    }

    private static Holder<WorldClock> overworldClock(final MinecraftServer server) {
        return server.registryAccess()
                .lookupOrThrow(Registries.WORLD_CLOCK)
                .getOrThrow(WorldClocks.OVERWORLD);
    }

    private static void setDayTime(final MinecraftServer server, final long time) {
        final Holder<WorldClock> clock = overworldClock(server);
        final long total = server.clockManager().getInstance(clock).totalTicks();
        server.clockManager().setTotalTicks(clock, total - Math.floorMod(total, DAY) + time);
    }

    private static void printCaptureDrops(
            final ClientGameTestContext context,
            final String half,
            final String edge,
            final boolean settle) {
        if (settle) {
            context.waitTicks(CAPTURE_SETTLE_TICKS);
        }
        final Properties evidence = new Properties();
        GameCapture.describe(evidence);
        System.out.println(
                "CAPTURE_DROPS "
                        + half
                        + " "
                        + edge
                        + " "
                        + evidence.getProperty("gameCaptureDroppedFrames", "0"));
    }

    private static void run(final MinecraftServer server, final String command) {
        final CommandSourceStack source =
                server.createCommandSourceStack()
                        .withPermission(PermissionSet.ALL_PERMISSIONS)
                        .withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, command);
    }

    private static int dropToGround(
            final ServerLevel level, final Stage stage, final BoundingBox start) {
        final BoundingBox occupied = flatOccupied(level, start);
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final int x = occupied.minX() - 8;
        final int z = occupied.minZ() - 8;
        int ground = level.getMinY();
        for (int y = occupied.minY(); y > level.getMinY(); y--) {
            if (!level.getBlockState(cursor.set(x, y, z)).isAir()) {
                ground = y;
                break;
            }
        }
        final int dy = ground + 1 - occupied.minY();
        if (-dy <= FOUNDATION_DEPTH) {
            return 0;
        }
        if (-dy <= occupied.getYSpan()) {
            throw new AssertionError(
                    "The structure "
                            + stage.id()
                            + " overlaps its own new place: ground "
                            + ground
                            + " under "
                            + occupied
                            + " at "
                            + x
                            + ", "
                            + z);
        }
        final int flags =
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        final int removal = flags | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
        for (int y = ground + 1; y < occupied.minY(); y++) {
            for (int bx = start.minX() - 4; bx <= start.maxX() + 4; bx++) {
                for (int bz = start.minZ() - 4; bz <= start.maxZ() + 4; bz++) {
                    if (level.getBlockState(cursor.set(bx, y, bz)).isAir()) {
                        continue;
                    }
                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), removal);
                }
            }
        }
        final List<Entity> entities =
                level.getEntitiesOfClass(
                        Entity.class,
                        AABB.of(occupied).inflate(1.0D),
                        entity -> !(entity instanceof Player));
        final List<ResourceKey<?>> lootBefore = new ArrayList<>();
        final List<ResourceKey<?>> lootAfter = new ArrayList<>();
        final BlockPos.MutableBlockPos target = new BlockPos.MutableBlockPos();
        for (int y = occupied.minY(); y <= occupied.maxY(); y++) {
            for (int bx = occupied.minX(); bx <= occupied.maxX(); bx++) {
                for (int bz = occupied.minZ(); bz <= occupied.maxZ(); bz++) {
                    final BlockState state = level.getBlockState(cursor.set(bx, y, bz));
                    if (state.isAir()) {
                        continue;
                    }
                    final BlockEntity entity = level.getBlockEntity(cursor);
                    if (entity instanceof RandomizableContainerBlockEntity container
                            && container.getLootTable() != null) {
                        lootBefore.add(container.getLootTable());
                    }
                    final CompoundTag data =
                            entity == null
                                    ? null
                                    : entity.saveWithoutMetadata(level.registryAccess());
                    level.setBlock(target.set(bx, y + dy, bz), state, flags);
                    if (data != null) {
                        final BlockEntity moved = level.getBlockEntity(target);
                        if (moved != null) {
                            moved.loadWithComponents(
                                    TagValueInput.create(
                                            ProblemReporter.DISCARDING,
                                            level.registryAccess(),
                                            data));
                            moved.setChanged();
                            if (moved instanceof RandomizableContainerBlockEntity container
                                    && container.getLootTable() != null) {
                                lootAfter.add(container.getLootTable());
                            }
                        }
                    }
                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), removal);
                }
            }
        }
        for (Entity entity : entities) {
            entity.teleportTo(entity.getX(), entity.getY() + dy, entity.getZ());
        }
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " moved "
                        + dy
                        + " blocks down onto the ground with "
                        + lootAfter.size()
                        + " of "
                        + lootBefore.size()
                        + " unopened loot containers and "
                        + entities.size()
                        + " entities");
        if (!lootAfter.equals(lootBefore)) {
            throw new AssertionError(
                    stage.id() + " lost loot while moving: " + lootBefore + " became " + lootAfter);
        }
        return dy;
    }

    private static BoundingBox flatOccupied(final ServerLevel level, final BoundingBox start) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int x = start.minX() - 4; x <= start.maxX() + 4; x++) {
            for (int z = start.minZ() - 4; z <= start.maxZ() + 4; z++) {
                for (int y = start.minY(); y <= start.maxY() + 8; y++) {
                    final BlockState state = level.getBlockState(cursor.set(x, y, z));
                    if (state.isAir()
                            || state.is(Blocks.GRASS_BLOCK)
                            || state.is(Blocks.DIRT)
                            || state.is(Blocks.STONE)
                            || state.is(Blocks.BEDROCK)
                            || state.is(Blocks.WATER)
                            || state.is(Blocks.GRAVEL)) {
                        continue;
                    }
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    minZ = Math.min(minZ, z);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                    maxZ = Math.max(maxZ, z);
                }
            }
        }
        if (minX > maxX) {
            throw new AssertionError("Expected the structure to occupy blocks near " + start);
        }
        return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static BoundingBox occupiedBounds(
            final ServerLevel level, final BoundingBox pieces, final int groundY) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        final int lowest = groundY >= level.getMinY() ? groundY + 1 : pieces.minY();
        final int highest = Math.min(level.getMaxY(), Math.max(pieces.maxY() + 8, lowest + 64));
        for (int x = pieces.minX() - 4; x <= pieces.maxX() + 4; x++) {
            for (int z = pieces.minZ() - 4; z <= pieces.maxZ() + 4; z++) {
                for (int y = lowest; y <= highest; y++) {
                    if (level.getBlockState(cursor.set(x, y, z)).isAir()) {
                        continue;
                    }
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    minZ = Math.min(minZ, z);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                    maxZ = Math.max(maxZ, z);
                }
            }
        }
        if (minX > maxX) {
            throw new AssertionError("Expected the structure to occupy blocks near " + pieces);
        }
        return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static int removeStrays(
            final ServerLevel level, final Stage stage, final BoundingBox start) {
        final boolean nether = stage.dimension() == EnumDimension.NETHER;
        final int lowest = nether ? 128 : start.minY();
        final int highest = start.maxY() + 8;
        final int x0 = start.minX() - 4;
        final int z0 = start.minZ() - 4;
        final int width = start.maxX() + 4 - x0 + 1;
        final int depth = start.maxZ() + 4 - z0 + 1;
        final int height = highest - lowest + 1;
        final BitSet solid = new BitSet(width * height * depth);
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = lowest; y <= highest; y++) {
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    final BlockState state = level.getBlockState(cursor.set(x0 + x, y, z0 + z));
                    if (state.isAir()) {
                        continue;
                    }
                    if (!nether
                            && (state.is(Blocks.GRASS_BLOCK)
                                    || state.is(Blocks.DIRT)
                                    || state.is(Blocks.STONE)
                                    || state.is(Blocks.BEDROCK)
                                    || state.is(Blocks.WATER)
                                    || state.is(Blocks.GRAVEL))) {
                        continue;
                    }
                    solid.set((y - lowest) * width * depth + z * width + x);
                }
            }
        }
        final int[] stack = new int[Math.max(1, solid.cardinality())];
        final int[] piece = new int[stack.length];
        int removed = 0;
        final BitSet seen = new BitSet(solid.size());
        for (int start0 = solid.nextSetBit(0); start0 >= 0; start0 = solid.nextSetBit(start0 + 1)) {
            if (seen.get(start0)) {
                continue;
            }
            int top = 0;
            int size = 0;
            stack[top++] = start0;
            seen.set(start0);
            while (top > 0) {
                final int index = stack[--top];
                piece[size++] = index;
                final int y = index / (width * depth);
                final int z = (index / width) % depth;
                final int x = index % width;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            final int nx = x + dx;
                            final int ny = y + dy;
                            final int nz = z + dz;
                            if (nx < 0
                                    || ny < 0
                                    || nz < 0
                                    || nx >= width
                                    || ny >= height
                                    || nz >= depth) {
                                continue;
                            }
                            final int next = ny * width * depth + nz * width + nx;
                            if (!solid.get(next) || seen.get(next)) {
                                continue;
                            }
                            seen.set(next);
                            stack[top++] = next;
                        }
                    }
                }
            }
            if (size < MIN_PIECE_BLOCKS) {
                for (int i = 0; i < size; i++) {
                    final int index = piece[i];
                    level.setBlock(
                            cursor.set(
                                    x0 + index % width,
                                    lowest + index / (width * depth),
                                    z0 + (index / width) % depth),
                            Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
                }
                removed += size;
            }
        }
        return removed;
    }

    private static void waitForServerLight(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage) {
        int quiet = 0;
        for (int tick = 0; tick < LOAD_TIMEOUT_TICKS; tick++) {
            final boolean busy =
                    server.computeOnServer(
                            minecraftServer -> {
                                final ServerLevel level =
                                        minecraftServer.getLevel(stage.dimension().level);
                                return level != null && level.getLightEngine().hasLightWork();
                            });
            quiet = busy ? 0 : quiet + 1;
            if (quiet >= 40) {
                return;
            }
            context.waitTick();
        }
        throw new AssertionError("The server's light engine did not go idle");
    }

    private static void floodSea(
            final ServerLevel level,
            final List<ChunkPos> chunks,
            final ChunkRange skip,
            final int groundY) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final BlockState water = Blocks.WATER.defaultBlockState();
        final BlockState gravel = Blocks.GRAVEL.defaultBlockState();
        for (ChunkPos chunk : chunks) {
            if (skip != null && skip.contains(chunk)) {
                continue;
            }
            for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
                for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                    final BlockState floor = level.getBlockState(cursor.set(x, groundY, z));
                    if (floor.is(Blocks.GRASS_BLOCK) || floor.isAir()) {
                        level.setBlock(cursor, gravel, Block.UPDATE_CLIENTS);
                    }
                    for (int y = groundY + 1; y <= groundY + SEA_DEPTH; y++) {
                        if (level.getBlockState(cursor.set(x, y, z)).isAir()) {
                            level.setBlock(cursor, water, Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
        }
    }

    private static int groundHeight(final ServerLevel level, final ChunkRange padded) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final int x = SectionPos.sectionToBlockCoord(padded.minX());
        final int z = SectionPos.sectionToBlockCoord(padded.minZ());
        for (int y = level.getMaxY(); y > level.getMinY(); y--) {
            final BlockState state = level.getBlockState(cursor.set(x, y, z));
            if (!state.isAir() && state.getFluidState().isEmpty()) {
                return y;
            }
        }
        throw new AssertionError("Expected ground at " + x + ", " + z);
    }

    private static void assertGround(
            final ServerLevel level,
            final Stage stage,
            final ChunkRange padded,
            final int groundY) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = SectionPos.sectionToBlockCoord(padded.minX());
                x < SectionPos.sectionToBlockCoord(padded.maxX() + 1);
                x++) {
            for (int z = SectionPos.sectionToBlockCoord(padded.minZ());
                    z < SectionPos.sectionToBlockCoord(padded.maxZ() + 1);
                    z++) {
                final BlockState state = level.getBlockState(cursor.set(x, groundY - 1, z));
                if (state.isAir()) {
                    throw new AssertionError(
                            "No ground under "
                                    + stage.id()
                                    + " at "
                                    + x
                                    + ", "
                                    + (groundY - 1)
                                    + ", "
                                    + z);
                }
            }
        }
    }

    private static void release(
            final TestDedicatedServerContext server, final Stage stage, final Prepared prepared) {
        server.runOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.getLevel(stage.dimension().level);
                    for (ChunkPos chunk : prepared.forced()) {
                        releaseLease(level, chunk);
                    }
                    trackingWindow = ChunkTrackingView.EMPTY;
                    ((IStageChunkTracking) (Object) level.getChunkSource().chunkMap)
                            .dimensionstructurevariants$updateTracking(player(minecraftServer));
                });
    }

    private static ShowcaseCamera.Orbit planOrbit(
            final ServerLevel level,
            final Stage stage,
            final BoundingBox box,
            final int groundY,
            final CameraPlan.Framing framing,
            final double[] points) {
        final double centreX = (box.minX() + box.maxX() + 1) / 2.0D;
        final double centreZ = (box.minZ() + box.maxZ() + 1) / 2.0D;
        final double centreY = (box.minY() + box.maxY() + 1) / 2.0D;
        final double ceiling = level.getMaxY() - 2.0D;
        final double halfX = box.getXSpan() / 2.0D;
        final double halfZ = box.getZSpan() / 2.0D;
        final double up = box.getYSpan() / 2.0D;
        final double ground = groundLevel(stage, box, groundY);
        final double end = Math.max(ground, centreY);
        final double startAngle = CameraPlan.stageStartAngle(stage.turn());
        final double elevation =
                stage.dimension() == EnumDimension.END
                        ? END_CAMERA_ELEVATION_DEGREES
                        : CameraPlan.ELEVATION_DEGREES;
        final double fitted =
                points.length >= 9
                        ? CameraPlan.fitRadius(
                                centreX,
                                centreY,
                                centreZ,
                                points,
                                end,
                                ceiling,
                                startAngle,
                                framing,
                                elevation)
                        : CameraPlan.fitRadius(
                                centreX,
                                centreY,
                                centreZ,
                                halfX,
                                up,
                                halfZ,
                                end,
                                ceiling,
                                startAngle,
                                framing,
                                elevation);
        final double base = Math.max(fitted, Math.max(halfX, halfZ) + REQUIRED_CLEARANCE);
        final Solids solids =
                new Solids(level, stage.hasGround() ? groundY : Integer.MIN_VALUE, box);
        for (int round = 0; round < ORBIT_ROUNDS; round++) {
            final double radius = base + round * 6.0D;
            final ShowcaseCamera.Orbit orbit =
                    new ShowcaseCamera.Orbit(
                            centreX, centreY, centreZ, radius, end, ceiling, startAngle, elevation);
            if (clear(orbit, solids)) {
                return orbit;
            }
        }
        throw new AssertionError("Could not keep the camera clear of " + stage.id() + " " + box);
    }

    private static double groundLevel(final Stage stage, final BoundingBox box, final int groundY) {
        if (stage.variant().equals("end_city_overworld")) {
            return groundY + SEA_DEPTH + 1 + SEA_CAMERA_CLEARANCE;
        }
        final int lowest = stage.hasGround() ? Math.max(box.minY(), groundY + 1) : box.minY();
        return lowest + 0.5D;
    }

    private static String submergedEnd(
            final ServerLevel level, final ShowcaseCamera.Pose end, final String stage) {
        final BlockPos eye = BlockPos.containing(end.x(), end.y(), end.z());
        if (!stageWindow.contains(
                SectionPos.blockToSectionCoord(eye.getX()),
                SectionPos.blockToSectionCoord(eye.getZ()))) {
            return null;
        }
        if (level.getFluidState(eye).isEmpty()) {
            return null;
        }
        return String.format(
                Locale.ROOT,
                "%s: the camera ends at (%.1f, %.1f, %.1f), inside %s",
                stage,
                end.x(),
                end.y(),
                end.z(),
                level.getBlockState(eye).getBlock());
    }

    private static int[] overhead(
            final ServerLevel level,
            final double x,
            final double y,
            final double z,
            final double reach) {
        final int cameraX = (int) Math.floor(x);
        final int cameraZ = (int) Math.floor(z);
        final int span = (int) Math.ceil(reach);
        int[] nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (int dx = -span; dx <= span; dx++) {
            for (int dz = -span; dz <= span; dz++) {
                final double distance = Math.hypot(dx, dz);
                if (distance > reach || distance >= nearestDistance) {
                    continue;
                }
                final int top = columnTop(level, cameraX + dx, cameraZ + dz);
                if (top <= y) {
                    continue;
                }
                nearestDistance = distance;
                nearest = new int[] {cameraX + dx, top - 1, cameraZ + dz};
            }
        }
        return nearest;
    }

    private static String blockedSky(
            final ServerLevel level, final ShowcaseCamera.Pose[] samples, final String stage) {
        for (int frame = 0; frame < samples.length; frame++) {
            final ShowcaseCamera.Pose pose = samples[frame];
            final int[] block = overhead(level, pose.x(), pose.y(), pose.z(), REQUIRED_CLEARANCE);
            if (block == null) {
                continue;
            }
            return String.format(
                    Locale.ROOT,
                    "%s: at frame %d the camera at (%.1f, %.1f, %.1f) has the block at %d %d %d"
                            + " over it or within %.0f blocks of it sideways",
                    stage,
                    frame,
                    pose.x(),
                    pose.y(),
                    pose.z(),
                    block[0],
                    block[1],
                    block[2],
                    REQUIRED_CLEARANCE);
        }
        return null;
    }

    private static int columnTop(final ServerLevel level, final int x, final int z) {
        if (!stageWindow.contains(
                SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
            return level.getMinY();
        }
        if (!level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
            throw new IllegalStateException("The staged terrain is not loaded at " + x + ", " + z);
        }
        return level.getHeight(
                net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z);
    }

    private static int verticalFloor(
            final ServerLevel level,
            final Stage stage,
            final BoundingBox occupied,
            final int groundY) {
        return switch (stage.dimension()) {
            case OVERWORLD -> RecordingFloor.overworld(level.getMinY());
            case NETHER -> RecordingFloor.nether(groundY);
            case END -> RecordingFloor.end(occupied.minY(), level.getMinY());
        };
    }

    /**
     * Clears disposable recording blocks below the vertical floor before the stage's chunks are
     * sent to the client. Vanilla chunk tickets stay X/Z only; this changes the staged chunks
     * rather than unloading sections.
     */
    private static int clearBelow(
            final ServerLevel level, final ChunkRange range, final int keepFromY) {
        final int flags =
                Block.UPDATE_KNOWN_SHAPE
                        | Block.UPDATE_SUPPRESS_DROPS
                        | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
        final BlockState air = Blocks.AIR.defaultBlockState();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int cleared = 0;
        for (int chunkX = range.minX(); chunkX <= range.maxX(); chunkX++) {
            for (int chunkZ = range.minZ(); chunkZ <= range.maxZ(); chunkZ++) {
                final LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                final int baseX = chunk.getPos().getMinBlockX();
                final int baseZ = chunk.getPos().getMinBlockZ();
                final LevelChunkSection[] sections = chunk.getSections();
                for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
                    final int sectionY = level.getMinSectionY() + sectionIndex;
                    final int sectionBase = SectionPos.sectionToBlockCoord(sectionY);
                    if (sectionBase >= keepFromY) {
                        break;
                    }
                    final LevelChunkSection section = sections[sectionIndex];
                    if (section.hasOnlyAir()) {
                        continue;
                    }
                    final int top = Math.min(15, keepFromY - 1 - sectionBase);
                    for (int y = 0; y <= top; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (section.getBlockState(x, y, z).isAir()) {
                                    continue;
                                }
                                level.setBlock(
                                        cursor.set(baseX + x, sectionBase + y, baseZ + z),
                                        air,
                                        flags);
                                cleared++;
                            }
                        }
                    }
                }
            }
        }
        return cleared;
    }

    private static int clearStrayFeatures(
            final ServerLevel level,
            final BoundingBox pieces,
            final int groundY,
            final double halfFov) {
        final ChunkRange range = chunkRange(pieces, STAGE_PADDING);
        final int fromX = SectionPos.sectionToBlockCoord(range.minX());
        final int toX = SectionPos.sectionToBlockCoord(range.maxX() + 1) - 1;
        final int fromZ = SectionPos.sectionToBlockCoord(range.minZ());
        final int toZ = SectionPos.sectionToBlockCoord(range.maxZ() + 1) - 1;
        final int floor = groundY + 1;
        final int ceiling = groundY + 16;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final int flags = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS;
        int removed = 0;
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                for (int y = floor; y <= ceiling; y++) {
                    final BlockState state = level.getBlockState(cursor.set(x, y, z));
                    if (state.isAir() || state.is(Blocks.WATER)) {
                        continue;
                    }
                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), flags);
                    removed++;
                }
            }
        }
        return removed;
    }

    private static boolean clear(final ShowcaseCamera.Orbit orbit, final Solids solids) {
        final CameraPlan.Plan plan = orbit.plan();
        final double length = 2.0D * Math.PI * CameraPlan.REVOLUTIONS * orbit.radius();
        final int samples = Math.max(800, (int) Math.ceil(length / 0.5D));
        for (int i = samples; i >= 0; i--) {
            final ShowcaseCamera.Pose pose =
                    plan.at(i * (double) (CameraPlan.SHOT_FRAMES - 1) / samples);
            if (solids.near(pose.x(), pose.y(), pose.z(), REQUIRED_CLEARANCE)) {
                return false;
            }
            if (overhead(solids.level, pose.x(), pose.y(), pose.z(), REQUIRED_CLEARANCE) != null) {
                return false;
            }
        }
        return true;
    }

    private static final class Solids {
        private static final double SPARSE_CLEARANCE = 2.5D;

        private final ServerLevel level;
        private final int groundTop;
        private final BoundingBox dense;
        private final Map<Long, Long> cells = new HashMap<>();

        Solids(final ServerLevel level, final int groundTop, final BoundingBox dense) {
            this.level = level;
            this.groundTop = groundTop;
            this.dense = dense;
        }

        private long cell(final int cellX, final int cellY, final int cellZ) {
            if (!stageWindow.contains(
                    SectionPos.blockToSectionCoord(cellX * 4),
                    SectionPos.blockToSectionCoord(cellZ * 4))) {
                return 0L;
            }
            final long key = BlockPos.asLong(cellX, cellY, cellZ);
            final Long known = this.cells.get(key);
            if (known != null) {
                return known;
            }
            long mask = 0L;
            final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int i = 0; i < 64; i++) {
                final int y = cellY * 4 + (i >> 4);
                if (y <= this.groundTop || y < this.level.getMinY() || y > this.level.getMaxY()) {
                    continue;
                }
                final BlockState state =
                        this.level.getBlockState(
                                cursor.set(cellX * 4 + (i & 3), y, cellZ * 4 + ((i >> 2) & 3)));
                if (state.isAir() || state.is(Blocks.LIGHT) || state.is(Blocks.STRUCTURE_VOID)) {
                    continue;
                }
                mask |= 1L << i;
            }
            this.cells.put(key, mask);
            return mask;
        }

        boolean near(final double x, final double y, final double z, final double radius) {
            final int fromX = Math.floorDiv((int) Math.floor(x - radius), 4);
            final int toX = Math.floorDiv((int) Math.floor(x + radius), 4);
            final int fromY = Math.floorDiv((int) Math.floor(y - radius), 4);
            final int toY = Math.floorDiv((int) Math.floor(y + radius), 4);
            final int fromZ = Math.floorDiv((int) Math.floor(z - radius), 4);
            final int toZ = Math.floorDiv((int) Math.floor(z + radius), 4);
            final double limit = radius * radius;
            final double sparse = SPARSE_CLEARANCE * SPARSE_CLEARANCE;
            for (int cellX = fromX; cellX <= toX; cellX++) {
                for (int cellY = fromY; cellY <= toY; cellY++) {
                    for (int cellZ = fromZ; cellZ <= toZ; cellZ++) {
                        long mask = this.cell(cellX, cellY, cellZ);
                        while (mask != 0L) {
                            final int i = Long.numberOfTrailingZeros(mask);
                            mask &= mask - 1L;
                            final double bx = cellX * 4 + (i & 3);
                            final double by = cellY * 4 + (i >> 4);
                            final double bz = cellZ * 4 + ((i >> 2) & 3);
                            final double dx = Math.max(0.0D, Math.max(bx - x, x - bx - 1.0D));
                            final double dy = Math.max(0.0D, Math.max(by - y, y - by - 1.0D));
                            final double dz = Math.max(0.0D, Math.max(bz - z, z - bz - 1.0D));
                            final double distance = dx * dx + dy * dy + dz * dz;
                            final boolean inside =
                                    bx >= this.dense.minX()
                                            && bx <= this.dense.maxX() + 1
                                            && by >= this.dense.minY()
                                            && by <= this.dense.maxY() + 1
                                            && bz >= this.dense.minZ()
                                            && bz <= this.dense.maxZ() + 1;
                            if (distance < (inside ? limit : sparse)) {
                                return true;
                            }
                        }
                    }
                }
            }
            return false;
        }
    }

    private static void filmStage(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared) {
        final ShowcaseCamera.Orbit orbit = prepared.orbit();
        context.runOnClient(
                client -> {
                    ClientGameTestRecordingHud.placePerformanceOverlay(
                            PerformanceOverlayPlacement.HIDDEN);
                    StageCaptionPanel.clear();
                    ShowcaseCamera.hold(orbit, 0);
                });
        context.waitForScreen(null);
        context.runOnClient(
                client -> {
                    client.options.renderDistance().set(prepared.cacheRadius());
                    client.options.broadcastOptions();
                });
        server.runOnServer(
                minecraftServer -> {
                    minecraftServer.getPlayerList().setSimulationDistance(SIMULATION_DISTANCE);
                    final ServerPlayer player = player(minecraftServer);
                    player.connection.send(
                            new ClientboundSetChunkCacheCenterPacket(
                                    player.chunkPosition().x(), player.chunkPosition().z()));
                    player.connection.send(
                            new ClientboundSetChunkCacheRadiusPacket(prepared.cacheRadius()));
                });
        context.waitFor(
                client ->
                        client.level != null
                                && client.level.dimension().equals(stage.dimension().level)
                                && client.options.getEffectiveRenderDistance()
                                        == prepared.cacheRadius(),
                LOAD_TIMEOUT_TICKS);
        context.runOnClient(
                client -> {
                    if (client.options.getEffectiveRenderDistance() != prepared.cacheRadius()) {
                        throw new AssertionError(
                                "The final chunk cache radius is not ready: " + stage.id());
                    }
                    StageBiome.set(
                            client.level
                                    .registryAccess()
                                    .lookupOrThrow(Registries.BIOME)
                                    .getOrThrow(stage.biome()));
                    client.options.renderDistance().set(prepared.renderDistance());
                    if (client.options.getEffectiveRenderDistance() < prepared.renderDistance()) {
                        throw new AssertionError(
                                "The orbit render distance is capped: " + stage.id());
                    }
                });
        waitForBoundedLoading(context, server, stage, prepared);
        server.runOnServer(
                minecraftServer -> {
                    trackingWindow =
                            new StageTrackingView(stageWindow, List.copyOf(chunks(stageWindow)));
                    final ServerPlayer player = player(minecraftServer);
                    ((IStageChunkTracking) (Object) player.level().getChunkSource().chunkMap)
                            .dimensionstructurevariants$updateTracking(player);
                });
        waitForRegionLoaded(context, stage, prepared);
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " cache ready at "
                        + prepared.cacheRadius()
                        + ", effective render "
                        + prepared.renderDistance()
                        + ", bounded lease sources "
                        + prepared.forced().size());

        BitSet baseline = settle(context, stage, prepared);
        context.runOnClient(client -> assertRenderRadius(client, stage, prepared));
        double framesPerSecond = 0.0D;
        for (int pass = 1; pass <= MAX_REHEARSALS; pass++) {
            final long beganFrames = context.computeOnClient(client -> ShowcaseCamera.frames());
            final long began = System.nanoTime();
            for (int frame = 0; frame < CameraPlan.SHOT_FRAMES; frame++) {
                final int shown = frame;
                context.runOnClient(
                        client -> {
                            assertRenderRadius(client, stage, prepared);
                            ShowcaseCamera.hold(orbit, shown);
                        });
                context.waitTick();
            }
            final double seconds = (System.nanoTime() - began) / 1.0E9D;
            final long rendered =
                    context.computeOnClient(client -> ShowcaseCamera.frames()) - beganFrames;
            framesPerSecond = rendered / seconds;
            context.runOnClient(client -> ShowcaseCamera.hold(orbit, 0));
            waitForRegionLoaded(context, stage, prepared);
            final BitSet after = settle(context, stage, prepared);
            if (pass == MAX_REHEARSALS && !after.equals(baseline)) {
                throw new AssertionError(
                        "The stage still builds new sections after rehearsals: " + stage.id());
            }
            final boolean converged = after.equals(baseline);
            System.out.println(
                    "[DSV] "
                            + stage.id()
                            + " rehearsal "
                            + pass
                            + ": "
                            + after.cardinality()
                            + " sections built, "
                            + (converged ? "nothing new" : "more than before")
                            + String.format(
                                    Locale.ROOT, ", %.1f frames a second", framesPerSecond));
            baseline = after;
            if (converged) {
                break;
            }
        }
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " films on the frame counter: frame n of the shot is the camera at n / "
                        + CameraPlan.FRAMES_PER_SECOND
                        + " s of the plan, whatever the client's speed (it presented "
                        + String.format(Locale.ROOT, "%.1f", framesPerSecond)
                        + " frames a second)");
        if (baseline.isEmpty()) {
            throw new AssertionError("Expected sections to be built for " + stage.id());
        }

        if (stage.hasGround()) {
            final String hole = context.computeOnClient(client -> missingGround(client, prepared));
            if (hole != null) {
                PROBLEMS.add("No ground under " + stage.id() + " on the client at " + hole);
            }
        }
        final String[] items =
                server.computeOnServer(
                        minecraftServer -> {
                            final ServerLevel level =
                                    minecraftServer.getLevel(stage.dimension().level);
                            AABB area = stageArea(level, prepared);
                            if (stage.hasGround()) {
                                area = area.setMinY(prepared.groundY());
                            }
                            final List<ItemEntity> drops =
                                    level.getEntitiesOfClass(
                                            ItemEntity.class,
                                            stageArea(level, prepared),
                                            item -> MOB_DROPS.contains(item.getUUID()));
                            final Map<String, Integer> removed = new TreeMap<>();
                            for (ItemEntity drop : drops) {
                                removed.merge(
                                        BuiltInRegistries.ITEM
                                                .getKey(drop.getItem().getItem())
                                                .toString(),
                                        drop.getItem().getCount(),
                                        Integer::sum);
                                drop.discard();
                            }
                            final List<ItemEntity> all =
                                    level.getEntitiesOfClass(ItemEntity.class, area);
                            final List<ItemEntity> loose =
                                    all.stream().filter(item -> item.getOwner() == null).toList();
                            final String thrown = (all.size() - loose.size()) + " thrown by mobs";
                            return new String[] {
                                loose.isEmpty()
                                        ? null
                                        : loose.size()
                                                + " items, e.g. "
                                                + loose.getFirst().getItem()
                                                + " at "
                                                + loose.getFirst().blockPosition(),
                                thrown,
                                drops.size() + " dropped by dying mobs removed " + removed
                            };
                        });
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " items before the shot: "
                        + items[2]
                        + ", then "
                        + (items[0] == null ? "none loose" : items[0])
                        + ", "
                        + items[1]);
        if (items[0] != null) {
            PROBLEMS.add("Loose items at " + stage.id() + " before its shot: " + items[0]);
        }
        final String before =
                server.computeOnServer(
                        minecraftServer ->
                                mobs(minecraftServer.getLevel(stage.dimension().level), prepared));

        final List<String> sharing =
                server.computeOnServer(minecraftServer -> sharingBiomes(minecraftServer, stage));
        printCaptureDrops(context, stage.id(), "start", false);
        server.runOnServer(
                minecraftServer -> {
                    setDayTime(minecraftServer, NOON);
                    minecraftServer.tickRateManager().setTickRate(ShowcaseCamera.SHOT_TICK_RATE);
                    minecraftServer.tickRateManager().setFrozen(false);
                });
        context.runOnClient(client -> ClientGameTestStages.markStage(stage.id()));
        ClientGameTestRecorder.showStep(
                context,
                "dimensionstructurevariants." + stage.id(),
                stage.title(),
                stage.subtitle());
        context.runOnClient(
                client -> {
                    StageCaptionPanel.show(
                            switch (sharing.size()) {
                                case 1 -> null;
                                case 2 -> "Both biomes with these blocks:";
                                default -> "All " + sharing.size() + " biomes with these blocks:";
                            },
                            sharing,
                            PALETTE_OFF);
                    DimensionStructureVariants.LOGGER.info(
                            "[DSV] caption panel left edge {} px", StageCaptionPanel.screenLeft());
                    ShowcaseCamera.setFrameHook(
                            frame -> {
                                if (frame == CameraPlan.STATE_END_MARKER_FRAME) {
                                    ClientGameTestStages.endStage(stage.id());
                                } else if (frame
                                        == CameraPlan.PALETTE_FRAME
                                                + CameraPlan.STATE_END_MARKER_FRAME) {
                                    ClientGameTestStages.endStage(stage.id() + PALETTE_HALF);
                                }
                            });
                    ShowcaseCamera.run(orbit);
                    ShowcaseCamera.takeLongestFrameGap();
                });
        final long startMs = System.currentTimeMillis();
        final ShotTiming timing =
                new ShotTiming(
                        stage.id(),
                        context.computeOnClient(client -> client.options.framerateLimit().get()));
        int busyTicks = 0;
        int poppedTicks = 0;
        final StringBuilder problems = new StringBuilder();
        boolean switched = false;
        boolean finished = false;
        for (int tick = 1; tick <= MAX_SHOT_TICKS; tick++) {
            timing.beforeWait();
            context.waitTick();
            final ShotTiming.Shown shown = timing.afterWait(context, server, tick);
            if (!switched && shown.holding()) {
                switched = true;
                baseline = switchPalette(context, server, stage, prepared, timing);
                continue;
            }
            if (switched && shown.holding() && shown.frame() >= CameraPlan.SHOT_FRAMES - 1) {
                finished = true;
                break;
            }
            if (tick % CHECK_INTERVAL != 0) {
                continue;
            }
            final ShowcaseCamera.Pose pose = orbit.atFrame(Math.max(0, shown.frame()));
            final Snapshot now =
                    context.computeOnClient(
                            client -> snapshot(client, prepared.region(), pose, Double.MAX_VALUE));
            if (now == null) {
                throw new AssertionError(
                        "A chunk of " + stage.id() + " left the client during the shot");
            }
            final BitSet built = (BitSet) now.compiled().clone();
            built.andNot(baseline);
            built.and(now.visible());
            final BitSet lost = (BitSet) baseline.clone();
            lost.andNot(now.compiled());
            lost.and(now.visible());
            if (!built.isEmpty() || !lost.isEmpty()) {
                poppedTicks++;
                if (problems.length() < 1500) {
                    problems.append("\n  tick ")
                            .append(tick)
                            .append(": ")
                            .append(built.cardinality())
                            .append(" built, ")
                            .append(lost.cardinality())
                            .append(" lost, e.g. ")
                            .append(
                                    describe(
                                            prepared.region(),
                                            built.isEmpty()
                                                    ? lost.nextSetBit(0)
                                                    : built.nextSetBit(0)));
                }
            }
            if (!context.computeOnClient(client -> client.levelRenderer.hasRenderedAllSections())) {
                busyTicks++;
            }
        }
        if (!finished) {
            throw new AssertionError(
                    stage.id()
                            + ": the camera did not draw the shot's last frame in "
                            + MAX_SHOT_TICKS
                            + " ticks");
        }
        final long endMs = System.currentTimeMillis();
        context.runOnClient(client -> ShowcaseCamera.pause());
        printCaptureDrops(context, stage.id() + PALETTE_HALF, "end", true);
        checkPath(context, stage, orbit.plan());
        final ShowcaseCamera.Still still =
                context.computeOnClient(client -> ShowcaseCamera.takeStill());
        final String after =
                server.computeOnServer(
                        minecraftServer -> {
                            final Holder<WorldClock> clock = overworldClock(minecraftServer);
                            minecraftServer.tickRateManager().setFrozen(true);
                            final long total =
                                    minecraftServer.clockManager().getInstance(clock).totalTicks();
                            return mobs(minecraftServer.getLevel(stage.dimension().level), prepared)
                                    + " at day time "
                                    + Math.floorMod(total, DAY);
                        });
        context.waitTicks(6);
        if (System.getenv("DSV_GALLERY") != null) {
            context.runOnClient(
                    client -> {
                        ClientGameTestRecordingHud.clear();
                        StageCaptionPanel.clear();
                    });
            context.runOnClient(client -> ShowcaseCamera.hold(orbit, CameraPlan.PALETTE_FRAME));
            settle(context, stage, prepared);
            context.takeScreenshot(
                    TestScreenshotOptions.of(structureOf(stage))
                            .disableCounterPrefix()
                            .withDestinationDir(Path.of("build", "dsv-gallery", stage.group())));
            captureDetails(context, server, stage, prepared);
        }
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + " shot finished: sections="
                        + baseline.cardinality()
                        + " ticksWithMeshWork="
                        + busyTicks
                        + " ticksWithPopIn="
                        + poppedTicks
                        + problems);
        timing.report(still);
        System.out.println(
                "[DSV] SUMMARY "
                        + String.format(
                                Locale.ROOT,
                                "%s | %s | %s | start %d end %d | radius %.1f | height %.1f"
                                        + " -> %.1f | final up angle %.1f | final pitch %.1f |"
                                        + " mobs at start %s | mobs at end %s",
                                stage.id(),
                                stage.title(),
                                stage.subtitle(),
                                startMs,
                                endMs,
                                orbit.radius(),
                                orbit.startY(),
                                orbit.endY(),
                                orbit.finalUpAngle(),
                                orbit.finalPitch(),
                                before,
                                after));
        if (poppedTicks > 0) {
            PROBLEMS.add(
                    "Sections of "
                            + stage.id()
                            + " popped in or out on camera during "
                            + poppedTicks
                            + " ticks:"
                            + problems);
        }
    }

    private static void captureDetails(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared) {
        final Path output = Path.of("build", "dsv-gallery");
        final Swap swap = prepared.swap();
        if (!swap.windows().isEmpty() && structureOf(stage).equals("fortress")) {
            final ShowcaseCamera.Pose pose = detailPose(server, stage, swap.windows());
            WindowOptionsGallery.capture(
                    context,
                    server,
                    stage.dimension().level,
                    stage.group(),
                    swap.windows(),
                    pose,
                    output.resolve("window-options"));
        }
        if (!swap.endRods().isEmpty()) {
            captureDetail(context, server, stage, prepared, Blocks.END_ROD, "end-rods", output);
        }
        if (stage.dimension() == EnumDimension.OVERWORLD && !swap.ladders().isEmpty()) {
            captureDetail(context, server, stage, prepared, Blocks.LADDER, "ocean-ladders", output);
        }
        if (stage.variant().equals("end_city_overworld")) {
            captureRejectedShallows(context, server, stage, prepared, output);
        }
    }

    private static ShowcaseCamera.Pose detailPose(
            final TestDedicatedServerContext server,
            final Stage stage,
            final List<BlockPos> positions) {
        final ShowcaseCamera.Pose[] result = new ShowcaseCamera.Pose[1];
        server.runOnServer(
                minecraftServer ->
                        result[0] =
                                findDetailPose(
                                        minecraftServer.getLevel(stage.dimension().level),
                                        stage.id(),
                                        positions));
        return result[0];
    }

    private static ShowcaseCamera.Pose findDetailPose(
            final ServerLevel level, final String stage, final List<BlockPos> positions) {
        for (double distance = DETAIL_DISTANCE_BLOCKS;
                distance >= DETAIL_MIN_DISTANCE_BLOCKS;
                distance -= DETAIL_DISTANCE_STEP_BLOCKS) {
            for (BlockPos target : positions) {
                final Vec3 aim =
                        level.getBlockState(target)
                                .getShape(level, target)
                                .bounds()
                                .getCenter()
                                .add(target.getX(), target.getY(), target.getZ());
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    final Vec3 eye =
                            new Vec3(
                                    aim.x + side.getStepX() * distance,
                                    target.getY() + DETAIL_EYE_HEIGHT,
                                    aim.z + side.getStepZ() * distance);
                    final BlockPos eyeBlock = BlockPos.containing(eye);
                    if (!stageWindow.contains(
                            SectionPos.blockToSectionCoord(eyeBlock.getX()),
                            SectionPos.blockToSectionCoord(eyeBlock.getZ()))) {
                        continue;
                    }
                    if (!level.getBlockState(eyeBlock)
                            .getCollisionShape(level, eyeBlock)
                            .isEmpty()) {
                        continue;
                    }
                    final BlockHitResult hit =
                            level.clip(
                                    new ClipContext(
                                            eye,
                                            aim,
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            CollisionContext.empty()));
                    if (hit.getType() != HitResult.Type.MISS && !hit.getBlockPos().equals(target)) {
                        continue;
                    }
                    final double dx = aim.x - eye.x;
                    final double dz = aim.z - eye.z;
                    DimensionStructureVariants.LOGGER.info(
                            "[DSV] detail-view {} target={} distance={} eye={}",
                            stage,
                            target,
                            distance,
                            eye);
                    return new ShowcaseCamera.Pose(
                            eye.x,
                            eye.y,
                            eye.z,
                            (float) Math.toDegrees(Math.atan2(-dx, dz)),
                            (float) Math.toDegrees(Math.atan2(eye.y - aim.y, Math.hypot(dx, dz))));
                }
            }
        }
        throw new IllegalStateException(
                "No unobstructed detail view for "
                        + stage
                        + " among "
                        + positions.size()
                        + " fixtures");
    }

    private static List<BlockPos> positionsOf(
            final ServerLevel level, final BoundingBox box, final Block block) {
        final List<BlockPos> positions = new ArrayList<>();
        for (BlockPos pos :
                BlockPos.betweenClosed(
                        box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockState(pos).is(block)) {
                positions.add(pos.immutable());
            }
        }
        return positions;
    }

    private static void captureDetail(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared,
            final Block fixture,
            final String name,
            final Path output) {
        final List<BlockPos> positions =
                server.computeOnServer(
                        minecraftServer ->
                                positionsOf(
                                        minecraftServer.getLevel(stage.dimension().level),
                                        prepared.swap().box(),
                                        fixture));
        final ShowcaseCamera.Pose pose = detailPose(server, stage, positions);
        context.runOnClient(client -> ShowcaseCamera.hold(pose));
        settle(context, stage, prepared);
        context.takeScreenshot(
                TestScreenshotOptions.of(name)
                        .disableCounterPrefix()
                        .withDestinationDir(output.resolve("details").resolve(stage.group())));
    }

    private static void captureRejectedShallows(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared,
            final Path output) {
        for (int depth : new int[] {DEEP_PREVIEW_DEPTH, SHALLOW_PREVIEW_DEPTH}) {
            final int seabed = prepared.groundY() + SEA_DEPTH - depth;
            final List<ChunkPos> positions = chunks(prepared.padded());
            for (int from = 0; from < positions.size(); from += CHUNK_BATCH) {
                final List<ChunkPos> batch =
                        positions.subList(from, Math.min(positions.size(), from + CHUNK_BATCH));
                server.runOnServer(
                        minecraftServer -> {
                            final ServerLevel level =
                                    minecraftServer.getLevel(stage.dimension().level);
                            final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
                            for (ChunkPos chunk : batch) {
                                for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
                                    for (int z = chunk.getMinBlockZ();
                                            z <= chunk.getMaxBlockZ();
                                            z++) {
                                        for (int y = prepared.groundY() + 1; y <= seabed; y++) {
                                            level.setBlock(
                                                    cursor.set(x, y, z),
                                                    Blocks.GRAVEL.defaultBlockState(),
                                                    SWITCH_FLAGS);
                                        }
                                    }
                                }
                            }
                        });
            }
            context.runOnClient(
                    client -> ShowcaseCamera.hold(prepared.orbit(), CameraPlan.PALETTE_FRAME));
            waitForServerLight(context, server, stage);
            settle(context, stage, prepared);
            context.takeScreenshot(
                    TestScreenshotOptions.of("rejected-depth-" + depth + "-buried-city")
                            .disableCounterPrefix()
                            .withDestinationDir(
                                    output.resolve("alignment-edge-cases").resolve(stage.group())));
            DimensionStructureVariants.LOGGER.info(
                    "[DSV] rejected alignment preview {} depth={} seabed={} city-bottom={}",
                    stage.id(),
                    depth,
                    seabed,
                    prepared.occupied().minY());
        }
    }

    private static void checkPath(
            final ClientGameTestContext context, final Stage stage, final CameraPlan.Plan plan) {
        final List<PathCheck.Frame> frames =
                context.computeOnClient(client -> ShowcaseCamera.appliedFrames());
        final long[] millis = context.computeOnClient(client -> ShowcaseCamera.loggedMillis());
        for (int n = 0; n < frames.size(); n++) {
            final PathCheck.Frame frame = frames.get(n);
            System.out.println(
                    String.format(
                            Locale.ROOT,
                            "[DSV] FRAME %s %d %d %.6f %.6f %.6f %.4f %.4f %s",
                            stage.id(),
                            n,
                            millis[n],
                            frame.x(),
                            frame.y(),
                            frame.z(),
                            frame.yaw(),
                            frame.pitch(),
                            frame.paletteOn() ? "on" : "off"));
        }
        final PathCheck.Report report = PathCheck.verify(plan, frames);
        System.out.println("[DSV] " + stage.id() + " path: " + report.summary());
        for (String problem : report.problems()) {
            PROBLEMS.add(stage.id() + ": " + problem);
        }
    }

    private static BitSet switchPalette(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared,
            final ShotTiming timing) {
        final int[] held = new int[1];
        server.runOnServer(minecraftServer -> minecraftServer.tickRateManager().setFrozen(true));
        context.runOnClient(
                client -> {
                    held[0] = ShowcaseCamera.lastFrame();
                    timing.half(ShowcaseCamera.takeStill());
                    client.level.tickRateManager().setFrozen(true);
                });
        final long began = System.nanoTime();
        final int changed =
                server.computeOnServer(
                        minecraftServer -> {
                            final ServerLevel level =
                                    minecraftServer.getLevel(stage.dimension().level);
                            final int count = showPalette(level, prepared.swap());
                            if (stage.variant().equals("end_city_overworld")) {
                                assertSettledSea(
                                        level,
                                        prepared.padded(),
                                        prepared.groundY(),
                                        prepared.groundY() + SEA_DEPTH,
                                        stage.id() + " palette");
                            }
                            return count;
                        });
        final long swapMs = (System.nanoTime() - began) / 1_000_000L;
        context.waitTicks(SWITCH_ARRIVAL_TICKS);
        waitForServerLight(context, server, stage);
        final BitSet built = settle(context, stage, prepared);
        context.runOnClient(client -> StageCaptionPanel.switchOn(PALETTE_ON));
        System.out.println(
                "[DSV] caption panel left edge "
                        + context.computeOnClient(client -> StageCaptionPanel.screenLeft())
                        + " px");
        context.waitTicks(6);
        printCaptureDrops(context, stage.id() + PALETTE_HALF, "start", false);
        System.out.println(
                "[DSV] "
                        + stage.id()
                        + String.format(
                                Locale.ROOT,
                                " switched to the palette off camera after frame %d: %d"
                                        + " blocks in %d ms on the server, then %d sections built",
                                held[0],
                                changed,
                                swapMs,
                                built.cardinality()));
        context.runOnClient(
                client -> {
                    ClientGameTestStages.markStage(stage.id() + PALETTE_HALF);
                    client.level.tickRateManager().setFrozen(false);
                    ShowcaseCamera.resume();
                    ShowcaseCamera.takeLongestFrameGap();
                });
        server.runOnServer(minecraftServer -> minecraftServer.tickRateManager().setFrozen(false));
        timing.resume();
        return built;
    }

    private static final class ShotTiming {
        private static final int DEFAULT_FRAME_RATE = 30;

        private static final double STILL_FRAMES = 2.5D;

        private static final double PICTURE_SHARE = 0.8D;

        private static final int MAX_LINES = 20;

        private final String id;
        private final double slotMs;
        private final int frameCap;
        private final List<String> slow = new ArrayList<>();
        private ShowcaseCamera.Still firstHalf = new ShowcaseCamera.Still(0L, 0L, 0L, 0L);
        private long returned;
        private long waitCalled;
        private long frames = -1L;
        private int ticks;
        private int overSlot;
        private double shotSeconds;
        private long drawnTotal;
        private double longestWall;
        private double longestGap;
        private double longestServer;
        private double longestWork;
        private int longestGapTick;
        private long gcMillis = gcMillis();

        ShotTiming(final String id, final int frameCap) {
            this.id = id;
            this.slotMs = 1000.0D / ShowcaseCamera.SHOT_TICK_RATE;
            this.frameCap =
                    frameCap > 0 && frameCap < Options.UNLIMITED_FRAMERATE_CUTOFF
                            ? frameCap
                            : DEFAULT_FRAME_RATE;
        }

        void beforeWait() {
            this.waitCalled = System.nanoTime();
            if (this.returned == 0L) {
                this.returned = this.waitCalled;
            }
        }

        Shown afterWait(
                final ClientGameTestContext context,
                final TestDedicatedServerContext server,
                final int tick) {
            final long now = System.nanoTime();
            final double wall = (now - this.returned) / 1.0E6D;
            final double work = (this.waitCalled - this.returned) / 1.0E6D;
            this.returned = now;
            final long gcNow = gcMillis();
            final long gc = gcNow - this.gcMillis;
            this.gcMillis = gcNow;
            final double serverMs =
                    server.computeOnServer(
                            minecraftServer ->
                                    minecraftServer
                                                    .getTickTimesNanos()[
                                                    minecraftServer.getTickCount() % 100]
                                            / 1.0E6D);
            final double[] client =
                    context.computeOnClient(
                            c ->
                                    new double[] {
                                        ShowcaseCamera.frames(),
                                        ShowcaseCamera.takeLongestFrameGap(),
                                        ShowcaseCamera.lastFrame(),
                                        ShowcaseCamera.holding() ? 1.0D : 0.0D
                                    });
            final long drawn = this.frames < 0L ? -1L : (long) client[0] - this.frames;
            if (drawn > 0L) {
                this.drawnTotal += drawn;
            }
            this.frames = (long) client[0];
            final double gap = client[1] / 1.0E6D;
            this.ticks++;
            this.shotSeconds += wall / 1000.0D;
            if (wall > this.slotMs * 1.5D) {
                this.overSlot++;
            }
            this.longestWall = Math.max(this.longestWall, wall);
            this.longestServer = Math.max(this.longestServer, serverMs);
            this.longestWork = Math.max(this.longestWork, work);
            if (gap > this.longestGap) {
                this.longestGap = gap;
                this.longestGapTick = tick;
            }
            if ((wall > this.slotMs * 1.5D || gap > this.slotMs * 1.5D)
                    && this.slow.size() < MAX_LINES) {
                this.slow.add(
                        String.format(
                                Locale.ROOT,
                                "tick %d: %.0f ms (server %.0f, test %.0f, gc %d), %d frames,"
                                        + " longest gap %.0f ms",
                                tick,
                                wall,
                                serverMs,
                                work,
                                gc,
                                drawn,
                                gap));
            }
            return new Shown((int) client[2], client[3] != 0.0D);
        }

        private static long gcMillis() {
            long total = 0L;
            for (GarbageCollectorMXBean collector :
                    ManagementFactory.getGarbageCollectorMXBeans()) {
                if (collector.getName().contains("Concurrent")) {
                    continue;
                }
                total += Math.max(0L, collector.getCollectionTime());
            }
            return total;
        }

        void half(final ShowcaseCamera.Still still) {
            this.firstHalf = plus(this.firstHalf, still);
        }

        private static ShowcaseCamera.Still plus(
                final ShowcaseCamera.Still a, final ShowcaseCamera.Still b) {
            return new ShowcaseCamera.Still(
                    Math.max(a.nanos(), b.nanos()),
                    Math.max(a.longestRepeats(), b.longestRepeats()),
                    a.repeats() + b.repeats(),
                    a.pictures() + b.pictures());
        }

        void resume() {
            this.returned = 0L;
            this.frames = -1L;
            this.gcMillis = gcMillis();
        }

        void report(final ShowcaseCamera.Still secondHalf) {
            final ShowcaseCamera.Still still = plus(this.firstHalf, secondHalf);
            final double stillMs = still.nanos() / 1.0E6D;
            final double framesPerSecond =
                    this.shotSeconds > 0.0D ? this.drawnTotal / this.shotSeconds : 0.0D;
            final double stillLimitMs = STILL_FRAMES * 1000.0D / framesPerSecond;
            final double pictureShare =
                    this.drawnTotal > 0L ? still.pictures() / (double) this.drawnTotal : 1.0D;
            System.out.println(
                    "[DSV] "
                            + this.id
                            + String.format(
                                    Locale.ROOT,
                                    " timing: %d ticks of %.0f ms over %.2f s, %d over 1.5 slots;"
                                            + " longest tick %.0f ms, server tick %.0f ms, test"
                                            + " work %.0f ms; %d frames drawn (%.1f a second of the"
                                            + " %d the client's cap allows) and %d pictures (%.1f a"
                                            + " second, %.2f of the frames), %d repeats, longest"
                                            + " still %.0f ms, longest frame gap %.0f ms at tick %d;"
                                            + " host load %.1f on %d CPUs",
                                    this.ticks,
                                    this.slotMs,
                                    this.shotSeconds,
                                    this.overSlot,
                                    this.longestWall,
                                    this.longestServer,
                                    this.longestWork,
                                    this.drawnTotal,
                                    framesPerSecond,
                                    this.frameCap,
                                    still.pictures(),
                                    this.shotSeconds > 0.0D
                                            ? still.pictures() / this.shotSeconds
                                            : 0.0D,
                                    pictureShare,
                                    still.repeats(),
                                    stillMs,
                                    this.longestGap,
                                    this.longestGapTick,
                                    ManagementFactory.getOperatingSystemMXBean()
                                            .getSystemLoadAverage(),
                                    Runtime.getRuntime().availableProcessors()));
            for (String line : this.slow) {
                System.out.println("[DSV] " + this.id + " slow " + line);
            }
            if (this.drawnTotal > 2L && stillMs > stillLimitMs) {
                System.out.println(
                        String.format(
                                Locale.ROOT,
                                "[DSV] %s: one picture stood still for %.0f ms with %d frames"
                                        + " repeating it, over the %.0f ms of two and a half of the"
                                        + " frames the client drew (%.1f a second)",
                                this.id,
                                stillMs,
                                still.longestRepeats(),
                                stillLimitMs,
                                framesPerSecond));
            }
            if (pictureShare < PICTURE_SHARE) {
                PROBLEMS.add(
                        String.format(
                                Locale.ROOT,
                                "%s: only %.2f of the %d frames the client drew showed a new"
                                        + " picture, under the %.2f the film needs",
                                this.id,
                                pictureShare,
                                this.drawnTotal,
                                PICTURE_SHARE));
            }
        }

        record Shown(int frame, boolean holding) {}
    }

    private static AABB stageArea(final ServerLevel level, final Prepared prepared) {
        final ChunkRange padded = prepared.padded();
        return new AABB(
                SectionPos.sectionToBlockCoord(padded.minX()),
                level.getMinY(),
                SectionPos.sectionToBlockCoord(padded.minZ()),
                SectionPos.sectionToBlockCoord(padded.maxX() + 1),
                level.getMaxY() + 1,
                SectionPos.sectionToBlockCoord(padded.maxZ() + 1));
    }

    private static String mobs(final ServerLevel level, final Prepared prepared) {
        final Map<String, Integer> counts = new TreeMap<>();
        int converting = 0;
        int sleeping = 0;
        int villagers = 0;
        for (LivingEntity entity :
                level.getEntitiesOfClass(
                        LivingEntity.class,
                        stageArea(level, prepared),
                        entity -> !(entity instanceof Player) && entity.isAlive())) {
            counts.merge(
                    BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath(),
                    1,
                    Integer::sum);
            if ((entity instanceof AbstractPiglin piglin && piglin.isConverting())
                    || (entity instanceof Hoglin hoglin && hoglin.isConverting())) {
                converting++;
            }
            if (entity instanceof Villager villager) {
                villagers++;
                if (villager.isSleeping()) {
                    sleeping++;
                }
            }
        }
        final StringBuilder text = new StringBuilder(counts.toString());
        if (converting > 0) {
            text.append(" converting=").append(converting);
        }
        if (villagers > 0) {
            text.append(" villagersAsleep=").append(sleeping);
        }
        return text.toString();
    }

    private static void fillBiome(
            final ServerLevel level,
            final ChunkRange range,
            final ResourceKey<Biome> biome,
            final String stage) {
        final Holder<Biome> holder =
                level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        final var result =
                FillBiomeCommand.fill(
                        level,
                        new BlockPos(
                                SectionPos.sectionToBlockCoord(range.minX()),
                                level.getMinY(),
                                SectionPos.sectionToBlockCoord(range.minZ())),
                        new BlockPos(
                                SectionPos.sectionToBlockCoord(range.maxX() + 1) - 1,
                                level.getMaxY(),
                                SectionPos.sectionToBlockCoord(range.maxZ() + 1) - 1),
                        holder);
        result.ifRight(
                error -> {
                    if (error.getType() == FillBiomeCommand.ERROR_NO_BIOMES_SET) {
                        return;
                    }
                    throw new AssertionError("Could not fill the biome of " + stage, error);
                });
    }

    private static String describe(final Region region, final int index) {
        final int sections = region.highestSection() - region.lowestSection() + 1;
        final int depth = region.chunks().depth();
        final int chunkX = region.chunks().minX() + index / (sections * depth);
        final int chunkZ = region.chunks().minZ() + (index / sections) % depth;
        final int section = region.lowestSection() + index % sections;
        return "section " + chunkX + ", " + section + ", " + chunkZ;
    }

    private static void waitForRegionLoaded(
            final ClientGameTestContext context, final Stage stage, final Prepared prepared) {
        context.waitFor(
                client ->
                        client.level != null
                                && client.level.dimension().equals(stage.dimension().level)
                                && chunksLoaded(client, prepared.region()),
                LOAD_TIMEOUT_TICKS);
    }

    private static void assertPopulationWindow(
            final ChunkRange range, final BlockPos position, final String stage) {
        final int x = SectionPos.blockToSectionCoord(position.getX());
        final int z = SectionPos.blockToSectionCoord(position.getZ());
        if (!range.contains(x - START_DISTANCE, z - START_DISTANCE)
                || !range.contains(x + START_DISTANCE, z + START_DISTANCE)) {
            throw new AssertionError(
                    "Population's player-loading window leaves the stage at "
                            + position
                            + ": "
                            + stage);
        }
    }

    private static void assertRenderRadius(
            final Minecraft client, final Stage stage, final Prepared prepared) {
        if (client.options.getEffectiveRenderDistance() < prepared.renderDistance()
                || client.levelRenderer.viewArea() == null
                || client.levelRenderer.viewArea().getViewDistance() < prepared.renderDistance()) {
            throw new AssertionError(
                    "The effective renderer cannot cover the orbit: " + stage.id());
        }
        final int radius = client.levelRenderer.viewArea().getViewDistance();
        final int centreX = client.levelRenderer.viewArea().getCameraSectionPos().x();
        final int centreZ = client.levelRenderer.viewArea().getCameraSectionPos().z();
        final ChunkRange range = prepared.padded();
        if (range.minX() < centreX - radius
                || range.maxX() > centreX + radius
                || range.minZ() < centreZ - radius
                || range.maxZ() > centreZ + radius) {
            throw new AssertionError("The actual renderer grid clips the stage: " + stage.id());
        }
    }

    private static void waitForBoundedLoading(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared) {
        String failure = null;
        for (int tick = 0; tick < LOAD_TIMEOUT_TICKS; tick++) {
            failure =
                    server.computeOnServer(
                            minecraftServer -> {
                                expireTimedTickets(minecraftServer);
                                return loadingPolicyFailure(minecraftServer, stage, prepared);
                            });
            if (failure == null) {
                return;
            }
            context.waitTick();
        }
        throw new AssertionError("Unbounded stage loading at " + stage.id() + ": " + failure);
    }

    // Frozen servers skip ticket expiry (ServerChunkCache.java:317-319), so purge timed-out tickets
    // explicitly.
    private static void expireTimedTickets(final MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            level.getDataStorage()
                    .computeIfAbsent(TicketStorage.TYPE)
                    .purgeStaleTickets(level.getChunkSource().chunkMap);
        }
    }

    private static String loadingPolicyFailure(
            final MinecraftServer server, final Stage stage, final Prepared prepared) {
        if (!player(server).isSpectator()) {
            return "the observer is not a spectator";
        }
        if (server.getPlayerList().getViewDistance() != START_DISTANCE) {
            return "the server loading distance is not " + START_DISTANCE;
        }
        final ChunkRange range = prepared.padded();
        final ChunkRange loaded =
                chunkRange(prepared.occupied(), stagePadding(stage) + PADDING_TICKET_RADIUS);
        final ChunkRange occupied = chunkRange(prepared.occupied(), 0);
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getGameRules().get(GameRules.SPECTATORS_GENERATE_CHUNKS)) {
                return "spectators generate chunks in " + level.dimension().identifier();
            }
            final boolean current = level.dimension().equals(stage.dimension().level);
            final int expected = current ? range.width() * range.depth() : 0;
            if (level.getChunkSource().getForceLoadedChunks().size() != expected) {
                return "unexpected lease count in " + level.dimension().identifier();
            }
            final String[] violation = new String[1];
            final TicketStorage tickets =
                    level.getDataStorage().computeIfAbsent(TicketStorage.TYPE);
            ((IStageTickets) (Object) tickets)
                    .dimensionstructurevariants$forEachTicket(
                            (position, ticket) -> {
                                if (violation[0] != null) {
                                    return;
                                }
                                final TicketType type = ticket.getType();
                                if (type == TicketType.PLAYER_LOADING
                                        || type == TicketType.PLAYER_SIMULATION) {
                                    violation[0] =
                                            "observer ticket "
                                                    + ticket
                                                    + " at "
                                                    + position
                                                    + " in "
                                                    + level.dimension().identifier();
                                } else if (type == TicketType.FORCED
                                        && (!current
                                                || !range.contains(position.x(), position.z()))) {
                                    violation[0] =
                                            "lease outside the stage at "
                                                    + position
                                                    + " in "
                                                    + level.dimension().identifier();
                                } else if (type == TicketType.FORCED) {
                                    final int expectedLevel =
                                            occupied.contains(position.x(), position.z())
                                                    ? ChunkMap.FORCED_TICKET_LEVEL
                                                    : ChunkLevel.byStatus(ChunkStatus.FULL)
                                                            - PADDING_TICKET_RADIUS;
                                    if (ticket.getTicketLevel() != expectedLevel) {
                                        violation[0] =
                                                "incorrect lease level "
                                                        + ticket
                                                        + " at "
                                                        + position;
                                    }
                                }
                            });
            if (violation[0] != null) {
                return violation[0];
            }
            if (current) {
                for (ChunkPos position : prepared.forced()) {
                    if (!range.contains(position.x(), position.z())
                            || !level.getChunkSource()
                                    .getForceLoadedChunks()
                                    .contains(position.pack())) {
                        return "missing stage lease at " + position;
                    }
                }
            }
            try (Stream<ChunkHolder> full =
                    ((IStageChunkTracking) (Object) level.getChunkSource().chunkMap)
                            .dimensionstructurevariants$fullChunks(ChunkStatus.FULL)) {
                final ChunkHolder outside =
                        full.filter(
                                        holder ->
                                                !current
                                                        || !loaded.contains(
                                                                holder.getPos().x(),
                                                                holder.getPos().z()))
                                .findFirst()
                                .orElse(null);
                if (outside != null) {
                    return "FULL loading outside the stage at "
                            + outside.getPos()
                            + " in "
                            + level.dimension().identifier()
                            + " (ticket level "
                            + outside.getTicketLevel()
                            + ", tickets reaching it: "
                            + ticketsReaching(tickets, outside.getPos())
                            + ")";
                }
            }
        }
        return null;
    }

    private static String ticketsReaching(final TicketStorage tickets, final ChunkPos chunk) {
        final List<String> reaching = new ArrayList<>();
        ((IStageTickets) (Object) tickets)
                .dimensionstructurevariants$forEachTicket(
                        (position, ticket) -> {
                            final int distance =
                                    Math.max(
                                            Math.abs(position.x() - chunk.x()),
                                            Math.abs(position.z() - chunk.z()));
                            if (ticket.getTicketLevel() + distance
                                    <= ChunkLevel.byStatus(ChunkStatus.FULL)) {
                                reaching.add(ticket + " at " + position);
                            }
                        });
        return String.join(", ", reaching);
    }

    private static boolean chunkLoaded(final Minecraft client, final int chunkX, final int chunkZ) {
        return client.level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false)
                != null;
    }

    private static String missingGround(final Minecraft client, final Prepared prepared) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final ChunkRange padded = prepared.padded();
        final BoundingBox box = prepared.occupied();
        for (int x = SectionPos.sectionToBlockCoord(padded.minX());
                x < SectionPos.sectionToBlockCoord(padded.maxX() + 1);
                x++) {
            for (int z = SectionPos.sectionToBlockCoord(padded.minZ());
                    z < SectionPos.sectionToBlockCoord(padded.maxZ() + 1);
                    z++) {
                if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) {
                    continue;
                }
                if (client.level.getBlockState(cursor.set(x, prepared.groundY(), z)).isAir()) {
                    return x + ", " + prepared.groundY() + ", " + z;
                }
            }
        }
        return null;
    }

    private static BitSet settle(
            final ClientGameTestContext context, final Stage stage, final Prepared prepared) {
        BitSet last = null;
        int stable = 0;
        final ShowcaseCamera.Pose pose = prepared.orbit().atFrame(0);
        for (int tick = 0; tick < LOAD_TIMEOUT_TICKS; tick++) {
            final boolean[] idle = new boolean[1];
            final Snapshot now =
                    context.computeOnClient(
                            client -> {
                                idle[0] =
                                        client.levelRenderer.hasRenderedAllSections()
                                                && client.level != null
                                                && !client.level.getLightEngine().hasLightWork();
                                return snapshot(client, prepared.region(), pose, Double.MAX_VALUE);
                            });
            if (now != null && idle[0] && now.compiled().equals(last)) {
                stable++;
            } else {
                stable = 0;
            }
            last = now == null ? null : now.compiled();
            if (stable >= STABLE_TICKS) {
                return last;
            }
            context.waitTick();
        }
        throw new AssertionError("The client did not finish building the chunks of " + stage.id());
    }

    private static boolean chunksLoaded(final Minecraft client, final Region region) {
        if (client.level == null) {
            return false;
        }
        final ChunkRange chunks = region.chunks();
        for (int chunkX = chunks.minX(); chunkX <= chunks.maxX(); chunkX++) {
            for (int chunkZ = chunks.minZ(); chunkZ <= chunks.maxZ(); chunkZ++) {
                if (!chunkLoaded(client, chunkX, chunkZ)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Snapshot snapshot(
            final Minecraft client,
            final Region region,
            final ShowcaseCamera.Pose camera,
            final double range) {
        if (!chunksLoaded(client, region)) {
            return null;
        }
        final ChunkRange chunks = region.chunks();
        final BitSet compiled = new BitSet();
        final BitSet visible = new BitSet();
        int index = 0;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int chunkX = chunks.minX(); chunkX <= chunks.maxX(); chunkX++) {
            for (int chunkZ = chunks.minZ(); chunkZ <= chunks.maxZ(); chunkZ++) {
                for (int section = region.lowestSection();
                        section <= region.highestSection();
                        section++) {
                    cursor.set(
                            SectionPos.sectionToBlockCoord(chunkX),
                            SectionPos.sectionToBlockCoord(section),
                            SectionPos.sectionToBlockCoord(chunkZ));
                    if (client.levelRenderer.isSectionCompiledAndVisible(cursor, 0L)) {
                        compiled.set(index);
                    }
                    final double dx = cursor.getX() + 8 - camera.x();
                    final double dy = cursor.getY() + 8 - camera.y();
                    final double dz = cursor.getZ() + 8 - camera.z();
                    if (range == Double.MAX_VALUE
                            || Math.sqrt(dx * dx + dy * dy + dz * dz) <= range + 14.0D) {
                        visible.set(index);
                    }
                    index++;
                }
            }
        }
        return new Snapshot(compiled, visible);
    }

    private static int requiredDistance(final ChunkRange range, final ShowcaseCamera.Pose[] path) {
        double farthest = 0.0D;
        for (ShowcaseCamera.Pose pose : path) {
            final int cameraX = SectionPos.blockToSectionCoord(pose.x());
            final int cameraZ = SectionPos.blockToSectionCoord(pose.z());
            for (int chunkX : new int[] {range.minX(), range.maxX()}) {
                for (int chunkZ : new int[] {range.minZ(), range.maxZ()}) {
                    farthest = Math.max(farthest, Math.hypot(chunkX - cameraX, chunkZ - cameraZ));
                }
            }
        }
        return (int) Math.ceil(farthest) + 2;
    }

    private static ChunkRange chunkRange(final BoundingBox box, final int padding) {
        return new ChunkRange(
                SectionPos.blockToSectionCoord(box.minX()) - padding,
                SectionPos.blockToSectionCoord(box.maxX()) + padding,
                SectionPos.blockToSectionCoord(box.minZ()) - padding,
                SectionPos.blockToSectionCoord(box.maxZ()) + padding);
    }

    private record ChunkRange(int minX, int maxX, int minZ, int maxZ) {
        int width() {
            return this.maxX - this.minX + 1;
        }

        int depth() {
            return this.maxZ - this.minZ + 1;
        }

        boolean contains(final int x, final int z) {
            return x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ;
        }

        boolean contains(final ChunkPos chunk) {
            return chunk.x() >= this.minX
                    && chunk.x() <= this.maxX
                    && chunk.z() >= this.minZ
                    && chunk.z() <= this.maxZ;
        }
    }

    private record Region(ChunkRange chunks, int lowestSection, int highestSection) {}

    private record Snapshot(BitSet compiled, BitSet visible) {}
}
