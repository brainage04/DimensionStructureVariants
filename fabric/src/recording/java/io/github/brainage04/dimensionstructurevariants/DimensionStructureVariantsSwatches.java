package io.github.brainage04.dimensionstructurevariants;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.tags.TagKey;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * One swatch board per palette: for every block a structure's role set names, the vanilla block
 * beside the blocks the palette puts there, on a flat backdrop under noon daylight. The blocks come
 * from {@link StructurePalettes#palette(Identifier, Holder)}, the code the structures are placed
 * with, so a board shows what the mod writes.
 */
public final class DimensionStructureVariantsSwatches {
    /** Set to anything to run the boards instead of the film. */
    public static final String ENV = "DSV_SWATCHES";

    /** Restricts the run to the palettes it lists, comma separated. */
    private static final String ONLY_ENV = "DSV_SWATCH_ONLY";

    private static final String DATA = "/" + DimensionStructureVariants.MOD_ID + "/palettes.json";
    private static final Path OUTPUT = Path.of("build", "dsv-swatches");
    private static final int WIDTH = 3840;
    private static final int HEIGHT = 2160;
    private static final long NOON = 6000L;
    private static final long DAY = 24000L;
    private static final int PLACE_FLAGS =
            Block.UPDATE_CLIENTS
                    | Block.UPDATE_KNOWN_SHAPE
                    | Block.UPDATE_SKIP_ON_PLACE
                    | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS
                    | Block.UPDATE_SUPPRESS_DROPS;

    /** Blocks of width of one item column and the gap after a cell. */
    private static final int COLUMN = 3;

    private static final int CELL_GAP = 1;

    /** Blocks of height of one row of cells: label, pedestal, a tall item, header, gap. */
    private static final int ROW = 7;

    private static final int LABEL_HEIGHT = 2;
    private static final int TITLE_BLOCKS = 3;
    private static final int PAD = 2;
    private static final double TEXT_SCALE = 1.3D;
    private static final double TITLE_SCALE = 2.2D;
    private static final int LINE_CHARS = 13;
    private static final double VIEW_MARGIN = 1.03D;
    private static final int BOARD_BOTTOM = 80;
    private static final int BOARD_Z = 0;
    private static final int BACKDROP_EXTRA = 6;

    /** In front of the items' faces, which stand one block in front of the backdrop. */
    private static final double TEXT_Z = BOARD_Z + 2.05D;

    private static final int SETTLE_TICKS = 2400;
    private static final int STABLE_TICKS = 20;
    private static final float TEXT_VIEW_RANGE = 8.0F;

    /** Marks a cell that sets its block into a small sandstone wall. */
    private static final String WALL = "wall";

    /** The palette name of the extra board that compares lamp and gilded candidates. */
    private static final String CANDIDATES = "warm_ocean-lamp-candidates";

    private static final String[] LAMP_CANDIDATES = {
        "sea_lantern",
        "ochre_froglight",
        "glowstone",
        "shroomlight",
        "redstone_lamp",
        "verdant_froglight",
        "pearlescent_froglight"
    };

    private static final String[] GILDED_CANDIDATES = {
        "chiseled_sandstone",
        "cut_sandstone",
        "gold_block",
        "raw_gold_block",
        "chiseled_red_sandstone",
        "smooth_sandstone"
    };

    private static final Block BACKDROP = Blocks.CONCRETE.white();
    private static final Block PEDESTAL = Blocks.CONCRETE.gray();

    private DimensionStructureVariantsSwatches() {}

    private record Entry(BlockState state, String label) {}

    private record Cell(String header, Entry vanilla, List<Entry> to, String note) {
        boolean wall() {
            return WALL.equals(note);
        }

        int columns() {
            if (wall()) return 1;
            int count = (vanilla == null ? 0 : 1) + Math.max(to.size(), 1);
            return Math.max(count, note == null ? 1 : 2);
        }
    }

    private record Spec(String structure, String palette, String roles, Holder<Biome> biome) {}

    private record Board(String structure, String palette, List<Cell> cells, String title) {}

    private record Placed(Cell cell, int x, int row) {}

    public static void run(ClientGameTestContext context) {
        Properties properties = ClientGameTestServers.flatServerProperties();
        properties.setProperty("view-distance", "12");
        properties.setProperty("simulation-distance", "4");
        properties.setProperty("max-tick-time", "-1");
        properties.setProperty("entity-broadcast-range-percentage", "500");
        ClientGameTestServers.withDedicatedServer(
                context,
                properties,
                "DimensionStructureVariants swatches",
                server ->
                        server.runOnServer(
                                minecraftServer -> {
                                    for (String command :
                                            List.of(
                                                    "gamerule advance_time false",
                                                    "gamerule advance_weather false",
                                                    "gamerule send_command_feedback false",
                                                    "gamerule random_tick_speed 0",
                                                    "gamerule spawn_mobs false",
                                                    "weather clear")) {
                                        command(minecraftServer, command);
                                    }
                                    setDayTime(minecraftServer);
                                }),
                server -> {
                    ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                    context.runOnClient(
                            client -> {
                                client.smartCull = false;
                                client.options.chunkSectionFadeInTime().set(0.0D);
                                client.options.entityDistanceScaling().set(5.0D);
                            });
                    server.runOnServer(
                            minecraftServer ->
                                    minecraftServer
                                            .getPlayerList()
                                            .getPlayers()
                                            .get(0)
                                            .setGameMode(GameType.SPECTATOR));
                    List<Board> boards =
                            server.computeOnServer(DimensionStructureVariantsSwatches::boards);
                    System.out.println("[DSV] swatch boards: " + boards.size());
                    PictureCapture.setActive(true);
                    boolean hudWasShown = context.computeOnClient(client -> hideHud(client));
                    try {
                        for (Board board : boards) shoot(context, server, board);
                    } finally {
                        PictureCapture.setActive(false);
                        ShowcaseCamera.release();
                        if (hudWasShown) context.runOnClient(client -> client.gui.hud.toggle());
                    }
                });
    }

    private static boolean hideHud(net.minecraft.client.Minecraft client) {
        if (client.gui.hud.isHidden()) return false;
        client.gui.hud.toggle();
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // What a board shows
    // ------------------------------------------------------------------------------------------

    private static JsonObject table() {
        try (InputStream stream = StructurePalettes.class.getResourceAsStream(DATA)) {
            if (stream == null) throw new IllegalStateException("Missing palette table " + DATA);
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unreadable palette table " + DATA, exception);
        }
    }

    /** A palette as written, its {@code extends} chain folded in. */
    private static JsonObject resolved(JsonObject palettes, String name) {
        JsonObject object = palettes.getAsJsonObject(name);
        JsonObject merged = new JsonObject();
        if (object.has("extends")) {
            merged = resolved(palettes, object.get("extends").getAsString());
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String key = entry.getKey();
            if (key.equals("extends")) continue;
            if (entry.getValue().isJsonObject()
                    && merged.has(key)
                    && (key.equals("blocks")
                            || key.equals("walk_surface")
                            || key.equals("roof_surface"))) {
                JsonObject union = merged.getAsJsonObject(key).deepCopy();
                for (Map.Entry<String, JsonElement> inner :
                        entry.getValue().getAsJsonObject().entrySet()) {
                    union.add(inner.getKey(), inner.getValue());
                }
                merged.add(key, union);
            } else {
                merged.add(key, entry.getValue());
            }
        }
        return merged;
    }

    private static List<Board> boards(MinecraftServer server) {
        JsonObject root = table();
        JsonObject palettes = root.getAsJsonObject("palettes");
        HolderLookup.RegistryLookup<Biome> biomes =
                server.registryAccess().lookupOrThrow(Registries.BIOME);
        String only = System.getenv(ONLY_ENV);
        List<Spec> specs = new ArrayList<>();
        for (Map.Entry<String, JsonElement> structure :
                root.getAsJsonObject("structures").entrySet()) {
            JsonObject object = structure.getValue().getAsJsonObject();
            Map<String, Holder<Biome>> byPalette = new LinkedHashMap<>();
            for (JsonElement element : object.getAsJsonArray("biomes")) {
                JsonObject rule = element.getAsJsonObject();
                String first = rule.getAsJsonArray("match").get(0).getAsString();
                Holder<Biome> holder =
                        first.startsWith("#")
                                ? biomes
                                        .getOrThrow(
                                                TagKey.create(
                                                        Registries.BIOME,
                                                        Identifier.parse(first.substring(1))))
                                        .stream()
                                        .findFirst()
                                        .orElseThrow()
                                : biomes.getOrThrow(
                                        ResourceKey.create(
                                                Registries.BIOME, Identifier.parse(first)));
                byPalette.putIfAbsent(rule.get("palette").getAsString(), holder);
            }
            String fallback = object.get("default").getAsString();
            if (!byPalette.containsKey(fallback)) {
                throw new IllegalStateException(
                        structure.getKey() + " has no biome rule for its default " + fallback);
            }
            for (Map.Entry<String, Holder<Biome>> entry : byPalette.entrySet()) {
                if (only != null && !List.of(only.split(",")).contains(entry.getKey())) continue;
                specs.add(
                        new Spec(
                                structure.getKey(),
                                entry.getKey(),
                                object.get("roles").getAsString(),
                                entry.getValue()));
            }
        }
        List<Board> boards = new ArrayList<>();
        for (Spec spec : specs) boards.add(board(root, palettes, spec));
        if (only == null || List.of(only.split(",")).contains(CANDIDATES)) {
            boards.add(candidates());
        }
        return boards;
    }

    private static Board board(JsonObject root, JsonObject palettes, Spec spec) {
        StructurePalettes.Palette palette =
                StructurePalettes.palette(
                        Identifier.fromNamespaceAndPath(
                                DimensionStructureVariants.MOD_ID, spec.structure()),
                        spec.biome());
        if (palette == null) throw new IllegalStateException("No palette for " + spec.structure());
        JsonObject raw = resolved(palettes, spec.palette());
        JsonObject blocks = raw.getAsJsonObject("blocks");
        JsonObject roles = root.getAsJsonObject("role_sets").getAsJsonObject(spec.roles());
        List<Cell> cells = new ArrayList<>();
        for (Map.Entry<String, JsonElement> role : roles.entrySet()) {
            Block vanilla = block(role.getKey());
            BlockState state = vanilla.defaultBlockState();
            StructurePalettes.Choice choice = palette.choiceFor(state);
            List<Entry> to = new ArrayList<>();
            if (choice == null) {
                to.add(new Entry(state, "kept"));
            } else {
                to.addAll(entries(choice, blocks.get(role.getValue().getAsString())));
            }
            cells.add(
                    new Cell(
                            role.getValue().getAsString(),
                            new Entry(state, label(role.getKey())),
                            to,
                            null));
        }
        if (palette.accent() != null) {
            JsonObject accent = raw.getAsJsonObject("piece_accent");
            JsonObject accentBlocks = accent.getAsJsonObject("blocks");
            StringBuilder pieces = new StringBuilder();
            for (JsonElement piece : accent.getAsJsonArray("pieces")) {
                if (pieces.length() > 0) pieces.append(", ");
                pieces.append(piece.getAsString().replace("minecraft:", ""));
            }
            for (Map.Entry<String, JsonElement> role : roles.entrySet()) {
                String roleName = role.getValue().getAsString();
                if (!accentBlocks.has(roleName)) continue;
                BlockState state = block(role.getKey()).defaultBlockState();
                StructurePalettes.Choice choice = palette.accent().states().get(state);
                if (choice == null) continue;
                cells.add(
                        new Cell(
                                "accent " + roleName,
                                new Entry(state, label(role.getKey())),
                                entries(choice, accentBlocks.get(roleName)),
                                "in pieces " + pieces));
            }
        }
        addSurfaces(cells, raw, "walk_surface", "walk surface");
        addSurfaces(cells, raw, "roof_surface", "roof surface");
        if (raw.has("ground")) {
            StructurePalettes.Choice ground = palette.ground();
            cells.add(
                    new Cell(
                            "ground",
                            null,
                            entries(ground, raw.get("ground")),
                            "laid around the structure"));
        }
        if (raw.has("column_layers")) {
            JsonObject layers = raw.getAsJsonObject("column_layers");
            List<Entry> stack = new ArrayList<>();
            for (JsonElement element : layers.getAsJsonArray("layers")) {
                JsonObject layer = element.getAsJsonObject();
                String id = layer.get("block").getAsString();
                stack.add(
                        new Entry(
                                block(id).defaultBlockState(),
                                label(id)
                                        + "\\n"
                                        + layer.get("min").getAsInt()
                                        + "-"
                                        + layer.get("max").getAsInt()
                                        + " deep"));
            }
            String[] halves = {"rest, upper half", "rest, lower half"};
            int half = 0;
            for (JsonElement element : layers.getAsJsonArray("rest")) {
                stack.add(
                        new Entry(
                                block(element.getAsString()).defaultBlockState(),
                                label(element.getAsString()) + "\\n" + halves[half++]));
            }
            cells.add(new Cell("column layers, top down", null, stack, null));
        }
        List<String> extras = new ArrayList<>();
        if (raw.has("vines")) {
            extras.add(percent(raw.get("vines").getAsFloat()) + " of wall blocks grow vines");
        }
        if (raw.has("ground_feature")) {
            JsonObject feature = raw.getAsJsonObject("ground_feature");
            extras.add(
                    percent(feature.get("chance").getAsFloat())
                            + " of ground columns grow "
                            + feature.get("feature").getAsString().replace("minecraft:", ""));
        }
        if (!extras.isEmpty()) {
            cells.add(new Cell(String.join("; ", extras), null, List.of(), "no block here"));
        }
        String title =
                spec.structure()
                        + " / "
                        + spec.palette()
                        + "\\nvanilla block on the left, the block the palette places on the right";
        return new Board(spec.structure(), spec.palette(), cells, title);
    }

    /** Lamp and gilded candidates for the warm ocean bastion, each set into a sandstone wall. */
    private static Board candidates() {
        List<Cell> cells = new ArrayList<>();
        for (String id : LAMP_CANDIDATES) {
            cells.add(candidateCell("lamp candidate", id));
        }
        for (String id : GILDED_CANDIDATES) {
            cells.add(candidateCell("gilded candidate", id));
        }
        return new Board(
                "bastion",
                CANDIDATES,
                cells,
                "bastion_warm_ocean candidates for the lamp and gilded roles, set in sandstone"
                        + "\\nthe wall is sandstone, cut sandstone and smooth sandstone");
    }

    private static Cell candidateCell(String header, String id) {
        BlockState state = block(id).defaultBlockState();
        if (state.hasProperty(BlockStateProperties.LIT)) {
            state = state.setValue(BlockStateProperties.LIT, true);
        }
        return new Cell(header, null, List.of(new Entry(state, label(id))), WALL);
    }

    private static void addSurfaces(List<Cell> cells, JsonObject raw, String key, String header) {
        if (!raw.has(key)) return;
        for (Map.Entry<String, JsonElement> entry : raw.getAsJsonObject(key).entrySet()) {
            Block target = block(entry.getValue().getAsString());
            cells.add(
                    new Cell(
                            header,
                            new Entry(
                                    block(entry.getKey()).defaultBlockState(),
                                    label(entry.getKey())),
                            List.of(
                                    new Entry(
                                            target.defaultBlockState(),
                                            label(entry.getValue().getAsString()))),
                            null));
        }
    }

    /** The blocks of a choice, each labelled with its id and its share when there are several. */
    private static List<Entry> entries(StructurePalettes.Choice choice, JsonElement written) {
        List<BlockState> states = choice.states();
        List<String> ids = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        if (written.isJsonPrimitive()) {
            ids.add(written.getAsString());
            weights.add(1);
        } else {
            for (Map.Entry<String, JsonElement> entry : written.getAsJsonObject().entrySet()) {
                ids.add(entry.getKey());
                weights.add(entry.getValue().getAsInt());
            }
        }
        if (ids.size() != states.size()) {
            throw new IllegalStateException("Palette choice and table disagree: " + ids);
        }
        int total = weights.stream().mapToInt(Integer::intValue).sum();
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            String text = label(ids.get(i));
            if (ids.size() > 1) {
                text += "\\n" + Math.round(100.0D * weights.get(i) / total) + "%";
            }
            entries.add(new Entry(states.get(i), text));
        }
        return entries;
    }

    private static String percent(float chance) {
        return String.format(Locale.ROOT, "%.0f%%", chance * 100.0F);
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    /** A block id without its namespace, broken into lines that fit under an item. */
    private static String label(String id) {
        String path = id.replace("minecraft:", "");
        StringBuilder out = new StringBuilder();
        int line = 0;
        for (String part : path.split("_")) {
            if (line > 0 && line + 1 + part.length() > LINE_CHARS) {
                out.append("\\n");
                line = 0;
            } else if (line > 0) {
                out.append('_');
                line++;
            }
            out.append(part);
            line += part.length();
        }
        return out.toString();
    }

    // ------------------------------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------------------------------

    private static int width(Cell cell) {
        return cell.columns() * COLUMN + CELL_GAP;
    }

    private static List<Placed> flow(List<Cell> cells, int rowWidth) {
        List<Placed> placed = new ArrayList<>();
        int x = 0;
        int row = 0;
        for (Cell cell : cells) {
            int width = width(cell);
            if (x > 0 && x + width - CELL_GAP > rowWidth) {
                x = 0;
                row++;
            }
            placed.add(new Placed(cell, x, row));
            x += width;
        }
        return placed;
    }

    private static int rows(List<Placed> placed) {
        return placed.get(placed.size() - 1).row() + 1;
    }

    /** The width the placed cells really use, without the gap after the last of a row. */
    private static int used(List<Placed> placed) {
        int used = 0;
        for (Placed each : placed) used = Math.max(used, each.x() + width(each.cell()) - CELL_GAP);
        return used;
    }

    /** The row width whose board is closest to the picture's shape. */
    private static int bestRowWidth(List<Cell> cells) {
        double target = (double) WIDTH / HEIGHT;
        int widest = 0;
        for (Cell cell : cells) widest = Math.max(widest, width(cell) - CELL_GAP);
        int best = widest;
        double bestError = Double.MAX_VALUE;
        for (int rowWidth = widest; rowWidth <= 400; rowWidth += 2) {
            List<Placed> placed = flow(cells, rowWidth);
            double w = used(placed) + 2 * PAD;
            double h = rows(placed) * ROW + TITLE_BLOCKS + 2 * PAD;
            double error = Math.abs(w / h - target);
            if (error < bestError) {
                bestError = error;
                best = rowWidth;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------
    // Building and shooting
    // ------------------------------------------------------------------------------------------

    private static void shoot(
            ClientGameTestContext context, TestDedicatedServerContext server, Board board) {
        int rowWidth = bestRowWidth(board.cells());
        List<Placed> placed = flow(board.cells(), rowWidth);
        int boardWidth = used(placed) + 2 * PAD;
        int boardHeight = rows(placed) * ROW + TITLE_BLOCKS + 2 * PAD;
        double centreX = boardWidth / 2.0D;
        double centreY = BOARD_BOTTOM + boardHeight / 2.0D;
        // Settle once with a camera in front so the client reports the field of view it draws with.
        double halfFov =
                Math.toRadians(
                                context.computeOnClient(
                                        client ->
                                                (double) client.gameRenderer.mainCamera().getFov()))
                        / 2.0D;
        double aspect = (double) WIDTH / HEIGHT;
        double viewHeight = boardHeight * VIEW_MARGIN;
        double distance =
                Math.max(
                        viewHeight / 2.0D / Math.tan(halfFov),
                        boardWidth * VIEW_MARGIN / 2.0D / (Math.tan(halfFov) * aspect));
        double cameraZ = BOARD_Z + 1 + distance;
        double frameHeight = 2.0D * distance * Math.tan(halfFov);
        double frameWidth = frameHeight * aspect;
        int minX = (int) Math.floor(centreX - frameWidth / 2.0D) - BACKDROP_EXTRA;
        int maxX = (int) Math.ceil(centreX + frameWidth / 2.0D) + BACKDROP_EXTRA;
        int minY = (int) Math.floor(centreY - frameHeight / 2.0D) - BACKDROP_EXTRA;
        int maxY = (int) Math.ceil(centreY + frameHeight / 2.0D) + BACKDROP_EXTRA;
        System.out.println(
                "[DSV] swatch "
                        + board.palette()
                        + " board "
                        + boardWidth
                        + "x"
                        + boardHeight
                        + " blocks, "
                        + board.cells().size()
                        + " cells, camera distance "
                        + String.format(Locale.ROOT, "%.1f", distance));
        int[] expectedTexts = new int[1];
        server.runOnServer(
                minecraftServer -> {
                    ServerPlayer player = minecraftServer.getPlayerList().getPlayers().get(0);
                    ServerLevel level = minecraftServer.overworld();
                    player.teleportTo(
                            level, centreX, centreY, cameraZ, Set.of(), 180.0F, 0.0F, false);
                    command(minecraftServer, "kill @e[type=text_display]");
                });
        context.waitTicks(40);
        server.runOnServer(
                minecraftServer -> {
                    ServerLevel level = minecraftServer.overworld();
                    for (int x = minX; x <= maxX; x++) {
                        for (int y = minY; y <= maxY; y++) {
                            level.setBlock(
                                    new BlockPos(x, y, BOARD_Z),
                                    BACKDROP.defaultBlockState(),
                                    PLACE_FLAGS);
                            for (int z = BOARD_Z + 1; z <= BOARD_Z + 2; z++) {
                                level.setBlock(
                                        new BlockPos(x, y, z),
                                        Blocks.AIR.defaultBlockState(),
                                        PLACE_FLAGS);
                            }
                        }
                    }
                    List<BlockPos> shaped = new ArrayList<>();
                    int texts = 0;
                    int top = BOARD_BOTTOM + boardHeight - PAD;
                    texts +=
                            text(
                                    minecraftServer,
                                    board.title(),
                                    centreX,
                                    top - TITLE_BLOCKS + 0.5D,
                                    TITLE_SCALE);
                    for (Placed each : placed) {
                        texts += build(minecraftServer, level, each, top, shaped);
                    }
                    for (BlockPos pos : shaped) {
                        BlockState state = level.getBlockState(pos);
                        BlockState updated = Block.updateFromNeighbourShapes(state, level, pos);
                        if (updated != state) level.setBlock(pos, updated, PLACE_FLAGS);
                    }
                    expectedTexts[0] = texts;
                });
        ShowcaseCamera.Pose pose = new ShowcaseCamera.Pose(centreX, centreY, cameraZ, 180.0F, 0.0F);
        context.runOnClient(client -> ShowcaseCamera.hold(pose));
        settle(context, expectedTexts[0], board.palette());
        Path file =
                context.takeScreenshot(
                        TestScreenshotOptions.of(board.structure() + "_" + board.palette())
                                .disableCounterPrefix()
                                .withSize(WIDTH, HEIGHT)
                                .withDestinationDir(OUTPUT));
        System.out.println("[DSV] swatch written " + file);
    }

    /** Builds one cell's blocks and labels, returns how many text displays it summoned. */
    private static int build(
            MinecraftServer server,
            ServerLevel level,
            Placed placed,
            int top,
            List<BlockPos> shaped) {
        Cell cell = placed.cell();
        int x0 = PAD + placed.x();
        int baseY = top - TITLE_BLOCKS - (placed.row() + 1) * ROW;
        int texts = 0;
        int column = 0;
        List<Entry> items = new ArrayList<>();
        if (cell.vanilla() != null) items.add(cell.vanilla());
        items.addAll(cell.to());
        if (cell.wall()) {
            Entry item = cell.to().get(0);
            placeWall(level, item.state(), x0 + 1, baseY + LABEL_HEIGHT);
            texts += text(server, item.label(), x0 + COLUMN / 2.0D, baseY + 0.2D, TEXT_SCALE);
            texts +=
                    text(
                            server,
                            cell.header(),
                            x0 + COLUMN / 2.0D,
                            baseY + LABEL_HEIGHT + 3.4D,
                            TEXT_SCALE);
            return texts;
        }
        for (Entry item : items) {
            double centre = x0 + column * COLUMN + COLUMN / 2.0D;
            if (item.state() != null && !item.state().isAir()) {
                placeItem(
                        level,
                        item.state(),
                        x0 + column * COLUMN + COLUMN / 2,
                        baseY + LABEL_HEIGHT,
                        shaped);
            }
            texts += text(server, item.label(), centre, baseY + 0.2D, TEXT_SCALE);
            column++;
        }
        if (cell.to().isEmpty()) {
            texts +=
                    text(
                            server,
                            cell.note() == null ? "" : cell.note(),
                            x0 + cell.columns() * COLUMN / 2.0D,
                            baseY + LABEL_HEIGHT,
                            TEXT_SCALE);
        } else if (cell.vanilla() != null) {
            texts += text(server, ">>", x0 + COLUMN, baseY + LABEL_HEIGHT + 1.0D, TEXT_SCALE);
        }
        String header = cell.note() == null ? cell.header() : cell.header() + "\\n" + cell.note();
        texts +=
                text(
                        server,
                        header,
                        x0 + cell.columns() * COLUMN / 2.0D,
                        baseY + LABEL_HEIGHT + 3.4D,
                        TEXT_SCALE);
        return texts;
    }

    /** Three by three: sandstone, cut and smooth sandstone round the candidate in the middle. */
    private static void placeWall(ServerLevel level, BlockState candidate, int centreX, int y) {
        Block[][] rows = {
            {Blocks.CUT_SANDSTONE, Blocks.SANDSTONE, Blocks.CUT_SANDSTONE},
            {Blocks.SANDSTONE, null, Blocks.SMOOTH_SANDSTONE},
            {Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SANDSTONE}
        };
        for (int row = 0; row < rows.length; row++) {
            for (int column = 0; column < rows[row].length; column++) {
                BlockState state =
                        rows[row][column] == null
                                ? candidate
                                : rows[row][column].defaultBlockState();
                level.setBlock(
                        new BlockPos(centreX - 1 + column, y + rows.length - 1 - row, BOARD_Z + 1),
                        state,
                        PLACE_FLAGS);
            }
        }
    }

    private static void placeItem(
            ServerLevel level, BlockState state, int x, int y, List<BlockPos> shaped) {
        BlockState oriented = orient(state);
        boolean connects =
                oriented.getBlock() instanceof FenceBlock
                        || oriented.getBlock() instanceof WallBlock
                        || oriented.getBlock() instanceof IronBarsBlock;
        int z = BOARD_Z + 1;
        int[] offsets = connects ? new int[] {-1, 0, 1} : new int[] {0};
        for (int offset : offsets) {
            BlockPos floor = new BlockPos(x + offset, y, z);
            level.setBlock(floor, PEDESTAL.defaultBlockState(), PLACE_FLAGS);
            BlockPos pos = floor.above();
            if (oriented.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                level.setBlock(
                        pos,
                        oriented.setValue(
                                BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER),
                        PLACE_FLAGS);
                level.setBlock(
                        pos.above(),
                        oriented.setValue(
                                BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                        PLACE_FLAGS);
            } else {
                level.setBlock(pos, oriented, PLACE_FLAGS);
            }
            if (connects) shaped.add(pos);
        }
    }

    /** Turns wall-mounted and flap blocks to face the camera, as they would stand on a wall. */
    private static BlockState orient(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        BlockState result = state;
        if (path.contains("wall_torch")
                || path.contains("wall_banner")
                || path.contains("wall_sign")
                || path.contains("ladder")) {
            if (result.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                result = result.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            }
        }
        if (result.hasProperty(BlockStateProperties.ATTACH_FACE)
                && result.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            result =
                    result.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL)
                            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        }
        if (result.hasProperty(BlockStateProperties.OPEN)
                && result.hasProperty(BlockStateProperties.HALF)) {
            result =
                    result.setValue(BlockStateProperties.OPEN, true)
                            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                            .setValue(BlockStateProperties.HALF, Half.BOTTOM);
        }
        return result;
    }

    private static int text(MinecraftServer server, String text, double x, double y, double scale) {
        if (text.isEmpty()) return 0;
        String scaled = String.format(Locale.ROOT, "%.2ff", scale);
        command(
                server,
                String.format(
                        Locale.ROOT,
                        "summon text_display %.2f %.2f %.2f {text:{text:\"%s\",color:\"black\"},"
                                + "billboard:\"center\",background:0,line_width:600,"
                                + "alignment:\"center\",view_range:%.1ff,"
                                + "brightness:{sky:15,block:15},"
                                + "transformation:{left_rotation:[0f,0f,0f,1f],"
                                + "right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
                                + "scale:[%s,%s,%s]}}",
                        x,
                        y,
                        TEXT_Z,
                        text.replace("\"", ""),
                        TEXT_VIEW_RANGE,
                        scaled,
                        scaled,
                        scaled));
        return 1;
    }

    private static void setDayTime(MinecraftServer server) {
        Holder<WorldClock> clock =
                server.registryAccess()
                        .lookupOrThrow(Registries.WORLD_CLOCK)
                        .getOrThrow(WorldClocks.OVERWORLD);
        long total = server.clockManager().getInstance(clock).totalTicks();
        server.clockManager().setTotalTicks(clock, total - Math.floorMod(total, DAY) + NOON);
    }

    private static void command(MinecraftServer server, String command) {
        CommandSourceStack source =
                server.createCommandSourceStack()
                        .withPermission(PermissionSet.ALL_PERMISSIONS)
                        .withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, command);
    }

    private static void settle(ClientGameTestContext context, int texts, String palette) {
        int stable = 0;
        for (int tick = 0; tick < SETTLE_TICKS; tick++) {
            context.waitTick();
            boolean ready =
                    context.computeOnClient(
                            client -> {
                                if (client.level == null
                                        || client.level.getLightEngine().hasLightWork()
                                        || !client.levelRenderer.hasRenderedAllSections()) {
                                    return false;
                                }
                                int seen = 0;
                                for (net.minecraft.world.entity.Entity entity :
                                        client.level.entitiesForRendering()) {
                                    if (entity instanceof Display.TextDisplay) seen++;
                                }
                                return seen == texts;
                            });
            stable = ready ? stable + 1 : 0;
            if (stable >= STABLE_TICKS) return;
        }
        throw new IllegalStateException(
                "Swatch board " + palette + " did not settle in " + SETTLE_TICKS + " ticks");
    }
}
