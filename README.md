# DimensionStructureVariants

DimensionStructureVariants is a server-side Fabric and NeoForge mod for Minecraft 26.4.1 that adds natural cross-dimension variants of vanilla structures. Existing chunks are unchanged, so explore new chunks after installing the mod, and vanilla clients can join without the mod or a resource pack.

## Features

- **Nether fortress in the Overworld**: built from the materials of the biome it stands in, such as stone bricks in green biomes, sandstone in deserts, mud bricks in swamps, packed ice in snowy biomes, white or red mushroom blocks in mushroom fields and prismarine in oceans
- **Bastion remnant in the Overworld**: oceans only, resting on the sea floor, in prismarine in temperate and cold oceans, sandstone and coral in warm oceans and stone and ice in frozen oceans, with lava turned into water
- **End city in the Overworld**: oceans other than warm ones, where the city and its ship move together so the ship floats with its keel 3 blocks under the water, and a layout that cannot fit above the seabed is not generated
- **Plains village in the Nether**: one family of blocks per Nether biome, placed one block above the Nether's surface on a wandering patch of the biome's ground, with water turned into lava
- **End city in the Nether**: one family per Nether biome, so the Nether's own blocks form the city
- **Plains village in the End**: outer End islands only, with end-stone foundations and paths, purpur roofs and pillars, magenta glazing and end rods
- **Bastion remnant in the End**: outer End islands only, with end stone, end stone bricks and purpur, and lava turned into solid purpur
- **Nether fortress in the End**: outer End islands only, in end stone bricks, including downward supports, stairs and walls
- **Biome palettes**: every variant swaps vanilla blocks for the materials of its biome, with one palette per structure and biome (or a weighted choice between palettes, as for the white and red mushroom fortresses) and a default palette for any other biome, including biomes a datapack adds
- **Biome loot**: every chest a variant places holds the loot table of its palette, so an ocean fortress holds prismarine, nautilus shells and the heart of the sea instead of nether wart
- **Biome mobs**: the throne room and bastion spawners and mobs come from the biome's natural monster list, and a biome with no monster gets none
- **Three spread sets**: the variants use three independent random-spread structure sets, so they generate alongside vanilla structures and do not replace them

## Requirements

- Minecraft 26.4.1
- Java 25+
- [Fabric Loader](https://fabricmc.net/use/) 0.20.0+ with [Fabric API](https://modrinth.com/mod/fabric-api) ([download the latest release](https://modrinth.com/mod/fabric-api/versions)), or [NeoForge](https://neoforged.net/) 26.4.0.0-beta+

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [Palettes and placement rules](docs/PALETTES.md) - the blocks each variant uses and where each generates
- [Development](docs/DEVELOPMENT.md) - GameTests, showcase recording and placement implementation
- [Icon](docs/icon/README.md) - artwork source and credits
