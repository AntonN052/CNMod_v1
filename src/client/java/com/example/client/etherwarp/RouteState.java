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

	public static void clear() {
		a = null;
		b = null;
		plans = List.of();
	}
}
