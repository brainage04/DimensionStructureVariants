package io.github.brainage04.dimensionstructurevariants;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;

public final class ShowcaseCamera {
    public static final int SHOT_TICK_RATE = 20;

    private static final int LOG_FRAMES = 1024;

    private static final double[] LOG_X = new double[LOG_FRAMES];
    private static final double[] LOG_Y = new double[LOG_FRAMES];
    private static final double[] LOG_Z = new double[LOG_FRAMES];
    private static final float[] LOG_YAW = new float[LOG_FRAMES];
    private static final float[] LOG_PITCH = new float[LOG_FRAMES];
    private static final boolean[] LOG_PALETTE = new boolean[LOG_FRAMES];
    private static final long[] LOG_MILLIS = new long[LOG_FRAMES];

    private static Orbit orbit;
    private static Pose heldPose;

    private static Pose[] poses;

    private static int heldFrame;
    private static boolean running;
    private static long frames;

    private static int nextFrame;

    private static int lastFrame = -1;

    private static boolean holding;
    private static boolean passedPalette;
    private static boolean paletteOn;
    private static boolean finished;
    private static IntConsumer frameHook;
    private static int logged;
    private static boolean pendingLog;
    private static long lastFrameNanos;
    private static long longestFrameGapNanos;
    private static long stillStartNanos;
    private static long longestStillNanos;
    private static long stillRepeats;
    private static long longestStillRepeats;
    private static long repeats;
    private static long pictures;

    private ShowcaseCamera() {}

    private static void use(final Orbit next) {
        heldPose = null;
        if (next == orbit && poses != null) {
            return;
        }
        orbit = next;
        poses = new Pose[CameraPlan.SHOT_FRAMES];
        final CameraPlan.Plan plan = next.plan();
        for (int n = 0; n < poses.length; n++) {
            poses[n] = plan.at(n);
        }
    }

    public static void setFrameHook(final IntConsumer hook) {
        frameHook = hook;
    }

    public static void hold(final Orbit orbit, final int frame) {
        use(orbit);
        heldFrame = frame;
        running = false;
    }

    public static void hold(final Pose pose) {
        heldPose = pose;
        running = false;
    }

    public static void run(final Orbit orbit) {
        use(orbit);
        running = true;
        nextFrame = 0;
        lastFrame = -1;
        holding = false;
        passedPalette = false;
        paletteOn = false;
        finished = false;
        logged = 0;
        pendingLog = false;
        resetStills();
    }

    private static void resetStills() {
        stillStartNanos = 0L;
        longestStillNanos = 0L;
        stillRepeats = 0L;
        longestStillRepeats = 0L;
        repeats = 0L;
        pictures = 0L;
    }

    public static int pause() {
        final int frame = Math.max(0, lastFrame);
        hold(orbit, frame);
        return frame;
    }

    public static void resume() {
        holding = false;
        passedPalette = true;
        paletteOn = true;
        finished = false;
        running = true;
        resetStills();
    }

    public static int lastFrame() {
        return lastFrame;
    }

    public static boolean holding() {
        return holding;
    }

    public static void release() {
        orbit = null;
        poses = null;
        heldPose = null;
        running = false;
        finished = false;
        frameHook = null;
    }

    public static boolean isFinished() {
        return finished;
    }

    public static Pose framePose() {
        frames++;
        final long now = System.nanoTime();
        if (lastFrameNanos != 0L) {
            longestFrameGapNanos = Math.max(longestFrameGapNanos, now - lastFrameNanos);
        }
        lastFrameNanos = now;
        if (heldPose != null) {
            return heldPose;
        }
        if (orbit == null) {
            return null;
        }
        int frame = heldFrame;
        pendingLog = false;
        if (running) {
            if (holding || (!passedPalette && nextFrame == CameraPlan.PALETTE_FRAME)) {
                holding = true;
                frame = lastFrame;
            } else if (nextFrame >= CameraPlan.SHOT_FRAMES) {
                finished = true;
                holding = true;
                frame = lastFrame;
            } else {
                frame = nextFrame;
                pendingLog = true;
                nextFrame++;
                if (frameHook != null) {
                    frameHook.accept(frame);
                }
            }
            if (stillStartNanos == 0L) {
                stillStartNanos = now;
            }
            if (frame != lastFrame) {
                pictures++;
                if (now - stillStartNanos > longestStillNanos) {
                    longestStillNanos = now - stillStartNanos;
                    longestStillRepeats = stillRepeats;
                }
                stillStartNanos = now;
                stillRepeats = 0L;
            } else {
                stillRepeats++;
                repeats++;
            }
        }
        lastFrame = frame;
        return poses[frame];
    }

    public static void applied(
            final double x, final double y, final double z, final float yaw, final float pitch) {
        if (!pendingLog) {
            return;
        }
        pendingLog = false;
        if (logged < LOG_FRAMES) {
            LOG_X[logged] = x;
            LOG_Y[logged] = y;
            LOG_Z[logged] = z;
            LOG_YAW[logged] = yaw;
            LOG_PITCH[logged] = pitch;
            LOG_PALETTE[logged] = paletteOn;
            LOG_MILLIS[logged] = System.currentTimeMillis();
        }
        logged++;
    }

    public static long[] loggedMillis() {
        return Arrays.copyOf(LOG_MILLIS, Math.min(logged, LOG_FRAMES));
    }

    public static List<PathCheck.Frame> appliedFrames() {
        final List<PathCheck.Frame> frames = new ArrayList<>();
        for (int n = 0; n < Math.min(logged, LOG_FRAMES); n++) {
            frames.add(
                    new PathCheck.Frame(
                            LOG_X[n],
                            LOG_Y[n],
                            LOG_Z[n],
                            LOG_YAW[n],
                            LOG_PITCH[n],
                            LOG_PALETTE[n]));
        }
        return frames;
    }

    public static long takeLongestFrameGap() {
        final long longest = longestFrameGapNanos;
        longestFrameGapNanos = 0L;
        return longest;
    }

    public static Still takeStill() {
        final Still taken = new Still(longestStillNanos, longestStillRepeats, repeats, pictures);
        longestStillNanos = 0L;
        longestStillRepeats = 0L;
        repeats = 0L;
        pictures = 0L;
        return taken;
    }

    public record Still(long nanos, long longestRepeats, long repeats, long pictures) {}

    public static long frames() {
        return frames;
    }

    public record Pose(double x, double y, double z, float yaw, float pitch) {}

    public record Orbit(
            double centreX,
            double centreY,
            double centreZ,
            double radius,
            double endY,
            double ceilingY,
            double startAngle,
            double elevationDegrees) {
        public Orbit(
                final double centreX,
                final double centreY,
                final double centreZ,
                final double radius,
                final double endY,
                final double ceilingY,
                final double startAngle) {
            this(
                    centreX,
                    centreY,
                    centreZ,
                    radius,
                    endY,
                    ceilingY,
                    startAngle,
                    CameraPlan.ELEVATION_DEGREES);
        }

        public CameraPlan.Plan plan() {
            return CameraPlan.Plan.of(
                    this.centreX,
                    this.centreY,
                    this.centreZ,
                    this.radius,
                    this.endY,
                    this.ceilingY,
                    this.startAngle,
                    this.elevationDegrees);
        }

        public Pose at(final double frame) {
            return this.plan().at(frame);
        }

        public Pose atFrame(final int frame) {
            return this.at(frame);
        }

        public double startY() {
            return this.plan().startY();
        }

        public double finalUpAngle() {
            return -this.finalPitch();
        }

        public double finalPitch() {
            return this.at(CameraPlan.SHOT_FRAMES).pitch();
        }
    }
}
