package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.List;

/**
 * Chooses the best start block while the automatic search goes through its candidates. No Minecraft dependencies.
 *
 * <p>The search stops at the first candidate that has a clear plan with a comfortable aim tolerance
 * ({@link EtherwarpConstants#COMFORTABLE_TOLERANCE_DEGREES}). If no candidate reaches that, the clear plan with the
 * largest tolerance seen is the fallback. Candidates arrive nearest-to-the-start first, so an earlier one wins a tie.
 */
public final class AutoPick {
    /** The chosen start block and its clear plans, the chosen plan first. */
    public record Choice(Pos a, List<EtherwarpPlan> plans) {
    }

    private Choice best;
    private double bestTolerance = Double.NEGATIVE_INFINITY;
    private boolean comfortable;

    /**
     * Offers a candidate.
     *
     * @param clearPlans the plans for this start block that have no unbreakable block on the line of sight
     *                   (empty if there are none), fewest warps first.
     * @return true if the candidate is good enough that the search can stop.
     */
    public boolean offer(Pos a, List<EtherwarpPlan> clearPlans) {
        for (int i = 0; i < clearPlans.size(); i++) {
            double tolerance = clearPlans.get(i).toleranceDegrees();
            if (tolerance > bestTolerance) {
                best = new Choice(a, chosenFirst(clearPlans, i));
                bestTolerance = tolerance;
            }
            if (tolerance >= EtherwarpConstants.COMFORTABLE_TOLERANCE_DEGREES) {
                comfortable = true;
                return true;
            }
        }
        return false;
    }

    /** The best choice so far, or null if no candidate has had a clear plan. */
    public Choice best() {
        return best;
    }

    /** True if the best choice has a comfortable aim tolerance. */
    public boolean isComfortable() {
        return comfortable;
    }

    private static List<EtherwarpPlan> chosenFirst(List<EtherwarpPlan> plans, int index) {
        List<EtherwarpPlan> result = new ArrayList<>();
        result.add(plans.get(index));
        for (int i = 0; i < plans.size(); i++) {
            if (i != index) {
                result.add(plans.get(i));
            }
        }
        return List.copyOf(result);
    }
}
