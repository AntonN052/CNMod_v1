package com.example.client.etherwarp;

/** Tunable numbers for the etherwarp planner. Change them here only. */
public final class EtherwarpConstants {
	private EtherwarpConstants() {
	}

	/**
	 * Longest allowed distance from the eye to where the ray enters the target block.
	 * In game the real limit is 61; 60 is used on purpose to leave a safety margin.
	 */
	public static final double MAX_RANGE = 60.0;

	/**
	 * Eye height above the player's feet while sneaking (etherwarp always happens while sneaking).
	 * UNVERIFIED: 1.54 is the 1.8.9 sneaking eye height, which Hypixel's server is based on.
	 * Modern clients render a lower sneaking eye (about 1.27). If hops land on the wrong
	 * block in game, this is the first number to change.
	 */
	public static final double SNEAK_EYE_HEIGHT = 1.54;

	/** After a warp the player stands at the centre of the top of the node block (feet at node y + 1). */
	public static final double FEET_ABOVE_NODE = 1.0;

	/** Nodes further than this from the straight line between the two end blocks are not considered. */
	public static final double TUBE_RADIUS = 2.5;

	/** View angles are searched on this grid (degrees) so they can be reproduced from the F3 screen (1 decimal). */
	public static final double ANGLE_STEP_DEGREES = 0.1;

	/**
	 * How far (degrees) around the calculated ideal angle to search, in each of yaw and pitch. Tests showed the
	 * best angle is always within about 0.3 degrees of the ideal one, so 0.8 leaves a comfortable margin.
	 * The yaw range is widened automatically at steep pitches, where a degree of yaw covers less ground.
	 */
	public static final double ANGLE_SEARCH_HALF_RANGE_DEGREES = 0.8;

	/** If the minimum number of hops has no solution, try up to this many extra hops. */
	public static final int MAX_EXTRA_HOPS = 3;

	/**
	 * A route whose aim tolerance is below this (degrees) is hard to reproduce by hand: the F3 screen only
	 * shows one decimal, and mouse movement has its own step size. Callers should warn and offer the
	 * extra-hop alternative from {@code EtherwarpPlanner.plans}.
	 */
	public static final double COMFORTABLE_TOLERANCE_DEGREES = 0.15;
}
