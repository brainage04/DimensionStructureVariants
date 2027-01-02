# Development

This page covers only what differs from [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md).

## Tests

The GameTests cover the registry, biome targeting, natural structure sets, End solid ground, palettes, placement context and natural generation. The natural-generation test places a vanilla fortress and the Overworld fortress variant through the FEATURES step's `WorldGenRegion`, in a chunk two or more chunks from each start's centre, as natural generation does, because a GameTest world makes no structure starts of its own.

`WeightedPickTest` checks with jqwik that the weighted pick behind a palette role with several blocks (`WeightedPick`) stays among the role's blocks and picks each about as often as its weight says. It also pins the pick to a reference copy of its arithmetic, so a structure keeps its blocks from one release to the next.

`StructurePalettesTest` checks the palette table and lookup without a server. A variant centred in a biome its rules do not name (a beach, a warm ocean, a datapack Nether biome) gets its default palette. A table with an unknown block id or a structure without a default fails to load.

`:fabric:pitest` runs mutation tests on `WeightedPick` against those tests. It is not part of `check`. The report is written to `fabric/build/reports/pitest`.

## Showcase recording

`DimensionStructureVariantsShowcase` in the `recording` source set (`fabric/src/recording`) films each of the eight variants in terrain that generated with it. Every variant has two shots with the same camera path: first in a film-only dimension with the same seed and none of the mod's structures, then with them.

Before the client joins, the film searches up to twelve places for each variant and picks the camera path (`CameraPlan`) that sees the most of the structure's pieces. `ChunkGeneratorMixin` leaves the mod's structures out of the film-only dimensions, and `WorldOptionsMixin` turns structures on, because Fabric's test world is created without them. The mod never loads either mixin.

CI and the merge check run the short film profile (`CLIENT_GAMETEST_PROFILE=smoke`). Before you push a `v*` tag, run the whole film once and only tag when it passes:

```shell
env -u CLIENT_GAMETEST_PROFILE xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew --no-daemon :fabric:runProductionClientGameTest
```

### Matched placement gallery

Use the client GameTest with `DSV_GALLERY_DIR` pointing to a new output directory to take stills instead of filming the showcase:

```shell
DSV_GALLERY_DIR="$PWD/build/placements" xvfb-run -n 244 -a -s "-screen 0 1920x1080x24" ./gradlew :fabric:runProductionClientGameTest
```

`placements.tsv` lists the seed, start chunk, bounds, piece count, square size and camera for every natural start. Each pair uses the same view with the HUD hidden. The suffix in its filename is the noise biome at the structure's centre, which selects its palette; where a biome chooses between palettes, as the mushroom fields do, the palette name follows the biome (for example `fortress_overworld-mushroom_fields-fortress_mushroom_white`). The plain dimensions omit the mod's structures. The spectator uses night vision on the Nether roof. A whole structure fits inside the frame, but water, trees or mountains can still hide it. A fortress under a mountain can leave the surface unchanged.

Set `DSV_GALLERY_FILTER` to a full-name regular expression such as `fortress_overworld-desert|village_end-end_highlands` to photograph just those pairs. The full survey still determines the shared square of chunks. Rerun in the same directory to resume after an interruption, or choose a new directory for a fresh take.

## Placement implementation

The palette table lives in [`palettes.json`](../common/src/main/resources/dimensionstructurevariants/palettes.json), outside `data/`, because it is read from the mod's jar and not from datapacks. A role set names a role for each block a vanilla structure places. A palette gives each role its blocks, and a structure names the palette each of its biomes uses (or several palettes with weights, as the mushroom fields do for its white and red fortresses) and a `default` palette for every biome its rules do not name, such as a beach at the centre of an ocean bastion or a biome a datapack adds to `#minecraft:is_nether`. `StructurePalettes` reads the table once, checks that every block id exists and that every palette answers every role its structure uses (an explicit null keeps the vanilla block), and compiles a block-state map per structure and palette.

`StructureStartMixin` picks the palette from the biome at the structure start's centre, and where that biome names several palettes it picks one with a weighted hash of the start's centre position, so all chunks of one structure share it; it then lays the palette's ground before the pieces are placed (`StructureGround`). Structures outside the mod's namespace return before any biome is read. During natural generation the start's centre can lie in a chunk the decorating `WorldGenRegion` may not read, so there the biome comes from the generator's biome source (`getUncachedNoiseBiome`), which is the noise biome a freshly generated chunk stores, except where the chunk is blended with chunks from before 1.18. Placement through a `ServerLevel` (`/place`, the GameTests and the film) reads the chunk's stored biome. Template, jigsaw and procedural fortress writes then pass through the active palette (`StructureBlockMixin`, a hook on `setBlock` that also reads the position). A role may name several blocks with weights, for example `{"minecraft:stone_bricks": 10, "minecraft:cracked_stone_bricks": 3}`. The block at a position comes from a hash of the packed block position alone, so a structure looks the same every time its world generates. Compatible block-state properties are preserved, including horizontal wall attachments, and a number the target block cannot hold, such as a wheat age of 7 on nether wart's 0 to 3, is cut down to the target's largest so a grown crop turns into grown wart. Unrelated structures and later terrain or player block writes are untouched.

`StructureGround` lays the ground in every open column under the pieces and in each column whose distance to the nearest piece stays under an edge of 4 blocks, which simplex noise moves by up to 3 blocks either way, so the patch has the round, wandering outline of terrain and stays inside the 12 blocks a structure with terrain adaptation adds to its bounding box. A palette's `ground` may also name several blocks with weights, picked per clump of about 4 blocks whose borders the noise bends, and its `ground_feature` names a feature (a planted crimson or warped fungus) that grows with the given chance on a ground column at least 5 blocks from every piece.

The Nether village pools under `worldgen/template_pool/village_nether` are rigid copies of the plains pools, so every piece stands at the structure's own height instead of following the terrain. Its `start_height` of 1, projected onto the `WORLD_SURFACE_WG` heightmap like a vanilla village's, puts that height one block above the first free block over the generator's terrain. In the vanilla Nether that block is y 128, over the roof, so the pieces stand at y 129, which leaves the ground layer its palettes name (crimson nylium, warped nylium, soul soil, netherrack or blackstone) at y 128. The bedrock roof at y 127 stays untouched. Its `dimension_padding` of 1 at the top drops a start whose centre piece would reach the dimension's top block or beyond (`JigsawPlacement.java:168-178`), which happens only where a datapack's Nether terrain reaches the build limit: projected onto that terrain, the village would lie wholly above the world.

Custom Nether/End villager types are not added: in Minecraft 26.3, villager types are a built-in static registry rather than a datapack-loaded dynamic registry. New types and their client textures would break the no-client-requirement contract. Existing vanilla villagers and professions remain unchanged.
