package io.github.brainage04.dimensionstructurevariants;

import it.unimi.dsi.fastutil.HashCommon;

public final class WeightedPick {
    private final int[] upTo;

    public WeightedPick(final int[] weights) {
        this.upTo = new int[weights.length];
        int total = 0;
        for (int i = 0; i < weights.length; i++) {
            total += weights[i];
            this.upTo[i] = total;
        }
    }

    public int index(final long seed) {
        final int roll =
                (int) Math.floorMod(HashCommon.mix(seed), (long) this.upTo[this.upTo.length - 1]);
        for (int i = 0; i < this.upTo.length; i++) {
            if (roll < this.upTo[i]) {
                return i;
            }
        }
        return this.upTo.length - 1;
    }

    public int weight(final int index) {
        return this.upTo[index] - (index == 0 ? 0 : this.upTo[index - 1]);
    }
}
