package io.github.brainage04.dimensionstructurevariants.neoforge;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.EndCityAtSea;
import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(DimensionStructureVariants.MOD_ID)
public final class DimensionStructureVariantsNeoForge {
    public DimensionStructureVariantsNeoForge(final IEventBus modBus) {
        DimensionStructureVariants.initialize();
        ShipBoxes.install(new NeoForgeShipBoxStorage());
        modBus.addListener(DimensionStructureVariantsNeoForge::register);
    }

    private static void register(final RegisterEvent event) {
        event.register(
                Registries.STRUCTURE_TYPE,
                DimensionStructureVariants.of(EndCityAtSea.NAME),
                () -> EndCityAtSea.TYPE);
        event.register(
                NeoForgeRegistries.Keys.ATTACHMENT_TYPES,
                DimensionStructureVariants.of("ship_boxes"),
                () -> NeoForgeShipBoxStorage.BOXES);
    }
}
