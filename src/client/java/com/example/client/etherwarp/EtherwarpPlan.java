package com.example.client.etherwarp;

import java.util.List;

/**
 * A finished route.
 *
 * @param nodes            every block to stand on, in order: the start block first, the end block last.
 *                         Intermediate nodes are blocks the player has to place (if not already solid).
 * @param yaw              view yaw to hold for every warp, in degrees, as shown on the F3 screen.
 * @param pitch            view pitch to hold for every warp, in degrees, as shown on the F3 screen.
 * @param toleranceDegrees conservative estimate of how far the aim may be off (degrees) before a hop
 *                         can miss its node. Small values mean the angle must be set very precisely.
 * @param corridor         blocks that must be air for the route to work: everything the rays pass
 *                         through, plus the two blocks of headroom above every node.
 */
public record EtherwarpPlan(List<Pos> nodes, double yaw, double pitch, double toleranceDegrees, List<Pos> corridor) {
	public int hops() {
		return nodes.size() - 1;
	}
}
