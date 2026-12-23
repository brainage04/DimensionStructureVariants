package io.github.brainage04.dimensionstructurevariants;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class DimensionStructureVariantsGameTest {
    @GameTest
    public void aFloatingShipKeepsItsGateArmAligned(final GameTestHelper helper) {
        SeaCityAlignmentRegressionGameTests.aFloatingShipKeepsItsGateArmAligned(helper);
    }

    @GameTest(maxTicks = 400)
    public void oceanCitiesOnRealTerrainKeepTheirShipAndAlignment(final GameTestHelper helper) {
        EndCityAtSeaGameTests.oceanCitiesOnRealTerrainKeepTheirShipAndAlignment(helper);
    }

    @GameTest
    public void allVariantsAreRegisteredForTheirTargetDimensions(final GameTestHelper helper) {
        VariantRegistrationGameTests.allVariantsAreRegisteredForTheirTargetDimensions(helper);
    }

    @GameTest
    public void allVariantsBelongToNaturalStructureSets(final GameTestHelper helper) {
        VariantRegistrationGameTests.allVariantsBelongToNaturalStructureSets(helper);
    }

    @GameTest(maxTicks = 200)
    public void endIslandVariantsOnlyStartOnSolidGround(final GameTestHelper helper) {
        SolidGroundGameTests.endIslandVariantsOnlyStartOnSolidGround(helper);
    }

    @GameTest(maxTicks = 400)
    public void endVillageFarmWaterStaysInItsFarm(final GameTestHelper helper) {
        EndVillageGameTests.endVillageFarmWaterStaysInItsFarm(helper);
    }

    @GameTest
    public void dimensionMaterialsAndProperties(final GameTestHelper helper) {
        PaletteGameTests.dimensionMaterialsAndProperties(helper);
    }

    @GameTest
    public void biomeGroupsGetTheirOwnPalette(final GameTestHelper helper) {
        PaletteGameTests.biomeGroupsGetTheirOwnPalette(helper);
    }

    @GameTest
    public void everyTargetedBiomeResolvesAPalette(final GameTestHelper helper) {
        PaletteGameTests.everyTargetedBiomeResolvesAPalette(helper);
    }

    @GameTest
    public void placementRestoresContextAfterSuccessAndFailure(final GameTestHelper helper) {
        PaletteGameTests.placementRestoresContextAfterSuccessAndFailure(helper);
    }

    @GameTest
    public void nestedAndWorkerContextsStayIsolated(final GameTestHelper helper) {
        PaletteGameTests.nestedAndWorkerContextsStayIsolated(helper);
    }

    @GameTest
    public void oceanAndIslandVariantsStayInTheirBiomes(final GameTestHelper helper) {
        BiomeRestrictionGameTests.oceanAndIslandVariantsStayInTheirBiomes(helper);
    }

    @GameTest
    public void fenceConnectionsSurviveWallConversion(final GameTestHelper helper) {
        PaletteGameTests.fenceConnectionsSurviveWallConversion(helper);
    }

    @GameTest
    public void fortressWallsAreTexturedAndWindowsSeeThrough(final GameTestHelper helper) {
        PaletteGameTests.fortressWallsAreTexturedAndWindowsSeeThrough(helper);
    }

    @GameTest
    public void villageGroundIsANaturalPatch(final GameTestHelper helper) {
        PaletteGameTests.villageGroundIsANaturalPatch(helper);
    }

    @GameTest
    public void structuresPlaceFromAChunkAwayFromTheirCentre(final GameTestHelper helper) {
        NaturalGenerationGameTests.structuresPlaceFromAChunkAwayFromTheirCentre(helper);
    }

    @GameTest
    public void theNetherVillageStandsOnItsGeneratorsSurface(final GameTestHelper helper) {
        NaturalGenerationGameTests.theNetherVillageStandsOnItsGeneratorsSurface(helper);
    }

    @GameTest
    public void accentPiecesWearTheAccentBlock(final GameTestHelper helper) {
        PaletteGameTests.accentPiecesWearTheAccentBlock(helper);
    }

    @GameTest(maxTicks = 200)
    public void placedFortressWearsTheAccentInItsPieces(final GameTestHelper helper) {
        PaletteGameTests.placedFortressWearsTheAccentInItsPieces(helper);
    }

    @GameTest
    public void snowyFortressWeightsBlocksByStrength(final GameTestHelper helper) {
        PaletteGameTests.snowyFortressWeightsBlocksByStrength(helper);
    }

    @GameTest
    public void rareBlocksKeepTheirShare(final GameTestHelper helper) {
        PaletteGameTests.rareBlocksKeepTheirShare(helper);
    }

    @GameTest(maxTicks = 200)
    public void endCityInTheNetherLeavesNoPurpur(final GameTestHelper helper) {
        EndCityNetherGameTests.endCityInTheNetherLeavesNoPurpur(helper);
    }

    @GameTest(maxTicks = 200)
    public void netherVillageFarmsUseSoulSandAndKeepComposters(final GameTestHelper helper) {
        NetherVillageGameTests.netherVillageFarmsUseSoulSandAndKeepComposters(helper);
    }

    @GameTest
    public void badlandsFortressUsesNoTerracotta(final GameTestHelper helper) {
        PaletteGameTests.badlandsFortressUsesNoTerracotta(helper);
    }

    @GameTest
    public void villageGroundHoldsNoBoneOrGildedBlocks(final GameTestHelper helper) {
        PaletteGameTests.villageGroundHoldsNoBoneOrGildedBlocks(helper);
    }

    @GameTest(maxTicks = 200)
    public void everyPaletteShowsInThePlacedStructure(final GameTestHelper helper) {
        PaletteGameTests.everyPaletteShowsInThePlacedStructure(helper);
    }

    @GameTest(maxTicks = 200)
    public void jungleFortressesGrowVines(final GameTestHelper helper) {
        PaletteGameTests.jungleFortressesGrowVines(helper);
    }

    @GameTest
    public void everyMovedStructureNamesItsOwnLootTable(final GameTestHelper helper) {
        LootAndMobGameTests.everyMovedStructureNamesItsOwnLootTable(helper);
    }

    @GameTest(maxTicks = 200)
    public void movedStructuresPlaceTheirOwnLoot(final GameTestHelper helper) {
        LootAndMobGameTests.movedStructuresPlaceTheirOwnLoot(helper);
    }

    @GameTest(maxTicks = 200)
    public void fortressThroneSpawnerTakesAMonsterOfItsBiome(final GameTestHelper helper) {
        LootAndMobGameTests.fortressThroneSpawnerTakesAMonsterOfItsBiome(helper);
    }

    @GameTest(maxTicks = 200)
    public void bastionMobsAreTheBiomesMonsters(final GameTestHelper helper) {
        LootAndMobGameTests.bastionMobsAreTheBiomesMonsters(helper);
    }

    @GameTest(maxTicks = 200)
    public void placedBastionsHoldNoNetherMob(final GameTestHelper helper) {
        LootAndMobGameTests.placedBastionsHoldNoNetherMob(helper);
    }

    @GameTest(maxTicks = 400)
    public void endIslandStartsSitOnAnIslandThatReachesThem(final GameTestHelper helper) {
        SolidGroundGameTests.endIslandStartsSitOnAnIslandThatReachesThem(helper);
    }

    @GameTest(maxTicks = 200)
    public void templateEntitiesThatAreNotMobsStayAsTheyAre(final GameTestHelper helper) {
        LootAndMobGameTests.templateEntitiesThatAreNotMobsStayAsTheyAre(helper);
    }

    @GameTest(maxTicks = 200)
    public void fortressEndTakesItsBiomesFromItsOwnTag(final GameTestHelper helper) {
        VariantRegistrationGameTests.fortressEndTakesItsBiomesFromItsOwnTag(helper);
    }

    @GameTest(maxTicks = 200)
    public void templateIronGolemsStayAsTheTemplateHasThem(final GameTestHelper helper) {
        LootAndMobGameTests.templateIronGolemsStayAsTheTemplateHasThem(helper);
    }

    @GameTest(maxTicks = 400)
    public void oceanCitiesKeepTheirVanillaAlignmentAndFloatTheirShip(final GameTestHelper helper) {
        EndCityAtSeaGameTests.oceanCitiesKeepTheirVanillaAlignmentAndFloatTheirShip(helper);
    }

    @GameTest(maxTicks = 400)
    public void landEndCitiesAreVanillas(final GameTestHelper helper) {
        EndCityAtSeaGameTests.landEndCitiesAreVanillas(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesOverAShelfTooShallowForTheirShipAreRefused(final GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesOverAShelfTooShallowForTheirShipAreRefused(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesOverALavaSeaAreVanillas(final GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesOverALavaSeaAreVanillas(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesInAFrozenOceanKeepTheirShip(final GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesInAFrozenOceanKeepTheirShip(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesInDeepWaterRespectTheirFullHeight(final GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesInDeepWaterRespectTheirFullHeight(helper);
    }

    @GameTest(maxTicks = 400)
    public void icebergsLeaveTheHullOfAnEndCityShipAlone(final GameTestHelper helper) {
        EndShipIceGameTests.icebergsLeaveTheHullOfAnEndCityShipAlone(helper);
    }

    @GameTest(maxTicks = 400)
    public void blueIceLeavesTheHullOfAnEndCityShipAlone(final GameTestHelper helper) {
        EndShipIceGameTests.blueIceLeavesTheHullOfAnEndCityShipAlone(helper);
    }

    @GameTest(maxTicks = 400)
    public void anEndCityShipPlacementClearsTheSurfaceIceInItsBox(final GameTestHelper helper) {
        EndShipIceGameTests.anEndCityShipPlacementClearsTheSurfaceIceInItsBox(helper);
    }

    @GameTest(maxTicks = 400)
    public void aFeaturesRegionReadsOnlyTheStartsItMayRead(final GameTestHelper helper) {
        EndShipIceGameTests.aFeaturesRegionReadsOnlyTheStartsItMayRead(helper);
    }

    @GameTest(maxTicks = 400)
    public void aShipStaysGuardedAfterAResourceReload(final GameTestHelper helper) {
        EndShipIceGameTests.aShipStaysGuardedAfterAResourceReload(helper);
    }

    @GameTest(maxTicks = 400)
    public void aNonShipEndCityPieceKeepsTheIceInItsMarkerCells(final GameTestHelper helper) {
        EndShipIceGameTests.aNonShipEndCityPieceKeepsTheIceInItsMarkerCells(helper);
    }

    @GameTest(maxTicks = 400)
    public void anIcebergLeavesAShipMooredEightChunksFromItsStart(final GameTestHelper helper) {
        EndShipIceGameTests.anIcebergLeavesAShipMooredEightChunksFromItsStart(helper);
    }

    @GameTest(maxTicks = 400)
    public void anIcebergLeavesTheShipOfADryCity(final GameTestHelper helper) {
        EndShipIceGameTests.anIcebergLeavesTheShipOfADryCity(helper);
    }

    @GameTest(maxTicks = 400)
    public void aShipBoxSurvivesSavingTheChunkThatHoldsIt(final GameTestHelper helper) {
        EndShipIceGameTests.aShipBoxSurvivesSavingTheChunkThatHoldsIt(helper);
    }

    @GameTest(maxTicks = 400)
    public void unfitAlignedCitiesAreRefusedWithoutMovingAnyPiece(final GameTestHelper helper) {
        EndCityAtSeaGameTests.unfitAlignedCitiesAreRefusedWithoutMovingAnyPiece(helper);
    }
}
