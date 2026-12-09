package io.github.brainage04.dimensionstructurevariants;

/** Picks one of several weighted options from a seed alone, each as often as its weight says. */
public final class WeightedPick {
    private final int[] upTo;

    /** {@code weights} are positive; option {@code i} is picked with weight {@code weights[i]}. */
    public WeightedPick(int[] weights) {
        upTo = new int[weights.length];
        int total = 0;
        for (int i = 0; i < weights.length; i++) {
            total += weights[i];
            upTo[i] = total;
        }
    }

    /** The option a roll of {@code seed} lands on; the same seed always lands on the same one. */
    public int index(long seed) {
        int roll = (int) Math.floorMod(scramble(seed), (long) upTo[upTo.length - 1]);
        for (int i = 0; i < upTo.length; i++) {
            if (roll < upTo[i]) return i;
        }
        return upTo.length - 1;
    }

    /**
     * The 64-bit finalizer of MurmurHash3: every bit of the seed changes every bit of the result.
     * A packed block position changes its low bits with y and x, so a hash that leaves them mostly
     * alone (fastutil's {@code HashCommon.mix}) makes a two-way pick a checkerboard in rows of
     * pairs.
     */
    private static long scramble(long seed) {
        long mixed = seed;
        mixed ^= mixed >>> 33;
        mixed *= 0xFF51AFD7ED558CCDL;
        mixed ^= mixed >>> 33;
        mixed *= 0xC4CEB9FE1A85EC53L;
        mixed ^= mixed >>> 33;
        return mixed;
    }

    public int weight(int index) {
        return upTo[index] - (index == 0 ? 0 : upTo[index - 1]);
    }
}
