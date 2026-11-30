package com.example.client.etherwarp;

import static com.example.client.etherwarp.EtherwarpConstants.FEET_ABOVE_NODE;
import static com.example.client.etherwarp.EtherwarpConstants.MAX_RANGE;
import static com.example.client.etherwarp.EtherwarpConstants.SNEAK_EYE_HEIGHT;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Finds obstacle blocks on a plan's line of sight. No Minecraft dependencies: what counts as an obstacle is
 * passed in as a predicate, so this can be tested with javac.
 *
 * <p>The line checked is the same one the overlay draws: for every warp, the ray from the eye (standing on a
 * node) along the fixed view angle to the point where it enters the next node. A block counts if the line
 * passes through it OR within {@link #LINE_MARGIN} of it, so a ray grazing a block edge is caught too. The
 * nodes themselves (start, end and the blocks to place) are never reported. Besides the line, the two blocks above every node (start and end included) are checked, since the player stands there.
 */
public final class RouteObstacles {
    private RouteObstacles() {
    }

    /** Blocks whose surface is closer to the line than this (in blocks) are checked too. */
    public static final double LINE_MARGIN = 0.1;

    /** Distance between sample points along the line. Must be well below {@link #LINE_MARGIN} so nothing slips between samples. */
    private static final double SAMPLE_STEP = 0.05;

    /** Blocks above every node that must not be unbreakable (the player's height). */
    private static final int HEADROOM = 2;

    private static final double EYE_ABOVE_NODE = FEET_ABOVE_NODE + SNEAK_EYE_HEIGHT;

    /** Obstacle blocks on the plan's line of sight, in the order met. Empty if the line is clear. */
    public static List<Pos> find(EtherwarpPlan plan, Predicate<Pos> isObstacle) {
        double[] d = EtherwarpPlanner.directionOf(plan.yaw(), plan.pitch());
        Set<Pos> nodes = new HashSet<>(plan.nodes());
        Map<Pos, Boolean> cache = new HashMap<>();
        Set<Pos> found = new LinkedHashSet<>();

        for (int i = 0; i < plan.nodes().size() - 1; i++) {
            Pos from = plan.nodes().get(i);
            Pos target = plan.nodes().get(i + 1);
            double ex = from.x() + 0.5;
            double ey = from.y() + EYE_ABOVE_NODE;
            double ez = from.z() + 0.5;

            double length = entryDistance(target, ex, ey, ez, d[0], d[1], d[2]);
            if (length < 0) {
                length = MAX_RANGE; // should not happen for a valid plan; check the whole range to be safe
            }

            int samples = (int) Math.ceil(length / SAMPLE_STEP);
            for (int k = 0; k <= samples; k++) {
                double u = Math.min(k * SAMPLE_STEP, length);
                double px = ex + d[0] * u;
                double py = ey + d[1] * u;
                double pz = ez + d[2] * u;

                for (int x = (int) Math.floor(px - LINE_MARGIN); x <= (int) Math.floor(px + LINE_MARGIN); x++) {
                    for (int y = (int) Math.floor(py - LINE_MARGIN); y <= (int) Math.floor(py + LINE_MARGIN); y++) {
                        for (int z = (int) Math.floor(pz - LINE_MARGIN); z <= (int) Math.floor(pz + LINE_MARGIN); z++) {
                            double dx = Math.max(Math.max(x - px, 0.0), px - (x + 1));
                            double dy = Math.max(Math.max(y - py, 0.0), py - (y + 1));
                            double dz = Math.max(Math.max(z - pz, 0.0), pz - (z + 1));
                            if (dx * dx + dy * dy + dz * dz > LINE_MARGIN * LINE_MARGIN) {
                                continue;
                            }
                            Pos cell = new Pos(x, y, z);
                            if (nodes.contains(cell)) {
                                continue;
                            }
                            if (cache.computeIfAbsent(cell, isObstacle::test)) {
                                found.add(cell);
                            }
                        }
                    }
                }
            }
        }

        // The player stands on every node (start and end too), so the two blocks above it must be breakable too.
        // The node block itself is not checked (the player said it may be unbreakable).
        for (Pos node : plan.nodes()) {
            for (int up = 1; up <= HEADROOM; up++) {
                Pos cell = node.offset(0, up, 0);
                if (!nodes.contains(cell) && cache.computeIfAbsent(cell, isObstacle::test)) {
                    found.add(cell);
                }
            }
        }
        return new ArrayList<>(found);
    }

    /**
     * True if one of the {@link #HEADROOM} blocks above this node is an obstacle. Every plan has A and B as nodes,
     * so a pair whose A or B fails this can never give a clear plan: /cnm auto uses it to skip such a pair before
     * the expensive planning.
     */
    public static boolean headroomBlocked(Pos node, Predicate<Pos> isObstacle) {
        for (int up = 1; up <= HEADROOM; up++) {
            if (isObstacle.test(node.offset(0, up, 0))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The plans with the first obstacle-free one moved to the front (the overlay draws the first plan), or
     * {@code null} if every plan crosses an obstacle.
     */
    public static List<EtherwarpPlan> cleanFirst(List<EtherwarpPlan> plans, Predicate<Pos> isObstacle) {
        for (int i = 0; i < plans.size(); i++) {
            if (find(plans.get(i), isObstacle).isEmpty()) {
                List<EtherwarpPlan> result = new ArrayList<>();
                result.add(plans.get(i));
                for (int j = 0; j < plans.size(); j++) {
                    if (j != i) {
                        result.add(plans.get(j));
                    }
                }
                return List.copyOf(result);
            }
        }
        return null;
    }

    /** Distance along the ray to where it first enters the block, or -1 if it never does (slab test). */
    static double entryDistance(Pos cell, double ex, double ey, double ez, double dx, double dy, double dz) {
        double tMin = 0.0;
        double tMax = Double.MAX_VALUE;
        double[] origin = {ex, ey, ez};
        double[] dir = {dx, dy, dz};
        int[] low = {cell.x(), cell.y(), cell.z()};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(dir[axis]) < 1e-12) {
                if (origin[axis] < low[axis] || origin[axis] > low[axis] + 1) {
                    return -1;
                }
                continue;
            }
            double t1 = (low[axis] - origin[axis]) / dir[axis];
            double t2 = (low[axis] + 1 - origin[axis]) / dir[axis];
            tMin = Math.max(tMin, Math.min(t1, t2));
            tMax = Math.min(tMax, Math.max(t1, t2));
        }
        return tMin <= tMax ? tMin : -1;
    }
}