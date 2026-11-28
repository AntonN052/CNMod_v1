package com.example.client.overlay;

import java.util.List;

import com.example.client.etherwarp.EtherwarpConstants;
import com.example.client.etherwarp.EtherwarpPlan;
import com.example.client.etherwarp.EtherwarpPlanner;
import com.example.client.etherwarp.Pos;

/**
 * Decides what the in-world overlay shows, as geometry. No Minecraft dependencies.
 *
 * <ul>
 * <li>Point A: green block outline. Point B: red block outline (as soon as each is set).</li>
 * <li>After a plan exists: yellow outlines on the blocks to place (the nodes between A and B), and one cyan
 *     line per warp showing the actual line of sight: from the eye (standing on a node) along the fixed view
 *     angle to the point where the ray enters the next node.</li>
 * </ul>
 *
 * Only the first (fewest warps) plan is drawn. Waypoints (jungle temple) get magenta outlines.
 */
public final class OverlayGeometry {
	private OverlayGeometry() {
	}

	/** Half thickness of block outline edges, in blocks. */
	static final double OUTLINE_HALF_THICKNESS = 0.03;
	/** Half thickness of the A to B line, in blocks. */
	static final double LINE_HALF_THICKNESS = 0.02;

	public static WireModel build(Pos a, Pos b, List<EtherwarpPlan> plans) {
		return build(a, b, plans, List.of());
	}

	/** Same as above, plus magenta outlines on the given waypoint blocks (the jungle temple waypoints). */
	public static WireModel build(Pos a, Pos b, List<EtherwarpPlan> plans, List<Pos> waypoints) {
		WireModel model = new WireModel();

		model.color(1.0f, 0.3f, 1.0f, 0.9f);
		for (Pos waypoint : waypoints) {
			model.blockOutline(waypoint.x(), waypoint.y(), waypoint.z(), OUTLINE_HALF_THICKNESS);
		}

		if (a != null) {
			model.color(0.2f, 1.0f, 0.2f, 0.9f).blockOutline(a.x(), a.y(), a.z(), OUTLINE_HALF_THICKNESS);
		}
		if (b != null) {
			model.color(1.0f, 0.25f, 0.25f, 0.9f).blockOutline(b.x(), b.y(), b.z(), OUTLINE_HALF_THICKNESS);
		}

		if (a != null && b != null && !plans.isEmpty()) {
			List<Pos> nodes = plans.get(0).nodes();

			model.color(1.0f, 0.85f, 0.1f, 0.9f);
			for (int i = 1; i < nodes.size() - 1; i++) {
				Pos node = nodes.get(i);
				model.blockOutline(node.x(), node.y(), node.z(), OUTLINE_HALF_THICKNESS);
			}

			EtherwarpPlan plan = plans.get(0);
			double[] d = EtherwarpPlanner.directionOf(plan.yaw(), plan.pitch());
			double eyeAboveNode = EtherwarpConstants.FEET_ABOVE_NODE + EtherwarpConstants.SNEAK_EYE_HEIGHT;

			model.color(0.3f, 0.9f, 1.0f, 0.9f);
			for (int i = 0; i < nodes.size() - 1; i++) {
				Pos from = nodes.get(i);
				Pos target = nodes.get(i + 1);
				double ex = from.x() + 0.5;
				double ey = from.y() + eyeAboveNode;
				double ez = from.z() + 0.5;

				double t = entryDistance(target, ex, ey, ez, d[0], d[1], d[2]);
				if (t < 0) {
					// The ray misses the block (should not happen for a valid plan): aim at its centre instead.
					model.segment(ex, ey, ez, target.x() + 0.5, target.y() + 0.5, target.z() + 0.5, LINE_HALF_THICKNESS);
				} else {
					model.segment(ex, ey, ez, ex + d[0] * t, ey + d[1] * t, ez + d[2] * t, LINE_HALF_THICKNESS);
				}
			}
		}
		return model;
	}

	/**
	 * Distance along the ray (origin e, unit direction d) to where it first enters the block at {@code cell},
	 * or -1 if it never does. Standard slab test against the block's bounding box.
	 */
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