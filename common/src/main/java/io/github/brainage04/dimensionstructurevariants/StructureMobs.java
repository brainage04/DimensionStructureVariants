package io.github.brainage04.dimensionstructurevariants;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/**
 * The mobs a moved structure's pieces place (the fortress throne room's spawner, the bastion's
 * piglins, hoglins and magma cube spawner) come from the monster list of the biome they stand in,
 * the list natural spawning reads there ({@code ChunkGenerator.getMobsAt}, {@code
 * ChunkGenerator.java:473-497}). A variant opts in with {@code monsters_from_biome} in {@code
 * palettes.json}.
 */
public final class StructureMobs {
    private static final String SPAWNER_ID = "minecraft:mob_spawner";

    private StructureMobs() {}

    /** Whether the structure being placed takes its mobs from the biome. */
    public static boolean replaces() {
        final StructurePalettes.Palette palette = StructurePalettes.active();
        return palette != null && palette.biomeMonsters();
    }

    /**
     * A monster of the biome at {@code pos}, or empty where the biome spawns none. The pick follows
     * from {@code pos} alone, so a structure holds the same mobs every time the world generates it.
     */
    public static Optional<EntityType<?>> monsterAt(final LevelReader level, final BlockPos pos) {
        final MobSpawnSettings spawns =
                level.environmentAttributes()
                        .getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, pos);
        return spawns.getMobsToSpawn(MobCategory.MONSTER)
                .getRandom(RandomSource.create(HashCommon.mix(pos.asLong())))
                .map(data -> data.type());
    }

    /**
     * {@code info} with the spawner's mob swapped for a monster of the biome at its position, or
     * air where the biome has none; any other block is returned as it is.
     */
    public static StructureBlockInfo biomeSpawner(
            final LevelReader level, final StructureBlockInfo info) {
        final CompoundTag nbt = info.nbt();
        if (nbt == null || !SPAWNER_ID.equals(nbt.getStringOr("id", ""))) {
            return info;
        }
        final Optional<EntityType<?>> type = monsterAt(level, info.pos());
        if (type.isEmpty()) {
            return new StructureBlockInfo(info.pos(), Blocks.AIR.defaultBlockState(), null);
        }
        final CompoundTag entity = new CompoundTag();
        entity.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(type.get()).toString());
        final CompoundTag spawnData = new CompoundTag();
        spawnData.put("entity", entity);
        final CompoundTag potential = new CompoundTag();
        potential.put("data", spawnData.copy());
        potential.putInt("weight", 1);
        final ListTag potentials = new ListTag();
        potentials.add(potential);
        final CompoundTag swapped = nbt.copy();
        swapped.put("SpawnData", spawnData);
        swapped.put("SpawnPotentials", potentials);
        return new StructureBlockInfo(info.pos(), info.state(), swapped);
    }

    /**
     * The entity tag a template entity at {@code pos} becomes: a monster of the biome, standing
     * where the template put the original, or empty where the biome has none. An entity that is no
     * mob stays as it is.
     */
    public static Optional<CompoundTag> biomeMob(
            final LevelReader level, final BlockPos pos, final CompoundTag tag) {
        if (!isMob(tag)) {
            return Optional.of(tag);
        }
        return monsterAt(level, pos)
                .map(
                        type -> {
                            final CompoundTag mob = new CompoundTag();
                            mob.putString(
                                    "id", BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
                            mob.put("Pos", tag.get("Pos"));
                            mob.putBoolean("PersistenceRequired", true);
                            return mob;
                        });
    }

    /**
     * Whether the template entity is a mob: its type has a mob category, which item frames, armor
     * stands, minecarts and the other things a template holds do not ({@code MobCategory.MISC}). An
     * iron golem or a villager is a {@code Mob} in that category and stays on purpose: no monster
     * replaces it well (owner, 29 Nov 2026), though vanilla's template placement would test {@code
     * instanceof Mob} ({@code StructureTemplate.java:505-506}).
     */
    private static boolean isMob(final CompoundTag tag) {
        final Identifier id = Identifier.tryParse(tag.getStringOr("id", ""));
        return id != null
                && BuiltInRegistries.ENTITY_TYPE
                        .getOptional(id)
                        .map(type -> type.getCategory() != MobCategory.MISC)
                        .orElse(false);
    }
}
