package io.github.brainage04.dimensionstructurevariants.forge;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.EndCityAtSea;
import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;

@Mod(DimensionStructureVariants.MOD_ID)
public final class DimensionStructureVariantsForge {
    public DimensionStructureVariantsForge(final FMLJavaModLoadingContext context) {
        DimensionStructureVariants.initialize();
        ShipBoxes.install(new ForgeShipBoxStorage());
        RegisterEvent.getBus(context.getModBusGroup())
                .addListener(DimensionStructureVariantsForge::register);
    }

    private static void register(final RegisterEvent event) {
        event.register(
                Registries.STRUCTURE_TYPE,
                DimensionStructureVariants.of(EndCityAtSea.NAME),
                () -> EndCityAtSea.TYPE);
    }
}
