package com.example.client.etherwarp;

import static com.example.client.etherwarp.EtherwarpConstants.ANGLE_SEARCH_HALF_RANGE_DEGREES;
import static com.example.client.etherwarp.EtherwarpConstants.ANGLE_STEP_DEGREES;
import static com.example.client.etherwarp.EtherwarpConstants.FEET_ABOVE_NODE;
import static com.example.client.etherwarp.EtherwarpConstants.MAX_EXTRA_HOPS;
import static com.example.client.etherwarp.EtherwarpConstants.MAX_RANGE;
import static com.example.client.etherwarp.EtherwarpConstants.SNEAK_EYE_HEIGHT;
import static com.example.client.etherwarp.EtherwarpConstants.TUBE_RADIUS;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Plans a chain of etherwarps from block A to block B that all use ONE fixed view angle.
 *
 * <h2>Model</h2>
 * An etherwarp casts a ray from the eye along the view direction. The first solid block it enters
 * (within range) becomes the target, and the player lands standing at the centre of the top of that block.
 * The eye is then {@code FEET_ABOVE_NODE + SNEAK_EYE_HEIGHT} above the node's bottom face.
 *
 * <h2>Why the aim is not simply "from A towards B"</h2>
 * Each warp lands the eye about 2 blocks above where the ray hit. With the angle held fixed, every hop
 * therefore gains a fixed amount of height on top of what the ray itself covers. After n hops the total is
 * {@code (dx, dy - n * climb, dz)} with {@code climb = 0.5 + SNEAK_EYE_HEIGHT} (aiming at block centres),
 * so the ideal aim direction depends on the number of hops: more hops means aiming further down.
 *
 * <h2>Search</h2>
 * For each hop count the ideal direction is computed, then every direction on a 0.1 degree grid close to it
 * is tried. For each direction a layer-by-layer search finds the fewest hops from A to B, where each hop may
 * land on any block the ray passes through within range. Among equal-length routes the one whose rays pass
 * closest to the block centres wins (that is the most forgiving when aiming by hand).
 *
 * <p>The world is not consulted: the plan assumes the corridor is cleared. {@link EtherwarpPlan#corridor()}
 * lists what must be air.
 */
public final class EtherwarpPlanner {
	private EtherwarpPlanner() {
	}

	/** Eye height above the bottom face of the block the player stands on. */
	private static final double EYE_ABOVE_NODE = FEET_ABOVE_NODE + SNEAK_EYE_HEIGHT;

	/** The route with the fewest hops, or empty if none was found. */
	public static Optional<EtherwarpPlan> plan(Pos a, Pos b) {
		List<EtherwarpPlan> plans = plans(a, b);
		return plans.isEmpty() ? Optional.empty() : Optional.of(plans.get(0));
	}

	/**
	 * The fewest-hops route first, followed by the best route with a higher hop count (if one exists within
	 * {@link EtherwarpConstants#MAX_EXTRA_HOPS}). The extra hop is usually much easier to aim, which matters
	 * when the fewest-hops route has a tiny {@link EtherwarpPlan#toleranceDegrees()}.
	 */
	public static List<EtherwarpPlan> plans(Pos a, Pos b) {
		List<EtherwarpPlan> plans = new ArrayList<>();
		if (a.equals(b)) {
			return plans;
		}

		double dx = b.x() - a.x();
		double dy = b.y() - a.y();
		double dz = b.z() - a.z();
		double climbPerHop = EYE_ABOVE_NODE - 0.5;

		// Lower bound on the hop count, used only as a starting point. The range limit applies to where the ray
		// ENTERS a block, while the ideal aim is at block centres, so allow a little slack per hop. Hop counts
		// that turn out to be impossible are rejected by the search itself.
		int minHops = 1;
		while (minHops < 500 && length(dx, dy - minHops * climbPerHop, dz) > minHops * (MAX_RANGE + 1.5)) {
			minHops++;
		}

		for (int hops = minHops; hops <= minHops + MAX_EXTRA_HOPS && plans.size() < 2; hops++) {
			planWithHops(a, b, hops, dx, dy - hops * climbPerHop, dz).ifPresent(plans::add);
		}
		return plans;
	}

	// ---------------------------------------------------------------- direction search

	private record Found(List<Pos> nodes, double yaw, double pitch, double maxBadness, double sumBadness) {
	}

	/** Best route using exactly {@code hops} hops. (wx, wy, wz) is the ideal aim for that many hops. */
	private static Optional<EtherwarpPlan> planWithHops(Pos a, Pos b, int hops, double wx, double wy, double wz) {
		double idealYaw = yawOf(wx, wz);
		double idealPitch = pitchOf(wx, wy, wz);
		double baseYaw = Math.round(idealYaw / ANGLE_STEP_DEGREES) * ANGLE_STEP_DEGREES;
		double basePitch = Math.round(idealPitch / ANGLE_STEP_DEGREES) * ANGLE_STEP_DEGREES;

		int pitchSteps = (int) Math.round(ANGLE_SEARCH_HALF_RANGE_DEGREES / ANGLE_STEP_DEGREES);
		// A degree of yaw covers less ground the more steeply the player looks up or down, so search further in yaw.
		double cosPitch = Math.max(0.2, Math.cos(Math.toRadians(basePitch)));
		int yawSteps = (int) Math.ceil(pitchSteps / cosPitch);
		int pitchSide = pitchSteps * 2 + 1;
		int yawSide = yawSteps * 2 + 1;

		Geometry geometry = new Geometry(a, b);

		Optional<Found> best = IntStream.range(0, yawSide * pitchSide).parallel().mapToObj(index -> {
			int yawIndex = index / pitchSide - yawSteps;
			int pitchIndex = index % pitchSide - pitchSteps;
			double yaw = roundToStep(normalizeYaw(baseYaw + yawIndex * ANGLE_STEP_DEGREES));
			double pitch = roundToStep(Math.max(-90.0, Math.min(90.0, basePitch + pitchIndex * ANGLE_STEP_DEGREES)));
			return search(geometry, a, b, yaw, pitch, hops);
		}).filter(found -> found != null).min(Comparator
				.comparingInt((Found f) -> f.nodes().size())
				.thenComparingDouble(Found::maxBadness)
				.thenComparingDouble(Found::sumBadness));

		return best.map(found -> finish(found));
	}

	/** Straight line between the centres of A and B, used to keep the search near the intended route. */
	private static final class Geometry {
		final Pos a;
		final double ux;
		final double uy;
		final double uz;
		final double progressOfB;

		Geometry(Pos a, Pos b) {
			this.a = a;
			double dx = b.x() - a.x();
			double dy = b.y() - a.y();
			double dz = b.z() - a.z();
			double len = length(dx, dy, dz);
			this.ux = dx / len;
			this.uy = dy / len;
			this.uz = dz / len;
			this.progressOfB = len;
		}

		double progress(Pos p) {
			return (p.x() - a.x()) * ux + (p.y() - a.y()) * uy + (p.z() - a.z()) * uz;
		}

		double distanceFromLine(Pos p) {
			double rx = p.x() - a.x();
			double ry = p.y() - a.y();
			double rz = p.z() - a.z();
			double along = rx * ux + ry * uy + rz * uz;
			double sq = rx * rx + ry * ry + rz * rz - along * along;
			return Math.sqrt(Math.max(0.0, sq));
		}
	}

	private static final class Node {
		final Pos pos;
		final Node prev;
		final double maxBadness;
		final double sumBadness;

		Node(Pos pos, Node prev, double maxBadness, double sumBadness) {
			this.pos = pos;
			this.prev = prev;
			this.maxBadness = maxBadness;
			this.sumBadness = sumBadness;
		}

		boolean betterThan(double otherMax, double otherSum) {
			return maxBadness < otherMax || (maxBadness == otherMax && sumBadness < otherSum);
		}
	}

	/** Route from A to B with exactly {@code exactHops} hops for one fixed view angle, or null if there is none. */
	private static Found search(Geometry geometry, Pos a, Pos b, double yaw, double pitch, int exactHops) {
		double[] d = directionOf(yaw, pitch);
		double dirX = d[0];
		double dirY = d[1];
		double dirZ = d[2];

		Map<Pos, Node> layer = new HashMap<>();
		// Badness values are negative when the aim has margin, so the running worst case must start at minus infinity.
		layer.put(a, new Node(a, null, Double.NEGATIVE_INFINITY, 0.0));

		for (int hop = 1; hop <= exactHops; hop++) {
			Map<Pos, Node> next = new HashMap<>();

			boolean lastHop = hop == exactHops;
			int hopsLeft = exactHops - hop + 1;

			for (Node from : layer.values()) {
				double fromProgress = geometry.progress(from.pos);
				// A node too far from B to get there in the hops that are left can never lead to a route, so do not
				// expand it. One hop gains less than MAX_RANGE plus the eye height and a block diagonal along the line;
				// the extra margin makes the bound safe. The result is the same as without it, only reached sooner.
				if (geometry.progressOfB - fromProgress > hopsLeft * (MAX_RANGE + 6.0)) {
					continue;
				}
				double ex = from.pos.x() + 0.5;
				double ey = from.pos.y() + EYE_ABOVE_NODE;
				double ez = from.pos.z() + 0.5;

				traverse(ex, ey, ez, dirX, dirY, dirZ, MAX_RANGE, (x, y, z, t) -> {
					if (t <= 0.0) {
						return true;
					}
					if (x == from.pos.x() && y == from.pos.y() && z == from.pos.z()) {
						// The block being stood on is solid: a ray that reaches it stops there and can go no further.
						return false;
					}
					// On the last hop only B matters (nothing else is read from the last layer), so skip the rest cheaply.
					if (lastHop && (x != b.x() || y != b.y() || z != b.z())) {
						return true;
					}
					Pos cell = new Pos(x, y, z);
					double progress = geometry.progress(cell);
					// Only move forward along the route, and never past B.
					if (progress < fromProgress + 1.0 || progress > geometry.progressOfB + 0.5) {
						return true;
					}
					if (!cell.equals(b) && geometry.distanceFromLine(cell) > TUBE_RADIUS) {
						return true;
					}

					// Badness is minus the aiming margin as an angle (radians, small-angle form), so the route
					// that is hardest to aim at its worst hop is the one that gets avoided. This is the same
					// quantity as the tolerance reported in finish().
					double offset = offsetFromRay(cell, ex, ey, ez, dirX, dirY, dirZ);
					double distance = length(cell.x() + 0.5 - ex, cell.y() + 0.5 - ey, cell.z() + 0.5 - ez);
					double badness = -(0.5 - offset) / distance;
					double newMax = Math.max(from.maxBadness, badness);
					double newSum = from.sumBadness + badness;
					Node existing = next.get(cell);
					if (existing == null || new Node(cell, from, newMax, newSum).betterThan(existing.maxBadness, existing.sumBadness)) {
						next.put(cell, new Node(cell, from, newMax, newSum));
					}
					return true;
				});
			}

			// Reaching B sooner than asked is ignored here: that route belongs to a smaller hop count.
			Node reached = hop == exactHops ? next.get(b) : null;
			if (reached != null) {
				List<Pos> nodes = new ArrayList<>();
				for (Node n = reached; n != null; n = n.prev) {
					nodes.add(n.pos);
				}
				Collections.reverse(nodes);
				return new Found(nodes, yaw, pitch, reached.maxBadness, reached.sumBadness);
			}
			if (next.isEmpty()) {
				return null;
			}
			layer = next;
		}
		return null;
	}

	// ---------------------------------------------------------------- result

	private static EtherwarpPlan finish(Found found) {
		double[] d = directionOf(found.yaw(), found.pitch());
		List<Pos> nodes = found.nodes();

		Set<Pos> corridor = new LinkedHashSet<>();
		double tolerance = Double.MAX_VALUE;

		for (int i = 0; i < nodes.size() - 1; i++) {
			Pos from = nodes.get(i);
			Pos target = nodes.get(i + 1);
			double ex = from.x() + 0.5;
			double ey = from.y() + EYE_ABOVE_NODE;
			double ez = from.z() + 0.5;

			corridor.add(from.offset(0, 1, 0));
			corridor.add(from.offset(0, 2, 0));
			traverse(ex, ey, ez, d[0], d[1], d[2], MAX_RANGE, (x, y, z, t) -> {
				Pos cell = new Pos(x, y, z);
				if (cell.equals(target)) {
					return false; // the ray stops at its target; nothing beyond it matters
				}
				corridor.add(cell);
				return true;
			});

			double offset = offsetFromRay(target, ex, ey, ez, d[0], d[1], d[2]);
			double distance = length(target.x() + 0.5 - ex, target.y() + 0.5 - ey, target.z() + 0.5 - ez);
			// Treat the block as a sphere of radius 0.5 around its centre: conservative, but simple.
			double margin = Math.max(0.0, 0.5 - offset);
			tolerance = Math.min(tolerance, Math.toDegrees(Math.atan2(margin, distance)));
		}

		Pos last = nodes.get(nodes.size() - 1);
		corridor.add(last.offset(0, 1, 0));
		corridor.add(last.offset(0, 2, 0));
		corridor.removeAll(nodes);

		return new EtherwarpPlan(List.copyOf(nodes), found.yaw(), found.pitch(), tolerance, List.copyOf(corridor));
	}

	// ---------------------------------------------------------------- geometry helpers

	/** Distance from the centre of the block to the ray, i.e. how far from the middle of the block it passes. */
	private static double offsetFromRay(Pos cell, double ex, double ey, double ez, double dx, double dy, double dz) {
		double vx = cell.x() + 0.5 - ex;
		double vy = cell.y() + 0.5 - ey;
		double vz = cell.z() + 0.5 - ez;
		double along = vx * dx + vy * dy + vz * dz;
		double px = vx - along * dx;
		double py = vy - along * dy;
		double pz = vz - along * dz;
		return Math.sqrt(px * px + py * py + pz * pz);
	}

	private static double length(double x, double y, double z) {
		return Math.sqrt(x * x + y * y + z * z);
	}

	/** Minecraft convention: yaw 0 looks towards +Z (south), 90 towards -X (west); positive pitch looks down. */
	public static double[] directionOf(double yawDegrees, double pitchDegrees) {
		double yaw = Math.toRadians(yawDegrees);
		double pitch = Math.toRadians(pitchDegrees);
		double horizontal = Math.cos(pitch);
		return new double[] {-Math.sin(yaw) * horizontal, -Math.sin(pitch), Math.cos(yaw) * horizontal};
	}

	public static double yawOf(double x, double z) {
		return normalizeYaw(Math.toDegrees(Math.atan2(-x, z)));
	}

	public static double pitchOf(double x, double y, double z) {
		return Math.toDegrees(-Math.asin(y / length(x, y, z)));
	}

	private static double normalizeYaw(double yaw) {
		double result = yaw % 360.0;
		if (result >= 180.0) {
			result -= 360.0;
		} else if (result < -180.0) {
			result += 360.0;
		}
		return result;
	}

	private static double roundToStep(double degrees) {
		return Math.round(degrees / ANGLE_STEP_DEGREES) * ANGLE_STEP_DEGREES;
	}

	// ---------------------------------------------------------------- grid traversal

	@FunctionalInterface
	interface CellVisitor {
		/**
		 * Called for each block cell the ray enters; t is the distance along the (unit) ray at which it entered.
		 * Return false to stop the traversal (the ray hit something solid).
		 */
		boolean visit(int x, int y, int z, double t);
	}

	/**
	 * Visits every block cell a ray passes through, in order, up to maxT (Amanatides and Woo voxel traversal).
	 * The cell containing the start point is visited first with t = 0. Stops early if the visitor returns false.
	 */
	static void traverse(double ox, double oy, double oz, double dx, double dy, double dz, double maxT, CellVisitor visitor) {
		int x = (int) Math.floor(ox);
		int y = (int) Math.floor(oy);
		int z = (int) Math.floor(oz);

		int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
		int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
		int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);

		double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
		double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dy);
		double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);

		double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY : ((stepX > 0 ? x + 1 - ox : ox - x) * tDeltaX);
		double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY : ((stepY > 0 ? y + 1 - oy : oy - y) * tDeltaY);
		double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY : ((stepZ > 0 ? z + 1 - oz : oz - z) * tDeltaZ);

		if (!visitor.visit(x, y, z, 0.0)) {
			return;
		}

		while (true) {
			double t;
			if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
				t = tMaxX;
				x += stepX;
				tMaxX += tDeltaX;
			} else if (tMaxY <= tMaxZ) {
				t = tMaxY;
				y += stepY;
				tMaxY += tDeltaY;
			} else {
				t = tMaxZ;
				z += stepZ;
				tMaxZ += tDeltaZ;
			}
			if (t > maxT) {
				return;
			}
			if (!visitor.visit(x, y, z, t)) {
				return;
			}
		}
	}
}
