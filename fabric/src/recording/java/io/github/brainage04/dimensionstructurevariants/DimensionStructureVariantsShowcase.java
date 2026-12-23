package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.recording.OrbitCamera;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * The showcase film: one camera circles every variant without stopping. A variant's first place is
 * shown without the mod, then the variant stands in it and the turn goes on through its biomes.
 */
@SuppressWarnings("UnstableApiUsage")
public final class DimensionStructureVariantsShowcase {
    private static final String FILM_NAMESPACE = "dsv_film";
    private static final ResourceKey<Level> PLAIN_OVERWORLD = dimension("plain_overworld");
    private static final ResourceKey<Level> PLAIN_NETHER = dimension("plain_nether");
    private static final ResourceKey<Level> PLAIN_END = dimension("plain_end");

    private static final int RENDER_DISTANCE = 20;

    /** Fog hides the hard edge of the loaded world. Off, the film needs no other change. */
    public static final boolean EDGE_FOG = true;

    /** Every structure stands nearer to the camera than this, in clear air. */
    public static final float CLEAR_DISTANCE = (RENDER_DISTANCE - 5) * 16.0F;

    public static final float WORLD_EDGE = (RENDER_DISTANCE - 1) * 16.0F;

    private static final int LOAD_TIMEOUT_TICKS = 6000;
    private static final int IDLE_TICKS = 5;
    private static final long SETTLED_TICK_NANOS = 10_000_000L;

    /** Variants stand only in the first chunks of each period, with nothing generated between. */
    private static final int PERIOD_CHUNKS = 96;

    private static final int GROUP_CHUNKS = 36;

    private static final int SEARCHED_CHUNKS = 3000;

    /** Past the End's main island and the void around it. */
    private static final int NEAREST_CHUNKS = 80;

    private static final int NETHER_ROOF = 128;
    private static final int RATED_PLACES = 8;
    private static final int CANDIDATES = 150;
    private static final int GROUND_SAMPLES = 5;

    /** A block of ground above the sea weighs as much as this many blocks of distance. */
    private static final double BURIED_COST = 3.0D;

    private static final int CAMERA_ANGLES = 12;
    private static final int CHECKED_POSES = 5;
    private static final double NEAREST = 28.0D;
    private static final double FARTHEST = 140.0D;
    private static final int FIT_STEPS = 10;
    private static final double CLEARANCE = 3.0D;
    private static final double GOOD_VIEW = 0.85D;

    /** The film's 70 degree lens at 16:9, and how much of the picture a structure may fill. */
    private static final double HALF_HEIGHT = Math.tan(Math.toRadians(35.0D)) * 0.85D;

    private static final double HALF_WIDTH = Math.tan(Math.toRadians(35.0D)) * 16.0D / 9.0D * 0.9D;

    private static final Identifier SHIP = Identifier.withDefaultNamespace("end_city/ship");

    private static final int WITHOUT_TICKS = 30;
    private static final int WITH_TICKS = 70;

    /** The camera already turns when a shot starts, so no cut catches it at rest. */
    private static final int LEAD_TICKS = 4;

    private static final int SWEEP_TICKS = 5;

    private static final List<Scene> SCENES =
            List.of(
                    new Scene(
                            "fortress_overworld",
                            PLAIN_OVERWORLD,
                            Biomes.DESERT,
                            "Nether fortress in the Overworld",
                            "Desert: sandstone"),
                    new Scene(
                            "fortress_overworld",
                            PLAIN_OVERWORLD,
                            Biomes.BADLANDS,
                            "Nether fortress in the Overworld",
                            "Badlands"),
                    new Scene(
                            "fortress_overworld",
                            PLAIN_OVERWORLD,
                            Biomes.SNOWY_PLAINS,
                            "Nether fortress in the Overworld",
                            "Snowy plains: packed ice"),
                    new Scene(
                            "end_city_overworld",
                            PLAIN_OVERWORLD,
                            Biomes.OCEAN,
                            "End city in the Overworld",
                            "Ocean: prismarine, and its ship floats"),
                    new Scene(
                            "bastion_overworld",
                            PLAIN_OVERWORLD,
                            Biomes.OCEAN,
                            "Bastion remnant in the Overworld",
                            "Ocean: prismarine, on the sea floor"),
                    new Scene(
                            "bastion_overworld",
                            PLAIN_OVERWORLD,
                            Biomes.WARM_OCEAN,
                            "Bastion remnant in the Overworld",
                            "Warm ocean: sandstone and coral"),
                    new Scene(
                            "village_nether",
                            PLAIN_NETHER,
                            Biomes.CRIMSON_FOREST,
                            "Plains village in the Nether",
                            "Crimson forest"),
                    new Scene(
                            "village_nether",
                            PLAIN_NETHER,
                            Biomes.WARPED_FOREST,
                            "Plains village in the Nether",
                            "Warped forest"),
                    new Scene(
                            "end_city_nether",
                            PLAIN_NETHER,
                            Biomes.WARPED_FOREST,
                            "End city in the Nether",
                            "Warped forest"),
                    new Scene(
                            "end_city_nether",
                            PLAIN_NETHER,
                            Biomes.SOUL_SAND_VALLEY,
                            "End city in the Nether",
                            "Soul sand valley"),
                    new Scene(
                            "village_end",
                            PLAIN_END,
                            Biomes.END_HIGHLANDS,
                            "Plains village in the End",
                            "End stone, purpur and end rods"),
                    new Scene(
                            "bastion_end",
                            PLAIN_END,
                            Biomes.END_HIGHLANDS,
                            "Bastion remnant in the End",
                            "End stone bricks and purpur"),
                    new Scene(
                            "fortress_end",
                            PLAIN_END,
                            Biomes.END_HIGHLANDS,
                            "Nether fortress in the End",
                            "End stone bricks"));

    private static final List<Rated> PLACES = new ArrayList<>();

    private DimensionStructureVariantsShowcase() {}

    private record Scene(
            String variant,
            ResourceKey<Level> plain,
            ResourceKey<Biome> biome,
            String title,
            String subtitle) {
        ResourceKey<Level> dimension() {
            return DimensionStructureVariantsShowcase.dimension(this.variant);
        }

        String id() {
            return "dimensionstructurevariants."
                    + this.variant
                    + "_"
                    + this.biome.identifier().getPath();
        }
    }

    private record Place(StructureStart start, List<BoundingBox> pieces, List<BoundingBox> ships, double cost) {}

    private record Rated(CameraPlan.@Nullable Plan plan, double seen) {
        /** Prefers the closer of two orbits that show the structure equally well. */
        double score() {
            return this.plan == null ? 0.0D : Math.min(this.seen, GOOD_VIEW) - this.plan.radius() / 1000.0D;
        }
    }

    private static final Rated NOTHING = new Rated(null, 0.0D);

    public static boolean generates(
            final ResourceKey<Level> level,
            final Holder<Structure> structure,
            final ChunkPos chunk) {
        return !level.identifier().getNamespace().equals(FILM_NAMESPACE)
                || structure.is(DimensionStructureVariants.of(level.identifier().getPath()))
                        && Math.floorMod(chunk.x(), PERIOD_CHUNKS) < GROUP_CHUNKS
                        && Math.floorMod(chunk.z(), PERIOD_CHUNKS) < GROUP_CHUNKS;
    }

    public static Properties serverProperties(final Properties properties) {
        properties.setProperty("view-distance", Integer.toString(RENDER_DISTANCE));
        properties.setProperty("max-tick-time", "-1");
        return properties;
    }

    /** Chooses a place and a camera path for every scene, before the client joins. */
    public static void findPlaces(final MinecraftServer server) {
        // film-setting: the sun stands high in every Overworld shot
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
        for (int index = 0; index < SCENES.size(); index++) {
            final Scene scene = SCENES.get(index);
            final int ticks = isFirst(index) ? WITHOUT_TICKS + WITH_TICKS : WITH_TICKS;
            final Rated best = bestPlace(server.getLevel(scene.dimension()), scene, ticks);
            System.out.println("[DSV] " + scene.id() + " " + best);
            PLACES.add(best);
        }
    }

    private static boolean isFirst(final int index) {
        return index == 0 || !SCENES.get(index).variant().equals(SCENES.get(index - 1).variant());
    }

    private static Rated bestPlace(final ServerLevel level, final Scene scene, final int ticks) {
        final Holder<Structure> structure =
                level.registryAccess()
                        .lookupOrThrow(Registries.STRUCTURE)
                        .getOrThrow(ResourceKey.create(Registries.STRUCTURE, DimensionStructureVariants.of(scene.variant())));
        final List<Place> places =
                candidates(level, structure, scene.biome()).stream()
                        .map(chunk -> place(level, structure, scene, chunk, ticks))
                        .filter(Objects::nonNull)
                        .sorted(Comparator.comparingDouble(Place::cost))
                        .toList();
        System.out.println("[DSV] " + scene.id() + " has " + places.size() + " places");
        final Rated best =
                places.stream()
                        .filter(place -> isAlone(level, structure, place.start().getChunkPos()))
                        .limit(RATED_PLACES)
                        .map(place -> ratePaths(level, place, ticks))
                        .peek(rated -> System.out.println("[DSV] rated " + rated))
                        .reduce(NOTHING, (first, next) -> next.score() > first.score() ? next : first);
        check(best.seen() >= GOOD_VIEW, "No " + scene.id() + " can be seen well: " + best);
        return best;
    }

    /** A place as far as its layout tells, before any of its terrain is generated. */
    private static Place place(
            final ServerLevel level, final Holder<Structure> structure, final Scene scene, final ChunkPos chunk, final int ticks) {
        final StructureStart start = start(level, structure, chunk);
        if (start == null
                || !start.isValid()
                || !biomeAt(level, start.getBoundingBox().getCenter()).is(scene.biome())) {
            return null;
        }
        final List<BoundingBox> ships = ships(level, start);
        if (scene.variant().equals("end_city_overworld") && ships.isEmpty()) {
            return null;
        }
        final List<BoundingBox> pieces = start.getPieces().stream().map(StructurePiece::getBoundingBox).toList();
        final double closest =
                IntStream.range(0, CAMERA_ANGLES)
                        .mapToObj(step -> fit(level, pieces, start.getBoundingBox(), step, ticks))
                        .filter(Objects::nonNull)
                        .mapToDouble(CameraPlan.Plan::radius)
                        .min()
                        .orElse(Double.NaN);
        return Double.isNaN(closest)
                ? null
                : new Place(start, pieces, ships, closest + BURIED_COST * groundAboveSea(level, start.getBoundingBox()));
    }

    private static double groundAboveSea(final ServerLevel level, final BoundingBox box) {
        if (!level.dimension().identifier().getPath().endsWith("_overworld")) {
            return 0.0D;
        }
        double sum = 0.0D;
        for (int x = 0; x < GROUND_SAMPLES; x++) {
            for (int z = 0; z < GROUND_SAMPLES; z++) {
                sum +=
                        level.getChunkSource()
                                .getGenerator()
                                .getBaseHeight(
                                        box.minX() + x * box.getXSpan() / (GROUND_SAMPLES - 1),
                                        box.minZ() + z * box.getZSpan() / (GROUND_SAMPLES - 1),
                                        Heightmap.Types.WORLD_SURFACE_WG,
                                        level,
                                        level.getChunkSource().randomState());
            }
        }
        return sum / (GROUND_SAMPLES * GROUND_SAMPLES) - level.getSeaLevel();
    }

    /** The chunks in this biome where the variant's placement would try it, from the centre out. */
    private static List<ChunkPos> candidates(
            final ServerLevel level,
            final Holder<Structure> structure,
            final ResourceKey<Biome> biome) {
        final RandomSpreadStructurePlacement placement =
                (RandomSpreadStructurePlacement)
                        level.getChunkSource()
                                .getGeneratorState()
                                .getPlacementsForStructure(structure)
                                .getFirst();
        final int reach = SEARCHED_CHUNKS / placement.spacing();
        final int height =
                level.dimension().identifier().getPath().endsWith("_nether")
                        ? NETHER_ROOF
                        : level.getSeaLevel();
        return ChunkPos.rangeClosed(new ChunkPos(0, 0), reach)
                .map(
                        region ->
                                placement.getPotentialStructureChunk(
                                        level.getSeed(),
                                        region.x() * placement.spacing(),
                                        region.z() * placement.spacing()))
                .filter(
                        chunk ->
                                generates(level.dimension(), structure, chunk)
                                        && chunk.getChessboardDistance(new ChunkPos(0, 0))
                                                >= NEAREST_CHUNKS)
                .filter(chunk -> biomeAt(level, chunk.getMiddleBlockPosition(height)).is(biome))
                .sorted(
                        Comparator.comparingInt(
                                chunk -> chunk.getChessboardDistance(new ChunkPos(0, 0))))
                .limit(CANDIDATES)
                .toList();
    }

    private static StructureStart start(
            final ServerLevel level, final Holder<Structure> structure, final ChunkPos chunk) {
        return level.getChunk(chunk.x(), chunk.z(), ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(structure.value());
    }

    private static Holder<Biome> biomeAt(final ServerLevel level, final BlockPos pos) {
        return level.getUncachedNoiseBiome(
                QuartPos.fromBlock(pos.getX()),
                QuartPos.fromBlock(pos.getY()),
                QuartPos.fromBlock(pos.getZ()));
    }

    /** Whether no other structure stands within the film's view of this one. */
    private static boolean isAlone(
            final ServerLevel level, final Holder<Structure> structure, final ChunkPos centre) {
        return ChunkPos.rangeClosed(centre, RENDER_DISTANCE + 8)
                .filter(
                        chunk ->
                                !chunk.equals(centre)
                                        && generates(level.dimension(), structure, chunk))
                .noneMatch(
                        chunk -> {
                            final StructureStart start = start(level, structure, chunk);
                            return start != null && start.isValid();
                        });
    }

    private static Rated ratePaths(final ServerLevel level, final Place place, final int ticks) {
        Rated best = NOTHING;
        for (int step = 0; step < CAMERA_ANGLES; step++) {
            final CameraPlan.Plan plan = fit(level, place.pieces(), place.start().getBoundingBox(), step, ticks);
            if (plan == null) {
                continue;
            }
            double seen = 1.0D;
            for (int check = 0; check < CHECKED_POSES && seen > 0.0D; check++) {
                final ShowcaseCamera.Pose pose = checkedPose(plan, check, ticks);
                seen = Math.min(seen, seen(level, pose, place.pieces(), place.pieces()));
                if (!place.ships().isEmpty() && seen(level, pose, place.ships(), place.ships()) < 1.0D) {
                    seen = 0.0D;
                }
            }
            final Rated rated = new Rated(plan, seen);
            if (rated.score() > best.score()) {
                best = rated;
            }
        }
        return best;
    }

    private static ShowcaseCamera.Pose checkedPose(
            final CameraPlan.Plan plan, final int check, final int ticks) {
        return plan.at(check * ticks / (CHECKED_POSES - 1.0D) * OrbitCamera.FRAMES_PER_TICK);
    }

    /** The closest orbit that keeps every piece in the picture and in clear air, if there is one. */
    private static CameraPlan.Plan fit(
            final ServerLevel level,
            final List<BoundingBox> pieces,
            final BoundingBox box,
            final int angleStep,
            final int ticks) {
        final Vec3 centre = AABB.of(box).getCenter();
        final double lowest = Math.max(level.getSeaLevel(), level.getMinY()) + CLEARANCE;
        final double angle = angleStep * Math.TAU / CAMERA_ANGLES;
        double near = NEAREST;
        double far = FARTHEST;
        CameraPlan.Plan fitting = null;
        for (int step = 0; step < FIT_STEPS; step++) {
            final double distance = step == 0 ? far : (near + far) / 2.0D;
            final CameraPlan.Plan plan =
                    CameraPlan.Plan.of(
                            centre.x, centre.y, centre.z, distance, lowest, level.getMaxY(), angle);
            boolean fits = true;
            for (int check = 0; check < CHECKED_POSES && fits; check++) {
                final ShowcaseCamera.Pose pose = checkedPose(plan, check, ticks);
                fits = pieces.stream().allMatch(piece -> isFramed(pose, piece));
            }
            if (fits) {
                fitting = plan;
                far = distance;
            } else if (step == 0) {
                return null;
            } else {
                near = distance;
            }
        }
        return fitting;
    }

    private static boolean isFramed(final ShowcaseCamera.Pose pose, final BoundingBox piece) {
        for (int corner = 0; corner < 8; corner++) {
            final Vec3 sight =
                    new Vec3(
                                    (corner & 1) == 0 ? piece.minX() : piece.maxX() + 1.0D,
                                    (corner & 2) == 0 ? piece.minY() : piece.maxY() + 1.0D,
                                    (corner & 4) == 0 ? piece.minZ() : piece.maxZ() + 1.0D)
                            .subtract(pose.x(), pose.y(), pose.z());
            final Vec3 forward = Vec3.directionFromRotation(pose.pitch(), pose.yaw());
            final Vec3 right = Vec3.directionFromRotation(0.0F, pose.yaw() + 90.0F);
            final double depth = sight.dot(forward);
            if (depth <= 0.0D
                    || sight.length() > CLEAR_DISTANCE
                    || Math.abs(sight.dot(right)) > depth * HALF_WIDTH
                    || Math.abs(sight.dot(right.cross(forward))) > depth * HALF_HEIGHT) {
                return false;
            }
        }
        return true;
    }

    private static List<BoundingBox> ships(final ServerLevel level, final StructureStart start) {
        final StructureTemplate ship = level.getStructureTemplateManager().getOrCreate(SHIP);
        return start.getPieces().stream()
                .filter(
                        piece ->
                                piece instanceof TemplateStructurePiece template
                                        && template.template() == ship)
                .map(StructurePiece::getBoundingBox)
                .toList();
    }

    /** The share of these pieces that the terrain does not hide. The structure may hide itself. */
    private static double seen(
            final ServerLevel level,
            final ShowcaseCamera.Pose pose,
            final List<BoundingBox> pieces,
            final List<BoundingBox> structure) {
        final Vec3 eye = new Vec3(pose.x(), pose.y(), pose.z());
        if (!level.noBlockCollision(null, AABB.ofSize(eye, CLEARANCE, CLEARANCE, CLEARANCE))
                || !level.getFluidState(BlockPos.containing(eye)).isEmpty()) {
            return 0.0D;
        }
        return pieces.stream().filter(piece -> isSeen(level, eye, piece, structure)).count()
                / (double) pieces.size();
    }

    private static boolean isSeen(
            final ServerLevel level,
            final Vec3 eye,
            final BoundingBox piece,
            final List<BoundingBox> structure) {
        final BlockHitResult hit =
                level.clip(
                        new ClipContext(
                                eye,
                                AABB.of(piece).getCenter(),
                                ClipContext.Block.VISUAL,
                                ClipContext.Fluid.NONE,
                                CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS
                || structure.stream().anyMatch(part -> part.isInside(hit.getBlockPos()));
    }

    public static void film(
            final ClientGameTestContext context, final TestDedicatedServerContext server) {
        ClientGameTestStages.allowSettingForTake(
                context, "renderDistance", "the world has to reach past a whole fortress");
        ClientGameTestStages.allowSettingForTake(
                context, "cloudStatus", "clouds drift between two shots that join without a jump");
        ClientGameTestRecorder.setScenicView(context, true);
        context.runOnClient(
                client -> {
                    client.options.cloudStatus().set(CloudStatus.OFF);
                    client.options.renderDistance().set(RENDER_DISTANCE);
                    // The server sends chunks only out to the distance the client last told it.
                    client.options.broadcastOptions();
                });
        for (int index = 0; index < SCENES.size(); index++) {
            final Scene scene = SCENES.get(index);
            final CameraPlan.Plan path = PLACES.get(index).plan();
            int tick = 0;
            if (isFirst(index)) {
                tick =
                        shoot(
                                context,
                                server,
                                scene.plain(),
                                path,
                                tick,
                                WITHOUT_TICKS,
                                scene.id() + "_without",
                                scene.title(),
                                "Without the mod");
            }
            shoot(
                    context,
                    server,
                    scene.dimension(),
                    path,
                    tick,
                    WITH_TICKS,
                    scene.id(),
                    scene.title(),
                    scene.subtitle());
        }
    }

    /** Films the path from a tick on, and returns the tick at which the next shot takes over. */
    private static int shoot(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final ResourceKey<Level> dimension,
            final CameraPlan.Plan path,
            final int from,
            final int ticks,
            final String id,
            final String title,
            final String subtitle) {
        arrive(context, server, dimension, path);
        for (int tick = from - LEAD_TICKS;
                tick < from + ticks + 2 * SWEEP_TICKS;
                tick += SWEEP_TICKS) {
            final int at = tick;
            context.runOnClient(_ -> OrbitCamera.hold(path, at));
            ClientGameTestWaits.waitForRenderSettled(context, IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        }
        context.runOnClient(
                _ -> {
                    OrbitCamera.hold(path, from - LEAD_TICKS);
                    OrbitCamera.turn();
                });
        context.waitTicks(LEAD_TICKS);
        ClientGameTestStages.markStage(id);
        ClientGameTestRecorder.showStep(context, id, title, subtitle);
        context.waitFor(_ -> OrbitCamera.tick() >= from + ticks);
        ClientGameTestStages.endStage(context, id, 0);
        final int end = context.computeOnClient(_ -> OrbitCamera.tick());
        context.waitTicks(LEAD_TICKS);
        return end;
    }

    /** Stands the unseen player at the centre of the orbit, so that the loaded world stays put. */
    private static void arrive(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final ResourceKey<Level> dimension,
            final CameraPlan.Plan path) {
        context.runOnClient(_ -> OrbitCamera.hold(path, 0));
        server.runOnServer(
                s -> {
                    final ServerPlayer player = player(s);
                    player.setGameMode(GameType.SPECTATOR);
                    player.addEffect(
                            new MobEffectInstance(
                                    MobEffects.NIGHT_VISION,
                                    MobEffectInstance.INFINITE_DURATION,
                                    0,
                                    false,
                                    false,
                                    false));
                    player.setDeltaMovement(Vec3.ZERO);
                    player.teleportTo(
                            s.getLevel(dimension),
                            path.centreX(),
                            path.startY(),
                            path.centreZ(),
                            Set.of(),
                            0.0F,
                            0.0F,
                            true);
                });
        context.waitFor(
                client ->
                        client.level != null
                                && client.level.dimension() == dimension
                                && client.gui.screen() == null,
                LOAD_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForWholeView(context, IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForServer(
                context,
                server,
                s -> s.getAverageTickTimeNanos() < SETTLED_TICK_NANOS,
                LOAD_TIMEOUT_TICKS,
                "the server to finish generating the view");
        ClientGameTestCommands.clearChat(context);
    }

    private static ResourceKey<Level> dimension(final String path) {
        return ResourceKey.create(
                Registries.DIMENSION, Identifier.fromNamespaceAndPath(FILM_NAMESPACE, path));
    }

    private static ServerPlayer player(final MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
