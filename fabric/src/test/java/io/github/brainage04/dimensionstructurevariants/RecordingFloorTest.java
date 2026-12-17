package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.jqwik.api.Example;

class RecordingFloorTest {
    @Example
    void netherKeepsTheRoofTopLayerAndClearsBelowIt() {
        assertEquals(127, RecordingFloor.nether(127));
    }

    @Example
    void endKeepsTwoChunksBelowTheLowestStructureBlock() {
        assertEquals(16, RecordingFloor.end(48, 0));
        assertEquals(21, RecordingFloor.end(53, 0));
        assertEquals(0, RecordingFloor.end(12, 0));
        assertEquals(30, RecordingFloor.end(46, 30));
    }

    @Example
    void overworldIsNotVerticallyCut() {
        assertEquals(-64, RecordingFloor.overworld(-64));
    }
}
