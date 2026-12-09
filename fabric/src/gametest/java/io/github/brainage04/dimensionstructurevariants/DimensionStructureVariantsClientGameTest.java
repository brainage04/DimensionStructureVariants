package io.github.brainage04.dimensionstructurevariants;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Films every shipped variant ({@link DimensionStructureVariantsFilm}), or with {@code
 * DSV_SWATCHES} set draws each palette's swatch board ({@link DimensionStructureVariantsSwatches})
 * in its place, because a run has one recording session.
 */
@SuppressWarnings("UnstableApiUsage")
public final class DimensionStructureVariantsClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (System.getenv(DimensionStructureVariantsSwatches.ENV) != null) {
            DimensionStructureVariantsSwatches.run(context);
            return;
        }
        DimensionStructureVariantsFilm.run(
                context,
                StructureVariantCatalog.VARIANTS.stream()
                        .map(StructureVariantCatalog.Variant::structure)
                        .toList());
    }
}
