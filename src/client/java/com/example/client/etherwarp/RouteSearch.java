package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

/**
 * After {@code /cnm plan}: checks the planned line of sight for unbreakable blocks (see
 * {@link UnbreakableBlocks} and {@link RouteObstacles}) and, if it crosses any, tries other start and end
 * points until it finds a route that does not (order: see {@link ShiftCandidates}).
 *
 * <p>Threading: planning runs on a background thread (it can take seconds); everything that reads the world
 * or {@link RouteState} runs on the game thread. Attempts run one after another. The search stops by itself if
 * the player changes or clears A or B, or starts a new plan.
 *
 * <p>A block in a chunk that is not loaded cannot be checked, so it counts as an obstacle: a route is never
 * called clear on the strength of terrain the game has not loaded.
 */
public final class RouteSearch {
    private RouteSearch() {
    }

    /** Number of the newest search. An older one sees a different number and stops. */
    private static int generation = 0;

    private static final Executor GAME_THREAD = task -> Minecraft.getInstance().execute(task);

    /** Print a progress line every this many attempts. */
    private static final int PROGRESS_EVERY = 12;

    /** Called on the game thread with the result of planning A to B (replaces the direct call to report). */
    static void onPlanned(Consumer<Component> feedback, Pos a, Pos b, List<EtherwarpPlan> plans) {
        // The points may have changed while planning; do not publish a plan for the wrong route.
        if (!a.equals(RouteState.a) || !b.equals(RouteState.b)) {
            return;
        }
        if (plans.isEmpty()) {
            RouteActions.report(feedback, a, b, plans);
            return;
        }

        List<Pos> obstacles = RouteObstacles.find(plans.get(0), RouteSearch::isObstacle);
        if (obstacles.isEmpty()) {
            RouteActions.report(feedback, a, b, plans);
            feedback.accept(Component.literal("Line check: no unbreakable blocks on the line of sight."));
            return;
        }

        // The fewest-warps route is blocked; the extra-warp alternative might not be.
        List<EtherwarpPlan> alternative = RouteObstacles.cleanFirst(plans, RouteSearch::isObstacle);
        if (alternative != null) {
            RouteActions.report(feedback, a, b, alternative);
            feedback.accept(Component.literal("Line check: the fewest-warps route crosses unbreakable blocks, so the alternative with "
                    + alternative.get(0).hops() + " warps is shown instead. It is clear."));
            return;
        }

        // Every plan for these points is blocked. Show the original (so there is something on screen) and search.
        RouteActions.report(feedback, a, b, plans);
        feedback.accept(Component.literal("Line check: " + obstacles.size() + " unbreakable block"
                + (obstacles.size() == 1 ? "" : "s") + " on the line of sight: " + describe(obstacles) + "."));
        feedback.accept(Component.literal("Searching for nearby start/end points with a clear line ..."));

        int mine = ++generation;
        List<ShiftCandidates.Candidate> candidates = ShiftCandidates.generate(a, b);
        tryNext(feedback, a, b, candidates.iterator(), candidates.size(), 0, mine);
    }

    private static void tryNext(Consumer<Component> feedback, Pos a, Pos b, Iterator<ShiftCandidates.Candidate> candidates,
                                int total, int tried, int mine) {
        if (isStale(a, b, mine)) {
            return;
        }
        if (!candidates.hasNext()) {
            feedback.accept(Component.literal("No clear route found after " + tried + " tries (up to "
                    + ShiftCandidates.STEP * ShiftCandidates.MAX_LEVELS + " blocks away). A and B are unchanged. "
                    + "Move A or B yourself, or mine/avoid the blocks listed above."));
            return;
        }
        if (tried > 0 && tried % PROGRESS_EVERY == 0) {
            feedback.accept(Component.literal("Still searching ... " + tried + " of " + total + " tried."));
        }

        ShiftCandidates.Candidate candidate = candidates.next();
        CompletableFuture
                .supplyAsync(() -> EtherwarpPlanner.plans(candidate.a(), candidate.b()))
                .thenAcceptAsync(plans -> {
                    if (isStale(a, b, mine)) {
                        return;
                    }
                    List<EtherwarpPlan> clear = plans.isEmpty() ? null : RouteObstacles.cleanFirst(plans, RouteSearch::isObstacle);
                    if (clear == null) {
                        tryNext(feedback, a, b, candidates, total, tried + 1, mine);
                        return;
                    }
                    RouteState.a = candidate.a();
                    RouteState.b = candidate.b();
                    feedback.accept(Component.literal("Found a clear route after " + (tried + 1) + " tries: " + candidate.description()
                            + ". A is now " + candidate.a() + ", B is now " + candidate.b()
                            + " (it was " + a + " -> " + b + "). Place or mine blocks so you can stand on both."));
                    RouteActions.report(feedback, candidate.a(), candidate.b(), clear);
                    feedback.accept(Component.literal("Line check: no unbreakable blocks on the line of sight."));
                }, GAME_THREAD)
                .exceptionally(error -> {
                    GAME_THREAD.execute(() -> feedback.accept(Component.literal("Route search failed: " + error)));
                    return null;
                });
    }

    /** True if the player changed or cleared the points, or a newer search has started. */
    private static boolean isStale(Pos a, Pos b, int mine) {
        return mine != generation || !a.equals(RouteState.a) || !b.equals(RouteState.b);
    }

    // ---------------------------------------------------------------- world access (game thread only)

    static boolean isObstacle(Pos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return true;
        }
        BlockPos blockPos = new BlockPos(pos.x(), pos.y(), pos.z());
        if (!level.hasChunkAt(blockPos)) {
            return true; // cannot be checked, so not trusted
        }
        return UnbreakableBlocks.matches(blockId(level, blockPos));
    }

    /**
     * Like {@link #isObstacle} but a block in an unloaded chunk is NOT an obstacle. Used by /cnm auto as a second
     * opinion: a route that is clear everywhere it can be checked, with parts of the line still unverified.
     */
    static boolean isObstacleIgnoringUnloaded(Pos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return false;
        }
        BlockPos blockPos = new BlockPos(pos.x(), pos.y(), pos.z());
        if (!level.hasChunkAt(blockPos)) {
            return false;
        }
        return UnbreakableBlocks.matches(blockId(level, blockPos));
    }

    private static String blockId(ClientLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }

    /** Up to three obstacles as "minecraft:glass at 1 2 3, ...", with a count of the rest. */
    private static String describe(List<Pos> obstacles) {
        ClientLevel level = Minecraft.getInstance().level;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(3, obstacles.size()); i++) {
            Pos pos = obstacles.get(i);
            BlockPos blockPos = new BlockPos(pos.x(), pos.y(), pos.z());
            String name = level == null || !level.hasChunkAt(blockPos) ? "unloaded chunk" : blockId(level, blockPos);
            parts.add(name.replace("minecraft:", "") + " at " + pos);
        }
        String text = String.join(", ", parts);
        return obstacles.size() > 3 ? text + " and " + (obstacles.size() - 3) + " more" : text;
    }
}