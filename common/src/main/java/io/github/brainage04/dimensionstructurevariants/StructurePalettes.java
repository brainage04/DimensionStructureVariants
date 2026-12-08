package io.github.brainage04.dimensionstructurevariants;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;

/**
 * Block substitution for the variants, one palette per structure and biome.
 *
 * <p>The tables live in {@code dimensionstructurevariants/palettes.json}, bundled in the mod's jar:
 * a role set maps the blocks a vanilla structure places to roles, a palette gives each role the
 * block of the biome it stands in, and a structure names the palette each of its biomes uses and a
 * default palette for every other biome. A role may name several blocks with weights; the block at
 * a position is then picked from the position alone, so a structure looks the same every time the
 * world generates it. Every target is a vanilla block, so a client needs neither this mod nor a
 * resource pack.
 */
public final class StructurePalettes {
    private static final String DATA = "/" + DimensionStructureVariants.MOD_ID + "/palettes.json";
    private static final ThreadLocal<SurfaceWrites> SURFACE_WRITES = new ThreadLocal<>();
    private static final ThreadLocal<SurfaceWrites> IDLE_SURFACE_WRITES =
            ThreadLocal.withInitial(() -> new SurfaceWrites(true));
    private static final ThreadLocal<Boolean> ROOF_TEMPLATE = new ThreadLocal<>();

    private static final ThreadLocal<Palette> ACTIVE = new ThreadLocal<>();

    /**
     * The piece being placed, so a palette can give one role a different block in the pieces it
     * names. Set around a piece's own placement, and null outside one.
     */
    private static final ThreadLocal<Identifier> PIECE = new ThreadLocal<>();

    private static final Map<String, Palette> COMPILED = new ConcurrentHashMap<>();
    private static volatile Data data;

    private StructurePalettes() {}

    /**
     * The palette of a structure start at {@code pos}, or null when the structure keeps its vanilla
     * blocks. The position picks the biome; the start's own centre is the natural choice.
     */
    public static @Nullable Palette palette(
            final WorldGenLevel level, final Structure structure, final BlockPos pos) {
        final Identifier id =
                level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure);
        if (id == null || !id.getNamespace().equals(DimensionStructureVariants.MOD_ID)) {
            return null;
        }
        return palette(id, biome(level, pos));
    }

    /**
     * The biome at {@code pos}. During natural generation the level is a {@code WorldGenRegion},
     * which throws for a chunk more than one chunk from the one it decorates ({@code
     * WorldGenRegion.java:131-158}), so there the biome comes from the generator's biome source:
     * the noise biome a newly generated chunk stores ({@code ChunkGenerator.java:134-150}), except
     * where the chunk is blended with chunks from before 1.18 ({@code
     * NoiseBasedChunkGenerator.java:94-97}). Placed through a server level ({@code /place}, the
     * GameTests, the film), the chunk's stored biome counts, so a biome filled before placement
     * picks the palette.
     */
    private static Holder<Biome> biome(final WorldGenLevel level, final BlockPos pos) {
        final int x = QuartPos.fromBlock(pos.getX());
        final int y = QuartPos.fromBlock(pos.getY());
        final int z = QuartPos.fromBlock(pos.getZ());
        return level instanceof ServerLevel
                ? level.getNoiseBiome(x, y, z)
                : level.getUncachedNoiseBiome(x, y, z);
    }

    /**
     * The palette of variant {@code id} in {@code biome}, or null when {@code id} is no variant.
     */
    public static @Nullable Palette palette(final Identifier id, final Holder<Biome> biome) {
        if (!id.getNamespace().equals(DimensionStructureVariants.MOD_ID)) {
            return null;
        }
        final Rules rules = data().structures.get(id.getPath());
        if (rules == null) {
            return null;
        }
        final String palette = rules.paletteFor(biome);
        return COMPILED.computeIfAbsent(
                id.getPath() + "|" + palette,
                key -> compile(rules.roles(), palette, rules.biomeMonsters()));
    }

    /**
     * Whether a rule of variant {@code id} names {@code biome}, so that it does not fall back to
     * the variant's default palette there.
     */
    public static boolean hasRule(final Identifier id, final Holder<Biome> biome) {
        if (!id.getNamespace().equals(DimensionStructureVariants.MOD_ID)) {
            return false;
        }
        final Rules rules = data().structures.get(id.getPath());
        return rules != null && rules.ruleFor(biome) != null;
    }

    /** Makes {@code palette} the active one and returns the palette the caller must restore. */
    public static @Nullable Palette push(@Nullable final Palette palette) {
        final Palette previous = ACTIVE.get();
        restore(palette);
        return previous;
    }

    public static void restore(@Nullable final Palette palette) {
        if (palette == null) {
            ACTIVE.remove();
        } else {
            ACTIVE.set(palette);
        }
    }

    /** The palette of the variant being placed, or null outside a variant's placement. */
    public static @Nullable Palette active() {
        return ACTIVE.get();
    }

    /**
     * The loot table a chest written during a variant's placement carries in place of {@code
     * table}: the active palette's own, or {@code table} where the palette names none or the chest
     * has no table.
     */
    public static @Nullable ResourceKey<LootTable> lootTable(
            @Nullable final ResourceKey<LootTable> table) {
        final Palette palette = ACTIVE.get();
        return palette == null || palette.lootTable == null || table == null
                ? table
                : palette.lootTable;
    }

    /**
     * Makes {@code piece} the piece being placed and returns the one the caller must restore, so a
     * palette can give one role a different block in the pieces it names.
     */
    public static @Nullable Identifier pushPiece(@Nullable final Identifier piece) {
        final Identifier previous = PIECE.get();
        if (piece == null) {
            PIECE.remove();
        } else {
            PIECE.set(piece);
        }
        return previous;
    }

    public static void restorePiece(@Nullable final Identifier piece) {
        if (piece == null) {
            PIECE.remove();
        } else {
            PIECE.set(piece);
        }
    }

    /** The block the active palette puts at {@code pos} in place of {@code state}. */
    public static BlockState remap(final BlockState state, final BlockPos pos) {
        final Palette palette = ACTIVE.get();
        if (palette == null) {
            return state;
        }
        final BlockState result = palette.remap(state, pos);
        final SurfaceWrites writes = SURFACE_WRITES.get();
        if (writes != null) {
            writes.geometry().put(pos.asLong(), result);
            if (!Boolean.TRUE.equals(ROOF_TEMPLATE.get())
                    && palette.walkSurfaces.containsKey(result)) {
                writes.placed().add(pos.asLong());
                writes.supports().add(pos.asLong());
            } else {
                writes.placed().remove(pos.asLong());
                writes.supports().remove(pos.asLong());
            }
        }
        return result;
    }

    /**
     * Starts collecting the surface writes of one {@code placeInChunk} of a variant and returns the
     * collection the caller must give back to {@link #restoreSurfaceWrites}. A thread reuses one
     * cleared collection and allocates another only when a placement nests inside another.
     */
    public static @Nullable SurfaceWrites pushSurfaceWrites(
            @Nullable final Palette palette, final ChunkPos chunk) {
        final SurfaceWrites previous = SURFACE_WRITES.get();
        if (palette == null || palette.walkSurfaces.isEmpty()) {
            SURFACE_WRITES.remove();
        } else {
            final SurfaceWrites idle = IDLE_SURFACE_WRITES.get();
            final SurfaceWrites writes = idle.busy ? new SurfaceWrites(false) : idle;
            writes.begin(chunk);
            SURFACE_WRITES.set(writes);
        }
        return previous;
    }

    public static void restoreSurfaceWrites(@Nullable final SurfaceWrites writes) {
        final SurfaceWrites finished = SURFACE_WRITES.get();
        if (finished != null) {
            finished.release();
        }
        if (writes == null) {
            SURFACE_WRITES.remove();
        } else {
            SURFACE_WRITES.set(writes);
        }
    }

    /**
     * The blocks a variant's placement in one chunk wrote: the walk surfaces it placed, the ones
     * that can support a floor, and the geometry of every block its pieces plan.
     */
    public static final class SurfaceWrites {
        private final LongSet placed = new LongLinkedOpenHashSet();
        private final LongSet supports = new LongLinkedOpenHashSet();
        private final Long2ObjectMap<BlockState> geometry = new Long2ObjectOpenHashMap<>();
        private final boolean pooled;
        private boolean busy;
        private int chunkX;
        private int chunkZ;

        private SurfaceWrites(final boolean pooled) {
            this.pooled = pooled;
        }

        private void begin(final ChunkPos chunk) {
            this.busy = this.pooled;
            this.chunkX = chunk.x();
            this.chunkZ = chunk.z();
        }

        private void release() {
            if (!this.pooled) {
                return;
            }
            this.busy = false;
            this.placed.clear();
            this.supports.clear();
            this.geometry.clear();
        }

        boolean inChunk(final BlockPos pos) {
            return SectionPos.blockToSectionCoord(pos.getX()) == this.chunkX
                    && SectionPos.blockToSectionCoord(pos.getZ()) == this.chunkZ;
        }

        public LongSet placed() {
            return this.placed;
        }

        public LongSet supports() {
            return this.supports;
        }

        public Long2ObjectMap<BlockState> geometry() {
            return this.geometry;
        }
    }

    public static boolean collectingSurfaces() {
        return SURFACE_WRITES.get() != null;
    }

    public static boolean pushRoofTemplate(@Nullable final Identifier template) {
        final boolean previous = Boolean.TRUE.equals(ROOF_TEMPLATE.get());
        restoreRoofTemplate(template != null && data().roofTemplates().contains(template));
        return previous;
    }

    public static void restoreRoofTemplate(final boolean roof) {
        if (roof) {
            ROOF_TEMPLATE.set(true);
        } else {
            ROOF_TEMPLATE.remove();
        }
    }

    public static void recordSurfaceSupport(final BlockState state, final BlockPos pos) {
        final SurfaceWrites writes = SURFACE_WRITES.get();
        final Palette palette = ACTIVE.get();
        if (writes == null || palette == null) {
            return;
        }
        final BlockState mapped = palette.remap(state, pos);
        writes.geometry().put(pos.asLong(), mapped);
        if (!Boolean.TRUE.equals(ROOF_TEMPLATE.get()) && palette.walkSurfaces.containsKey(mapped)) {
            writes.supports().add(pos.asLong());
        } else {
            writes.supports().remove(pos.asLong());
        }
    }

    public static void prepareTemplateSurfaces(
            final ServerLevelAccessor level,
            final BlockPos origin,
            final StructurePlaceSettings settings,
            final List<StructureTemplate.StructureBlockInfo> infos) {
        final SurfaceWrites writes = SURFACE_WRITES.get();
        final Palette palette = ACTIVE.get();
        if (writes == null || palette == null) {
            return;
        }
        final boolean roof = Boolean.TRUE.equals(ROOF_TEMPLATE.get());
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (StructureTemplate.StructureBlockInfo info : infos) {
            boolean ignored = false;
            for (StructureProcessor processor : settings.getProcessors()) {
                if (processor instanceof BlockIgnoreProcessor ignore
                        && ignore.processBlock(level, origin, origin, info.pos(), info, settings)
                                == null) {
                    ignored = true;
                    break;
                }
            }
            if (ignored) {
                continue;
            }
            placedPosition(settings, info.pos(), origin, pos);
            final BlockState mapped = palette.remap(info.state(), pos);
            writes.geometry().put(pos.asLong(), mapped);
            if (!roof && palette.walkSurfaces.containsKey(mapped)) {
                writes.supports().add(pos.asLong());
            } else {
                writes.supports().remove(pos.asLong());
            }
        }
    }

    /**
     * Sets {@code out} to {@code StructureTemplate.calculateRelativePosition(settings,
     * templatePos).offset(origin)} without allocating ({@code StructureTemplate.transform}, {@code
     * StructureTemplate.java:456-484} in the 1.16.1 sources, the same arithmetic as 26.3's
     * bytecode).
     */
    static void placedPosition(
            final StructurePlaceSettings settings,
            final BlockPos templatePos,
            final BlockPos origin,
            final BlockPos.MutableBlockPos out) {
        int x = templatePos.getX();
        int z = templatePos.getZ();
        switch (settings.getMirror()) {
            case LEFT_RIGHT -> z = -z;
            case FRONT_BACK -> x = -x;
            default -> {}
        }
        final BlockPos pivot = settings.getRotationPivot();
        final int px = pivot.getX();
        final int pz = pivot.getZ();
        int rotatedX = x;
        int rotatedZ = z;
        switch (settings.getRotation()) {
            case COUNTERCLOCKWISE_90 -> {
                rotatedX = px - pz + z;
                rotatedZ = px + pz - x;
            }
            case CLOCKWISE_90 -> {
                rotatedX = px + pz - z;
                rotatedZ = pz - px + x;
            }
            case CLOCKWISE_180 -> {
                rotatedX = px + px - x;
                rotatedZ = pz + pz - z;
            }
            default -> {}
        }
        out.set(
                rotatedX + origin.getX(),
                templatePos.getY() + origin.getY(),
                rotatedZ + origin.getZ());
    }

    /**
     * A compiled palette: what it puts in place of each vanilla state, its ground, and the accent
     * it gives one role in the pieces it names.
     */
    public static final class Palette {
        private final Map<BlockState, Choice> states;
        private final Map<BlockState, BlockState> walkSurfaces;
        private final @Nullable Choice ground;
        private final @Nullable ResourceKey<Feature> groundFeature;
        private final float groundFeatureChance;
        private final @Nullable Accent accent;
        private final @Nullable ResourceKey<LootTable> lootTable;
        private final float vines;
        private final boolean biomeMonsters;

        private Palette(
                final Map<BlockState, Choice> states,
                final Map<BlockState, BlockState> walkSurfaces,
                @Nullable final Choice ground,
                @Nullable final ResourceKey<Feature> groundFeature,
                final float groundFeatureChance,
                @Nullable final Accent accent,
                @Nullable final ResourceKey<LootTable> lootTable,
                final float vines,
                final boolean biomeMonsters) {
            this.states = states;
            this.walkSurfaces = walkSurfaces;
            this.ground = ground;
            this.groundFeature = groundFeature;
            this.groundFeatureChance = groundFeatureChance;
            this.accent = accent;
            this.lootTable = lootTable;
            this.vines = vines;
            this.biomeMonsters = biomeMonsters;
        }

        public BlockState remap(final BlockState state, final BlockPos pos) {
            final Choice choice = this.choiceFor(state);
            return choice == null ? state : choice.at(pos.getX(), pos.getY(), pos.getZ());
        }

        public void finishSurfaces(final WorldGenLevel level) {
            if (this.walkSurfaces.isEmpty()) {
                return;
            }
            final SurfaceWrites writes = SURFACE_WRITES.get();
            if (writes == null) {
                throw new IllegalStateException("Missing structure surface placement context");
            }
            final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
            final BlockPos.MutableBlockPos clearance = new BlockPos.MutableBlockPos();
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            SURFACE_WRITES.remove();
            try {
                for (LongIterator iterator = writes.placed().iterator(); iterator.hasNext(); ) {
                    pos.set(iterator.nextLong());
                    final BlockState state = level.getBlockState(pos);
                    final BlockState floor = this.walkSurfaces.get(state);
                    if (floor == null
                            || state == floor
                            || !hasHeadroom(level, writes, pos, neighbor)) {
                        continue;
                    }
                    if (hasFloorArea(
                            level,
                            writes,
                            pos,
                            neighbor,
                            clearance,
                            state.getBlock() instanceof StairBlock)) {
                        level.setBlock(pos, floor, Block.UPDATE_CLIENTS);
                    }
                }
            } finally {
                SURFACE_WRITES.set(writes);
            }
        }

        private static boolean hasFloorArea(
                final WorldGenLevel level,
                final SurfaceWrites writes,
                final BlockPos pos,
                final BlockPos.MutableBlockPos neighbor,
                final BlockPos.MutableBlockPos clearance,
                final boolean steps) {
            for (int x = -1; x <= 1; x += 2) {
                for (int z = -1; z <= 1; z += 2) {
                    if (supportsFloor(level, writes, pos, neighbor, clearance, x, 0, steps)
                            && supportsFloor(level, writes, pos, neighbor, clearance, 0, z, steps)
                            && supportsFloor(
                                    level, writes, pos, neighbor, clearance, x, z, steps)) {
                        return true;
                    }
                }
            }
            return false;
        }

        private static boolean supportsFloor(
                final WorldGenLevel level,
                final SurfaceWrites writes,
                final BlockPos pos,
                final BlockPos.MutableBlockPos neighbor,
                final BlockPos.MutableBlockPos clearance,
                final int x,
                final int z,
                final boolean steps) {
            for (int y = steps ? -1 : 0; y <= (steps ? 1 : 0); y++) {
                neighbor.setWithOffset(pos, x, y, z);
                if (writes.supports().contains(neighbor.asLong())
                        && hasHeadroom(level, writes, neighbor, clearance)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean hasHeadroom(
                final WorldGenLevel level,
                final SurfaceWrites writes,
                final BlockPos pos,
                final BlockPos.MutableBlockPos neighbor) {
            neighbor.setWithOffset(pos, 0, 1, 0);
            if (!geometryState(level, writes, neighbor)
                    .getCollisionShape(level, neighbor)
                    .isEmpty()) {
                return false;
            }
            neighbor.setWithOffset(pos, 0, 2, 0);
            return geometryState(level, writes, neighbor)
                    .getCollisionShape(level, neighbor)
                    .isEmpty();
        }

        /**
         * The block the structure's own geometry puts at {@code pos}. A position outside the chunk
         * being placed that no piece planned counts as air: the world there holds whatever the
         * neighbouring chunk has generated by now, which varies with generation order.
         */
        private static BlockState geometryState(
                final WorldGenLevel level, final SurfaceWrites writes, final BlockPos pos) {
            final BlockState planned = writes.geometry().get(pos.asLong());
            if (planned != null) {
                return planned;
            }
            return writes.inChunk(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
        }

        /**
         * The choice this palette makes for {@code state} in the piece being placed, or null when
         * it keeps it. A piece the palette names as an accent piece takes the accent's block for
         * the accent's role; every other piece takes the palette's own.
         */
        public @Nullable Choice choiceFor(final BlockState state) {
            if (this.accent != null && this.accent.appliesTo(PIECE.get())) {
                final Choice choice = this.accent.states().get(state);
                if (choice != null) {
                    return choice;
                }
            }
            return this.states.get(state);
        }

        /** Every block state the palette can place in place of a vanilla one. */
        public Set<BlockState> targets() {
            final Set<BlockState> targets = new LinkedHashSet<>();
            for (Choice choice : this.states.values()) {
                targets.addAll(choice.states());
            }
            targets.addAll(this.walkSurfaces.values());
            if (this.accent != null) {
                for (Choice choice : this.accent.states().values()) {
                    targets.addAll(choice.states());
                }
            }
            return targets;
        }

        /** The accent this palette gives the pieces it names, or null where it gives none. */
        public @Nullable Accent accent() {
            return this.accent;
        }

        /** The ground the structure lays around its pieces, or null where it lays none. */
        public @Nullable Choice ground() {
            return this.ground;
        }

        /** The feature that now and then grows on that ground, or null. */
        public @Nullable ResourceKey<Feature> groundFeature() {
            return this.groundFeature;
        }

        /** The chance that a column of ground clear of the pieces grows the feature. */
        public float groundFeatureChance() {
            return this.groundFeatureChance;
        }

        /** The loot table this variant's chests carry, or null where they keep their own. */
        public @Nullable ResourceKey<LootTable> lootTable() {
            return this.lootTable;
        }

        /** The chance that a wall block of the structure grows a vine, or 0 for none. */
        public float vines() {
            return this.vines;
        }

        /**
         * Whether the mobs the structure's pieces place come from the monster list of the biome
         * they stand in, instead of the list the structure was written for.
         */
        public boolean biomeMonsters() {
            return this.biomeMonsters;
        }
    }

    /**
     * One role's block in the pieces a palette names, so a part of the structure reads as its own.
     */
    public record Accent(Set<Identifier> pieces, Map<BlockState, Choice> states) {
        boolean appliesTo(@Nullable final Identifier piece) {
            return piece != null && this.pieces.contains(piece);
        }
    }

    /** One block, or several picked by weight from the position alone. */
    public static final class Choice {
        private final BlockState[] states;
        private final WeightedPick pick;

        private Choice(final BlockState[] states, final int[] weights) {
            this.states = states;
            this.pick = new WeightedPick(weights);
        }

        public BlockState at(final int x, final int y, final int z) {
            if (this.states.length == 1) {
                return this.states[0];
            }
            return this.pick(BlockPos.asLong(x, y, z));
        }

        /** The state a roll of {@code seed} lands on, each state as often as its weight says. */
        public BlockState pick(final long seed) {
            return this.states[this.pick.index(seed)];
        }

        public List<BlockState> states() {
            return List.of(this.states);
        }

        /** The state with the largest weight. */
        public BlockState main() {
            int best = 0;
            for (int i = 1; i < this.states.length; i++) {
                if (this.weight(i) > this.weight(best)) {
                    best = i;
                }
            }
            return this.states[best];
        }

        private int weight(final int index) {
            return this.pick.weight(index);
        }
    }

    // ------------------------------------------------------------------------------------------
    // The table
    // ------------------------------------------------------------------------------------------

    private static final class Matcher {
        private final ResourceKey<Biome> biome;
        private final TagKey<Biome> tag;

        private Matcher(final ResourceKey<Biome> biome, final TagKey<Biome> tag) {
            this.biome = biome;
            this.tag = tag;
        }

        boolean matches(final Holder<Biome> candidate) {
            return this.biome != null ? candidate.is(this.biome) : candidate.is(this.tag);
        }
    }

    private record Rule(List<Matcher> match, String palette) {}

    /** The palette of the first rule that matches a biome, else the structure's default. */
    private record Rules(String roles, List<Rule> biomes, String fallback, boolean biomeMonsters) {
        String paletteFor(final Holder<Biome> biome) {
            final String palette = this.ruleFor(biome);
            return palette == null ? this.fallback : palette;
        }

        @Nullable
        String ruleFor(final Holder<Biome> biome) {
            for (Rule rule : this.biomes) {
                for (Matcher matcher : rule.match()) {
                    if (matcher.matches(biome)) {
                        return rule.palette();
                    }
                }
            }
            return null;
        }
    }

    /**
     * One palette as written: role to weighted blocks, where null keeps the source block as it is,
     * the ground it lays with the feature that grows on it, and the accent it gives one role in the
     * pieces it names.
     */
    private record RawPalette(
            Map<String, Map<String, Integer>> blocks,
            Map<String, String> walkSurfaces,
            Map<String, Integer> ground,
            String groundFeature,
            float groundFeatureChance,
            @Nullable PieceAccent accent,
            @Nullable String lootTable,
            float vines) {}

    /** The roles' blocks in the named pieces, so a part of the structure reads as its own. */
    private record PieceAccent(Set<Identifier> pieces, Map<String, Map<String, Integer>> blocks) {}

    record Data(
            Set<Identifier> roofTemplates,
            Map<String, Map<String, String>> roleSets,
            Map<String, RawPalette> palettes,
            Map<String, Rules> structures) {}

    private static Data data() {
        final Data loaded = data;
        if (loaded != null) {
            return loaded;
        }
        synchronized (StructurePalettes.class) {
            if (data == null) {
                data = read();
            }
            return data;
        }
    }

    private static Data read() {
        try (InputStream stream = StructurePalettes.class.getResourceAsStream(DATA)) {
            if (stream == null) {
                throw new IllegalStateException("Missing palette table " + DATA);
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return parse(JsonParser.parseReader(reader).getAsJsonObject());
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unreadable palette table " + DATA, exception);
        }
    }

    static Data parse(final JsonObject root) {
        final Set<Identifier> roofTemplates = new LinkedHashSet<>();
        if (root.has("roof_templates")) {
            for (JsonElement template : root.getAsJsonArray("roof_templates")) {
                roofTemplates.add(Identifier.parse(template.getAsString()));
            }
        }
        final Map<String, Map<String, String>> roleSets = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> set : root.getAsJsonObject("role_sets").entrySet()) {
            final Map<String, String> roles = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry :
                    set.getValue().getAsJsonObject().entrySet()) {
                block(entry.getKey());
                roles.put(entry.getKey(), entry.getValue().getAsString());
            }
            roleSets.put(set.getKey(), roles);
        }

        final Map<String, JsonObject> raw = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("palettes").entrySet()) {
            raw.put(entry.getKey(), entry.getValue().getAsJsonObject());
        }
        final Map<String, RawPalette> palettes = new LinkedHashMap<>();
        for (String name : raw.keySet()) {
            palettes.put(name, resolvePalette(name, raw, new ArrayList<>()));
        }

        final Map<String, Rules> structures = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("structures").entrySet()) {
            final JsonObject object = entry.getValue().getAsJsonObject();
            final String roles = object.get("roles").getAsString();
            if (!roleSets.containsKey(roles)) {
                throw new IllegalStateException(
                        entry.getKey() + " names the unknown role set " + roles);
            }
            final List<Rule> biomes = new ArrayList<>();
            for (JsonElement element : object.getAsJsonArray("biomes")) {
                final JsonObject rule = element.getAsJsonObject();
                final List<Matcher> match = new ArrayList<>();
                for (JsonElement biome : rule.getAsJsonArray("match")) {
                    match.add(matcher(biome.getAsString()));
                }
                final String palette = rule.get("palette").getAsString();
                checkPalette(entry.getKey(), roleSets.get(roles), palette, palettes);
                biomes.add(new Rule(List.copyOf(match), palette));
            }
            if (!object.has("default")) {
                throw new IllegalStateException(entry.getKey() + " names no default palette");
            }
            final String fallback = object.get("default").getAsString();
            checkPalette(entry.getKey(), roleSets.get(roles), fallback, palettes);
            final boolean biomeMonsters =
                    object.has("monsters_from_biome")
                            && object.get("monsters_from_biome").getAsBoolean();
            structures.put(
                    entry.getKey(), new Rules(roles, List.copyOf(biomes), fallback, biomeMonsters));
        }
        return new Data(Collections.unmodifiableSet(roofTemplates), roleSets, palettes, structures);
    }

    private static void checkPalette(
            final String structure,
            final Map<String, String> roles,
            final String palette,
            final Map<String, RawPalette> palettes) {
        final RawPalette resolved = palettes.get(palette);
        if (resolved == null) {
            throw new IllegalStateException(structure + " names the unknown palette " + palette);
        }
        checkCoverage(structure, roles, palette, resolved);
    }

    private static RawPalette resolvePalette(
            final String name, final Map<String, JsonObject> raw, final List<String> path) {
        final JsonObject object = raw.get(name);
        if (object == null) {
            throw new IllegalStateException("Unknown palette " + name);
        }
        if (path.contains(name)) {
            throw new IllegalStateException("Palette " + name + " extends itself through " + path);
        }
        path.add(name);
        final Map<String, Map<String, Integer>> blocks = new LinkedHashMap<>();
        final Map<String, String> walkSurfaces = new LinkedHashMap<>();
        Map<String, Integer> ground = null;
        String feature = null;
        float chance = 0.0F;
        PieceAccent accent = null;
        String lootTable = null;
        float vines = 0.0F;
        if (object.has("extends")) {
            final RawPalette parent =
                    resolvePalette(object.get("extends").getAsString(), raw, path);
            blocks.putAll(parent.blocks());
            walkSurfaces.putAll(parent.walkSurfaces());
            ground = parent.ground();
            feature = parent.groundFeature();
            chance = parent.groundFeatureChance();
            accent = parent.accent();
            lootTable = parent.lootTable();
            vines = parent.vines();
        }
        if (object.has("blocks")) {
            for (Map.Entry<String, JsonElement> entry :
                    object.getAsJsonObject("blocks").entrySet()) {
                blocks.put(entry.getKey(), weights(name, entry.getValue()));
            }
        }
        if (object.has("walk_surface")) {
            for (Map.Entry<String, JsonElement> entry :
                    object.getAsJsonObject("walk_surface").entrySet()) {
                block(entry.getKey());
                final String target = entry.getValue().getAsString();
                block(target);
                walkSurfaces.put(entry.getKey(), target);
            }
        }
        if (object.has("ground")) {
            ground = weights(name, object.get("ground"));
        }
        if (object.has("ground_feature")) {
            final JsonObject spec = object.getAsJsonObject("ground_feature");
            feature = spec.get("feature").getAsString();
            Identifier.parse(feature);
            chance = spec.get("chance").getAsFloat();
            if (chance <= 0.0F || chance > 1.0F) {
                throw new IllegalStateException(
                        "Palette " + name + " gives its ground feature the chance " + chance);
            }
        }
        if (object.has("piece_accent")) {
            final JsonObject spec = object.getAsJsonObject("piece_accent");
            final Map<String, Map<String, Integer>> accentBlocks = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : spec.getAsJsonObject("blocks").entrySet()) {
                if (!blocks.containsKey(entry.getKey())) {
                    throw new IllegalStateException(
                            "Palette "
                                    + name
                                    + " gives its accent to the unknown role "
                                    + entry.getKey());
                }
                accentBlocks.put(entry.getKey(), weights(name, entry.getValue()));
            }
            if (accentBlocks.isEmpty()) {
                throw new IllegalStateException("Palette " + name + " names no accent role");
            }
            final Set<Identifier> pieces = new LinkedHashSet<>();
            for (JsonElement piece : spec.getAsJsonArray("pieces")) {
                final Identifier id = Identifier.parse(piece.getAsString());
                if (!BuiltInRegistries.STRUCTURE_PIECE.containsKey(id)) {
                    throw new IllegalStateException(
                            "Palette " + name + " names the unknown piece " + id);
                }
                pieces.add(id);
            }
            if (pieces.isEmpty()) {
                throw new IllegalStateException("Palette " + name + " names no accent piece");
            }
            accent =
                    new PieceAccent(
                            Collections.unmodifiableSet(pieces),
                            Collections.unmodifiableMap(accentBlocks));
        }
        if (object.has("loot")) {
            lootTable = object.get("loot").getAsString();
            Identifier.parse(lootTable);
        }
        if (object.has("vines")) {
            vines = object.get("vines").getAsFloat();
            if (vines <= 0.0F || vines > 1.0F) {
                throw new IllegalStateException(
                        "Palette " + name + " gives its vines the chance " + vines);
            }
        }
        path.remove(path.size() - 1);
        return new RawPalette(
                Collections.unmodifiableMap(blocks),
                Collections.unmodifiableMap(walkSurfaces),
                ground,
                feature,
                chance,
                accent,
                lootTable,
                vines);
    }

    /**
     * A target as written: one block id, an object of block ids to weights, or null for "keep the
     * vanilla block" (returned as null).
     */
    private static Map<String, Integer> weights(final String palette, final JsonElement target) {
        if (target.isJsonNull()) {
            return null;
        }
        final Map<String, Integer> weights = new LinkedHashMap<>();
        if (target.isJsonPrimitive()) {
            weights.put(target.getAsString(), 1);
        } else {
            for (Map.Entry<String, JsonElement> entry : target.getAsJsonObject().entrySet()) {
                final int weight = entry.getValue().getAsInt();
                if (weight <= 0) {
                    throw new IllegalStateException(
                            "Palette "
                                    + palette
                                    + " gives "
                                    + entry.getKey()
                                    + " the weight "
                                    + weight);
                }
                weights.put(entry.getKey(), weight);
            }
            if (weights.isEmpty()) {
                throw new IllegalStateException("Palette " + palette + " names an empty choice");
            }
        }
        for (String block : weights.keySet()) {
            block(block);
        }
        return Collections.unmodifiableMap(weights);
    }

    private static Matcher matcher(final String value) {
        if (value.startsWith("#")) {
            return new Matcher(
                    null, TagKey.create(Registries.BIOME, Identifier.parse(value.substring(1))));
        }
        return new Matcher(ResourceKey.create(Registries.BIOME, Identifier.parse(value)), null);
    }

    /**
     * Every role a structure's role set names must be answered by each palette the structure uses,
     * with a block or an explicit null for "keep the vanilla block", so a role name no palette
     * knows fails here instead of quietly leaving blocks vanilla.
     */
    private static void checkCoverage(
            final String structure,
            final Map<String, String> roles,
            final String palette,
            final RawPalette resolved) {
        final List<String> used = new ArrayList<>(roles.values());
        for (String role : used) {
            if (!resolved.blocks().containsKey(role)) {
                throw new IllegalStateException(
                        "Palette "
                                + palette
                                + " for "
                                + structure
                                + " has no block for role "
                                + role);
            }
        }
        for (String role : resolved.blocks().keySet()) {
            if (!used.contains(role)) {
                throw new IllegalStateException(
                        "Palette "
                                + palette
                                + " sets role "
                                + role
                                + ", which "
                                + structure
                                + " never uses");
            }
        }
    }

    private static Palette compile(
            final String rolesName, final String paletteName, final boolean biomeMonsters) {
        final Data loaded = data();
        final Map<String, String> roles = loaded.roleSets.get(rolesName);
        final RawPalette palette = loaded.palettes.get(paletteName);
        final Map<BlockState, Choice> states = new IdentityHashMap<>();
        final Map<BlockState, BlockState> walkSurfaces = new IdentityHashMap<>();
        for (Map.Entry<String, String> entry : palette.walkSurfaces().entrySet()) {
            final Block target = block(entry.getValue());
            for (BlockState state :
                    block(entry.getKey()).getStateDefinition().getPossibleStates()) {
                final BlockState floor = convert(state, target);
                walkSurfaces.put(state, floor);
                walkSurfaces.put(floor, floor);
            }
        }
        boolean lava = false;
        for (Map.Entry<String, String> entry : roles.entrySet()) {
            final Map<String, Integer> target = palette.blocks().get(entry.getValue());
            if (target == null) {
                continue;
            }
            for (String block : target.keySet()) {
                lava |= block(block) == Blocks.LAVA;
            }
            addMappings(states, block(entry.getKey()), target);
        }
        if (lava) {
            // Lava cannot fill a block, so nothing beside it may hold water.
            states.replaceAll((source, choice) -> withoutWater(choice));
        }
        Choice ground = null;
        if (palette.ground() != null) {
            final List<BlockState> blocks = new ArrayList<>();
            for (String block : palette.ground().keySet()) {
                blocks.add(block(block).defaultBlockState());
            }
            ground = choice(blocks, palette.ground());
        }
        final ResourceKey<Feature> feature =
                palette.groundFeature() == null
                        ? null
                        : ResourceKey.create(
                                Registries.FEATURE, Identifier.parse(palette.groundFeature()));
        Accent accent = null;
        if (palette.accent() != null) {
            final PieceAccent spec = palette.accent();
            final Map<BlockState, Choice> accentStates = new IdentityHashMap<>();
            for (Map.Entry<String, Map<String, Integer>> role : spec.blocks().entrySet()) {
                for (Map.Entry<String, String> entry : roles.entrySet()) {
                    if (!entry.getValue().equals(role.getKey())) {
                        continue;
                    }
                    addMappings(accentStates, block(entry.getKey()), role.getValue());
                }
            }
            if (lava) {
                accentStates.replaceAll((source, choice) -> withoutWater(choice));
            }
            accent = new Accent(spec.pieces(), Collections.unmodifiableMap(accentStates));
        }
        return new Palette(
                Collections.unmodifiableMap(states),
                Collections.unmodifiableMap(walkSurfaces),
                ground,
                feature,
                palette.groundFeatureChance(),
                accent,
                palette.lootTable() == null
                        ? null
                        : ResourceKey.create(
                                Registries.LOOT_TABLE, Identifier.parse(palette.lootTable())),
                palette.vines(),
                biomeMonsters);
    }

    private static Choice withoutWater(final Choice choice) {
        final BlockState[] states = choice.states.clone();
        for (int i = 0; i < states.length; i++) {
            if (states[i].hasProperty(BlockStateProperties.WATERLOGGED)) {
                states[i] = states[i].setValue(BlockStateProperties.WATERLOGGED, false);
            }
        }
        final int[] weights = new int[states.length];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = choice.weight(i);
        }
        return new Choice(states, weights);
    }

    private static Choice choice(
            final List<BlockState> states, final Map<String, Integer> weights) {
        final int[] values = new int[states.size()];
        int i = 0;
        for (int weight : weights.values()) {
            values[i++] = weight;
        }
        return new Choice(states.toArray(BlockState[]::new), values);
    }

    private static Block block(final String id) {
        final Identifier key = Identifier.parse(id);
        if (!BuiltInRegistries.BLOCK.containsKey(key)) {
            throw new IllegalStateException("Unknown block " + id + " in " + DATA);
        }
        return BuiltInRegistries.BLOCK.getValue(key);
    }

    private static void addMappings(
            final Map<BlockState, Choice> states,
            final Block source,
            final Map<String, Integer> targets) {
        for (BlockState state : source.getStateDefinition().getPossibleStates()) {
            final List<BlockState> replacements = new ArrayList<>(targets.size());
            for (String id : targets.keySet()) {
                replacements.add(convert(state, block(id)));
            }
            states.put(state, choice(replacements, targets));
        }
    }

    /**
     * Copies the source's properties onto the target block. A number the target cannot hold, such
     * as a wheat age of 7 on nether wart's 0 to 3 ({@code NetherWartBlock.java:20-21}), is cut down
     * to the target's largest first, so a grown crop becomes grown wart instead of a sprout.
     */
    private static BlockState convert(final BlockState state, final Block target) {
        final BlockState capped = capToTarget(state, target);
        BlockState replacement = target.withPropertiesOf(capped);
        for (Property<?> property : capped.getProperties()) {
            final Property<?> targetProperty =
                    target.getStateDefinition().getProperty(property.getName());
            if (targetProperty != null && !replacement.hasProperty(property)) {
                replacement = copyCompatibleValue(capped, replacement, property, targetProperty);
            }
        }
        return replacement;
    }

    /** {@code state} with each number above what {@code target} allows cut down to its largest. */
    private static BlockState capToTarget(final BlockState state, final Block target) {
        BlockState capped = state;
        for (Property<?> property : state.getProperties()) {
            final Property<?> targetProperty =
                    target.getStateDefinition().getProperty(property.getName());
            if (!(property instanceof IntegerProperty source)
                    || !(targetProperty instanceof IntegerProperty limit)) {
                continue;
            }
            final int largest = Collections.max(limit.getPossibleValues());
            final int value = capped.getValue(source);
            if (value > largest) {
                capped = capped.setValue(source, largest);
            }
        }
        return capped;
    }

    /** Retains facing values and converts fence connections into low wall sides. */
    private static <T extends Comparable<T>, U extends Comparable<U>>
            BlockState copyCompatibleValue(
                    final BlockState source,
                    final BlockState target,
                    final Property<T> sourceProperty,
                    final Property<U> targetProperty) {
        String value = sourceProperty.getName(source.getValue(sourceProperty));
        if (sourceProperty instanceof BooleanProperty
                && WallSide.class.equals(targetProperty.getValueClass())) {
            value = source.getValue(sourceProperty).equals(Boolean.TRUE) ? "low" : "none";
        }
        return targetProperty
                .getValue(value)
                .map(parsed -> target.setValue(targetProperty, parsed))
                .orElse(target);
    }
}
