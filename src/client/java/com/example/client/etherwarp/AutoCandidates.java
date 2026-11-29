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

    /**
     * Blocks at or ABOVE {@code start} in y (never below, in steps of {@code verticalStep} up to {@code verticalUp}),
     * with x and z equal or lower (steps of {@code horizontalStep} up to {@code horizontalReach}). Nearest first.
     * This is the north-west (jungle) rule; see {@link #startsOutward} for the other corners.
     */
    public static List<Pos> startsAbove(Pos start, int horizontalStep, int horizontalReach, int verticalStep, int verticalUp) {
        return startsOutward(start, -1, -1, horizontalStep, horizontalReach, verticalStep, verticalUp);
    }

    /**
     * Like {@link #startsAbove} for any corner: x moves only in direction {@code xDir} (+1 or -1) from the start,
     * z only in direction {@code zDir}, y only up. In every corner the directions point away from the middle of
     * the Crystal Hollows (north-west: -1, -1; south-west: -1, +1; south-east: +1, +1). Nearest first.
     */
    public static List<Pos> startsOutward(Pos start, int xDir, int zDir, int horizontalStep, int horizontalReach,
                                          int verticalStep, int verticalUp) {
        List<Pos> result = new ArrayList<>();
        for (int dx = 0; dx <= horizontalReach; dx += horizontalStep) {
            for (int dz = 0; dz <= horizontalReach; dz += horizontalStep) {
                for (int dy = 0; dy <= verticalUp; dy += verticalStep) {
                    result.add(start.offset(xDir * dx, dy, zDir * dz));
                }
            }
        }
        return sorted(result, start);
    }

    /**
     * Alternatives for an end block: every block within {@code xzReach} sideways, from {@code yDown} below to
     * {@code yUp} above, in steps of {@code yStep} in y, except the block itself. Nearest first.
     */
    public static List<Pos> variants(Pos end, int xzReach, int yDown, int yUp, int yStep) {
        List<Pos> result = new ArrayList<>();
        for (int dx = -xzReach; dx <= xzReach; dx++) {
            for (int dz = -xzReach; dz <= xzReach; dz++) {
                for (int dy = -yDown; dy <= yUp; dy++) {
                    if (dy % yStep == 0 && (dx != 0 || dy != 0 || dz != 0)) {
                        result.add(end.offset(dx, dy, dz));
                    }
                }
            }
        }
        return sorted(result, end);
    }

    /**
     * Every block in a flat disc around {@code center}: same y, horizontal distance at most {@code radius}, except
     * the centre itself. Nearest first.
     */
    public static List<Pos> disc(Pos center, int radius) {
        List<Pos> result = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if ((dx != 0 || dz != 0) && dx * dx + dz * dz <= radius * radius) {
                    result.add(center.offset(dx, 0, dz));
                }
            }
        }
        return sorted(result, center);
    }

    /** The union of two candidate lists without duplicates, nearest to {@code start} first. */
    public static List<Pos> merge(Pos start, List<Pos> first, List<Pos> second) {
        java.util.LinkedHashSet<Pos> all = new java.util.LinkedHashSet<>(first);
        all.addAll(second);
        return sorted(new ArrayList<>(all), start);
    }

    /** Every block within {@code reach} of {@code end} in each axis, except {@code end} itself, nearest first. */
    public static List<Pos> around(Pos end, int reach) {
        List<Pos> result = new ArrayList<>();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dy = -reach; dy <= reach; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        result.add(end.offset(dx, dy, dz));
                    }
                }
            }
        }
        return sorted(result, end);
    }

    private static List<Pos> sorted(List<Pos> list, Pos origin) {
        list.sort(Comparator
                .comparingLong((Pos p) -> squaredDistance(p, origin))
                .thenComparingInt(Pos::y)
                .thenComparingInt(Pos::x)
                .thenComparingInt(Pos::z));
        return List.copyOf(list);
    }
}
