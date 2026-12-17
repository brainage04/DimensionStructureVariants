# Development

This page covers only what differs from [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md).

## Tests

The GameTests cover the registry, biome targeting, natural structure sets, End solid ground, palettes, placement context and natural generation. The natural-generation test places a vanilla fortress and the Overworld fortress variant through the FEATURES step's `WorldGenRegion`, in a chunk two or more chunks from each start's centre, as natural generation does, because a GameTest world makes no structure starts of its own.

`WeightedPickTest` checks with jqwik that the weighted pick behind a palette role with several blocks (`WeightedPick`) stays among the role's blocks and picks each about as often as its weight says. It also pins the pick to a reference copy of its arithmetic, so a structure keeps its blocks from one release to the next. `StructurePalettesTest` checks the palette table and lookup without a server. A variant centred in a biome its rules do not name (a beach, a warm ocean, a datapack Nether biome) gets its default palette, a table with an unknown block id or a structure without a default fails to load, and a lookup through a FEATURES `WorldGenRegion` reads no chunk the region withholds.

`:fabric:pitest` runs mutation tests on `WeightedPick` against those tests. It is not part of `check`. The report is written to `fabric/build/reports/pitest`.

## Showcase recording

The film lives in the `recording` source set (`fabric/src/recording`): `DimensionStructureVariantsFilm` with its camera (`ShowcaseCamera`), its biome panel (`StageCaptionPanel`) and the film-only mixins. MinecraftModConventions removes atmospheric and render-distance fog during recording. `fabric/src/gametest` holds only tests. Its client GameTest, `DimensionStructureVariantsClientGameTest`, runs the film over the variants of `StructureVariantCatalog`.

`DimensionStructureVariantsFilm` groups every variant of one structure across its dimensions and biomes. Each biome follows 120 camera poses at 60 frames a second: a quarter turn at a constant angular step, with the next biome starting where the previous one ended. The camera targets the centre of the complete occupied bounding box at a fixed height and uses a 20-degree elevation, or 35 degrees in the End so the island terrain sits behind dark structures. Its radius fits the solid blocks in the occupied box, reduced to eight-block cells, inside the client's vertical and aspect-scaled horizontal field of view, with a 92% framing margin. The old sphere bound left wide structures small in frame. Frame 60 is the palette switch. The camera holds while the server swaps the blocks and the client rebuilds them, then continues at the next angle. Each palette half writes its stage end marker seven frames before its last frame, so the trim's 0.12 s tail still yields exactly 60 frames per half and no held frames enter the cut. The clock stays at noon and the camera player has Night Vision. Before the shot, natural spawning and the structure's spawners run with the player in creative mode. The recording logs every applied camera frame and checks it against the plan. `STAGE_START` and `STAGE_END` markers delimit each half for the cutter.

Each shot opens on the structure's pieces in their vanilla blocks and switches to the mod's palette halfway through the shot. The test keeps the blocks the mod built, places the same pieces again as the vanilla structure (`minecraft:fortress`, `minecraft:bastion_remnant`, `minecraft:end_city` or `minecraft:village_plains`) and writes the kept blocks back at frame 60. `DimensionStructureVariantsFilm.writeBack` restores fluids first so lava does not meet vanilla water that has yet to be replaced. A Nether stage goes back to its bare roof first because the village's ground patch and fungi belong to the palette. The test removes entities placed by the duplicate vanilla structure. The pop-in check takes a fresh set of built sections after the client rebuilds the switched blocks. The caption panel lists the palette's biomes and marks the palette as on after that rebuild completes.

End stages stand on terrain that generated with the structure's start already in its chunk, as natural generation does, so the terrain rises under the pieces where the structure's terrain adaptation says. The test server makes no structure starts itself (MinecraftModConventions turns `generate-structures` off), so the test gives the start to its chunk before the chunks around it generate.

```shell
./gradlew --no-daemon :fabric:recordClientGameTest
GTR_RECORDING_DISPLAY=:1 ./gradlew --no-daemon :fabric:recordClientGameTest
DSV_STAGES=fortress_overworld/desert,village_nether ./gradlew --no-daemon :fabric:recordClientGameTest
```

The first command records at 60 frames a second offscreen on the graphics card on Linux. `GTR_RECORDING_DISPLAY=:1` records an X display that already has the machine's graphics card behind its GLX (an `Xorg` on the card, or `:0` on a machine whose desktop runs on it) instead of the offscreen display or the recorder's own `Xvfb`. The recording's metadata then names the graphics device, the presented frame rate and the reason when the software path was kept.

The server sends the structure's occupied chunks plus two chunks of padding, or five chunks around the Overworld End city so the water covers the camera path. The client receives that entire rectangle and rehearses the complete camera path before filming. The recording fails if the renderer still builds new sections after its rehearsal limit. Ocean stages use one water height throughout the rectangle. The Overworld End city uses a 96-block-deep diagnostic sea so a complete city can retain its ship-to-gate alignment while its ship floats. Its sea is filled after the structure is placed and re-filled after the vanilla pieces are placed, and foundations cleared for the vanilla half are water sources. Both the vanilla and palette states fail the run if any air or non-source fluid remains in that sea volume.

Before the client tracks a stage's chunks, the disposable server scene clears blocks below its floor: in the Nether everything below the generated roof layer (`groundY`), and in the End everything below the lowest occupied structure block minus two chunks (32 blocks). Vanilla chunk tickets are X/Z only, so chunk sections still load. The cleared blocks mean no terrain below that floor is sent or drawn, and the source game data is untouched. The Nether variants place their pieces above the roof through the mod's normal placement code.

Set `DSV_GALLERY=1` to include every ocean palette group and save one structure picture per palette under the client run directory's `build/dsv-gallery/`. This mode also saves fortress window materials, close views of End rods and ocean ladders, and rejected shallow-sea alignment previews. The window materials affect only these disposable recording scenes and are restored after capture.

Cut the film with MinecraftModConventions' [`scripts/trim_stages.py`](https://github.com/brainage04/MinecraftModConventions/blob/main/scripts/trim_stages.py):

```shell
python3 ../MinecraftModConventions/scripts/trim_stages.py LOG VIDEO.mp4 OUT.mp4 META.json
```

The cutter uses the markers and caption record to keep each filmed half with its audio, including a short tail after its end marker. It removes preparation and palette rebuilding between halves. The film writes marker times on MMC's presentation clock. `tools/cut_film.py` expects wall-clock camera timestamps and cannot cut these recordings.

`DSV_STAGES` (comma separated stage ids such as `fortress_overworld/desert`, or variant ids) films only those stages.

Run the film continuity check after cutting:

```shell
python3 tools/check_film_continuity.py LOG FILM.mp4 FILM.stages.json
```

It checks the grouped stage order, 23 grouped biome stages, 60 frames per palette half at 60 fps, the marker-to-trim frame mapping, continuous 0.75-degree camera steps across every palette and biome cut, and that the decoded frames on both sides of each cut differ. Its unit tests run with `python3 -m unittest test_check_film_continuity.py` in `tools/`.

Without `DSV_STAGES`, `CLIENT_GAMETEST_PROFILE=smoke` films one stage of each structure (bastion, end city, fortress, village), spread over the three dimensions. Both CI jobs that start the client run that profile, because the full run takes much longer. Items that mobs dropped as they died while a stage was populated are removed before its shot and logged. Any other loose item, chest loot above all, fails the run.

A biome's drone is a streamed sound, so the sound engine holds four one-second buffers of it and
refills them once per frame (`ChannelAccess.scheduleTick`, reached from `SoundEngine.tick`). Placing a
stage's structure stalls the client for seconds, the buffers run dry, the engine drops the loop, and
vanilla never replays it until the player's ambient setting changes (`BiomeAmbientSoundsHandler.tick`
only reacts to a changed loop event). The recording client therefore runs `AmbientLoopKeeperMixin`,
which forgets a loop instance the engine has dropped so the handler recreates it, and logs each
restart. The mixin is in the recording source set and is never loaded by the mod.

## Placement implementation

The palette table lives in [`palettes.json`](../common/src/main/resources/dimensionstructurevariants/palettes.json), outside `data/`, because it is read from the mod's jar and not from datapacks. A role set names a role for each block a vanilla structure places. A palette gives each role the block of one biome, and a structure names the palette each of its biomes uses and a `default` palette for every biome its rules do not name, such as a beach at the centre of an ocean bastion or a biome a datapack adds to `#minecraft:is_nether`. `StructurePalettes` reads the table once, checks that every block id exists and that every palette answers every role its structure uses (an explicit null keeps the vanilla block), and compiles a block-state map per structure and palette.

`StructureStartMixin` picks the palette from the biome at the structure start's centre, so all chunks of one structure share it, and lays the palette's ground before the pieces are placed (`StructureGround`). Structures outside the mod's namespace return before any biome is read. During natural generation the start's centre can lie in a chunk the decorating `WorldGenRegion` may not read, so there the biome comes from the generator's biome source (`getUncachedNoiseBiome`), which is the noise biome a freshly generated chunk stores, except where the chunk is blended with chunks from before 1.18. Placement through a `ServerLevel` (`/place`, the GameTests and the film) reads the chunk's stored biome. Template, jigsaw and procedural fortress writes then pass through the active palette (`StructureBlockMixin`, a hook on `setBlock` that also reads the position). A role may name several blocks with weights, for example `{"minecraft:stone_bricks": 10, "minecraft:cracked_stone_bricks": 3}`. The block at a position comes from a hash of the packed block position alone, so a structure looks the same every time its world generates. Compatible block-state properties are preserved, including horizontal wall attachments, and a number the target block cannot hold, such as a wheat age of 7 on nether wart's 0 to 3, is cut down to the target's largest so a grown crop turns into grown wart. Unrelated structures and later terrain or player block writes are untouched.

`StructureGround` lays the ground in every open column under the pieces and in each column whose distance to the nearest piece stays under an edge of 4 blocks, which simplex noise moves by up to 3 blocks either way, so the patch has the round, wandering outline of terrain and stays inside the 12 blocks a structure with terrain adaptation adds to its bounding box. A palette's `ground` may also name several blocks with weights, picked per clump of about 4 blocks whose borders the noise bends, and its `ground_feature` names a feature (a planted crimson or warped fungus) that grows with the given chance on a ground column at least 5 blocks from every piece.

The Nether village pools under `worldgen/template_pool/village_nether` are rigid copies of the plains pools, so every piece stands at the structure's own height instead of following the terrain. Its `start_height` of 1, projected onto the `WORLD_SURFACE_WG` heightmap like a vanilla village's, puts that height one block above the first free block over the generator's terrain. In the vanilla Nether that block is y 128, over the roof, so the pieces stand at y 129, which leaves the ground layer its palettes name (crimson nylium, warped nylium, soul soil, netherrack or blackstone) at y 128. The bedrock roof at y 127 stays untouched. Its `dimension_padding` of 1 at the top drops a start whose centre piece would reach the dimension's top block or beyond (`JigsawPlacement.java:168-178`), which happens only where a datapack's Nether terrain reaches the build limit: projected onto that terrain, the village would lie wholly above the world.

Custom Nether/End villager types are not added: in Minecraft 26.3, villager types are a built-in static registry rather than a datapack-loaded dynamic registry. New types and their client textures would break the no-client-requirement contract. Existing vanilla villagers and professions remain unchanged.
