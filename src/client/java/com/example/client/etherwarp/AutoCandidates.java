package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Candidate start blocks for the automatic route search. No Minecraft dependencies. */
public final class AutoCandidates {
    private AutoCandidates() {
    }

    /**
     * Blocks around {@code start} where x and z are NEVER above the start's (only equal or lower, in steps of
     * {@code horizontalStep} up to {@code horizontalReach} blocks), and y is within {@code verticalReach} of the
     * start's (in steps of {@code verticalStep}). Ordered nearest to the start first, so the start itself is
     * tried before anything else.
     */
    public static List<Pos> startsNear(Pos start, int horizontalStep, int horizontalReach, int verticalStep, int verticalReach) {
        List<Pos> result = new ArrayList<>();
        for (int dx = 0; dx <= horizontalReach; dx += horizontalStep) {
            for (int dz = 0; dz <= horizontalReach; dz += horizontalStep) {
                for (int dy = -verticalReach; dy <= verticalReach; dy += verticalStep) {
                    result.add(start.offset(-dx, dy, -dz));
                }
            }
        }
        // Equal distances are ordered by coordinates only so that the order is the same every time.
        result.sort(Comparator
                .comparingLong((Pos p) -> squaredDistance(p, start))
                .thenComparingInt(Pos::y)
                .thenComparingInt(Pos::x)
                .thenComparingInt(Pos::z));
        return List.copyOf(result);
    }

    private static long squaredDistance(Pos a, Pos b) {
        long dx = a.x() - b.x();
        long dy = a.y() - b.y();
        long dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz;
    }
}
