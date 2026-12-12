package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.dimensionstructurevariants.StructureMobs;
import io.github.brainage04.dimensionstructurevariants.StructurePalettes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(StructureTemplate.class)
abstract class StructureTemplateMixin {
    // Vanilla placeInWorld calls the 5-arg overload and NeoForge calls the 6-arg overload, so wrap
    // both.
    @WrapMethod(method = "createEntityIgnoreException")
    private static Optional<Entity> createEntityIgnoreException$biomeMob(
            final ProblemReporter reporter,
            final ServerLevelAccessor level,
            final CompoundTag tag,
            final Operation<Optional<Entity>> original) {
        if (!StructureMobs.replaces()) {
            return original.call(reporter, level, tag);
        }
        final Optional<Vec3> at = tag.read("Pos", Vec3.CODEC);
        if (at.isEmpty()) {
            return original.call(reporter, level, tag);
        }
        return StructureMobs.biomeMob(level, BlockPos.containing(at.get()), tag)
                .flatMap(mob -> original.call(reporter, level, mob));
    }

    @WrapMethod(
            method =
                    "processBlockInfos(Lnet/minecraft/world/level/ServerLevelAccessor;"
                            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;"
                            + "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings;"
                            + "Ljava/util/List;)Ljava/util/List;")
    private static List<StructureBlockInfo> processBlockInfos$biomeSpawners(
            final ServerLevelAccessor level,
            final BlockPos position,
            final BlockPos referencePos,
            final StructurePlaceSettings settings,
            final List<StructureBlockInfo> infos,
            final Operation<List<StructureBlockInfo>> original) {
        StructurePalettes.prepareTemplateSurfaces(level, position, settings, infos);
        return dimensionstructurevariants$swapSpawners(
                level, original.call(level, position, referencePos, settings, infos));
    }

    @WrapMethod(
            method =
                    "processBlockInfos(Lnet/minecraft/world/level/ServerLevelAccessor;"
                            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;"
                            + "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings;"
                            + "Ljava/util/List;"
                            + "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;)"
                            + "Ljava/util/List;",
            require = 0)
    private static List<StructureBlockInfo> processBlockInfos$biomeSpawnersNeoForge(
            final ServerLevelAccessor level,
            final BlockPos position,
            final BlockPos referencePos,
            final StructurePlaceSettings settings,
            final List<StructureBlockInfo> infos,
            final StructureTemplate template,
            final Operation<List<StructureBlockInfo>> original) {
        StructurePalettes.prepareTemplateSurfaces(level, position, settings, infos);
        return dimensionstructurevariants$swapSpawners(
                level, original.call(level, position, referencePos, settings, infos, template));
    }

    @Unique
    private static List<StructureBlockInfo> dimensionstructurevariants$swapSpawners(
            final ServerLevelAccessor level, final List<StructureBlockInfo> processed) {
        if (!StructureMobs.replaces()) {
            return processed;
        }
        final List<StructureBlockInfo> swapped = new ArrayList<>(processed.size());
        for (StructureBlockInfo info : processed) {
            swapped.add(StructureMobs.biomeSpawner(level, info));
        }
        return swapped;
    }
}
