package com.example.client.overlay;

import java.util.List;

import com.example.client.etherwarp.EtherwarpPlan;
import com.example.client.etherwarp.Pos;

/**
 * Decides what the in-world overlay shows, as geometry. No Minecraft dependencies.
 *
 * <ul>
 * <li>Point A: green block outline. Point B: red block outline (as soon as each is set).</li>
 * <li>After a plan exists: yellow outlines on the blocks to place (the nodes between A and B), and a cyan
 *     straight line from the centre of A to the centre of B.</li>
 * </ul>
 *
 * Only the first (fewest warps) plan is drawn.
 */
public final class OverlayGeometry {
	private OverlayGeometry() {
	}

	/** Half thickness of block outline edges, in blocks. */
	static final double OUTLINE_HALF_THICKNESS = 0.03;
	/** Half thickness of the A to B line, in blocks. */
	static final double LINE_HALF_THICKNESS = 0.02;

	public static WireModel build(Pos a, Pos b, List<EtherwarpPlan> plans) {
		WireModel model = new WireModel();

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

			model.color(0.3f, 0.9f, 1.0f, 0.9f).segment(
					a.x() + 0.5, a.y() + 0.5, a.z() + 0.5,
					b.x() + 0.5, b.y() + 0.5, b.z() + 0.5,
					LINE_HALF_THICKNESS);
		}
		return model;
	}
}
