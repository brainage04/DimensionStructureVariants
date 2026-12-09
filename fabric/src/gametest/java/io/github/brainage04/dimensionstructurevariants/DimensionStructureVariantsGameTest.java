package io.github.brainage04.dimensionstructurevariants;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class DimensionStructureVariantsGameTest {
    @GameTest
    public void aFloatingShipKeepsItsGateArmAligned(GameTestHelper helper) {
        SeaCityAlignmentRegressionGameTests.aFloatingShipKeepsItsGateArmAligned(helper);
    }

    @GameTest(maxTicks = 400)
    public void oceanCitiesOnRealTerrainKeepTheirShipAndAlignment(GameTestHelper helper) {
        EndCityAtSeaGameTests.oceanCitiesOnRealTerrainKeepTheirShipAndAlignment(helper);
    }

    @GameTest
    public void allVariantsAreRegisteredForTheirTargetDimensions(GameTestHelper helper) {
        VariantRegistrationGameTests.allVariantsAreRegisteredForTheirTargetDimensions(helper);
    }

    @GameTest
    public void allVariantsBelongToNaturalStructureSets(GameTestHelper helper) {
        VariantRegistrationGameTests.allVariantsBelongToNaturalStructureSets(helper);
    }

    @GameTest(maxTicks = 200)
    public void endIslandVariantsOnlyStartOnSolidGround(GameTestHelper helper) {
        SolidGroundGameTests.endIslandVariantsOnlyStartOnSolidGround(helper);
    }

    @GameTest(maxTicks = 400)
    public void endVillageFarmWaterStaysInItsFarm(GameTestHelper helper) {
        EndVillageGameTests.endVillageFarmWaterStaysInItsFarm(helper);
    }

    @GameTest
    public void dimensionMaterialsAndProperties(GameTestHelper helper) {
        PaletteGameTests.dimensionMaterialsAndProperties(helper);
    }

    @GameTest
    public void biomeGroupsGetTheirOwnPalette(GameTestHelper helper) {
        PaletteGameTests.biomeGroupsGetTheirOwnPalette(helper);
    }

    @GameTest
    public void everyTargetedBiomeResolvesAPalette(GameTestHelper helper) {
        PaletteGameTests.everyTargetedBiomeResolvesAPalette(helper);
    }

    @GameTest
    public void placementRestoresContextAfterSuccessAndFailure(GameTestHelper helper) {
        PaletteGameTests.placementRestoresContextAfterSuccessAndFailure(helper);
    }

    @GameTest
    public void nestedAndWorkerContextsStayIsolated(GameTestHelper helper) {
        PaletteGameTests.nestedAndWorkerContextsStayIsolated(helper);
    }

    @GameTest
    public void oceanAndIslandVariantsStayInTheirBiomes(GameTestHelper helper) {
        BiomeRestrictionGameTests.oceanAndIslandVariantsStayInTheirBiomes(helper);
    }

    @GameTest
    public void frostAndSeaPalettesFollowTheFeedback(GameTestHelper helper) {
        PaletteGameTests.frostAndSeaPalettesFollowTheFeedback(helper);
    }

    @GameTest
    public void frozenColumnsAreLayeredFromTheTop(GameTestHelper helper) {
        PaletteGameTests.frozenColumnsAreLayeredFromTheTop(helper);
    }

    @GameTest
    public void noPaletteBlockIsAWall(GameTestHelper helper) {
        PaletteGameTests.noPaletteBlockIsAWall(helper);
    }

    @GameTest
    public void wallSidesBecomeBarsAndFenceConnections(GameTestHelper helper) {
        PaletteGameTests.wallSidesBecomeBarsAndFenceConnections(helper);
    }

    @GameTest
    public void fenceConnectionsSurviveWallConversion(GameTestHelper helper) {
        PaletteGameTests.fenceConnectionsSurviveWallConversion(helper);
    }

    @GameTest
    public void fortressWallsAreTexturedAndWindowsSeeThrough(GameTestHelper helper) {
        PaletteGameTests.fortressWallsAreTexturedAndWindowsSeeThrough(helper);
    }

    @GameTest
    public void villageGroundIsANaturalPatch(GameTestHelper helper) {
        PaletteGameTests.villageGroundIsANaturalPatch(helper);
    }

    @GameTest
    public void structuresPlaceFromAChunkAwayFromTheirCentre(GameTestHelper helper) {
        NaturalGenerationGameTests.structuresPlaceFromAChunkAwayFromTheirCentre(helper);
    }

    @GameTest
    public void theNetherVillageStandsOnItsGeneratorsSurface(GameTestHelper helper) {
        NaturalGenerationGameTests.theNetherVillageStandsOnItsGeneratorsSurface(helper);
    }

    @GameTest
    public void accentPiecesWearTheAccentBlock(GameTestHelper helper) {
        PaletteGameTests.accentPiecesWearTheAccentBlock(helper);
    }

    @GameTest(maxTicks = 200)
    public void placedFortressWearsTheAccentInItsPieces(GameTestHelper helper) {
        PaletteGameTests.placedFortressWearsTheAccentInItsPieces(helper);
    }

    @GameTest
    public void snowyFortressWeightsBlocksByStrength(GameTestHelper helper) {
        PaletteGameTests.snowyFortressWeightsBlocksByStrength(helper);
    }

    @GameTest
    public void rareBlocksKeepTheirShare(GameTestHelper helper) {
        PaletteGameTests.rareBlocksKeepTheirShare(helper);
    }

    @GameTest(maxTicks = 200)
    public void endCityInTheNetherLeavesNoPurpur(GameTestHelper helper) {
        EndCityNetherGameTests.endCityInTheNetherLeavesNoPurpur(helper);
    }

    @GameTest(maxTicks = 200)
    public void netherVillageFarmsUseSoulSandAndKeepComposters(GameTestHelper helper) {
        NetherVillageGameTests.netherVillageFarmsUseSoulSandAndKeepComposters(helper);
    }

    @GameTest
    public void badlandsFortressUsesNoTerracotta(GameTestHelper helper) {
        PaletteGameTests.badlandsFortressUsesNoTerracotta(helper);
    }

    @GameTest
    public void villageGroundHoldsNoBoneOrGildedBlocks(GameTestHelper helper) {
        PaletteGameTests.villageGroundHoldsNoBoneOrGildedBlocks(helper);
    }

    @GameTest(maxTicks = 200)
    public void jungleFortressesGrowVines(GameTestHelper helper) {
        PaletteGameTests.jungleFortressesGrowVines(helper);
    }

    @GameTest
    public void everyMovedStructureNamesItsOwnLootTable(GameTestHelper helper) {
        LootAndMobGameTests.everyMovedStructureNamesItsOwnLootTable(helper);
    }

    @GameTest(maxTicks = 200)
    public void movedStructuresPlaceTheirOwnLoot(GameTestHelper helper) {
        LootAndMobGameTests.movedStructuresPlaceTheirOwnLoot(helper);
    }

    @GameTest(maxTicks = 200)
    public void fortressThroneSpawnerTakesAMonsterOfItsBiome(GameTestHelper helper) {
        LootAndMobGameTests.fortressThroneSpawnerTakesAMonsterOfItsBiome(helper);
    }

    @GameTest(maxTicks = 200)
    public void bastionMobsAreTheBiomesMonsters(GameTestHelper helper) {
        LootAndMobGameTests.bastionMobsAreTheBiomesMonsters(helper);
    }

    @GameTest(maxTicks = 200)
    public void placedBastionsHoldNoNetherMob(GameTestHelper helper) {
        LootAndMobGameTests.placedBastionsHoldNoNetherMob(helper);
    }

    @GameTest(maxTicks = 400)
    public void endIslandStartsSitOnAnIslandThatReachesThem(GameTestHelper helper) {
        SolidGroundGameTests.endIslandStartsSitOnAnIslandThatReachesThem(helper);
    }

    @GameTest(maxTicks = 200)
    public void templateEntitiesThatAreNotMobsStayAsTheyAre(GameTestHelper helper) {
        LootAndMobGameTests.templateEntitiesThatAreNotMobsStayAsTheyAre(helper);
    }

    @GameTest(maxTicks = 200)
    public void fortressEndTakesItsBiomesFromItsOwnTag(GameTestHelper helper) {
        VariantRegistrationGameTests.fortressEndTakesItsBiomesFromItsOwnTag(helper);
    }

    @GameTest(maxTicks = 200)
    public void templateIronGolemsStayAsTheTemplateHasThem(GameTestHelper helper) {
        LootAndMobGameTests.templateIronGolemsStayAsTheTemplateHasThem(helper);
    }

    @GameTest(maxTicks = 400)
    public void oceanCitiesKeepTheirVanillaAlignmentAndFloatTheirShip(GameTestHelper helper) {
        EndCityAtSeaGameTests.oceanCitiesKeepTheirVanillaAlignmentAndFloatTheirShip(helper);
    }

    @GameTest(maxTicks = 400)
    public void landEndCitiesAreVanillas(GameTestHelper helper) {
        EndCityAtSeaGameTests.landEndCitiesAreVanillas(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesOverAShelfTooShallowForTheirShipAreRefused(GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesOverAShelfTooShallowForTheirShipAreRefused(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesOverALavaSeaAreVanillas(GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesOverALavaSeaAreVanillas(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesInAFrozenOceanKeepTheirShip(GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesInAFrozenOceanKeepTheirShip(helper);
    }

    @GameTest(maxTicks = 400)
    public void citiesInDeepWaterRespectTheirFullHeight(GameTestHelper helper) {
        EndCityAtSeaGameTests.citiesInDeepWaterRespectTheirFullHeight(helper);
    }

    @GameTest(maxTicks = 400)
    public void icebergsLeaveTheHullOfAnEndCityShipAlone(GameTestHelper helper) {
        EndShipIceGameTests.icebergsLeaveTheHullOfAnEndCityShipAlone(helper);
    }

    @GameTest(maxTicks = 400)
    public void blueIceLeavesTheHullOfAnEndCityShipAlone(GameTestHelper helper) {
        EndShipIceGameTests.blueIceLeavesTheHullOfAnEndCityShipAlone(helper);
    }

    @GameTest(maxTicks = 400)
    public void anEndCityShipPlacementClearsTheSurfaceIceInItsBox(GameTestHelper helper) {
        EndShipIceGameTests.anEndCityShipPlacementClearsTheSurfaceIceInItsBox(helper);
    }

    @GameTest(maxTicks = 400)
    public void aFeaturesRegionReadsOnlyTheStartsItMayRead(GameTestHelper helper) {
        EndShipIceGameTests.aFeaturesRegionReadsOnlyTheStartsItMayRead(helper);
    }

    @GameTest(maxTicks = 400)
    public void aShipStaysGuardedAfterAResourceReload(GameTestHelper helper) {
        EndShipIceGameTests.aShipStaysGuardedAfterAResourceReload(helper);
    }

    @GameTest(maxTicks = 400)
    public void aNonShipEndCityPieceKeepsTheIceInItsMarkerCells(GameTestHelper helper) {
        EndShipIceGameTests.aNonShipEndCityPieceKeepsTheIceInItsMarkerCells(helper);
    }

    @GameTest(maxTicks = 400)
    public void anIcebergLeavesAShipMooredEightChunksFromItsStart(GameTestHelper helper) {
        EndShipIceGameTests.anIcebergLeavesAShipMooredEightChunksFromItsStart(helper);
    }

    @GameTest(maxTicks = 400)
    public void anIcebergLeavesTheShipOfADryCity(GameTestHelper helper) {
        EndShipIceGameTests.anIcebergLeavesTheShipOfADryCity(helper);
    }

    @GameTest(maxTicks = 400)
    public void aShipBoxSurvivesSavingTheChunkThatHoldsIt(GameTestHelper helper) {
        EndShipIceGameTests.aShipBoxSurvivesSavingTheChunkThatHoldsIt(helper);
    }

    @GameTest(maxTicks = 400)
    public void unfitAlignedCitiesAreRefusedWithoutMovingAnyPiece(GameTestHelper helper) {
        EndCityAtSeaGameTests.unfitAlignedCitiesAreRefusedWithoutMovingAnyPiece(helper);
    }
}
