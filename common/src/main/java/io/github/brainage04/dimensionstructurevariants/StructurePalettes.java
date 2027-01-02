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
import java.util.function.Predicate;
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

public final class StructurePalettes {
    private static final String DATA = "/" + DimensionStructureVariants.MOD_ID + "/palettes.json";
    private static final ThreadLocal<SurfaceWrites> SURFACE_WRITES = new ThreadLocal<>();
    private static final ThreadLocal<SurfaceWrites> IDLE_SURFACE_WRITES =
            ThreadLocal.withInitial(() -> new SurfaceWrites(true));
    private static final ThreadLocal<Boolean> ROOF_TEMPLATE = new ThreadLocal<>();

    private static final ThreadLocal<Palette> ACTIVE = new ThreadLocal<>();

    private static final ThreadLocal<Identifier> PIECE = new ThreadLocal<>();

    private static final Map<String, Palette> COMPILED = new ConcurrentHashMap<>();

    private StructurePalettes() {}

    public static @Nullable Palette palette(
            final WorldGenLevel level, final Structure structure, final BlockPos pos) {
        final Identifier id =
                level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure);
        if (id == null || !id.getNamespace().equals(DimensionStructureVariants.MOD_ID)) {
            return null;
        }
        return palette(id, biome(level, pos), pos.asLong());
    }

    // WorldGenRegion throws beyond one chunk from its centre (WorldGenRegion.java:131-158), so
    // natural generation queries the biome source.
    private static Holder<Biome> biome(final WorldGenLevel level, final BlockPos pos) {
        final int x = QuartPos.fromBlock(pos.getX());
        final int y = QuartPos.fromBlock(pos.getY());
        final int z = QuartPos.fromBlock(pos.getZ());
        return level instanceof ServerLevel
                ? level.getNoiseBiome(x, y, z)
                : level.getUncachedNoiseBiome(x, y, z);
    }

    public static @Nullable Palette palette(final Identifier id, final Holder<Biome> biome) {
        final Rules rules = rules(id);
        if (rules == null) {
            return null;
        }
        return compiled(id, rules.firstPaletteFor(biome), rules);
    }

    public static @Nullable Palette palette(
            final Identifier id, final Holder<Biome> biome, final long seed) {
        final Rules rules = rules(id);
        if (rules == null) {
            return null;
        }
        return compiled(id, rules.paletteFor(biome, seed), rules);
    }

    public static List<Palette> palettes(final Identifier id, final Holder<Biome> biome) {
        final Rules rules = rules(id);
        if (rules == null) {
            return List.of();
        }
        final List<Palette> result = new ArrayList<>();
        for (String palette : rules.paletteNamesFor(biome)) {
            result.add(compiled(id, palette, rules));
        }
        return List.copyOf(result);
    }

    private static Palette compiled(final Identifier id, final String palette, final Rules rules) {
        return COMPILED.computeIfAbsent(
                id.getPath() + "|" + palette,
                key -> compile(rules.roles(), palette, rules.biomeMonsters()));
    }

    public static boolean hasRule(final Identifier id, final Holder<Biome> biome) {
        final Rules rules = rules(id);
        return rules != null && rules.ruleFor(biome) != null;
    }

    private static @Nullable Rules rules(final Identifier id) {
        return id.getNamespace().equals(DimensionStructureVariants.MOD_ID)
                ? Bundled.DATA.structures.get(id.getPath())
                : null;
    }

    static <T> void setOrRemove(final ThreadLocal<T> local, @Nullable final T value) {
        if (value == null) {
            local.remove();
        } else {
            local.set(value);
        }
    }

    public static @Nullable Palette push(@Nullable final Palette palette) {
        final Palette previous = ACTIVE.get();
        restore(palette);
        return previous;
    }

    public static void restore(@Nullable final Palette palette) {
        setOrRemove(ACTIVE, palette);
    }

    public static @Nullable Palette active() {
        return ACTIVE.get();
    }

    public static @Nullable ResourceKey<LootTable> lootTable(
            @Nullable final ResourceKey<LootTable> table) {
        final Palette palette = ACTIVE.get();
        return palette == null || palette.lootTable == null || table == null
                ? table
                : palette.lootTable;
    }

    public static @Nullable Identifier pushPiece(@Nullable final Identifier piece) {
        final Identifier previous = PIECE.get();
        restorePiece(piece);
        return previous;
    }

    public static void restorePiece(@Nullable final Identifier piece) {
        setOrRemove(PIECE, piece);
    }

    public static BlockState remap(final BlockState state, final BlockPos pos) {
        final Palette palette = ACTIVE.get();
        if (palette == null) {
            return state;
        }
        final BlockState result = palette.remap(state, pos);
        final SurfaceWrites writes = SURFACE_WRITES.get();
        if (writes != null) {
            if (writes.plan(palette, result, pos, roofTemplate())) {
                writes.placed().add(pos.asLong());
            } else {
                writes.placed().remove(pos.asLong());
            }
        }
        return result;
    }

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
        setOrRemove(SURFACE_WRITES, writes);
    }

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

        private boolean plan(
                final Palette palette,
                final BlockState state,
                final BlockPos pos,
                final boolean roof) {
            this.geometry.put(pos.asLong(), state);
            final boolean walkable = !roof && palette.walkSurfaces.containsKey(state);
            if (walkable) {
                this.supports.add(pos.asLong());
            } else {
                this.supports.remove(pos.asLong());
            }
            return walkable;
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

    private static boolean roofTemplate() {
        return ROOF_TEMPLATE.get() != null;
    }

    public static boolean pushRoofTemplate(@Nullable final Identifier template) {
        final boolean previous = roofTemplate();
        restoreRoofTemplate(template != null && Bundled.DATA.roofTemplates().contains(template));
        return previous;
    }

    public static void restoreRoofTemplate(final boolean roof) {
        setOrRemove(ROOF_TEMPLATE, roof ? Boolean.TRUE : null);
    }

    public static void recordSurfaceSupport(final BlockState state, final BlockPos pos) {
        final SurfaceWrites writes = SURFACE_WRITES.get();
        final Palette palette = ACTIVE.get();
        if (writes == null || palette == null) {
            return;
        }
        writes.plan(palette, palette.remap(state, pos), pos, roofTemplate());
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
        final boolean roof = roofTemplate();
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
            writes.plan(palette, palette.remap(info.state(), pos), pos, roof);
        }
    }

    // Allocation-free equivalent of StructureTemplate.calculateRelativePosition(settings,
    // templatePos).offset(origin).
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

    public record Palette(
            String name,
            Map<BlockState, Choice> states,
            Map<BlockState, BlockState> walkSurfaces,
            @Nullable Choice ground,
            @Nullable ResourceKey<Feature> groundFeature,
            float groundFeatureChance,
            @Nullable Accent accent,
            @Nullable ResourceKey<LootTable> lootTable,
            float vines,
            boolean biomeMonsters) {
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

        private static BlockState geometryState(
                final WorldGenLevel level, final SurfaceWrites writes, final BlockPos pos) {
            final BlockState planned = writes.geometry().get(pos.asLong());
            if (planned != null) {
                return planned;
            }
            return writes.inChunk(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
        }

        public @Nullable Choice choiceFor(final BlockState state) {
            if (this.accent != null && this.accent.appliesTo(PIECE.get())) {
                final Choice choice = this.accent.states().get(state);
                if (choice != null) {
                    return choice;
                }
            }
            return this.states.get(state);
        }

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
    }

    public record Accent(Set<Identifier> pieces, Map<BlockState, Choice> states) {
        boolean appliesTo(@Nullable final Identifier piece) {
            return piece != null && this.pieces.contains(piece);
        }
    }

    public static final class Choice {
        private final BlockState[] states;
        private final WeightedPick pick;

        private Choice(final BlockState[] states, final WeightedPick pick) {
            this.states = states;
            this.pick = pick;
        }

        public BlockState at(final int x, final int y, final int z) {
            if (this.states.length == 1) {
                return this.states[0];
            }
            return this.pick(BlockPos.asLong(x, y, z));
        }

        public BlockState pick(final long seed) {
            return this.states[this.pick.index(seed)];
        }

        public List<BlockState> states() {
            return List.of(this.states);
        }

        public BlockState main() {
            int best = 0;
            for (int i = 1; i < this.states.length; i++) {
                if (this.pick.weight(i) > this.pick.weight(best)) {
                    best = i;
                }
            }
            return this.states[best];
        }
    }

    private record Rule(
            List<Predicate<Holder<Biome>>> match, List<String> palettes, WeightedPick pick) {
        String paletteAt(final long seed) {
            return this.palettes.get(this.pick.index(seed));
        }
    }

    private record Rules(String roles, List<Rule> biomes, String fallback, boolean biomeMonsters) {
        String paletteFor(final Holder<Biome> biome, final long seed) {
            final Rule rule = this.ruleFor(biome);
            return rule == null ? this.fallback : rule.paletteAt(seed);
        }

        String firstPaletteFor(final Holder<Biome> biome) {
            final Rule rule = this.ruleFor(biome);
            return rule == null ? this.fallback : rule.palettes().getFirst();
        }

        List<String> paletteNamesFor(final Holder<Biome> biome) {
            final Rule rule = this.ruleFor(biome);
            return rule == null ? List.of(this.fallback) : rule.palettes();
        }

        @Nullable
        Rule ruleFor(final Holder<Biome> biome) {
            for (Rule rule : this.biomes) {
                for (Predicate<Holder<Biome>> match : rule.match()) {
                    if (match.test(biome)) {
                        return rule;
                    }
                }
            }
            return null;
        }
    }

    private record RawPalette(
            Map<String, Map<String, Integer>> blocks,
            Map<String, String> walkSurfaces,
            Map<String, Integer> ground,
            String groundFeature,
            float groundFeatureChance,
            @Nullable PieceAccent accent,
            @Nullable String lootTable,
            float vines) {}

    private record PieceAccent(Set<Identifier> pieces, Map<String, Map<String, Integer>> blocks) {}

    record Data(
            Set<Identifier> roofTemplates,
            Map<String, Map<String, String>> roleSets,
            Map<String, RawPalette> palettes,
            Map<String, Rules> structures) {}

    private static final class Bundled {
        private static final Data DATA = read();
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
                final List<Predicate<Holder<Biome>>> match = new ArrayList<>();
                for (JsonElement biome : rule.getAsJsonArray("match")) {
                    match.add(matcher(biome.getAsString()));
                }
                if (!rule.has("palette")) {
                    throw new IllegalStateException(
                            entry.getKey() + " names no palette for a biome");
                }
                final Map<String, Integer> choices = new LinkedHashMap<>();
                final JsonElement elementPalette = rule.get("palette");
                if (elementPalette.isJsonPrimitive()) {
                    choices.put(elementPalette.getAsString(), 1);
                } else if (elementPalette.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> choice :
                            elementPalette.getAsJsonObject().entrySet()) {
                        final int weight = choice.getValue().getAsInt();
                        if (weight <= 0) {
                            throw new IllegalStateException(
                                    entry.getKey()
                                            + " gives palette "
                                            + choice.getKey()
                                            + " the weight "
                                            + weight);
                        }
                        choices.put(choice.getKey(), weight);
                    }
                    if (choices.isEmpty()) {
                        throw new IllegalStateException(
                                entry.getKey() + " names an empty palette choice");
                    }
                } else {
                    throw new IllegalStateException(
                            entry.getKey() + " names an invalid palette choice");
                }
                for (String palette : choices.keySet()) {
                    checkPalette(entry.getKey(), roleSets.get(roles), palette, palettes);
                }
                final int[] weights =
                        choices.values().stream().mapToInt(Integer::intValue).toArray();
                biomes.add(
                        new Rule(
                                List.copyOf(match),
                                List.copyOf(choices.keySet()),
                                new WeightedPick(weights)));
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
        for (String role : roles.values()) {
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
            if (!roles.containsValue(role)) {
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

    private static Predicate<Holder<Biome>> matcher(final String value) {
        if (value.startsWith("#")) {
            final TagKey<Biome> tag =
                    TagKey.create(Registries.BIOME, Identifier.parse(value.substring(1)));
            return biome -> biome.is(tag);
        }
        final ResourceKey<Biome> key =
                ResourceKey.create(Registries.BIOME, Identifier.parse(value));
        return biome -> biome.is(key);
    }

    private static Palette compile(
            final String rolesName, final String paletteName, final boolean biomeMonsters) {
        final Map<String, String> roles = Bundled.DATA.roleSets.get(rolesName);
        final RawPalette palette = Bundled.DATA.palettes.get(paletteName);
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
                paletteName,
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
        return new Choice(states, choice.pick);
    }

    private static Choice choice(
            final List<BlockState> states, final Map<String, Integer> weights) {
        return new Choice(
                states.toArray(BlockState[]::new),
                new WeightedPick(weights.values().stream().mapToInt(Integer::intValue).toArray()));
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

    // Clamp integer properties to the target block range (e.g. wheat age 7 to nether wart 0..3,
    // NetherWartBlock.java:20-21).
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
