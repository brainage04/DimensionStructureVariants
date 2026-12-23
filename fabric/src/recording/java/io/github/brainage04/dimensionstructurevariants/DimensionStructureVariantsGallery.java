package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.minecraftmodconventions.ClientGameTestScenes;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Takes the four store pictures of DimensionStructureVariants. */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class DimensionStructureVariantsGallery implements FabricClientGameTest {
    private static final GalleryView START =
            new GalleryView(116.5D, 104.0D, -60.5D, 90.0F, 5.0F);

    private static final List<Shot> SHOTS =
            List.of(
                    new Shot(
                            "01-nether-fortress-in-the-overworld",
                            Level.OVERWORLD,
                            "fortress_overworld"),
                    new Shot("02-end-city-in-the-ocean", Level.OVERWORLD, "end_city_overworld"),
                    new Shot("03-village-on-the-nether-roof", Level.NETHER, "village_nether"),
                    new Shot("04-bastion-in-the-end", Level.END, "bastion_end"));

    private final Map<String, ShowcaseCamera.Pose> poses = new HashMap<>();

    private record Shot(String picture, ResourceKey<Level> dimension, String variant) {}

    @Override
    public void runTest(final ClientGameTestContext context) {
        NaturalGallery.run(context, Difficulty.PEACEFUL, this::findPlaces, this::takePictures);
    }

    /** Before the viewer joins, because the search blocks the server long enough to drop a client. */
    private GalleryView findPlaces(final ServerLevel overworld) {
        for (final Shot shot : SHOTS) {
            this.poses.put(
                    shot.picture(),
                    DimensionStructureVariantsShowcase.viewOf(
                            overworld.getServer().getLevel(shot.dimension()), shot.variant()));
        }
        return START;
    }

    private void takePictures(final NaturalGallery gallery) {
        for (final Shot shot : SHOTS) {
            if (gallery.wants(shot.picture())) {
                take(gallery, shot, this.poses.get(shot.picture()));
            }
        }
    }

    private static void take(
            final NaturalGallery gallery, final Shot shot, final ShowcaseCamera.Pose pose) {
        System.out.println("[DSV] " + shot.picture() + " " + pose);
        final double eyeHeight =
                gallery.context().computeOnClient(client -> (double) client.player.getEyeHeight());
        final GalleryView view =
                new GalleryView(
                        new Vec3(pose.x(), pose.y() - eyeHeight, pose.z()),
                        pose.yaw(),
                        pose.pitch());
        gallery.onServer(
                viewer -> {
                    viewer.setGameMode(GameType.SPECTATOR);
                    ClientGameTestScenes.teleport(
                            viewer,
                            viewer.level().getServer().getLevel(shot.dimension()),
                            view.position(),
                            view.yaw(),
                            view.pitch());
                });
        gallery.look(view, CameraType.FIRST_PERSON);
        gallery.settle();
        gallery.hideHud(true);
        gallery.context().waitTick();
        gallery.capture(shot.picture());
        gallery.hideHud(false);
    }
}
