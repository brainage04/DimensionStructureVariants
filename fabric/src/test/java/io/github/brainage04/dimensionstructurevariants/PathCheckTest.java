package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.jqwik.api.Example;

/** Each way a camera can leave the plan is a problem the frame check names. */
class PathCheckTest {
    private static final CameraPlan.Plan PLAN =
            CameraPlan.Plan.of(0.0D, 64.0D, 0.0D, 40.0D, 1.5D, 300.0D, 0.0D);

    /** The plan's own frames, each drawn from the plan's frame {@code source.applyAsInt(n)}. */
    private static List<PathCheck.Frame> frames(
            final int count, final IntUnaryOperator source, final int paletteFrame) {
        final List<PathCheck.Frame> frames = new ArrayList<>();
        for (int n = 0; n < count; n++) {
            final ShowcaseCamera.Pose pose = PLAN.at(source.applyAsInt(n));
            frames.add(
                    new PathCheck.Frame(
                            pose.x(),
                            pose.y(),
                            pose.z(),
                            pose.yaw(),
                            pose.pitch(),
                            n >= paletteFrame));
        }
        return frames;
    }

    private static List<String> problems(final List<PathCheck.Frame> frames) {
        return PathCheck.verify(PLAN, frames).problems();
    }

    private static boolean mentions(final List<String> problems, final String text) {
        return problems.stream().anyMatch(line -> line.contains(text));
    }

    @Example
    void theFirstFrameOneFrameLateIsOffThePlan() {
        final List<String> problems =
                problems(
                        frames(
                                CameraPlan.SHOT_FRAMES,
                                n -> Math.min(n + 1, CameraPlan.SHOT_FRAMES - 1),
                                CameraPlan.PALETTE_FRAME));
        assertTrue(mentions(problems, "frame 0 is"), problems.toString());
    }

    @Example
    void anUnexpectedHeightChangeIsCaught() {
        final List<PathCheck.Frame> frames =
                frames(CameraPlan.SHOT_FRAMES, n -> n, CameraPlan.PALETTE_FRAME);
        final PathCheck.Frame was = frames.get(80);
        frames.set(
                80,
                new PathCheck.Frame(
                        was.x(), was.y() - 1.0D, was.z(), was.yaw(), was.pitch(), true));
        assertTrue(mentions(problems(frames), "frame 80 is"), problems(frames).toString());
    }

    @Example
    void aHalfSpeedTurnIsCaught() {
        final List<PathCheck.Frame> slow = new ArrayList<>();
        for (int n = 0; n < CameraPlan.SHOT_FRAMES; n++) {
            final ShowcaseCamera.Pose pose = PLAN.at(n);
            final ShowcaseCamera.Pose half = PLAN.at(n / 2.0D);
            slow.add(
                    new PathCheck.Frame(
                            half.x(),
                            pose.y(),
                            half.z(),
                            half.yaw(),
                            pose.pitch(),
                            n >= CameraPlan.PALETTE_FRAME));
        }
        final List<String> problems = problems(slow);
        assertTrue(mentions(problems, "times around the structure"), problems.toString());
    }

    @Example
    void aPaletteSwitchOneFrameLateIsCaught() {
        final List<String> problems =
                problems(frames(CameraPlan.SHOT_FRAMES + 1, n -> n, CameraPlan.PALETTE_FRAME + 1));
        assertTrue(
                mentions(
                        problems,
                        "palette came on at frame " + (CameraPlan.PALETTE_FRAME + 1)),
                problems.toString());
    }

    @Example
    void aCameraThatStandsStillAtTheSwitchIsCaught() {
        // The camera shows the pose before the palette frame twice, then carries on one frame behind.
        final List<String> problems =
                problems(
                        frames(
                                CameraPlan.SHOT_FRAMES,
                                n ->
                                        n < CameraPlan.PALETTE_FRAME
                                                ? n
                                                : Math.min(n - 1, CameraPlan.SHOT_FRAMES - 1),
                                CameraPlan.PALETTE_FRAME));
        assertTrue(
                mentions(problems, "angle step into the first palette frame"), problems.toString());
    }

    @Example
    void aShotOfTheWrongLengthIsCaught() {
        final List<String> problems =
                problems(frames(CameraPlan.SHOT_FRAMES, n -> n, CameraPlan.PALETTE_FRAME));
        assertTrue(
                mentions(
                        problems,
                        "drew "
                                + (CameraPlan.SHOT_FRAMES - 1)
                                + " frames, not the "
                                + CameraPlan.SHOT_FRAMES),
                problems.toString());
    }

    @Example
    void thePlanReportsNoDeviation() {
        final PathCheck.Report report =
                PathCheck.verify(
                        PLAN, frames(CameraPlan.SHOT_FRAMES + 1, n -> n, CameraPlan.PALETTE_FRAME));
        assertEquals(0.0D, report.worstPosition(), 1.0E-9D);
        assertTrue(report.problems().isEmpty(), report.problems().toString());
    }
}
