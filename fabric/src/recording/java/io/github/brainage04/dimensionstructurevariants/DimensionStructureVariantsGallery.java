package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.minecraftmodconventions.ClientGameTestScenes;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Takes the four store pictures of DimensionStructureVariants. */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class DimensionStructureVariantsGallery implements FabricClientGameTest {
    private static final GalleryView START =
            new GalleryView(116.5D, 104.0D, -60.5D, 90.0F, 5.0F);

    @Override
    public void runTest(final ClientGameTestContext context) {
        NaturalGallery.run(context, Difficulty.PEACEFUL, _ -> START, this::takePictures);
    }

    private void takePictures(final NaturalGallery gallery) {
        take(gallery, "01-nether-fortress-in-the-overworld", Level.OVERWORLD, "fortress_overworld");
        take(gallery, "02-end-city-in-the-ocean", Level.OVERWORLD, "end_city_overworld");
        take(gallery, "03-village-on-the-nether-roof", Level.NETHER, "village_nether");
        take(gallery, "04-bastion-in-the-end", Level.END, "bastion_end");
    }

    private static void take(
            final NaturalGallery gallery,
            final String picture,
            final ResourceKey<Level> dimension,
            final String variant) {
        if (!gallery.wants(picture)) {
            return;
        }
        final ShowcaseCamera.Pose pose =
                gallery.server()
                        .computeOnServer(
                                server ->
                                        DimensionStructureVariantsShowcase.viewOf(
                                                server.getLevel(dimension), variant));
        System.out.println("[DSV] " + picture + " " + pose);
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
                            viewer.level().getServer().getLevel(dimension),
                            view.position(),
                            view.yaw(),
                            view.pitch());
                });
        gallery.look(view, CameraType.FIRST_PERSON);
        gallery.settle();
        gallery.hideHud(true);
        gallery.context().waitTick();
        gallery.capture(picture);
        gallery.hideHud(false);
    }
}
