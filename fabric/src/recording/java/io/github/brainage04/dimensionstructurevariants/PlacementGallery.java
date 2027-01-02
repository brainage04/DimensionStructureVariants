package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.Vec3;

/** Full-frame pairs of natural starts, not /place examples. Only loaded by the client GameTest. */
@SuppressWarnings("UnstableApiUsage")
public final class PlacementGallery {
    private static final int TIMEOUT = 6000;
    private static final String DIRECTORY = System.getenv("DSV_GALLERY_DIR");
    private static volatile GalleryFrame frame;
    private static volatile int radius;

    private PlacementGallery() {}

    public static boolean requested() {
        return DIRECTORY != null && !DIRECTORY.isBlank();
    }

    public static GalleryFrame frame() {
        return frame;
    }

    public static int radius() {
        return radius;
    }

    static void run(final ClientGameTestContext context) {
        final Properties properties = ClientGameTestServers.flatServerProperties();
        properties.setProperty("view-distance", "20");
        properties.setProperty("max-tick-time", "-1");
        final Survey survey = new Survey();
        try {
            ClientGameTestServers.withDedicatedServer(
                    context,
                    properties,
                    "Structure placement gallery",
                    server -> server.runOnServer(survey::plan),
                    server -> survey.photograph(context, server));
        } finally {
            frame = null;
            radius = 0;
        }
    }

    private record Site(
            String name,
            ResourceKey<Level> dimension,
            ResourceKey<Level> plain,
            ChunkPos start,
            BoundingBox bounds,
            int pieces,
            double score,
            GalleryFrame camera) {
        String row(final long seed) {
            return String.join(
                    "\t",
                    this.name,
                    Long.toString(seed),
                    this.dimension.identifier().toString(),
                    Integer.toString(this.start.x()),
                    Integer.toString(this.start.z()),
                    this.bounds.toString(),
                    Integer.toString(this.pieces),
                    Integer.toString(2 * radius + 1),
                    this.camera.toString());
        }
    }

    static final class Survey {
        private final List<Site> sites = new ArrayList<>();
        private final Path directory = Path.of(DIRECTORY).toAbsolutePath();
        private MinecraftServer server;
        private final List<Site> examples = new ArrayList<>();

        void plan(final MinecraftServer source) {
            this.server = source;
            source.getCommands()
                    .performPrefixedCommand(
                            source.createCommandSourceStack().withSuppressedOutput(),
                            // film-setting: compare both versions under the same overhead sun
                            "time set noon");
            DimensionStructureVariantsShowcase.forEachPlacement(this);
            // Include three clear chunks outside the largest piece footprint, accounting for
            // a centre up to half a chunk from the middle of the spectator's chunk.
            final int longest =
                    this.sites.stream().mapToInt(site -> span(site.bounds())).max().orElseThrow();
            radius = Math.ceilDiv(longest, 32) + 3;
            source.getPlayerList().setViewDistance(radius);
            final List<String> rows = new ArrayList<>();
            rows.add(
                    "placement\tseed\tdimension\tstartChunkX\tstartChunkZ\tbounds\tpieces\tsquareChunks\tcamera");
            for (final Site site : this.sites) {
                rows.add(site.row(source.getLevel(site.dimension()).getSeed()));
            }
            try {
                Files.createDirectories(this.directory);
                final Path index = this.directory.resolve("placements.tsv");
                if (Files.exists(index)) {
                    if (!Files.readAllLines(index).equals(rows)) {
                        throw new IllegalStateException(
                                "The seed, layout or camera changed. Choose a new DSV_GALLERY_DIR.");
                    }
                } else {
                    Files.write(index, rows);
                }
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
            DimensionStructureVariants.LOGGER.info(
                    "Gallery: {} placements, longest {} blocks, radius {}",
                    this.sites.size(),
                    longest,
                    radius);
        }

        void find(
                final String variant,
                final ResourceKey<Level> dimension,
                final ResourceKey<Level> plain) {
            final ServerLevel level = this.server.getLevel(dimension);
            final Identifier id = DimensionStructureVariants.of(variant);
            final Holder<Structure> structure =
                    level.registryAccess()
                            .lookupOrThrow(Registries.STRUCTURE)
                            .getOrThrow(ResourceKey.create(Registries.STRUCTURE, id));
            final var placement =
                    (RandomSpreadStructurePlacement)
                            level.getChunkSource()
                                    .getGeneratorState()
                                    .getPlacementsForStructure(structure)
                                    .getFirst();
            final Map<String, Integer> remaining = new TreeMap<>();
            final Map<String, Boolean> multiple = new HashMap<>();
            final Map<String, List<String>> labelsByBiome = new HashMap<>();
            final boolean fortress = variant.equals("fortress_overworld");
            final int total = fortress ? 12 : 4;
            for (final Holder<Biome> biome : structure.value().biomes()) {
                final String biomeName = name(biome);
                final List<StructurePalettes.Palette> options =
                        StructurePalettes.palettes(id, biome);
                multiple.put(biomeName, options.size() > 1);
                final int each = Math.max(1, total / options.size());
                final List<String> labels = new ArrayList<>();
                for (final StructurePalettes.Palette palette : options) {
                    final String label =
                            options.size() == 1 ? biomeName : biomeName + "-" + palette.name();
                    remaining.put(label, each);
                    labels.add(label);
                }
                labelsByBiome.put(biomeName, labels);
            }
            final Map<String, Site> best = new HashMap<>();
            // Walk random-spread cells outwards. Query noise first so rare biomes don't require
            // generating every intervening chunk. Only real STRUCTURE_STARTS can enter the list.
            for (int i = 0; i < (fortress ? 160000 : 6000) && !remaining.isEmpty(); i++) {
                final int ring = (int) Math.ceil((Math.sqrt(i + 1) - 1) / 2);
                final int edge = 2 * ring;
                final int offset = i - (edge - 1) * (edge - 1);
                final int x =
                        offset < edge
                                ? ring
                                : offset < 2 * edge
                                        ? ring + edge - offset
                                        : offset < 3 * edge ? -ring : offset - 3 * edge - ring;
                final int z =
                        offset < edge
                                ? offset - ring
                                : offset < 2 * edge
                                        ? ring
                                        : offset < 3 * edge ? ring + 2 * edge - offset : -ring;
                final ChunkPos pos =
                        placement.getPotentialStructureChunk(
                                level.getSeed(), x * placement.spacing(), z * placement.spacing());
                final String nearby =
                        biome(
                                level,
                                pos.getMiddleBlockPosition(dimension == Level.NETHER ? 129 : 62));
                if (!pending(labelsByBiome, remaining, nearby)) {
                    continue;
                }
                final StructureStart start =
                        level.getChunk(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS)
                                .getStartForStructure(structure.value());
                if (start == null || !start.isValid()) {
                    continue;
                }
                final BlockPos centrePos = start.getBoundingBox().getCenter();
                final Holder<Biome> centreBiome = biomeHolder(level, centrePos);
                final String centre = name(centreBiome);
                if (!pending(labelsByBiome, remaining, centre)) {
                    continue;
                }
                final StructurePalettes.Palette selected =
                        StructurePalettes.palette(id, centreBiome, centrePos.asLong());
                final String label = multiple.get(centre) ? centre + "-" + selected.name() : centre;
                if (!remaining.containsKey(label)) {
                    continue;
                }
                final List<StructurePiece> pieces = start.getPieces();
                final BoundingBox bounds =
                        BoundingBox.encapsulatingBoxes(
                                        pieces.stream()
                                                .map(StructurePiece::getBoundingBox)
                                                .toList())
                                .orElseThrow();
                final double score = fortress ? exposure(level, pieces) : pieces.size();
                final Site previous = best.get(label);
                if (previous == null || previous.score() < score) {
                    best.put(
                            label,
                            new Site(
                                    variant + "-" + label,
                                    dimension,
                                    plain,
                                    pos,
                                    bounds,
                                    pieces.size(),
                                    score,
                                    camera(level, variant, bounds, pieces)));
                }
                remaining.compute(label, (key, count) -> count == 1 ? null : count - 1);
            }
            remaining.keySet().removeAll(best.keySet());
            if (!remaining.isEmpty()) {
                throw new AssertionError(
                        "No natural " + variant + " centers found for " + remaining.keySet());
            }
            final List<Site> ranked =
                    best.values().stream()
                            .sorted(
                                    Comparator.comparingDouble(Site::score)
                                            .reversed()
                                            .thenComparing(Site::name))
                            .toList();
            DimensionStructureVariants.LOGGER.info(
                    "Gallery: {} {} natural placements", variant, ranked.size());
            this.examples.add(ranked.getFirst());
            this.sites.addAll(ranked);
        }

        private static GalleryFrame camera(
                final ServerLevel level,
                final String variant,
                final BoundingBox bounds,
                final List<StructurePiece> pieces) {
            final GalleryFrame view =
                    GalleryFrame.fit(bounds, pieces, variant.startsWith("end_city") ? 32 : 45);
            // Outside the build height, the renderer can lose the roof below an aerial camera.
            if (view.eye().y > level.getMaxY() - 2) {
                return GalleryFrame.fit(bounds, pieces, 22);
            }
            if (!variant.equals("fortress_overworld")) {
                return view;
            }
            // A mountain can reach higher than the entire fortress. Keep the same subject,
            // lift the lens above the terrain and leave all naturally buried pieces buried.
            final var chunks = level.getChunkSource();
            final int surface =
                    chunks.getGenerator()
                            .getBaseHeight(
                                    (int) Math.floor(view.eye().x),
                                    (int) Math.floor(view.eye().z),
                                    Heightmap.Types.WORLD_SURFACE_WG,
                                    level,
                                    chunks.randomState());
            if (view.eye().y >= surface + 12) {
                return view;
            }
            final GalleryFrame steep = GalleryFrame.fit(bounds, pieces, 70);
            final Vec3 direction = Vec3.directionFromRotation(steep.pitch(), steep.yaw());
            final double retreat = Math.max(0, surface + 32 - steep.eye().y) / -direction.y;
            return new GalleryFrame(
                    steep.eye().subtract(direction.scale(retreat)),
                    steep.yaw(),
                    steep.pitch(),
                    steep.centre());
        }

        private static boolean pending(
                final Map<String, List<String>> labelsByBiome,
                final Map<String, Integer> remaining,
                final String biome) {
            final List<String> labels = labelsByBiome.get(biome);
            if (labels == null) {
                return false;
            }
            for (final String label : labels) {
                if (remaining.containsKey(label)) {
                    return true;
                }
            }
            return false;
        }

        private static String name(final Holder<Biome> biome) {
            return biome.unwrapKey().orElseThrow().identifier().getPath();
        }

        private static String biome(final ServerLevel level, final BlockPos pos) {
            return name(biomeHolder(level, pos));
        }

        private static Holder<Biome> biomeHolder(final ServerLevel level, final BlockPos pos) {
            return level.getUncachedNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2);
        }

        private static int span(final BoundingBox box) {
            return Math.max(box.getXSpan(), box.getZSpan());
        }

        // A vanilla fortress chooses Y=48..70 without consulting the surface. Prefer starts
        // where more of the roof emerges; never excavate or move a buried structure.
        private static double exposure(final ServerLevel level, final List<StructurePiece> pieces) {
            final var chunks = level.getChunkSource();
            double total = 0;
            int samples = 0;
            for (int i = 0; i < pieces.size(); i += Math.ceilDiv(pieces.size(), 12)) {
                final BoundingBox box = pieces.get(i).getBoundingBox();
                final BlockPos pos = box.getCenter();
                final int surface =
                        chunks.getGenerator()
                                .getBaseHeight(
                                        pos.getX(),
                                        pos.getZ(),
                                        Heightmap.Types.WORLD_SURFACE_WG,
                                        level,
                                        chunks.randomState());
                total += Math.clamp(box.maxY() + 1 - surface, -8, 10);
                samples++;
            }
            return total / samples + Math.min(pieces.size(), 60) / 40.0;
        }

        void photograph(
                final ClientGameTestContext context, final TestDedicatedServerContext test) {
            final Pattern filter =
                    Pattern.compile(System.getenv().getOrDefault("DSV_GALLERY_FILTER", ".*"));
            context.runOnClient(
                    client -> {
                        // film-setting: keep the same whole square in view from every offset camera
                        client.options.renderDistance().set(radius + 9);
                        // film-setting: match the field of view used to fit the pieces
                        client.options.fov().set(GalleryFrame.FOV);
                        // film-setting: the aerial camera must not intersect a cloud
                        client.options.cloudStatus().set(CloudStatus.OFF);
                        // film-setting: keep the spectator model out of the aerial view
                        client.options.setCameraType(CameraType.FIRST_PERSON);
                        client.options.broadcastOptions();
                    });
            this.sites.removeAll(this.examples);
            this.sites.addAll(0, this.examples);
            for (final Site site : this.sites) {
                if (filter.matcher(site.name()).matches()) {
                    this.take(context, test, site, site.plain(), "before");
                    this.take(context, test, site, site.dimension(), "after");
                }
            }
        }

        private void take(
                final ClientGameTestContext context,
                final TestDedicatedServerContext test,
                final Site site,
                final ResourceKey<Level> dimension,
                final String half) {
            final String name = site.name() + "-" + half;
            final Path destination = this.directory.resolve(name + ".png");
            if (Files.exists(destination)) {
                return;
            }
            final BlockPos centre = site.bounds().getCenter();
            final int x = centre.getX() >> 4;
            final int z = centre.getZ() >> 4;
            DimensionStructureVariants.LOGGER.info("Gallery: {} at {}", name, centre);
            frame = site.camera();
            test.runOnServer(
                    source -> {
                        final var player = source.getPlayerList().getPlayers().getFirst();
                        player.setGameMode(GameType.SPECTATOR);
                        if (site.dimension() == Level.NETHER) {
                            player.addEffect(
                                    new MobEffectInstance(
                                            MobEffects.NIGHT_VISION,
                                            MobEffectInstance.INFINITE_DURATION,
                                            0,
                                            false,
                                            false));
                        } else {
                            player.removeEffect(MobEffects.NIGHT_VISION);
                        }
                        player.setDeltaMovement(Vec3.ZERO);
                        player.teleportTo(
                                source.getLevel(dimension),
                                centre.getX() + 0.5,
                                site.camera().eye().y,
                                centre.getZ() + 0.5,
                                Set.of(),
                                site.camera().yaw(),
                                site.camera().pitch(),
                                true);
                    });
            context.waitFor(
                    client ->
                            client.level != null
                                    && client.level.dimension() == dimension
                                    && client.gui.screen() == null,
                    TIMEOUT);
            context.runOnClient(
                    client -> {
                        // film-setting: don't cull the far side from the offset lens
                        client.options.setServerRenderDistance(radius + 9);
                        // film-setting: keep the Nether roof visible behind tall cities
                        client.smartCull = site.dimension() != Level.NETHER;
                        if (!client.gui.hud.isHidden()) {
                            // film-setting: keep F1 on across dimension changes
                            client.gui.hud.toggle();
                        }
                    });
            ClientGameTestWaits.waitForRegionLoaded(
                    context, x - radius, z - radius, x + radius, z + radius, TIMEOUT);
            if (site.dimension() == Level.NETHER) {
                context.runOnClient(
                        client -> client.levelRenderer.sectionOcclusionGraph().invalidate());
                context.waitFor(
                        client -> {
                            final var lens = client.gameRenderer.mainCamera().getCullFrustum();
                            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                            for (int dx = 1 - radius; dx < radius; dx++) {
                                for (int dz = 1 - radius; dz < radius; dz++) {
                                    pos.set((x + dx) * 16 + 8, 127, (z + dz) * 16 + 8);
                                    if (lens.pointInFrustum(pos.getX(), pos.getY(), pos.getZ())
                                            && !client.levelRenderer.isSectionCompiledAndVisible(
                                                    pos, 0L)) {
                                        return false;
                                    }
                                }
                            }
                            return true;
                        },
                        TIMEOUT);
            }
            ClientGameTestWaits.waitForRenderSettled(context, 4, TIMEOUT);
            context.waitFor(
                    client ->
                            client.gui.hud.isHidden()
                                    && client.gameRenderer
                                                    .mainCamera()
                                                    .position()
                                                    .distanceToSqr(site.camera().eye())
                                            < 0.001,
                    TIMEOUT);
            final Path shot =
                    context.takeScreenshot(
                            TestScreenshotOptions.of(name + "-capturing")
                                    .disableCounterPrefix()
                                    .withSize(1920, 1080)
                                    .withDestinationDir(this.directory));
            try {
                Files.move(shot, destination);
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }
}
