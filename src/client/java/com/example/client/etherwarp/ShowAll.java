package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * {@code /cnm showall}: draws every saved route and every finished /cnm auto route at the same time, whatever the
 * main route is. It is a snapshot taken when the command runs (run it again to refresh it); {@code /cnm showall off}
 * hides it, and so does a new lobby or {@code /cnm clear}.
 *
 * <p>Why the saved routes are planned again: the save file only keeps A, B and the angle, not the nodes the overlay
 * needs. Planning is deterministic, so the same A and B give the same plan; it runs on a background thread (a few
 * seconds per route) and everything is shown when all are done. A route whose A and B equal one that is already
 * drawn (the main route, an auto route, another saved one) is drawn once.
 */
public final class ShowAll {
    private ShowAll() {
    }

    /** Bumped on every call so an older, slower snapshot can never replace a newer one. */
    private static int generation;

    public static boolean show(Consumer<Component> feedback) {
        int mine = ++generation;
        List<SavedRoutes.SavedRoute> saved = SavedRoutes.all();
        if (!saved.isEmpty()) {
            feedback.accept(Component.literal("Showall: planning " + saved.size() + " saved route" + (saved.size() == 1 ? "" : "s") + " ..."));
        }
        CompletableFuture
                .supplyAsync(() -> planSaved(saved))
                .thenAcceptAsync(planned -> {
                    if (mine != generation) {
                        return;
                    }
                    // Game thread. What the overlay draws by itself (the main route and the extras) is not added again.
                    Set<List<Pos>> seen = new HashSet<>();
                    if (RouteState.a != null && RouteState.b != null) {
                        seen.add(List.of(RouteState.a, RouteState.b));
                    }
                    for (RouteState.Extra extra : RouteState.extras) {
                        seen.add(List.of(extra.a(), extra.b()));
                    }

                    List<RouteState.Extra> candidates = new ArrayList<>(AutoRoute.finished());
                    int autoCount = candidates.size();
                    candidates.addAll(planned);

                    List<RouteState.Extra> shown = new ArrayList<>();
                    for (RouteState.Extra route : candidates) {
                        if (!route.plans().isEmpty() && seen.add(List.of(route.a(), route.b()))) {
                            shown.add(route);
                        }
                    }
                    RouteState.showAll = List.copyOf(shown);
                    feedback.accept(Component.literal("Showall: " + autoCount + " auto route" + (autoCount == 1 ? "" : "s") + " and "
                            + saved.size() + " saved route" + (saved.size() == 1 ? "" : "s") + " (" + planned.size() + " planned), "
                            + shown.size() + " drawn in addition to the main route. /cnm showall off hides them."));
                }, command -> Minecraft.getInstance().execute(command))
                .exceptionally(error -> {
                    Minecraft.getInstance().execute(() -> feedback.accept(Component.literal("Showall failed: " + error)));
                    return null;
                });
        return true;
    }

    public static boolean hide(Consumer<Component> feedback) {
        generation++;
        RouteState.showAll = List.of();
        feedback.accept(Component.literal("Showall: hidden."));
        return true;
    }

    /** Plans every saved route (background thread). Routes with no plan are left out. */
    private static List<RouteState.Extra> planSaved(List<SavedRoutes.SavedRoute> saved) {
        List<RouteState.Extra> result = new ArrayList<>();
        for (SavedRoutes.SavedRoute route : saved) {
            List<EtherwarpPlan> plans = EtherwarpPlanner.plans(route.a(), route.b());
            if (!plans.isEmpty()) {
                result.add(new RouteState.Extra("Saved " + route.a() + " -> " + route.b(), route.a(), route.b(), plans));
            }
        }
        return result;
    }
}
