package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

@SuppressWarnings("UnstableApiUsage")
public final class DimensionStructureVariantsClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(final ClientGameTestContext context) {
        if (PlacementGallery.requested()) {
            PlacementGallery.run(context);
            return;
        }
        ClientGameTestServers.withDedicatedServer(
                context,
                DimensionStructureVariantsShowcase.serverProperties(
                        ClientGameTestServers.flatServerProperties()),
                "DimensionStructureVariants showcase",
                server -> server.runOnServer(DimensionStructureVariantsShowcase::findPlaces),
                server -> DimensionStructureVariantsShowcase.film(context, server));
    }
}
