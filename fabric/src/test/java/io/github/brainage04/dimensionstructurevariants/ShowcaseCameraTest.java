package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.jqwik.api.Example;

class ShowcaseCameraTest {
    @Example
    void releaseClearsAnExplicitHeldCameraPose() {
        final ShowcaseCamera.Pose held = new ShowcaseCamera.Pose(0, 1, 0, 0, 0);
        try {
            ShowcaseCamera.hold(held);
            assertEquals(held, ShowcaseCamera.framePose());
            ShowcaseCamera.release();
            assertNull(ShowcaseCamera.framePose(), "Release must discard the held gallery view");
        } finally {
            ShowcaseCamera.release();
        }
    }
}
