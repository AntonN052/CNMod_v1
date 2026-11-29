package com.example.client.etherwarp;

import java.util.List;

/**
 * The route currently being planned: the two end blocks and the latest plans.
 * Written from the main thread and from the planner thread, hence volatile.
 * The in-world overlay (not written yet) should read from here.
 */
public final class RouteState {
	private RouteState() {
	}

	public static volatile Pos a;
	public static volatile Pos b;

	/** Fewest-hops plan first, then the extra-hop alternative if there is one. Empty if not planned yet. */
	public static volatile List<EtherwarpPlan> plans = List.of();

	/** A finished route that is drawn in addition to the main one (used by /cnm auto when several are ready). */
	public record Extra(String name, Pos a, Pos b, List<EtherwarpPlan> plans) {
	}

	/** Extra routes drawn at the same time as the main one. Replaced as a whole, never changed in place. */
	public static volatile List<Extra> extras = List.of();

	/** Extra routes drawn by /cnm showall (saved routes and finished auto routes). Replaced as a whole. */
	public static volatile List<Extra> showAll = List.of();

	public static void clear() {
		a = null;
		b = null;
		plans = List.of();
		extras = List.of();
		showAll = List.of();
	}
}
