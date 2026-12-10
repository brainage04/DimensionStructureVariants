package io.github.brainage04.dimensionstructurevariants.neoforge;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.EndCityAtSea;
import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@Mod(DimensionStructureVariants.MOD_ID)
public final class DimensionStructureVariantsNeoForge {
    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, DimensionStructureVariants.MOD_ID);

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(
                    NeoForgeRegistries.ATTACHMENT_TYPES, DimensionStructureVariants.MOD_ID);

    private static final DeferredHolder<AttachmentType<?>, AttachmentType<List<BoundingBox>>>
            SHIP_BOXES =
                    ATTACHMENT_TYPES.register(
                            "ship_boxes",
                            () ->
                                    AttachmentType.builder(() -> List.<BoundingBox>of())
                                            .serialize(BoundingBox.CODEC.listOf().fieldOf("boxes"))
                                            .build());

    static {
        STRUCTURE_TYPES.register(EndCityAtSea.NAME, () -> EndCityAtSea.TYPE);
    }

    public DimensionStructureVariantsNeoForge(final IEventBus modBus) {
        DimensionStructureVariants.initialize();
        ShipBoxes.install(new NeoForgeShipBoxStorage(SHIP_BOXES));
        STRUCTURE_TYPES.register(modBus);
        ATTACHMENT_TYPES.register(modBus);
    }
}
