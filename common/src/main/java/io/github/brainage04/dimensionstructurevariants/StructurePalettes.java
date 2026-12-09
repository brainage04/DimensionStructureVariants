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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.Nullable;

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
    private static final int PERCENT = 100;
    private static final int COLUMN_SHIFT = 2;
    private static final int BLOCK_JITTER_SPAN = 5;
    private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;
    private static final int MIX_SHIFT = 32;
    private static final ThreadLocal<SurfaceWrites> SURFACE_WRITES = new ThreadLocal<>();
    private static final ThreadLocal<SurfaceWrites> IDLE_SURFACE_WRITES =
            ThreadLocal.withInitial(() -> new SurfaceWrites(true));
    private static final ThreadLocal<Boolean> ROOF_TEMPLATE = new ThreadLocal<>();

    private static final ThreadLocal<Palette> ACTIVE = new ThreadLocal<>();

    /** The bounding box of the structure being placed, which a gradient reads its height from. */
    private static final ThreadLocal<BoundingBox> RANGE = new ThreadLocal<>();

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
            WorldGenLevel level, Structure structure, BlockPos pos) {
        Identifier id =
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
    private static Holder<Biome> biome(WorldGenLevel level, BlockPos pos) {
        int x = QuartPos.fromBlock(pos.getX());
        int y = QuartPos.fromBlock(pos.getY());
        int z = QuartPos.fromBlock(pos.getZ());
        return level instanceof ServerLevel
                ? level.getNoiseBiome(x, y, z)
                : level.getUncachedNoiseBiome(x, y, z);
    }

    /**
     * The palette of variant {@code id} in {@code biome}, or null when {@code id} is no variant.
     */
    public static @Nullable Palette palette(Identifier id, Holder<Biome> biome) {
        if (!id.getNamespace().equals(DimensionStructureVariants.MOD_ID)) return null;
        Rules rules = data().structures.get(id.getPath());
        if (rules == null) return null;
        String palette = rules.paletteFor(biome);
        return COMPILED.computeIfAbsent(
                id.getPath() + "|" + palette,
                key -> compile(rules.roles(), palette, rules.biomeMonsters()));
    }

    /**
     * Whether a rule of variant {@code id} names {@code biome}, so that it does not fall back to
     * the variant's default palette there.
     */
    public static boolean hasRule(Identifier id, Holder<Biome> biome) {
        if (!id.getNamespace().equals(DimensionStructureVariants.MOD_ID)) return false;
        Rules rules = data().structures.get(id.getPath());
        return rules != null && rules.ruleFor(biome) != null;
    }

    /** Makes {@code palette} the active one and returns the palette the caller must restore. */
    public static @Nullable Palette push(@Nullable Palette palette) {
        Palette previous = ACTIVE.get();
        restore(palette);
        return previous;
    }

    public static void restore(@Nullable Palette palette) {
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
            @Nullable ResourceKey<LootTable> table) {
        Palette palette = ACTIVE.get();
        return palette == null || palette.lootTable == null || table == null
                ? table
                : palette.lootTable;
    }

    /**
     * Makes {@code piece} the piece being placed and returns the one the caller must restore, so a
     * palette can give one role a different block in the pieces it names.
     */
    public static @Nullable Identifier pushPiece(@Nullable Identifier piece) {
        Identifier previous = PIECE.get();
        if (piece == null) {
            PIECE.remove();
        } else {
            PIECE.set(piece);
        }
        return previous;
    }

    public static void restorePiece(@Nullable Identifier piece) {
        if (piece == null) {
            PIECE.remove();
        } else {
            PIECE.set(piece);
        }
    }

    /** The block the active palette puts at {@code pos} in place of {@code state}. */
    public static BlockState remap(BlockState state, BlockPos pos) {
        Palette palette = ACTIVE.get();
        if (palette == null) return state;
        BlockState result = palette.remap(state, pos);
        if (Boolean.TRUE.equals(ROOF_TEMPLATE.get())) {
            result = palette.roofSurfaces.getOrDefault(result, result);
        }
        SurfaceWrites writes = SURFACE_WRITES.get();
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
            @Nullable Palette palette, ChunkPos chunk) {
        SurfaceWrites previous = SURFACE_WRITES.get();
        if (palette == null || palette.walkSurfaces.isEmpty()) {
            SURFACE_WRITES.remove();
        } else {
            SurfaceWrites idle = IDLE_SURFACE_WRITES.get();
            SurfaceWrites writes = idle.busy ? new SurfaceWrites(false) : idle;
            writes.begin(chunk);
            SURFACE_WRITES.set(writes);
        }
        return previous;
    }

    public static void restoreSurfaceWrites(@Nullable SurfaceWrites writes) {
        SurfaceWrites finished = SURFACE_WRITES.get();
        if (finished != null) finished.release();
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

        private SurfaceWrites(boolean pooled) {
            this.pooled = pooled;
        }

        private void begin(ChunkPos chunk) {
            this.busy = this.pooled;
            this.chunkX = chunk.x();
            this.chunkZ = chunk.z();
        }

        private void release() {
            if (!this.pooled) return;
            this.busy = false;
            this.placed.clear();
            this.supports.clear();
            this.geometry.clear();
        }

        boolean inChunk(BlockPos pos) {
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

    /** Makes {@code box} the structure being placed and returns the box to restore. */
    public static @Nullable BoundingBox pushRange(@Nullable BoundingBox box) {
        BoundingBox previous = RANGE.get();
        restoreRange(box);
        return previous;
    }

    public static void restoreRange(@Nullable BoundingBox box) {
        if (box == null) {
            RANGE.remove();
        } else {
            RANGE.set(box);
        }
    }

    public static boolean pushRoofTemplate(@Nullable Identifier template) {
        boolean previous = Boolean.TRUE.equals(ROOF_TEMPLATE.get());
        restoreRoofTemplate(template != null && data().roofTemplates().contains(template));
        return previous;
    }

    public static void restoreRoofTemplate(boolean roof) {
        if (roof) ROOF_TEMPLATE.set(true);
        else ROOF_TEMPLATE.remove();
    }

    public static void recordSurfaceSupport(BlockState state, BlockPos pos) {
        SurfaceWrites writes = SURFACE_WRITES.get();
        Palette palette = ACTIVE.get();
        if (writes == null || palette == null) return;
        BlockState mapped = palette.remap(state, pos);
        writes.geometry().put(pos.asLong(), mapped);
        if (!Boolean.TRUE.equals(ROOF_TEMPLATE.get()) && palette.walkSurfaces.containsKey(mapped)) {
            writes.supports().add(pos.asLong());
        } else {
            writes.supports().remove(pos.asLong());
        }
    }

    public static void prepareTemplateSurfaces(
            ServerLevelAccessor level,
            BlockPos origin,
            StructurePlaceSettings settings,
            List<StructureTemplate.StructureBlockInfo> infos) {
        SurfaceWrites writes = SURFACE_WRITES.get();
        Palette palette = ACTIVE.get();
        if (writes == null || palette == null) return;
        boolean roof = Boolean.TRUE.equals(ROOF_TEMPLATE.get());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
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
            if (ignored) continue;
            placedPosition(settings, info.pos(), origin, pos);
            BlockState mapped = palette.remap(info.state(), pos);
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
            StructurePlaceSettings settings,
            BlockPos templatePos,
            BlockPos origin,
            BlockPos.MutableBlockPos out) {
        int x = templatePos.getX();
        int z = templatePos.getZ();
        switch (settings.getMirror()) {
            case LEFT_RIGHT -> z = -z;
            case FRONT_BACK -> x = -x;
            default -> {}
        }
        BlockPos pivot = settings.getRotationPivot();
        int px = pivot.getX();
        int pz = pivot.getZ();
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
        private final Map<BlockState, BlockState> roofSurfaces;
        private final @Nullable Choice ground;
        private final @Nullable ResourceKey<Feature> groundFeature;
        private final float groundFeatureChance;
        private final @Nullable Accent accent;
        private final @Nullable ResourceKey<LootTable> lootTable;
        private final float vines;
        private final boolean biomeMonsters;

        private Palette(
                Map<BlockState, Choice> states,
                Map<BlockState, BlockState> walkSurfaces,
                Map<BlockState, BlockState> roofSurfaces,
                @Nullable Choice ground,
                @Nullable ResourceKey<Feature> groundFeature,
                float groundFeatureChance,
                @Nullable Accent accent,
                @Nullable ResourceKey<LootTable> lootTable,
                float vines,
                boolean biomeMonsters) {
            this.states = states;
            this.walkSurfaces = walkSurfaces;
            this.roofSurfaces = roofSurfaces;
            this.ground = ground;
            this.groundFeature = groundFeature;
            this.groundFeatureChance = groundFeatureChance;
            this.accent = accent;
            this.lootTable = lootTable;
            this.vines = vines;
            this.biomeMonsters = biomeMonsters;
        }

        public BlockState remap(BlockState state, BlockPos pos) {
            Choice choice = choiceFor(state);
            if (choice == null) return state;
            if (!choice.isGradient()) return choice.at(pos.getX(), pos.getY(), pos.getZ());
            BoundingBox range = RANGE.get();
            if (range == null) {
                throw new IllegalStateException(
                        "A gradient palette needs the structure's height: push its bounding box");
            }
            return choice.atHeight(pos.getX(), pos.getY(), pos.getZ(), range);
        }

        public void finishSurfaces(WorldGenLevel level) {
            if (walkSurfaces.isEmpty()) return;
            SurfaceWrites writes = SURFACE_WRITES.get();
            if (writes == null)
                throw new IllegalStateException("Missing structure surface placement context");
            BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
            BlockPos.MutableBlockPos clearance = new BlockPos.MutableBlockPos();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            SURFACE_WRITES.remove();
            try {
                for (LongIterator iterator = writes.placed().iterator(); iterator.hasNext(); ) {
                    pos.set(iterator.nextLong());
                    BlockState state = level.getBlockState(pos);
                    BlockState floor = walkSurfaces.get(state);
                    if (floor == null
                            || state == floor
                            || !hasHeadroom(level, writes, pos, neighbor)) continue;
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
                WorldGenLevel level,
                SurfaceWrites writes,
                BlockPos pos,
                BlockPos.MutableBlockPos neighbor,
                BlockPos.MutableBlockPos clearance,
                boolean steps) {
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
                WorldGenLevel level,
                SurfaceWrites writes,
                BlockPos pos,
                BlockPos.MutableBlockPos neighbor,
                BlockPos.MutableBlockPos clearance,
                int x,
                int z,
                boolean steps) {
            for (int y = steps ? -1 : 0; y <= (steps ? 1 : 0); y++) {
                neighbor.setWithOffset(pos, x, y, z);
                if (writes.supports().contains(neighbor.asLong())
                        && hasHeadroom(level, writes, neighbor, clearance)) return true;
            }
            return false;
        }

        private static boolean hasHeadroom(
                WorldGenLevel level,
                SurfaceWrites writes,
                BlockPos pos,
                BlockPos.MutableBlockPos neighbor) {
            neighbor.setWithOffset(pos, 0, 1, 0);
            if (!geometryState(level, writes, neighbor)
                    .getCollisionShape(level, neighbor)
                    .isEmpty()) return false;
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
                WorldGenLevel level, SurfaceWrites writes, BlockPos pos) {
            BlockState planned = writes.geometry().get(pos.asLong());
            if (planned != null) return planned;
            return writes.inChunk(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
        }

        /**
         * The choice this palette makes for {@code state} in the piece being placed, or null when
         * it keeps it. A piece the palette names as an accent piece takes the accent's block for
         * the accent's role; every other piece takes the palette's own.
         */
        public @Nullable Choice choiceFor(BlockState state) {
            if (accent != null && accent.appliesTo(PIECE.get())) {
                Choice choice = accent.states().get(state);
                if (choice != null) return choice;
            }
            return states.get(state);
        }

        /** Every block state the palette can place in place of a vanilla one. */
        public Set<BlockState> targets() {
            Set<BlockState> targets = new LinkedHashSet<>();
            for (Choice choice : states.values()) targets.addAll(choice.states());
            targets.addAll(walkSurfaces.values());
            if (accent != null) {
                for (Choice choice : accent.states().values()) targets.addAll(choice.states());
            }
            return targets;
        }

        /** The accent this palette gives the pieces it names, or null where it gives none. */
        public @Nullable Accent accent() {
            return accent;
        }

        /** The ground the structure lays around its pieces, or null where it lays none. */
        public @Nullable Choice ground() {
            return ground;
        }

        /** The feature that now and then grows on that ground, or null. */
        public @Nullable ResourceKey<Feature> groundFeature() {
            return groundFeature;
        }

        /** The chance that a column of ground clear of the pieces grows the feature. */
        public float groundFeatureChance() {
            return groundFeatureChance;
        }

        /** The loot table this variant's chests carry, or null where they keep their own. */
        public @Nullable ResourceKey<LootTable> lootTable() {
            return lootTable;
        }

        /** The chance that a wall block of the structure grows a vine, or 0 for none. */
        public float vines() {
            return vines;
        }

        /**
         * Whether the mobs the structure's pieces place come from the monster list of the biome
         * they stand in, instead of the list the structure was written for.
         */
        public boolean biomeMonsters() {
            return biomeMonsters;
        }
    }

    /**
     * One role's block in the pieces a palette names, so a part of the structure reads as its own.
     */
    public record Accent(Set<Identifier> pieces, Map<BlockState, Choice> states) {
        boolean appliesTo(@Nullable Identifier piece) {
            return piece != null && pieces.contains(piece);
        }
    }

    /** One block, or several picked by weight from the position alone. */
    public static final class Choice {
        private final BlockState[] states;
        private final WeightedPick pick;

        /** Percent of a structure's height each band ends at, or null for a weighted choice. */
        private final int @Nullable [] bandEnds;

        private final int jitterPercent;

        private Choice(BlockState[] states, int[] weights) {
            this.states = states;
            this.pick = new WeightedPick(weights);
            this.bandEnds = null;
            this.jitterPercent = 0;
        }

        /** Bands from the bottom of a structure to its top, the share of each in percent. */
        private Choice(BlockState[] states, int[] shares, int jitterPercent) {
            this.states = states;
            this.pick = new WeightedPick(shares);
            this.bandEnds = new int[shares.length];
            int end = 0;
            for (int i = 0; i < shares.length; i++) {
                end += shares[i];
                this.bandEnds[i] = end;
            }
            this.jitterPercent = jitterPercent;
        }

        public boolean isGradient() {
            return bandEnds != null;
        }

        public BlockState at(int x, int y, int z) {
            if (bandEnds != null) {
                throw new IllegalStateException("A gradient choice needs the structure's height");
            }
            if (states.length == 1) return states[0];
            return pick(BlockPos.asLong(x, y, z));
        }

        /**
         * The band at height {@code y} of a structure spanning {@code range}: the share of the
         * height from the bottom, moved by the jitter of the 4 by 4 column (so a boundary is ragged
         * in steps of a few blocks) and by a little more for the single block.
         */
        public BlockState atHeight(int x, int y, int z, BoundingBox range) {
            int height = range.maxY() - range.minY() + 1;
            double share = PERCENT * (double) (y - range.minY()) / height;
            int span = 2 * jitterPercent + 1;
            long column = mix(BlockPos.asLong(x >> COLUMN_SHIFT, 0, z >> COLUMN_SHIFT));
            long block = mix(BlockPos.asLong(x, y, z));
            share += Math.floorMod(column, (long) span) - jitterPercent;
            share += Math.floorMod(block, (long) BLOCK_JITTER_SPAN) - BLOCK_JITTER_SPAN / 2;
            for (int i = 0; i < bandEnds.length; i++) {
                if (share < bandEnds[i]) return states[i];
            }
            return states[states.length - 1];
        }

        private static long mix(long seed) {
            long mixed = seed * GOLDEN_GAMMA;
            return mixed ^ (mixed >>> MIX_SHIFT);
        }

        /** The state a roll of {@code seed} lands on, each state as often as its weight says. */
        public BlockState pick(long seed) {
            return states[pick.index(seed)];
        }

        public List<BlockState> states() {
            return List.of(states);
        }

        /** The state with the largest weight. */
        public BlockState main() {
            int best = 0;
            for (int i = 1; i < states.length; i++) {
                if (weight(i) > weight(best)) best = i;
            }
            return states[best];
        }

        private int weight(int index) {
            return pick.weight(index);
        }
    }

    // ------------------------------------------------------------------------------------------
    // The table
    // ------------------------------------------------------------------------------------------

    private static final class Matcher {
        private final ResourceKey<Biome> biome;
        private final TagKey<Biome> tag;

        private Matcher(ResourceKey<Biome> biome, TagKey<Biome> tag) {
            this.biome = biome;
            this.tag = tag;
        }

        boolean matches(Holder<Biome> candidate) {
            return biome != null ? candidate.is(biome) : candidate.is(tag);
        }
    }

    private record Rule(List<Matcher> match, String palette) {}

    /** The palette of the first rule that matches a biome, else the structure's default. */
    private record Rules(String roles, List<Rule> biomes, String fallback, boolean biomeMonsters) {
        String paletteFor(Holder<Biome> biome) {
            String palette = ruleFor(biome);
            return palette == null ? fallback : palette;
        }

        @Nullable String ruleFor(Holder<Biome> biome) {
            for (Rule rule : biomes) {
                for (Matcher matcher : rule.match()) {
                    if (matcher.matches(biome)) return rule.palette();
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
            Map<String, String> roofSurfaces,
            @Nullable Gradient gradient,
            Map<String, Integer> ground,
            String groundFeature,
            float groundFeatureChance,
            @Nullable PieceAccent accent,
            @Nullable String lootTable,
            float vines) {}

    /**
     * Roles whose block depends on the height in the structure, from its bottom to its top: the
     * bands in order, each taking its share of the height, with the boundaries moved by up to
     * {@code jitterPercent} so they are ragged.
     */
    private record Gradient(Set<String> roles, List<Band> bands, int jitterPercent) {}

    private record Band(String block, int share) {}

    /** The roles' blocks in the named pieces, so a part of the structure reads as its own. */
    private record PieceAccent(Set<Identifier> pieces, Map<String, Map<String, Integer>> blocks) {}

    record Data(
            Set<Identifier> roofTemplates,
            Map<String, Map<String, String>> roleSets,
            Map<String, RawPalette> palettes,
            Map<String, Rules> structures) {}

    private static Data data() {
        Data loaded = data;
        if (loaded != null) return loaded;
        synchronized (StructurePalettes.class) {
            if (data == null) data = read();
            return data;
        }
    }

    private static Data read() {
        try (InputStream stream = StructurePalettes.class.getResourceAsStream(DATA)) {
            if (stream == null) throw new IllegalStateException("Missing palette table " + DATA);
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return parse(JsonParser.parseReader(reader).getAsJsonObject());
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unreadable palette table " + DATA, exception);
        }
    }

    static Data parse(JsonObject root) {
        Set<Identifier> roofTemplates = new LinkedHashSet<>();
        if (root.has("roof_templates")) {
            for (JsonElement template : root.getAsJsonArray("roof_templates")) {
                roofTemplates.add(Identifier.parse(template.getAsString()));
            }
        }
        Map<String, Map<String, String>> roleSets = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> set : root.getAsJsonObject("role_sets").entrySet()) {
            Map<String, String> roles = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry :
                    set.getValue().getAsJsonObject().entrySet()) {
                block(entry.getKey());
                roles.put(entry.getKey(), entry.getValue().getAsString());
            }
            roleSets.put(set.getKey(), roles);
        }

        Map<String, JsonObject> raw = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("palettes").entrySet()) {
            raw.put(entry.getKey(), entry.getValue().getAsJsonObject());
        }
        Map<String, RawPalette> palettes = new LinkedHashMap<>();
        for (String name : raw.keySet()) {
            palettes.put(name, resolvePalette(name, raw, new ArrayList<>()));
        }

        Map<String, Rules> structures = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("structures").entrySet()) {
            JsonObject object = entry.getValue().getAsJsonObject();
            String roles = object.get("roles").getAsString();
            if (!roleSets.containsKey(roles)) {
                throw new IllegalStateException(
                        entry.getKey() + " names the unknown role set " + roles);
            }
            List<Rule> biomes = new ArrayList<>();
            for (JsonElement element : object.getAsJsonArray("biomes")) {
                JsonObject rule = element.getAsJsonObject();
                List<Matcher> match = new ArrayList<>();
                for (JsonElement biome : rule.getAsJsonArray("match")) {
                    match.add(matcher(biome.getAsString()));
                }
                String palette = rule.get("palette").getAsString();
                checkPalette(entry.getKey(), roleSets.get(roles), palette, palettes);
                biomes.add(new Rule(List.copyOf(match), palette));
            }
            if (!object.has("default")) {
                throw new IllegalStateException(entry.getKey() + " names no default palette");
            }
            String fallback = object.get("default").getAsString();
            checkPalette(entry.getKey(), roleSets.get(roles), fallback, palettes);
            boolean biomeMonsters =
                    object.has("monsters_from_biome")
                            && object.get("monsters_from_biome").getAsBoolean();
            structures.put(
                    entry.getKey(), new Rules(roles, List.copyOf(biomes), fallback, biomeMonsters));
        }
        return new Data(Collections.unmodifiableSet(roofTemplates), roleSets, palettes, structures);
    }

    private static void checkPalette(
            String structure,
            Map<String, String> roles,
            String palette,
            Map<String, RawPalette> palettes) {
        RawPalette resolved = palettes.get(palette);
        if (resolved == null) {
            throw new IllegalStateException(structure + " names the unknown palette " + palette);
        }
        checkCoverage(structure, roles, palette, resolved);
    }

    private static RawPalette resolvePalette(
            String name, Map<String, JsonObject> raw, List<String> path) {
        JsonObject object = raw.get(name);
        if (object == null) throw new IllegalStateException("Unknown palette " + name);
        if (path.contains(name)) {
            throw new IllegalStateException("Palette " + name + " extends itself through " + path);
        }
        path.add(name);
        Map<String, Map<String, Integer>> blocks = new LinkedHashMap<>();
        Map<String, String> walkSurfaces = new LinkedHashMap<>();
        Map<String, String> roofSurfaces = new LinkedHashMap<>();
        Gradient gradient = null;
        Map<String, Integer> ground = null;
        String feature = null;
        float chance = 0.0F;
        PieceAccent accent = null;
        String lootTable = null;
        float vines = 0.0F;
        if (object.has("extends")) {
            RawPalette parent = resolvePalette(object.get("extends").getAsString(), raw, path);
            blocks.putAll(parent.blocks());
            walkSurfaces.putAll(parent.walkSurfaces());
            roofSurfaces.putAll(parent.roofSurfaces());
            gradient = parent.gradient();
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
                String target = entry.getValue().getAsString();
                block(target);
                walkSurfaces.put(entry.getKey(), target);
            }
        }
        if (object.has("roof_surface")) {
            for (Map.Entry<String, JsonElement> entry :
                    object.getAsJsonObject("roof_surface").entrySet()) {
                block(entry.getKey());
                String target = entry.getValue().getAsString();
                block(target);
                roofSurfaces.put(entry.getKey(), target);
            }
        }
        if (object.has("gradient")) {
            JsonObject spec = object.getAsJsonObject("gradient");
            Set<String> gradientRoles = new LinkedHashSet<>();
            for (JsonElement role : spec.getAsJsonArray("roles")) {
                String roleName = role.getAsString();
                if (!blocks.containsKey(roleName)) {
                    throw new IllegalStateException(
                            "Palette "
                                    + name
                                    + " gives a gradient to the unknown role "
                                    + roleName);
                }
                gradientRoles.add(roleName);
            }
            List<Band> bands = new ArrayList<>();
            int total = 0;
            for (JsonElement element : spec.getAsJsonArray("bands")) {
                JsonObject band = element.getAsJsonObject();
                block(band.get("block").getAsString());
                int share = band.get("share").getAsInt();
                if (share <= 0) {
                    throw new IllegalStateException(
                            "Palette " + name + " gives a gradient band the share " + share);
                }
                total += share;
                bands.add(new Band(band.get("block").getAsString(), share));
            }
            if (total != PERCENT) {
                throw new IllegalStateException(
                        "The gradient bands of palette " + name + " add up to " + total);
            }
            int jitter = spec.get("jitter").getAsInt();
            if (jitter < 0 || jitter > PERCENT) {
                throw new IllegalStateException(
                        "Palette " + name + " gives its gradient the jitter " + jitter);
            }
            gradient =
                    new Gradient(
                            Collections.unmodifiableSet(gradientRoles),
                            Collections.unmodifiableList(bands),
                            jitter);
        }
        if (object.has("ground")) ground = weights(name, object.get("ground"));
        if (object.has("ground_feature")) {
            JsonObject spec = object.getAsJsonObject("ground_feature");
            feature = spec.get("feature").getAsString();
            Identifier.parse(feature);
            chance = spec.get("chance").getAsFloat();
            if (chance <= 0.0F || chance > 1.0F) {
                throw new IllegalStateException(
                        "Palette " + name + " gives its ground feature the chance " + chance);
            }
        }
        if (object.has("piece_accent")) {
            JsonObject spec = object.getAsJsonObject("piece_accent");
            Map<String, Map<String, Integer>> accentBlocks = new LinkedHashMap<>();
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
            Set<Identifier> pieces = new LinkedHashSet<>();
            for (JsonElement piece : spec.getAsJsonArray("pieces")) {
                Identifier id = Identifier.parse(piece.getAsString());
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
                Collections.unmodifiableMap(roofSurfaces),
                gradient,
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
    private static Map<String, Integer> weights(String palette, JsonElement target) {
        if (target.isJsonNull()) return null;
        Map<String, Integer> weights = new LinkedHashMap<>();
        if (target.isJsonPrimitive()) {
            weights.put(target.getAsString(), 1);
        } else {
            for (Map.Entry<String, JsonElement> entry : target.getAsJsonObject().entrySet()) {
                int weight = entry.getValue().getAsInt();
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
        for (String block : weights.keySet()) block(block);
        return Collections.unmodifiableMap(weights);
    }

    private static Matcher matcher(String value) {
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
            String structure, Map<String, String> roles, String palette, RawPalette resolved) {
        List<String> used = new ArrayList<>(roles.values());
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

    private static Palette compile(String rolesName, String paletteName, boolean biomeMonsters) {
        Data loaded = data();
        Map<String, String> roles = loaded.roleSets.get(rolesName);
        RawPalette palette = loaded.palettes.get(paletteName);
        Map<BlockState, Choice> states = new IdentityHashMap<>();
        Map<BlockState, BlockState> walkSurfaces = new IdentityHashMap<>();
        for (Map.Entry<String, String> entry : palette.walkSurfaces().entrySet()) {
            Block target = block(entry.getValue());
            for (BlockState state :
                    block(entry.getKey()).getStateDefinition().getPossibleStates()) {
                BlockState floor = convert(state, target);
                walkSurfaces.put(state, floor);
                walkSurfaces.put(floor, floor);
            }
        }
        Map<BlockState, BlockState> roofSurfaces = new IdentityHashMap<>();
        for (Map.Entry<String, String> entry : palette.roofSurfaces().entrySet()) {
            Block target = block(entry.getValue());
            for (BlockState state :
                    block(entry.getKey()).getStateDefinition().getPossibleStates()) {
                roofSurfaces.put(state, convert(state, target));
            }
        }
        boolean lava = false;
        for (Map.Entry<String, String> entry : roles.entrySet()) {
            Map<String, Integer> target = palette.blocks().get(entry.getValue());
            if (target == null) continue;
            for (String block : target.keySet()) lava |= block(block) == Blocks.LAVA;
            Gradient gradient = palette.gradient();
            if (gradient != null && gradient.roles().contains(entry.getValue())) {
                addGradient(states, block(entry.getKey()), gradient);
            } else {
                addMappings(states, block(entry.getKey()), target);
            }
        }
        if (lava) {
            // Lava cannot fill a block, so nothing beside it may hold water.
            states.replaceAll((source, choice) -> withoutWater(choice));
        }
        Choice ground = null;
        if (palette.ground() != null) {
            List<BlockState> blocks = new ArrayList<>();
            for (String block : palette.ground().keySet()) {
                blocks.add(block(block).defaultBlockState());
            }
            ground = choice(blocks, palette.ground());
        }
        ResourceKey<Feature> feature =
                palette.groundFeature() == null
                        ? null
                        : ResourceKey.create(
                                Registries.FEATURE, Identifier.parse(palette.groundFeature()));
        Accent accent = null;
        if (palette.accent() != null) {
            PieceAccent spec = palette.accent();
            Map<BlockState, Choice> accentStates = new IdentityHashMap<>();
            for (Map.Entry<String, Map<String, Integer>> role : spec.blocks().entrySet()) {
                for (Map.Entry<String, String> entry : roles.entrySet()) {
                    if (!entry.getValue().equals(role.getKey())) continue;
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
                Collections.unmodifiableMap(roofSurfaces),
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

    private static Choice withoutWater(Choice choice) {
        BlockState[] states = choice.states.clone();
        for (int i = 0; i < states.length; i++) {
            if (states[i].hasProperty(BlockStateProperties.WATERLOGGED)) {
                states[i] = states[i].setValue(BlockStateProperties.WATERLOGGED, false);
            }
        }
        int[] weights = new int[states.length];
        for (int i = 0; i < weights.length; i++) weights[i] = choice.weight(i);
        return new Choice(states, weights);
    }

    private static Choice choice(List<BlockState> states, Map<String, Integer> weights) {
        int[] values = new int[states.size()];
        int i = 0;
        for (int weight : weights.values()) values[i++] = weight;
        return new Choice(states.toArray(BlockState[]::new), values);
    }

    private static Block block(String id) {
        Identifier key = Identifier.parse(id);
        if (!BuiltInRegistries.BLOCK.containsKey(key)) {
            throw new IllegalStateException("Unknown block " + id + " in " + DATA);
        }
        return BuiltInRegistries.BLOCK.getValue(key);
    }

    private static void addGradient(
            Map<BlockState, Choice> states, Block source, Gradient gradient) {
        int[] shares = new int[gradient.bands().size()];
        for (int i = 0; i < shares.length; i++) shares[i] = gradient.bands().get(i).share();
        for (BlockState state : source.getStateDefinition().getPossibleStates()) {
            BlockState[] bands = new BlockState[shares.length];
            for (int i = 0; i < bands.length; i++) {
                bands[i] = convert(state, block(gradient.bands().get(i).block()));
            }
            states.put(state, new Choice(bands, shares, gradient.jitterPercent()));
        }
    }

    private static void addMappings(
            Map<BlockState, Choice> states, Block source, Map<String, Integer> targets) {
        for (BlockState state : source.getStateDefinition().getPossibleStates()) {
            List<BlockState> replacements = new ArrayList<>(targets.size());
            for (String id : targets.keySet()) replacements.add(convert(state, block(id)));
            states.put(state, choice(replacements, targets));
        }
    }

    /**
     * Copies the source's properties onto the target block. A number the target cannot hold, such
     * as a wheat age of 7 on nether wart's 0 to 3 ({@code NetherWartBlock.java:20-21}), is cut down
     * to the target's largest first, so a grown crop becomes grown wart instead of a sprout.
     */
    private static BlockState convert(BlockState state, Block target) {
        BlockState capped = capToTarget(state, target);
        BlockState replacement = target.withPropertiesOf(capped);
        for (Property<?> property : capped.getProperties()) {
            Property<?> targetProperty =
                    target.getStateDefinition().getProperty(property.getName());
            if (targetProperty != null && !replacement.hasProperty(property)) {
                replacement = copyCompatibleValue(capped, replacement, property, targetProperty);
            }
        }
        return replacement;
    }

    /** {@code state} with each number above what {@code target} allows cut down to its largest. */
    private static BlockState capToTarget(BlockState state, Block target) {
        BlockState capped = state;
        for (Property<?> property : state.getProperties()) {
            Property<?> targetProperty =
                    target.getStateDefinition().getProperty(property.getName());
            if (!(property instanceof IntegerProperty source)
                    || !(targetProperty instanceof IntegerProperty limit)) {
                continue;
            }
            int largest = Collections.max(limit.getPossibleValues());
            int value = capped.getValue(source);
            if (value > largest) capped = capped.setValue(source, largest);
        }
        return capped;
    }

    /**
     * Retains facing values, converts fence connections into low wall sides and wall sides into
     * fence or bars connections (a low or tall side connects).
     */
    private static <T extends Comparable<T>, U extends Comparable<U>>
            BlockState copyCompatibleValue(
                    BlockState source,
                    BlockState target,
                    Property<T> sourceProperty,
                    Property<U> targetProperty) {
        String value = sourceProperty.getName(source.getValue(sourceProperty));
        if (sourceProperty instanceof BooleanProperty
                && WallSide.class.equals(targetProperty.getValueClass())) {
            value = source.getValue(sourceProperty).equals(Boolean.TRUE) ? "low" : "none";
        } else if (sourceProperty.getValueClass().equals(WallSide.class)
                && targetProperty instanceof BooleanProperty) {
            value = source.getValue(sourceProperty).equals(WallSide.NONE) ? "false" : "true";
        }
        return targetProperty
                .getValue(value)
                .map(parsed -> target.setValue(targetProperty, parsed))
                .orElse(target);
    }
}
