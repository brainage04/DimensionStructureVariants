package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * The showcase film: every variant in the terrain it generates in, first in a dimension that has
 * the same seed but none of the mod's structures, then with them, along the same camera path.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API as unstable.
public final class DimensionStructureVariantsShowcase {
    private static final String FILM_NAMESPACE = "dsv_film";
    private static final ResourceKey<Level> OVERWORLD = dimension("overworld");
    private static final ResourceKey<Level> PLAIN_OVERWORLD = dimension("plain_overworld");
    private static final ResourceKey<Level> PLAIN_NETHER = dimension("plain_nether");
    private static final ResourceKey<Level> PLAIN_END = dimension("plain_end");
    private static final Set<ResourceKey<Level>> PLAIN =
            Set.of(PLAIN_OVERWORLD, PLAIN_NETHER, PLAIN_END);

    private static final int RENDER_DISTANCE = 12;
    private static final int LOAD_TIMEOUT_TICKS = 6000;
    private static final int IDLE_TICKS = 5;
    private static final long SETTLED_TICK_NANOS = 10_000_000L;

    private static final int SEARCH_ORIGINS = 12;
    private static final int SEARCH_RINGS = 4;
    private static final int SEARCH_RADIUS = 40;
    private static final int CAMERA_ANGLES = 16;
    private static final double[] CAMERA_DISTANCES = {1.0D, 0.8D, 0.6D};
    private static final double HALF_FOV = Math.toRadians(35.0D);
    private static final double NEAREST = 28.0D;
    private static final double CLEARANCE = 3.0D;
    private static final double GOOD_VIEW = 0.9D;

    /** Inside the picture at the film's 70 degree lens, clear of its edges. */
    private static final float HALF_WIDTH_DEGREES = 42.0F;

    private static final float HALF_HEIGHT_DEGREES = 28.0F;
    private static final String CITY_WITH_SHIP = "end_city_overworld";
    private static final Identifier SHIP = Identifier.withDefaultNamespace("end_city/ship");

    private static final int PLAIN_TICKS = 34;
    private static final int VARIANT_TICKS = 52;

    /** Frames of {@link CameraPlan} for each tick: a third of the plan's full speed. */
    private static final double FRAMES_PER_TICK = 0.5D;

    private static final List<Scene> SCENES =
            List.of(
                    new Scene(
                            "fortress_overworld",
                            OVERWORLD,
                            PLAIN_OVERWORLD,
                            "The Overworld",
                            "Nether fortress in the Overworld",
                            "Built from the blocks of its biome",
                            1500,
                            100.0D),
                    new Scene(
                            "end_city_overworld",
                            OVERWORLD,
                            PLAIN_OVERWORLD,
                            "An ocean",
                            "End city in the ocean",
                            "Its ship floats beside it",
                            2500,
                            100.0D),
                    new Scene(
                            "bastion_overworld",
                            OVERWORLD,
                            PLAIN_OVERWORLD,
                            "An ocean",
                            "Bastion remnant in the ocean",
                            "It stands on the sea floor",
                            2000,
                            80.0D),
                    new Scene(
                            "village_nether",
                            Level.NETHER,
                            PLAIN_NETHER,
                            "The Nether roof",
                            "Village on the Nether roof",
                            "Nether blocks, and lava instead of water",
                            800,
                            80.0D),
                    new Scene(
                            "end_city_nether",
                            Level.NETHER,
                            PLAIN_NETHER,
                            "The Nether roof",
                            "End city on the Nether roof",
                            "Built from the blocks of its biome",
                            800,
                            80.0D),
                    new Scene(
                            "village_end",
                            Level.END,
                            PLAIN_END,
                            "The outer End",
                            "Village in the End",
                            "End stone, purpur and end rods",
                            2000,
                            80.0D),
                    new Scene(
                            "bastion_end",
                            Level.END,
                            PLAIN_END,
                            "The outer End",
                            "Bastion remnant in the End",
                            "End stone bricks and purpur",
                            2000,
                            80.0D),
                    new Scene(
                            "fortress_end",
                            Level.END,
                            PLAIN_END,
                            "The outer End",
                            "Nether fortress in the End",
                            "End stone bricks down to the last support",
                            2000,
                            100.0D));

    private static final List<CameraPlan.Plan> PATHS = new ArrayList<>();

    static void forEachPlacement(final PlacementGallery.Survey survey) {
        for (final Scene scene : SCENES) {
            survey.find(scene.variant(), scene.dimension(), scene.plain());
        }
    }

    private DimensionStructureVariantsShowcase() {}

    private record Scene(
            String variant,
            ResourceKey<Level> dimension,
            ResourceKey<Level> plain,
            String place,
            String title,
            String subtitle,
            int searchDistance,
            double farthest) {}

    private record Rated(CameraPlan.Plan plan, double seen, BlockPos origin) {}

    public static boolean isPlain(final ResourceKey<Level> level) {
        return PLAIN.contains(level);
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
        for (final Scene scene : SCENES) {
            final Rated best = bestPath(server.getLevel(scene.dimension()), scene);
            DimensionStructureVariants.LOGGER.info("{} {}", scene.variant(), best);
            PATHS.add(best.plan());
        }
    }

    /** Where a picture of this variant sees the most of it. */
    static ShowcaseCamera.Pose viewOf(final ServerLevel level, final String variant) {
        final Scene scene =
                SCENES.stream()
                        .filter(candidate -> candidate.variant().equals(variant))
                        .findFirst()
                        .orElseThrow();
        return bestPath(level, scene).plan().at(0);
    }

    private static Rated bestPath(final ServerLevel level, final Scene scene) {
        final Holder<Structure> structure =
                level.registryAccess()
                        .lookupOrThrow(Registries.STRUCTURE)
                        .getOrThrow(
                                ResourceKey.create(
                                        Registries.STRUCTURE,
                                        DimensionStructureVariants.of(scene.variant())));
        Rated best = null;
        final List<BlockPos> origins = new ArrayList<>();
        for (int search = 0; search < SEARCH_ORIGINS * SEARCH_RINGS; search++) {
            if (search % SEARCH_ORIGINS == 0 && best != null && best.seen() > 0.0D) {
                break;
            }
            final double angle = search * Math.TAU / SEARCH_ORIGINS;
            final int distance = scene.searchDistance() * (1 + search / SEARCH_ORIGINS);
            final var found =
                    level.getChunkSource()
                            .getGenerator()
                            .findNearestMapStructure(
                                    level,
                                    HolderSet.direct(structure),
                                    BlockPos.containing(
                                            Math.cos(angle) * distance,
                                            0.0D,
                                            Math.sin(angle) * distance),
                                    SEARCH_RADIUS,
                                    false);
            if (found == null || origins.contains(found.getFirst())) {
                continue;
            }
            final BlockPos origin = found.getFirst();
            origins.add(origin);
            final StructureStart start =
                    level.getChunk(
                                    origin.getX() >> 4,
                                    origin.getZ() >> 4,
                                    ChunkStatus.STRUCTURE_STARTS)
                            .getStartForStructure(structure.value());
            final List<BoundingBox> required = required(level, scene, start);
            if (scene.variant().equals(CITY_WITH_SHIP) && required.isEmpty()) {
                continue;
            }
            final Rated rated = ratePaths(level, start, required, scene, origin);
            if (best == null || rated.seen() > best.seen()) {
                best = rated;
            }
            if (best.seen() >= GOOD_VIEW) {
                break;
            }
        }
        check(
                best != null && best.seen() > 0.0D,
                "No " + scene.variant() + " can be seen from any camera path");
        return best;
    }

    private static Rated ratePaths(
            final ServerLevel level,
            final StructureStart start,
            final List<BoundingBox> required,
            final Scene scene,
            final BlockPos origin) {
        final BoundingBox box = start.getBoundingBox();
        final List<BoundingBox> pieces =
                start.getPieces().stream().map(StructurePiece::getBoundingBox).toList();
        final Vec3 centre =
                pieces.stream()
                        .map(piece -> AABB.of(piece).getCenter())
                        .reduce(Vec3.ZERO, Vec3::add)
                        .scale(1.0D / pieces.size());
        final double sphere =
                Math.sqrt(
                                Mth.square(box.getXSpan())
                                        + Mth.square(box.getYSpan())
                                        + Mth.square(box.getZSpan()))
                        / 2.0D;
        final double lowest = Math.max(level.getSeaLevel() + CLEARANCE, level.getMinY());
        final List<Rated> rated = new ArrayList<>();
        for (final double share : CAMERA_DISTANCES) {
            final double distance =
                    Math.clamp(
                            CameraPlan.framingRadius(sphere, HALF_FOV) * share,
                            NEAREST,
                            scene.farthest());
            for (int step = 0; step < CAMERA_ANGLES; step++) {
                final CameraPlan.Plan plan =
                        CameraPlan.Plan.of(
                                centre.x,
                                centre.y,
                                centre.z,
                                distance,
                                lowest,
                                level.getMaxY(),
                                step * Math.TAU / CAMERA_ANGLES);
                double seen = 1.0D;
                for (int tick = 0; tick <= VARIANT_TICKS; tick += VARIANT_TICKS / 4) {
                    final ShowcaseCamera.Pose pose = plan.at(tick * FRAMES_PER_TICK);
                    seen = Math.min(seen, seen(level, pose, pieces));
                    if (!required.isEmpty() && seen(level, pose, required) < 1.0D) {
                        seen = 0.0D;
                    }
                }
                rated.add(new Rated(plan, seen, origin));
            }
        }
        return rated.stream().max(Comparator.comparingDouble(Rated::seen)).orElseThrow();
    }

    private static boolean isSeen(
            final ServerLevel level,
            final ShowcaseCamera.Pose pose,
            final Vec3 eye,
            final BoundingBox piece) {
        final Vec3 target = AABB.of(piece).getCenter();
        final Vec3 sight = target.subtract(eye);
        final double yaw = Math.toDegrees(Math.atan2(sight.z, sight.x)) - 90.0D;
        final double pitch = -Math.toDegrees(Math.atan2(sight.y, sight.horizontalDistance()));
        if (Math.abs(Mth.wrapDegrees(yaw - pose.yaw())) > HALF_WIDTH_DEGREES
                || Math.abs(pitch - pose.pitch()) > HALF_HEIGHT_DEGREES) {
            return false;
        }
        final BlockHitResult hit =
                level.clip(
                        new ClipContext(
                                eye,
                                target,
                                ClipContext.Block.VISUAL,
                                ClipContext.Fluid.ANY,
                                CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || piece.isInside(hit.getBlockPos());
    }

    /** The pieces that must be in the picture whatever else is: the ship of the city at sea. */
    private static List<BoundingBox> required(
            final ServerLevel level, final Scene scene, final StructureStart start) {
        if (!scene.variant().equals(CITY_WITH_SHIP)) {
            return List.of();
        }
        final StructureTemplate ship = level.getStructureTemplateManager().getOrCreate(SHIP);
        return start.getPieces().stream()
                .filter(
                        piece ->
                                piece instanceof TemplateStructurePiece template
                                        && template.template() == ship)
                .map(StructurePiece::getBoundingBox)
                .toList();
    }

    /** The share of the structure's pieces that nothing in front of them hides. */
    private static double seen(
            final ServerLevel level,
            final ShowcaseCamera.Pose pose,
            final List<BoundingBox> pieces) {
        final Vec3 eye = new Vec3(pose.x(), pose.y(), pose.z());
        if (!level.noBlockCollision(null, AABB.ofSize(eye, CLEARANCE, CLEARANCE, CLEARANCE))
                || !level.getFluidState(BlockPos.containing(eye)).isEmpty()) {
            return 0.0D;
        }
        int clear = 0;
        for (final BoundingBox piece : pieces) {
            if (isSeen(level, pose, eye, piece)) {
                clear++;
            }
        }
        return clear / (double) pieces.size();
    }

    public static void film(
            final ClientGameTestContext context, final TestDedicatedServerContext server) {
        ClientGameTestStages.allowSettingForTake(
                context, "renderDistance", "a whole fortress needs this distance to fit");
        context.runOnClient(
                client -> {
                    client.options.renderDistance().set(RENDER_DISTANCE);
                    // The server sends chunks only out to the distance the client last told it.
                    client.options.broadcastOptions();
                });
        for (int index = 0; index < SCENES.size(); index++) {
            final Scene scene = SCENES.get(index);
            final CameraPlan.Plan path = PATHS.get(index);
            shoot(
                    context,
                    server,
                    scene.plain(),
                    path,
                    PLAIN_TICKS,
                    index > 0,
                    "dimensionstructurevariants." + scene.variant() + "_without",
                    scene.place(),
                    "Without the mod");
            shoot(
                    context,
                    server,
                    scene.dimension(),
                    path,
                    VARIANT_TICKS,
                    false,
                    "dimensionstructurevariants." + scene.variant(),
                    scene.title(),
                    scene.subtitle());
        }
    }

    private static void shoot(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final ResourceKey<Level> dimension,
            final CameraPlan.Plan path,
            final int ticks,
            final boolean newLocation,
            final String id,
            final String title,
            final String subtitle) {
        arrive(context, server, dimension, path.at(0));
        ClientGameTestStages.markStage(id);
        ClientGameTestStages.allowTurn(
                context, "The matching orbits show the terrain with and without the structure.");
        if (newLocation) {
            ClientGameTestStages.allowNewStart(
                    context, "Each structure generates at a different location.");
        }
        ClientGameTestRecorder.showStep(context, id, title, subtitle);
        for (int tick = 1; tick <= ticks; tick++) {
            move(context, path.at(tick * FRAMES_PER_TICK));
            context.waitTick();
        }
        ClientGameTestStages.endStage(context, id);
    }

    /** Flies the player to the next point. The game draws the frames between two ticks itself. */
    private static void move(final ClientGameTestContext context, final ShowcaseCamera.Pose pose) {
        context.runOnClient(
                client -> {
                    final var player = client.player;
                    player.setPos(pose.x(), pose.y() - player.getEyeHeight(), pose.z());
                    player.setYRot(
                            player.getYRot() + Mth.wrapDegrees(pose.yaw() - player.getYRot()));
                    player.setXRot(pose.pitch());
                    player.setDeltaMovement(Vec3.ZERO);
                });
    }

    private static void arrive(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final ResourceKey<Level> dimension,
            final ShowcaseCamera.Pose pose) {
        server.runOnServer(
                s -> {
                    final ServerPlayer player = player(s);
                    player.setGameMode(GameType.CREATIVE);
                    player.setDeltaMovement(Vec3.ZERO);
                    player.teleportTo(
                            s.getLevel(dimension),
                            pose.x(),
                            pose.y() - player.getEyeHeight(),
                            pose.z(),
                            Set.of(),
                            pose.yaw(),
                            pose.pitch(),
                            true);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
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
        context.waitTicks(2);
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
