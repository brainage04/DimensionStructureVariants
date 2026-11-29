package io.github.brainage04.dimensionstructurevariants.neoforge;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.EndCityAtSea;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(DimensionStructureVariants.MOD_ID)
public final class DimensionStructureVariantsNeoForge {
    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, DimensionStructureVariants.MOD_ID);

    static {
        STRUCTURE_TYPES.register(EndCityAtSea.NAME, () -> EndCityAtSea.TYPE);
    }

    public DimensionStructureVariantsNeoForge(IEventBus modBus) {
        DimensionStructureVariants.initialize();
        STRUCTURE_TYPES.register(modBus);
    }
}
