package io.github.brainage04.dimensionstructurevariants;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public enum WindowOptionsGallery {
    ;

    private static final int BLOCK_BATCH_SIZE = 1024;
    private static final int SETTLE_TIMEOUT_TICKS = 1200;
    private static final int STABLE_TICKS = 20;
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final List<Block> CANDIDATES =
            Stream.concat(
                            Stream.of(Blocks.GLASS_PANE, Blocks.IRON_BARS),
                            Blocks.STAINED_GLASS_PANE.asList().stream())
                    .toList();

    public static void capture(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final ResourceKey<Level> dimension,
            final String palette,
            final List<BlockPos> windows,
            final ShowcaseCamera.Pose pose,
            final Path outputDirectory) {
        if (windows.isEmpty()) {
            throw new IllegalArgumentException(
                    "No original fortress window positions for " + palette);
        }
        final Path destination = outputDirectory.resolve(palette);
        try {
            Files.createDirectories(destination);
        } catch (final IOException exception) {
            throw new UncheckedIOException(
                    "Cannot create window gallery directory " + destination, exception);
        }
        final List<BlockPos> positions = windows.stream().map(BlockPos::immutable).toList();
        final BlockState[] original =
                server.computeOnServer(
                        minecraftServer -> {
                            final ServerLevel level =
                                    Objects.requireNonNull(
                                            minecraftServer.getLevel(dimension),
                                            "Missing window gallery dimension " + dimension);
                            final BlockState[] states = new BlockState[positions.size()];
                            for (int index = 0; index < states.length; index++) {
                                states[index] = level.getBlockState(positions.get(index));
                            }
                            return states;
                        });
        try {
            context.runOnClient(client -> ShowcaseCamera.hold(pose));
            for (final Block block : CANDIDATES) {
                final String material = BuiltInRegistries.BLOCK.getKey(block).getPath();
                final BlockState[] candidate = new BlockState[original.length];
                for (int index = 0; index < candidate.length; index++) {
                    candidate[index] = block.withPropertiesOf(original[index]);
                }
                replace(context, server, dimension, positions, candidate);
                for (int start = 0; start < positions.size(); start += BLOCK_BATCH_SIZE) {
                    final int first = start;
                    final int end = Math.min(start + BLOCK_BATCH_SIZE, positions.size());
                    server.runOnServer(
                            minecraftServer -> {
                                final ServerLevel level =
                                        Objects.requireNonNull(
                                                minecraftServer.getLevel(dimension),
                                                "Missing window gallery dimension " + dimension);
                                for (int index = first; index < end; index++) {
                                    final BlockPos position = positions.get(index);
                                    candidate[index] =
                                            Block.updateFromNeighbourShapes(
                                                    level.getBlockState(position), level, position);
                                }
                            });
                    context.waitTick();
                }
                replace(context, server, dimension, positions, candidate);
                settle(context, server, dimension, positions, candidate, palette + "/" + material);
                context.takeScreenshot(
                        TestScreenshotOptions.of("fortress-window_" + material)
                                .disableCounterPrefix()
                                .withDestinationDir(destination));
            }
        } finally {
            replace(context, server, dimension, positions, original);
            settle(context, server, dimension, positions, original, palette + "/restored");
        }
    }

    private static void replace(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final ResourceKey<Level> dimension,
            final List<BlockPos> positions,
            final BlockState[] states) {
        for (int start = 0; start < positions.size(); start += BLOCK_BATCH_SIZE) {
            final int first = start;
            final int end = Math.min(start + BLOCK_BATCH_SIZE, positions.size());
            server.runOnServer(
                    minecraftServer -> {
                        final ServerLevel level =
                                Objects.requireNonNull(
                                        minecraftServer.getLevel(dimension),
                                        "Missing window gallery dimension " + dimension);
                        for (int index = first; index < end; index++) {
                            final BlockPos position = positions.get(index);
                            level.setBlock(position, states[index], UPDATE_FLAGS);
                            if (!level.getBlockState(position).equals(states[index])) {
                                throw new IllegalStateException(
                                        "Cannot set fortress window at " + position);
                            }
                        }
                    });
            context.waitTick();
        }
    }

    private static void settle(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final ResourceKey<Level> dimension,
            final List<BlockPos> positions,
            final BlockState[] expected,
            final String description) {
        int stable = 0;
        boolean serverIdle = false;
        boolean clientIdle = false;
        for (int tick = 0; tick < SETTLE_TIMEOUT_TICKS; tick++) {
            context.waitTick();
            serverIdle =
                    server.computeOnServer(
                            minecraftServer -> {
                                final ServerLevel level =
                                        Objects.requireNonNull(
                                                minecraftServer.getLevel(dimension),
                                                "Missing window gallery dimension " + dimension);
                                return !level.getLightEngine().hasLightWork();
                            });
            clientIdle =
                    context.computeOnClient(
                            client -> {
                                if (client.level == null
                                        || !client.level.dimension().equals(dimension)
                                        || client.level.getLightEngine().hasLightWork()
                                        || !client.levelRenderer.hasRenderedAllSections()) {
                                    return false;
                                }
                                for (int index = 0; index < expected.length; index++) {
                                    final BlockPos position = positions.get(index);
                                    if (client.level
                                                            .getChunkSource()
                                                            .getChunk(
                                                                    SectionPos.blockToSectionCoord(
                                                                            position.getX()),
                                                                    SectionPos.blockToSectionCoord(
                                                                            position.getZ()),
                                                                    ChunkStatus.FULL,
                                                                    false)
                                                    == null
                                            || !client.level
                                                    .getBlockState(position)
                                                    .equals(expected[index])) {
                                        return false;
                                    }
                                }
                                return true;
                            });
            stable = serverIdle && clientIdle ? stable + 1 : 0;
            if (stable >= STABLE_TICKS) {
                return;
            }
        }
        throw new IllegalStateException(
                "Window gallery did not settle for "
                        + description
                        + " after "
                        + SETTLE_TIMEOUT_TICKS
                        + " ticks: serverLightIdle="
                        + serverIdle
                        + ", clientBlocksRendererAndLightIdle="
                        + clientIdle
                        + ", stableTicks="
                        + stable);
    }
}
