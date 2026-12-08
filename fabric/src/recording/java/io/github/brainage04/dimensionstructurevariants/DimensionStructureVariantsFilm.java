package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.recording.StageBiome;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecordingHud;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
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
import net.minecraft.world.attribute.EnvironmentAttributes;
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

/**
 * Films every structure variant the mod adds in each group of biomes that looks different, one
 * 4-second shot each, ordered by dimension (Overworld, Nether, End), then structure, then biome
 * group. The client GameTest names the variants; their biomes come from the registry at runtime.
 *
 * <p>Stages are built one at a time while the client looks at the previous one: the structure is
 * placed, the biome is filled around it and the ground matched to it, natural spawning and the
 * structure's spawners then run with the player in creative mode (spectators do not count for
 * spawning), and the server is frozen until the shot. The camera rehearses the shot off screen
 * until a whole pass builds no new section; the filmed pass must then build and lose none.
 *
 * <p>Every shot holds the Overworld clock at noon with Night Vision on the camera player, and
 * circles the structure twice per shot at a fixed distance, descending from looking 60 degrees down
 * at the centre to looking level from the structure's ground level, as one function of the film's
 * frame number ({@link CameraPlan}). The first half shows the vanilla blocks; at frame 60, the
 * 2-second mark, the camera and the game stop off camera while the palette goes in, and the second
 * half carries on from the next frame of the same path. {@code STAGE_START} and {@code STAGE_END}
 * with a wall-clock time mark each half (the second one's id ends in {@code /on}), and the
 * delivered video is cut to them.
 */
@SuppressWarnings("UnstableApiUsage")
public final class DimensionStructureVariantsFilm {
    /** The Nether fog end the test mod's dimension type sets, in blocks (vanilla: 96). */
    private static final double FOG_END_NETHER = 220.0D;

    /** The pop-in check runs every this many ticks of the shot. */
    private static final int CHECK_INTERVAL = 4;

    /**
     * The most client ticks a shot may take. The harness runs about one game tick per drawn frame
     * (the recorded film's timing lines read 122 ticks for 121 frames), so the shot's 121 frames
     * take about 122 ticks; the rest is room for a client that draws a frame in more than one tick.
     */
    private static final int MAX_SHOT_TICKS = 140;

    /** Client ticks after a half's last frame before the recorder's drop count is read. */
    private static final int CAPTURE_SETTLE_TICKS = 4;

    /** Pieces of fewer blocks than this that touch nothing else are removed. */
    private static final int MIN_PIECE_BLOCKS = 40;

    private static final int STAGE_PADDING = 2;
    private static final int START_DISTANCE = STAGE_PADDING;
    private static final int MIN_RENDER_DISTANCE = STAGE_PADDING;
    private static final int SIMULATION_DISTANCE = STAGE_PADDING;

    private static final int MAX_REHEARSALS = 6;

    private static final int STABLE_TICKS = 20;

    /** Blocks a structure may float above the flat world's ground before it is moved onto it. */
    private static final int FOUNDATION_DEPTH = 8;

    private static final int MAX_SHIP_LAYOUTS = 256;

    private static final int SEA_DEPTH = 96;
    private static final int SHALLOW_PREVIEW_DEPTH = 16;
    private static final int DEEP_PREVIEW_DEPTH = 40;
    private static final double SEA_CAMERA_CLEARANCE = 0.5D;
    private static final int FLOOD_PADDING = STAGE_PADDING;

    /**
     * The ticket radius of the padding chunks: level FULL - 1 is block-ticking, the lowest level at
     * which a chunk is sent to the client. The chunks one ring further out load as FULL for it.
     */
    private static final int PADDING_TICKET_RADIUS = 1;

    private static final int LOAD_TIMEOUT_TICKS = 6000;

    /** How far the camera stays from every block of the structure (and the End's islands). */
    private static final double REQUIRED_CLEARANCE = 10.0D;

    private static final double DETAIL_DISTANCE_BLOCKS = 12.0D;
    private static final double DETAIL_EYE_HEIGHT = 1.5D;
    private static final double DETAIL_MIN_DISTANCE_BLOCKS = 2.0D;
    private static final double DETAIL_DISTANCE_STEP_BLOCKS = 2.0D;

    /** Chunks loaded and fed to the GameTest server in one task, so no task blocks for long. */
    private static final int CHUNK_BATCH = 96;

    private static final long NOON = 6000L;
    private static final long MIDNIGHT = 18000L;
    private static final long DAY = 24000L;

    /** Ticks of natural spawning in daylight (one creature pass runs every 400 ticks). */
    private static final int DAY_SPAWN_TICKS = 400;

    /** Ticks of natural spawning at night (Overworld only). */
    private static final int NIGHT_SPAWN_TICKS = 200;

    /**
     * Ticks the player stays beside each spawner: the first spawn comes after 20 ticks and the next
     * after 200 to 800 more, so this sees one or two of them.
     */
    private static final int SPAWNER_TICKS = 240;

    /** Radii the camera search tries, 6 blocks apart, from the one that frames the structure. */
    private static final int ORBIT_ROUNDS = 16;

    /**
     * Bastion piglins and hoglins convert after 300 ticks outside the Nether (vanilla). Spawning
     * before a bastion shot may take this many of them, so the shot's 80 ends before any convert.
     */
    private static final int BASTION_SPAWN_BUDGET = 180;

    /** The player watches from this far above the structure's top. */
    private static final int WATCH_HEIGHT = 30;

    /** Distance between the stages of one dimension. */
    private static final int OVERWORLD_SPACING = 4096;

    private static final int NETHER_SPACING = 2048;
    private static final int END_SPACING = 1600;

    /** Problems found while filming; reported after the last stage. */
    private static final List<String> PROBLEMS = new ArrayList<>();

    /** Item entities that mobs dropped as they died, removed before each shot. */
    private static final Set<UUID> MOB_DROPS = new HashSet<>();

    /** Entities the vanilla pieces add while {@link #showVanilla} places them, for removal. */
    private static final List<Entity> PLACED_AGAIN = new ArrayList<>();

    private static boolean placingVanilla;

    /** Item entities added to a server level in the current server tick. */
    private static final List<ItemEntity> NEW_ITEMS = new ArrayList<>();

    /** The client GameTest profile CI asks for: one stage of each structure. */
    private static final String SMOKE_PROFILE = "smoke";

    /** The panel's line while the shot shows the vanilla blocks, and once the palette is on. */
    private static final String PALETTE_OFF = "Palette off: the structure's vanilla blocks";

    private static final String PALETTE_ON = "Palette on: the blocks of this biome";

    /** What a shot's second half, with the palette on, adds to the stage id in its markers. */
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

    /** The flags every block write of the palette switch carries: the client learns each block. */
    private static final int SWITCH_FLAGS =
            Block.UPDATE_CLIENTS
                    | Block.UPDATE_KNOWN_SHAPE
                    | Block.UPDATE_SUPPRESS_DROPS
                    | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

    /** Ticks the changed blocks take to reach the client after the palette switch. */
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

    /** What the flat Overworld's grass top becomes around a stage. */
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

    /**
     * Overworld biomes that look the same on the flat ground: same ground block, about the same
     * grass, water and sky colour. Every Overworld biome must be in exactly one group.
     */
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

    /** The one ocean each Overworld variant is filmed in: the plain ocean for all three. */
    private static final Map<String, String> FILMED_OCEAN =
            Map.of(
                    "bastion_overworld", "ocean",
                    "end_city_overworld", "ocean",
                    "fortress_overworld", "ocean");

    private static final Set<String> OCEAN_GROUPS = Set.of("warm_ocean", "ocean", "frozen_ocean");

    /** Every Nether and End biome is its own group, in this order. */
    private static final List<String> NETHER_BIOMES =
            List.of(
                    "nether_wastes",
                    "crimson_forest",
                    "warped_forest",
                    "soul_sand_valley",
                    "basalt_deltas");

    private static final List<String> END_BIOMES =
            List.of("the_end", "end_highlands", "end_midlands", "end_barrens", "small_end_islands");

    /**
     * One shot: a variant in one biome group. {@code biome} is the group's biome the stage is
     * filled with; {@code members} are the variant's biomes the group stands for.
     */
    private record Stage(
            String id,
            String variant,
            EnumDimension dimension,
            String group,
            ResourceKey<Biome> biome,
            List<ResourceKey<Biome>> members,
            EnumGround ground,
            int ordinal) {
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

        double visibleRange() {
            return this.dimension == EnumDimension.NETHER
                    ? FOG_END_NETHER + 10.0D
                    : Double.MAX_VALUE;
        }
    }

    private DimensionStructureVariantsFilm() {}

    /** Films every variant in {@code variants}, the registry keys of the mod's structures. */
    public static void run(
            final ClientGameTestContext context, final List<ResourceKey<Structure>> variants) {
        trackMobDrops();
        final Properties serverProperties = ClientGameTestServers.flatServerProperties();
        serverProperties.setProperty("view-distance", Integer.toString(START_DISTANCE));
        // Software rendering can keep a client tick, and so the server waiting for it, busy for
        // more than the watchdog's minute.
        serverProperties.setProperty("max-tick-time", "-1");
        serverProperties.setProperty("simulation-distance", Integer.toString(SIMULATION_DISTANCE));
        // Mobs are tracked from the player, who watches from the structure's centre; the camera
        // circles up to a few hundred blocks away.
        serverProperties.setProperty("entity-broadcast-range-percentage", "500");
        ClientGameTestServers.withDedicatedServer(
                context,
                serverProperties,
                "DimensionStructureVariants visual GameTest",
                server ->
                        server.runOnServer(
                                minecraftServer -> {
                                    for (String command :
                                            List.of(
                                                    "gamerule advance_time false",
                                                    "gamerule advance_weather false",
                                                    // The sprint report and advancements for
                                                    // entering the Nether and the End would
                                                    // reach the player's chat on camera.
                                                    "gamerule send_command_feedback false",
                                                    "gamerule show_advancement_messages false",
                                                    "gamerule spectators_generate_chunks false",
                                                    "weather clear",
                                                    "gamerule max_block_modifications 2147483647",
                                                    // The client GameTest world starts with
                                                    // spawning off.
                                                    "gamerule spawn_mobs true",
                                                    "gamerule spawn_monsters true",
                                                    "gamerule spawner_blocks_work true",
                                                    // Natural generation places plants after
                                                    // structures; a structure placed into a
                                                    // live world strands chorus plants and
                                                    // flowers, which break and would litter the
                                                    // stage. Containers spill whatever this rule
                                                    // says, so the loot check still holds.
                                                    "gamerule block_drops false")) {
                                        run(minecraftServer, command);
                                    }
                                    // Each level's monster switch is spawn_mobs and
                                    // spawn_monsters, but the game recomputes it only when
                                    // spawn_monsters changes, so turning spawn_mobs on leaves
                                    // monsters off without this.
                                    minecraftServer.updateMobSpawningFlags();
                                    setDayTime(minecraftServer, NOON);
                                    System.out.println(
                                            "[DSV] difficulty="
                                                    + minecraftServer.getWorldData().getDifficulty()
                                                    + " seed="
                                                    + minecraftServer.overworld().getSeed());
                                }),
                server -> {
                    ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                    context.runOnClient(
                            client -> {
                                StageCaptionPanel.register();
                                // Without occlusion culling every section in range is drawn
                                // whatever the camera did in the last ticks.
                                client.smartCull = false;
                                client.options.chunkSectionFadeInTime().set(0.0D);
                                // Mobs are drawn out to 64 blocks times their size by default; the
                                // shot starts much farther out.
                                client.options.entityDistanceScaling().set(5.0D);
                            });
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
                    ClientGameTestRecorder.startRecording(context);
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

    // ------------------------------------------------------------------------------------------
    // The stages
    // ------------------------------------------------------------------------------------------

    /**
     * Records the items a mob drops as it dies: LivingEntity.die adds its loot to the level and
     * then fires AFTER_DEATH in the same server tick, so the items added in that tick around the
     * mob are its drops.
     */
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

    /**
     * Every stage, or those whose id or variant is named in {@code DSV_STAGES}. Without {@code
     * DSV_STAGES}, the smoke profile CI runs takes one stage of each structure.
     */
    private static List<Stage> activeStages(
            final MinecraftServer server, final List<ResourceKey<Structure>> variants) {
        final List<Stage> all = allStages(server, variants);
        final String only = System.getenv("DSV_STAGES");
        if (only == null || only.isBlank()) {
            return SMOKE_PROFILE.equals(System.getenv("CLIENT_GAMETEST_PROFILE"))
                    ? smokeStages(all)
                    : all;
        }
        final Set<String> wanted = Set.of(only.split(","));
        return all.stream()
                .filter(stage -> wanted.contains(stage.id()) || wanted.contains(stage.variant()))
                .toList();
    }

    /**
     * One stage of each structure (bastion, end city, fortress, village), first in a dimension no
     * earlier pick covers, so the smoke run still visits all three dimensions.
     */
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

    /** The structure a stage's variant moves, such as end_city for end_city_nether. */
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
        // One End stage per variant stands for its biome groups: the End has no other materials.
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
                            ordinal));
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

    /** Where a biome stands in its group, so the group's first biome is the one filmed. */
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

    /**
     * Every biome in which the stage's variant wears the palette the shot shows, in the order of
     * the stages: the biomes the shot stands for.
     */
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

    // ------------------------------------------------------------------------------------------
    // Building a stage
    // ------------------------------------------------------------------------------------------

    /** What a stage needs once it is built. */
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

    /**
     * What the shot switches to halfway: the blocks the mod built in {@code box}, x fastest, then
     * z, then y. The shot opens on the same pieces in their vanilla blocks.
     */
    private record Swap(
            BoundingBox box,
            BlockState[] palette,
            Map<BlockPos, BlockState> foundations,
            List<BlockPos> windows,
            List<BlockPos> endRods,
            List<BlockPos> ladders) {}

    /** The parts of a stage that are found one server task after the other. */
    private static final class Build {
        ServerLevel level;
        Holder.Reference<Structure> structure;
        StructureStart start;
        BoundingBox startBox;
        BoundingBox pieces;
        BoundingBox occupied;
        int groundY;
        ChunkRange padded;

        /** The chunks flooded before the structure was placed, or null. */
        ChunkRange flooded;

        /** The sea level of the flooded chunks. */
        int seaY;

        /** Chunks held loaded until the stage is released. */
        final List<ChunkPos> forced = new ArrayList<>();
    }

    private static Prepared prepareStage(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final List<BlockPos> endStages) {
        final long began = System.currentTimeMillis();
        // The vertical field of view the client draws is its fov option times the camera entity's
        // modifier (Camera.java:227, AbstractClientPlayer.java:92-96: a flying player's is 1.1), so
        // the framing is solved for that; 2 degrees are kept clear of its edge.
        final double halfFov =
                context.computeOnClient(
                                client ->
                                        client.options.fov().get()
                                                * (client.getCameraEntity()
                                                                instanceof
                                                                AbstractClientPlayer player
                                                        ? player.getFieldOfViewModifier(
                                                                client.options
                                                                        .getCameraType()
                                                                        .isFirstPerson(),
                                                                client.options
                                                                        .fovEffectScale()
                                                                        .get()
                                                                        .floatValue())
                                                        : 1.0F)
                                                / 2.0D)
                        - 2.0D;
        final Build build = new Build();
        // Nothing moves from the moment the structure exists until the shot, except while natural
        // spawning and the spawners run.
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
        setStageWindow(chunkRange(build.startBox, STAGE_PADDING));
        loadChunks(context, server, build, chunks(stageWindow));
        // The palette follows the biome at the structure start, so the stage's biome goes in before
        // the structure is placed and not only for the camera afterwards.
        server.runOnServer(
                minecraftServer -> {
                    fillBiome(
                            build.level, chunkRange(build.startBox, 1), stage.biome(), stage.id());
                    if (stage.variant().equals("end_city_overworld")) {
                        build.flooded = chunkRange(build.startBox, FLOOD_PADDING);
                        build.seaY = groundHeight(build.level, chunkRange(build.startBox, 1));
                    }
                });
        if (build.flooded != null) {
            final List<ChunkPos> sea = chunks(build.flooded);
            for (int from = 0; from < sea.size(); from += CHUNK_BATCH) {
                final List<ChunkPos> batch =
                        sea.subList(from, Math.min(sea.size(), from + CHUNK_BATCH));
                server.runOnServer(
                        minecraftServer -> floodSea(build.level, batch, null, build.seaY));
                context.waitTick();
            }
            System.out.println(
                    "[DSV] flooded "
                            + build.flooded
                            + " over ground "
                            + build.seaY
                            + " around "
                            + build.startBox);
        }
        server.runOnServer(minecraftServer -> place(build, stage, halfFov));

        final Prepared[] plan = new Prepared[1];
        final int maxRenderDistance =
                context.computeOnClient(
                        client ->
                                ((OptionInstance.IntRangeBase)
                                                client.options.renderDistance().values())
                                        .maxInclusive());
        server.runOnServer(
                minecraftServer -> plan[0] = plan(build, stage, halfFov, maxRenderDistance));
        Prepared prepared = plan[0];

        final ChunkRange filled = chunkRange(build.occupied, STAGE_PADDING);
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
                    if (tickingHalo > STAGE_PADDING) {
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
                            // Only a block-ticking chunk is sent to a player
                            // (ChunkHolder.java:90-92).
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
        server.runOnServer(
                minecraftServer -> fillBiome(build.level, filled, stage.biome(), stage.id()));
        if (stage.ground() != EnumGround.NATURAL) {
            final List<ChunkPos> ground = chunks(filled);
            for (int from = 0; from < ground.size(); from += CHUNK_BATCH) {
                final List<ChunkPos> batch =
                        ground.subList(from, Math.min(ground.size(), from + CHUNK_BATCH));
                server.runOnServer(
                        minecraftServer -> {
                            if (build.flooded != null) {
                                floodSea(build.level, batch, build.flooded, build.groundY);
                            }
                            convertGround(build.level, stage, build.groundY, batch);
                        });
                context.waitTick();
            }
        }
        // The ground is final here, so the water the camera could end in is in place.
        final ShowcaseCamera.Pose end = prepared.orbit().atFrame(CameraPlan.SHOT_FRAMES);
        server.runOnServer(
                minecraftServer -> {
                    final String submerged = submergedEnd(build.level, end, stage.id());
                    if (submerged != null) {
                        PROBLEMS.add(submerged);
                    }
                });
        waitForServerLight(context, server, stage);
        final Prepared populated = prepared;
        populate(context, server, stage, build, populated);
        final Swap swap = server.computeOnServer(minecraftServer -> showVanilla(build, stage));
        final Prepared ready = withSwap(populated, swap);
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

    /**
     * The chunk to start the structure in. Overworld and Nether stages stand in a row far enough
     * apart that none is ever in sight of another. End stages stand where the End really has the
     * stage's biome, so the islands under them are the biome's own, and solid-ground variants where
     * the mod lets them start.
     */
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

    /**
     * A start the game itself would accept for the stage's biome: the structure's own placement
     * rules (the mod's solid ground for the End island variants) with the stage's biome at the
     * start, which is where vanilla checks it. The biome at the middle of the start chunk must be
     * the stage's biome too, so the structure's surroundings are that biome's terrain.
     */
    private static ChunkPos endLocation(
            final Build build, final Stage stage, final List<BlockPos> endStages) {
        final ServerLevel level = build.level;
        final var generator = level.getChunkSource().getGenerator();
        final BiomeResolver biomes =
                generator
                        .getBiomeSource()
                        .createUncachedResolver(level.getChunkSource().randomState());
        final boolean mainIsland = stage.biome().identifier().getPath().equals("the_end");
        // The End biome fills the 64 chunks around the origin: the main island and the void
        // ring around it. A stage there stands in the ring, well away from the pillars.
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

    /**
     * Hands an End stage's start to its chunk before the terrain around it generates, as natural
     * generation does, so the terrain rises under the pieces where the structure's terrain
     * adaptation says ({@code NoiseBasedChunkGenerator.java:102} builds the terrain's beard from
     * the starts its chunk knows, {@code Beardifier.java:46-70}). Placed into terrain generated
     * without it, an End village's farm stood over the slope with its water open below and the
     * water ran down the island (12 Nov). The test server makes no starts itself: {@code
     * ClientGameTestServers} turns generate-structures off.
     */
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

    /** The vanilla structure a variant moves, which no palette touches. */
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

    /**
     * The box the shot swaps in: the structure's own blocks and a margin, from its lowest block up
     * to 32 above its highest. The box starts at the structure's lowest block, so a piece that
     * stands on the ground swaps with the rest: an End city's base floor lies at the ground's own
     * height, and a box starting above it left that floor vanilla purpur in the Nether. The box may
     * therefore hold the ground's own layer, which the Nether sweep skips; the columns a piece
     * fills down below it are clearFoundations' work.
     */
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

    /**
     * Rule 1 of the recordings (the feature off, then on): keeps the blocks the mod built for the
     * stage and puts the same pieces in their place as the vanilla structure, so the shot opens on
     * vanilla blocks and switches to the mod's palette halfway. The Nether village's ground patch
     * and fungi belong to the palette, so a Nether stage goes back to its bare roof first; the
     * structure's own entities, which the vanilla pieces place again, are removed.
     */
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
            // The box may hold the ground's own layer, where a piece stands on it; the ground
            // itself is the world's, not the structure's, so the sweep starts above it.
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

    /**
     * Removes the palette's copies of the Nether brick columns fortress pieces fill down to the
     * ground, and returns what it removed. Placing the vanilla pieces again would keep them: {@code
     * StructurePiece.fillColumnDown} only fills air, liquid and a few plants ({@code
     * StructurePiece.java:381-393}). Below each piece, down to the stage's ground (into it where
     * the ground is water, which the columns fill), a column is the palette's as long as each block
     * is one the palette puts in place of Nether bricks. Blocks are compared, not states: mushroom
     * blocks clear the face toward a mushroom block of their own kind ({@code
     * HugeMushroomBlock.java:53-66}). The block at one position cannot be compared with the
     * palette's pick there either, because an Overworld stage drops the structure to the ground
     * after placing it.
     */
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
        // A piece the palette gives an accent fills its columns with the accent's block, so those
        // blocks are the palette's too.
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
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), flags);
                    }
                }
            }
        }
        return cleared;
    }

    /** Switches the stage to the blocks the mod built for it; returns how many changed. */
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

    /**
     * Writes {@code states} (x fastest, then z, then y, as {@link #read} returns them) over {@code
     * box} and returns how many blocks differed. The fluids the vanilla half left in the box go
     * first: a lava source set beside a water block that is still there becomes obsidian, or
     * cobblestone if it is not a source, the moment it is set ({@code
     * LiquidBlock.shouldSpreadLiquid}, called from {@code LiquidBlock.onPlace}). The vanilla
     * village's farm channels are water where the Nether village's are lava, so writing them in one
     * pass turned part of each channel to obsidian and cobblestone.
     */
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

    /** The block states in {@code box}, x fastest, then z, then y. */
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

    /**
     * The structure's start, as {@code /place structure} makes it. End cities stand on the lowest
     * surface of their 5 by 5 corner and refuse anything below y 60, which an ocean's surface (y
     * 63) passes and the flat test world's (y -60) does not; the Overworld End city is built from
     * the same pieces and the same random at the flat world's surface instead.
     */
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
        // Overworld and Nether stages stand on ground the test gives the stage's biome afterwards.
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

    /**
     * Places the structure, moves a floating fortress onto the ground, registers the start in its
     * chunks as natural generation does and measures it. {@code /place structure} builds the blocks
     * only, so without the registration the game would not know the structure is there.
     */
    private static void place(final Build build, final Stage stage, final double halfFov) {
        final ServerLevel level = build.level;
        final BoundingBox box = build.startBox;
        // What the world's own features left on the ground goes before the structure is built, so
        // the sweep never touches the structure's own ground patch.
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
        build.padded = chunkRange(build.occupied, STAGE_PADDING);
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

    /** Where the villagers are, which are inside blocks and which asleep, for the log. */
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

    /** The camera, the region the pop-in check watches and the distances for the stage. */
    private static Prepared plan(
            final Build build,
            final Stage stage,
            final double halfFov,
            final int maxRenderDistance) {
        final ServerLevel level = build.level;
        final ShowcaseCamera.Orbit orbit =
                planOrbit(level, stage, build.occupied, build.groundY, halfFov);
        final ShowcaseCamera.Pose[] samples = new ShowcaseCamera.Pose[CameraPlan.SHOT_FRAMES + 1];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = orbit.atFrame(i);
        }
        final String blocked = blockedSky(level, samples, stage.id());
        if (blocked != null) {
            PROBLEMS.add(blocked);
        }
        final ChunkRange padded = build.padded;
        final int lowestSection =
                SectionPos.blockToSectionCoord(
                        stage.hasGround() ? build.groundY : build.occupied.minY());
        final int highestSection = SectionPos.blockToSectionCoord(build.occupied.maxY());
        final Region region = new Region(padded, lowestSection, highestSection);
        final int renderDistance = Math.max(MIN_RENDER_DISTANCE, requiredDistance(padded, samples));
        final int watchY =
                (int) Math.min(level.getMaxY() - 4, build.occupied.maxY() + WATCH_HEIGHT);
        final BlockPos watch = BlockPos.containing(orbit.centreX(), watchY, orbit.centreZ());
        final ShowcaseCamera.Pose watchPose =
                new ShowcaseCamera.Pose(watch.getX(), watchY, watch.getZ(), 0, 0);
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
        return new Prepared(
                build.occupied,
                build.groundY,
                padded,
                region,
                List.of(),
                orbit,
                samples,
                renderDistance,
                cacheRadius,
                watch,
                null);
    }

    /**
     * Loads the chunks and keeps them loaded until the stage is released, a batch per server task
     * so no task keeps the server (and the client's connection) waiting for long. A tick between
     * batches lets the server send its keepalive, because a connection silent for 30 seconds times
     * out on the client (Connection.java:433).
     */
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
                        // Forcing a whole batch first lets the workers generate it in parallel.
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

    /**
     * Gives the flat world's grass top the stage's ground: sand in the desert, red sand in the
     * badlands, snow, mycelium, or a shallow sea (ice in frozen oceans) over sand or gravel. Only
     * open grass changes; what the structure stands on stays.
     */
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

    /**
     * Lets the game populate the stage: the player turns creative (spectators count neither for
     * natural spawning nor for spawners), stays beside each spawner of the structure and then high
     * above its centre while natural spawning runs, in sprinted game ticks. The Overworld runs a
     * day pass (animals need light) and then the night (monsters, spawner blazes included, fail
     * their spawn rules in daylight); the Nether and the End have no day, and their passes run at
     * the Overworld clock's noon, which villager schedules follow everywhere. Nothing is spawned by
     * the test.
     */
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

    /** Runs this many game ticks as fast as the server can, then freezes again. */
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

    /** Sets the Overworld clock to this time of the current day. */
    private static void setDayTime(final MinecraftServer server, final long time) {
        final Holder<WorldClock> clock = overworldClock(server);
        final long total = server.clockManager().getInstance(clock).totalTicks();
        server.clockManager().setTotalTicks(clock, total - Math.floorMod(total, DAY) + time);
    }

    /**
     * Prints {@code CAPTURE_DROPS <half> <edge> <count>}: the frames the recorder has dropped so
     * far, which the cut compares between a half's start and end. The recorder counts a drop when
     * it hands a finished copy on, up to {@link #CAPTURE_SETTLE_TICKS} presents after the frame was
     * drawn ({@code GameCapture.hand}), so the client runs that many ticks before the count at a
     * half's end is read. A sleep on the test thread here held the half's last present back by 11
     * capture slots in a full recording, so the wait is in client ticks.
     */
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

    /**
     * Moves a structure that floats far above the flat world's ground (the Nether fortress keeps
     * its height of y 48 to 70, on supports that run down to the ground) down onto that ground and
     * clears the supports. Block entities move with their data (an unopened chest keeps its loot
     * table and spills nothing), and so do the structure's entities. Returns how far it moved.
     */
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
        // Removing a container without this flag drops its contents (and rolls an unopened loot
        // table) at the old place.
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

    /**
     * The blocks of a structure in the flat Overworld, without the flat world's own layers and the
     * sea and gravel the End city stage floods around it.
     */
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

    /**
     * The blocks the structure really occupies around its pieces' boxes, above the ground (the flat
     * Overworld's layers, the Nether's bedrock roof). Pieces that follow the terrain are placed on
     * the real surface, which may lie above their box, so the scan reaches 64 blocks above the
     * ground at least.
     */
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

    /**
     * Removes the stray pieces of the structure: groups of fewer than {@link #MIN_PIECE_BLOCKS}
     * blocks that touch nothing else, which hang in the air beside the structure like a lone block
     * over the horizon.
     */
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

    /** Waits until the stage dimension's light engine has been idle for a while. */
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

    /**
     * Fills the air over the flat world's ground in {@code chunks} with {@link #SEA_DEPTH} blocks
     * of water and makes the ground's top gravel, except in {@code skip}.
     */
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
                    level.setBlock(cursor.set(x, groundY, z), gravel, Block.UPDATE_CLIENTS);
                    for (int y = groundY + 1; y <= groundY + SEA_DEPTH; y++) {
                        if (level.getBlockState(cursor.set(x, y, z)).isAir()) {
                            level.setBlock(cursor, water, Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
        }
    }

    /** The top block of the ground at a corner of the padded region, which holds no structure. */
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

    /** Every column of the structure's chunks and the chunk of padding has ground, never void. */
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

    // ------------------------------------------------------------------------------------------
    // The camera
    // ------------------------------------------------------------------------------------------

    private static ShowcaseCamera.Orbit planOrbit(
            final ServerLevel level,
            final Stage stage,
            final BoundingBox box,
            final int groundY,
            final double halfFov) {
        final double centreX = (box.minX() + box.maxX() + 1) / 2.0D;
        final double centreZ = (box.minZ() + box.maxZ() + 1) / 2.0D;
        final double centreY = (box.minY() + box.maxY() + 1) / 2.0D;
        final double ceiling = level.getMaxY() - 2.0D;
        final double halfX = box.getXSpan() / 2.0D;
        final double halfZ = box.getZSpan() / 2.0D;
        final double up = box.getYSpan() / 2.0D;
        final double base = startRadius(halfX, halfZ, up, halfFov);
        final Solids solids =
                new Solids(level, stage.hasGround() ? groundY : Integer.MIN_VALUE, box);
        final double ground = groundLevel(stage, box, groundY);
        for (int round = 0; round < ORBIT_ROUNDS; round++) {
            final double radius = base + round * 6.0D;
            final double end = Math.max(ground, centreY);
            final ShowcaseCamera.Orbit orbit =
                    new ShowcaseCamera.Orbit(centreX, centreY, centreZ, radius, end, ceiling, 0.0D);
            if (clear(orbit, solids)) {
                return orbit;
            }
        }
        throw new AssertionError("Could not keep the camera clear of " + stage.id() + " " + box);
    }

    /**
     * The camera's height at the end of the shot: the middle of the structure's lowest layer, the
     * level it stands on. Below the ground's surface nothing of the structure shows, so a stage
     * with ground of its own counts from the layer above it. The Overworld End city stands on the
     * floor of a {@link #SEA_DEPTH}-block sea: its shot ends half a block over the water, level
     * with the ship, and does not dive to the dark floor.
     */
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

    /**
     * The column nearest to {@code (x, z)}, within {@code reach} blocks of it sideways, whose
     * highest block is above {@code y}: {@code {x, top, z}}, or null when the sky is open over the
     * whole disc. It reads the world's own surface heightmap, so it sees the ground, the End's
     * terrain, a stray feature and the structure itself. A camera with a block over it shows that
     * block's underside in the frame, which reads as filming from underneath.
     */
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

    /**
     * The first sampled pose of the shot that has a block over it, as a problem line, or null when
     * the camera has open sky over it at every frame.
     */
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

    private static double startRadius(
            final double halfX, final double halfZ, final double up, final double halfFov) {
        final double enclosingSphere = Math.sqrt(halfX * halfX + halfZ * halfZ + up * up);
        return Math.max(
                Math.max(halfX, halfZ) + REQUIRED_CLEARANCE,
                CameraPlan.framingRadius(enclosingSphere, Math.toRadians(halfFov)));
    }

    /**
     * Removes the blocks that stand on the stage's ground before the structure is built: a mushroom
     * on the bare bedrock, a stray plant, in the foreground of the shot. Only a stage with a ground
     * of its own is swept; the End's real terrain is left alone, and so is the sea the End city
     * stage floods before the structure is built.
     */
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

    /**
     * Whether every point of the path, half a block of circle apart, keeps its distance from blocks
     * and has open sky over it.
     */
    private static boolean clear(final ShowcaseCamera.Orbit orbit, final Solids solids) {
        final CameraPlan.Plan plan = orbit.plan();
        final double length = 2.0D * Math.PI * CameraPlan.REVOLUTIONS * orbit.radius();
        final int samples = Math.max(800, (int) Math.ceil(length / 0.5D));
        // From the end: the low part of the path is where it fails.
        for (int i = samples; i >= 0; i--) {
            final ShowcaseCamera.Pose pose = plan.at(i * (double) CameraPlan.SHOT_FRAMES / samples);
            if (solids.near(pose.x(), pose.y(), pose.z(), REQUIRED_CLEARANCE)) {
                return false;
            }
            if (overhead(solids.level, pose.x(), pose.y(), pose.z(), REQUIRED_CLEARANCE) != null) {
                return false;
            }
        }
        return true;
    }

    /** Which blocks the camera has to keep away from, read lazily in 4 by 4 by 4 cells. */
    private static final class Solids {
        /** How close the camera may come to a block outside the framed mass: not through it. */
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

    // ------------------------------------------------------------------------------------------
    // Filming
    // ------------------------------------------------------------------------------------------

    private static void filmStage(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared) {
        final ShowcaseCamera.Orbit orbit = prepared.orbit();
        context.runOnClient(
                client -> {
                    ClientGameTestRecordingHud.clear();
                    // The overlay would cover the world's bottom-right corner; the recording keeps
                    // its numbers in the metadata.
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
                    // ClientPacketListener.java:2431-2435 updates the cap and cache in one client
                    // task.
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

        // Rehearsal: the same shot, off camera, until a whole pass builds nothing new.
        BitSet baseline = settle(context, stage, prepared);
        context.runOnClient(client -> assertRenderRadius(client, stage, prepared));
        double framesPerSecond = 0.0D;
        for (int pass = 1; pass <= MAX_REHEARSALS; pass++) {
            final long beganFrames = context.computeOnClient(client -> ShowcaseCamera.frames());
            final long began = System.nanoTime();
            // One pose per film frame, the poses the film shows, each held for a tick so the
            // client builds what that frame sees.
            for (int frame = 0; frame <= CameraPlan.SHOT_FRAMES; frame++) {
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
        // A chest removed with its loot spills (A-0203): no item may lie where the camera can see,
        // above the ground. What mobs dropped as they died while the stage was populated is removed
        // first, so no item lies in the shot, and logged. Items a mob threw (villagers share food)
        // are the game's own and only logged; plants stranded by the placement drop nothing, as
        // block_drops is off.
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

        ClientGameTestRecorder.showStep(
                context,
                "dimensionstructurevariants." + stage.id(),
                stage.title(),
                stage.subtitle());
        final List<String> sharing =
                server.computeOnServer(minecraftServer -> sharingBiomes(minecraftServer, stage));
        context.runOnClient(
                client ->
                        StageCaptionPanel.show(
                                switch (sharing.size()) {
                                    case 1 -> null;
                                    case 2 -> "Both biomes with these blocks:";
                                    default ->
                                            "All " + sharing.size() + " biomes with these blocks:";
                                },
                                sharing,
                                PALETTE_OFF));
        // The caption and the still camera are on screen before the shot starts, so the cut never
        // falls on a frame without the caption.
        context.waitTicks(6);
        // The cut's still detection reads the world left of the caption panel, so it needs the
        // panel's own left edge: the panel's width follows the longest line it draws.
        System.out.println(
                "[DSV] caption panel left edge "
                        + context.computeOnClient(client -> StageCaptionPanel.screenLeft())
                        + " px");
        if (stage.dimension() == EnumDimension.NETHER) {
            assertNetherFog(context);
        }

        // The Overworld clock stands at noon for the whole shot, so the sky is the same in every
        // frame: advance_time has been false since the world's set-up commands and nothing here
        // turns it on. The harness ticks about once per drawn frame (take 14's log: 122 ticks for
        // 121 frames), which is 30 ticks a film second against the game's 20, so a clock that ran
        // would pass 1.5 times the day the film's seconds show.
        server.runOnServer(
                minecraftServer -> {
                    setDayTime(minecraftServer, NOON);
                    minecraftServer.tickRateManager().setTickRate(ShowcaseCamera.SHOT_TICK_RATE);
                    minecraftServer.tickRateManager().setFrozen(false);
                });
        context.runOnClient(
                client -> {
                    ShowcaseCamera.run(orbit);
                    ShowcaseCamera.takeLongestFrameGap();
                });
        final long startMs = System.currentTimeMillis();
        System.out.println("STAGE_START " + startMs + " " + stage.id());
        printCaptureDrops(context, stage.id(), "start", false);
        final ShotTiming timing =
                new ShotTiming(
                        stage.id(),
                        context.computeOnClient(client -> client.options.framerateLimit().get()));
        int busyTicks = 0;
        int poppedTicks = 0;
        final StringBuilder problems = new StringBuilder();
        boolean switched = false;
        // The shot ends when the camera has drawn its last frame, and the camera itself waits at
        // the palette frame, so neither follows a tick: a slow client draws the shot's 121 frames
        // in more ticks, a fast one in fewer, and the picture is the same.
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
            if (shown.frame() >= CameraPlan.SHOT_FRAMES) {
                finished = true;
                break;
            }
            if (tick % CHECK_INTERVAL != 0) {
                continue;
            }
            final ShowcaseCamera.Pose pose = orbit.atFrame(Math.max(0, shown.frame()));
            final Snapshot now =
                    context.computeOnClient(
                            client ->
                                    snapshot(
                                            client, prepared.region(), pose, stage.visibleRange()));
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
        // The shot ends on this frame: the clock stops here, so the held pose the next stage's
        // setup needs is not counted as the picture standing still.
        context.runOnClient(client -> ShowcaseCamera.pause());
        System.out.println("STAGE_END " + endMs + " " + stage.id() + PALETTE_HALF);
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
        // The camera stays where the shot ended for a moment, so the cut never falls on the next
        // stage's setup.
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

    /** Where the box holds the block now, with the palette on. */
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

    /**
     * Compares the camera every frame of the shot was drawn from with the plan, and prints the
     * frames so the cut can be measured against them. A deviation fails the run.
     */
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

    /**
     * Switches the shot to the palette between its halves, off camera: the camera has stopped on
     * frame 59's pose, where it waits for the palette frame, and the game freezes, the server swaps
     * the blocks, the client builds all of them, the caption changes, and the shot carries on from
     * the same pose. The cut joins the halves, so the film shows neither the swap's server time,
     * during which the client cannot draw a frame, nor a structure the client has only partly
     * rebuilt. Returns the sections built afterwards.
     */
    private static BitSet switchPalette(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Stage stage,
            final Prepared prepared,
            final ShotTiming timing) {
        final int[] held = new int[1];
        server.runOnServer(minecraftServer -> minecraftServer.tickRateManager().setFrozen(true));
        // The server tells the client it froze one tick later, which would let the client's day,
        // mobs and particles run one tick past the server's.
        context.runOnClient(
                client -> {
                    held[0] = ShowcaseCamera.lastFrame();
                    // The camera starts its numbers again when the shot carries on, so the half the
                    // swap interrupts is added here.
                    timing.half(ShowcaseCamera.takeStill());
                    client.level.tickRateManager().setFrozen(true);
                });
        System.out.println("STAGE_END " + System.currentTimeMillis() + " " + stage.id());
        printCaptureDrops(context, stage.id(), "end", true);
        final long began = System.nanoTime();
        final int changed =
                server.computeOnServer(
                        minecraftServer ->
                                showPalette(
                                        minecraftServer.getLevel(stage.dimension().level),
                                        prepared.swap()));
        final long swapMs = (System.nanoTime() - began) / 1_000_000L;
        context.waitTicks(SWITCH_ARRIVAL_TICKS);
        waitForServerLight(context, server, stage);
        final BitSet built = settle(context, stage, prepared);
        context.runOnClient(client -> StageCaptionPanel.switchOn(PALETTE_ON));
        // The palette half's status line can be longer than the off one, which would move the panel
        // left; the cut tool takes the smallest edge it is given.
        System.out.println(
                "[DSV] caption panel left edge "
                        + context.computeOnClient(client -> StageCaptionPanel.screenLeft())
                        + " px");
        // Frames of the held pose with the palette and its caption, for the cut to join on.
        context.waitTicks(6);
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
        System.out.println(
                "STAGE_START " + System.currentTimeMillis() + " " + stage.id() + PALETTE_HALF);
        printCaptureDrops(context, stage.id() + PALETTE_HALF, "start", false);
        context.runOnClient(
                client -> {
                    client.level.tickRateManager().setFrozen(false);
                    ShowcaseCamera.resume();
                    ShowcaseCamera.takeLongestFrameGap();
                });
        server.runOnServer(minecraftServer -> minecraftServer.tickRateManager().setFrozen(false));
        timing.resume();
        return built;
    }

    /**
     * What a shot's film looks like: how many frames the client drew, how many of them were new
     * pictures, and how long one picture ever stood still. Also how long each tick took by the
     * clock the film runs on and where the time went: the server's tick and the test's own work
     * between ticks, which the client waits for before its next tick (Fabric's gametest {@code
     * ThreadingImpl}), and garbage collection, which stops the client, the server and the test
     * alike (one JVM).
     *
     * <p>The film is judged by the camera's own motion against the frames the client actually drew,
     * not against its cap or its frame times: a client that draws the same pose twice fills the
     * film with a repeated picture however quickly it draws it, and a client that draws nothing for
     * a while leaves the capture to repeat its last picture. Both show up as one long still; the
     * first also shows up as pictures short of frames.
     */
    private static final class ShotTiming {
        /** Frames a second a film is captured at when the client names no cap of its own. */
        private static final int DEFAULT_FRAME_RATE = 30;

        /**
         * Stills of one picture allowed, in the frames the client drew: two frames of the same
         * picture are one repeat the eye reads as smooth, three are a stutter.
         */
        private static final double STILL_FRAMES = 2.5D;

        /** Of the frames the client drew, this share must show a new picture. */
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

        /**
         * @param frameCap the client's own frame cap ({@code maxFps}); the recorder sets it to the
         *     capture rate, so this is how fast the film's pictures may come
         */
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

        /**
         * Records the tick that just ended and returns the camera's frame, read in the same client
         * task as the frame counters: the test thread blocks until the client has run the task
         * (Fabric's {@code ThreadingImpl.runTaskOnOtherThread} waits on {@code TEST_SEMAPHORE}), so
         * the shot takes one client task a tick instead of two, and three on the ticks that also
         * check the sections.
         */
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

        /** The JVM's time in collector pauses; G1's concurrent cycles run beside the threads. */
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

        /** Adds the half of the shot that the palette swap interrupted, off camera. */
        void half(final ShowcaseCamera.Still still) {
            this.firstHalf = plus(this.firstHalf, still);
        }

        /**
         * The two halves of a shot's film as one: the worst still, the repeats and the pictures.
         */
        private static ShowcaseCamera.Still plus(
                final ShowcaseCamera.Still a, final ShowcaseCamera.Still b) {
            return new ShowcaseCamera.Still(
                    Math.max(a.nanos(), b.nanos()),
                    Math.max(a.longestRepeats(), b.longestRepeats()),
                    a.repeats() + b.repeats(),
                    a.pictures() + b.pictures());
        }

        /** Starts the clock again after a pause the film does not show. */
        void resume() {
            this.returned = 0L;
            this.frames = -1L;
            this.gcMillis = gcMillis();
        }

        /**
         * Prints what the shot's film came to and fails the run when the picture repeats or stands
         * still.
         *
         * @param still {@link ShowcaseCamera#takeStill()}: the longest one picture ever stood
         *     still, the frames that repeated it and the pictures the shot showed
         */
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
            // A long still is a client that drew nothing for a while. The camera follows the frame
            // counter, so the film shows no repeated picture for it: the capture's repeated slots
            // are dropped by the cut, which fails a stage that is short of frames. The still is
            // reported, not failed, so a busy host does not stop a take that cuts clean.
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

        /** What the camera showed at a tick's end: the frame it last drew and whether it waits. */
        record Shown(int frame, boolean holding) {}
    }

    /** The structure and the ground around it, full height. */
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

    /** The living mobs at the stage by type, with bastion mobs that are converting. */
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

    /** The Nether fog the camera sees must be the test mod's, not vanilla's 96 blocks. */
    /** Sets the biome of every chunk column in {@code range} to {@code biome}. */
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
        // The flat Overworld is plains already; nothing to change is fine.
        result.ifRight(
                error -> {
                    if (error.getType() == FillBiomeCommand.ERROR_NO_BIOMES_SET) {
                        return;
                    }
                    throw new AssertionError("Could not fill the biome of " + stage, error);
                });
    }

    private static void assertNetherFog(final ClientGameTestContext context) {
        final float[] fog =
                context.computeOnClient(
                        client -> {
                            final var probe = client.gameRenderer.mainCamera().attributeProbe();
                            return new float[] {
                                probe.getValue(EnvironmentAttributes.FOG_START_DISTANCE, 1.0F),
                                probe.getValue(EnvironmentAttributes.FOG_END_DISTANCE, 1.0F)
                            };
                        });
        System.out.println("[DSV] Nether fog: start=" + fog[0] + " end=" + fog[1]);
        if (fog[1] < FOG_END_NETHER) {
            throw new AssertionError(
                    "The Nether fog ends at " + fog[1] + " blocks, expected " + FOG_END_NETHER);
        }
    }

    /** The section a bit of a section set stands for, for the log. */
    private static String describe(final Region region, final int index) {
        final int sections = region.highestSection() - region.lowestSection() + 1;
        final int depth = region.chunks().depth();
        final int chunkX = region.chunks().minX() + index / (sections * depth);
        final int chunkZ = region.chunks().minZ() + (index / sections) % depth;
        final int section = region.lowestSection() + index % sections;
        return "section " + chunkX + ", " + section + ", " + chunkZ;
    }

    // ------------------------------------------------------------------------------------------
    // What the client has
    // ------------------------------------------------------------------------------------------

    /** Waits until the player is in the stage's dimension with every chunk of the region. */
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

    /**
     * Does what an unfrozen tick does for the tickets that time out. A frozen server never purges
     * them ({@code ServerChunkCache.tick}, lines 311-313 of the 26.3 class: the purge runs only
     * when the game runs normally), so a chunk that the stage's block updates or a chunk's
     * post-processing touched beyond the window (the {@code unknown} ticket of {@code
     * Level.getBlockState}) would stay FULL for as long as the game is frozen.
     */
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
                chunkRange(prepared.occupied(), STAGE_PADDING + PADDING_TICKET_RADIUS);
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

    /** The tickets whose level, plus their distance to the chunk, makes it FULL. */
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

    /** Whether the client holds the chunk's data. */
    private static boolean chunkLoaded(final Minecraft client, final int chunkX, final int chunkZ) {
        return client.level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false)
                != null;
    }

    /** The first column of the padding whose ground block is missing on the client, or null. */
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

    /**
     * Waits until the renderer has nothing queued and the set of built sections has stayed the same
     * for a while, so the next frame is a finished one. Returns that set.
     */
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

    /**
     * The sections of the region the client has built, and those within {@code range} blocks of the
     * camera (the ones a frame can show), one bit each; null while a chunk of the region is not on
     * the client.
     */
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
                    // A section's centre is at most 14 blocks from its farthest corner.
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

    /**
     * The render distance, in chunks, at which every pose sees every chunk of the range inside the
     * loaded circle.
     */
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

    /** Inclusive chunk coordinates. */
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

    /** The chunks of a structure plus its padding, and the sections that hold it and its ground. */
    private record Region(ChunkRange chunks, int lowestSection, int highestSection) {}

    /** Built sections and the sections a frame from the camera can show. */
    private record Snapshot(BitSet compiled, BitSet visible) {}
}
