package io.github.brainage04.dimensionstructurevariants.fabric;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.EndCityAtSea;
import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class DimensionStructureVariantsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        DimensionStructureVariants.initialize();
        ShipBoxes.install(new FabricShipBoxStorage());
        Registry.register(
                BuiltInRegistries.STRUCTURE_TYPE,
                DimensionStructureVariants.of(EndCityAtSea.NAME),
                EndCityAtSea.TYPE);
    }
}
