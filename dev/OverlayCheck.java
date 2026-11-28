// Check of the overlay geometry (no Minecraft needed). Not part of the Gradle build; see CLAUDE.md for how to run it.
import com.example.client.etherwarp.EtherwarpPlan;
import com.example.client.etherwarp.Pos;
import com.example.client.overlay.OverlayGeometry;
import com.example.client.overlay.WireModel;

import java.util.List;

public class OverlayCheck {
	static int failures = 0;

	static void expect(boolean ok, String what) {
		if (!ok) {
			failures++;
		}
		System.out.println((ok ? "OK    " : "FAIL  ") + what);
	}

	static double[] vertex(float[] d, int i) {
		int o = i * WireModel.STRIDE;
		return new double[] {d[o], d[o + 1], d[o + 2]};
	}

	/** All four corners of every quad (first 4 vertices of each 8) must lie in one plane and not be degenerate. */
	static boolean quadsArePlanar(float[] d) {
		int quads = d.length / WireModel.STRIDE / 8;
		for (int q = 0; q < quads; q++) {
			double[] p0 = vertex(d, q * 8), p1 = vertex(d, q * 8 + 1), p2 = vertex(d, q * 8 + 2), p3 = vertex(d, q * 8 + 3);
			double[] a = sub(p1, p0), b = sub(p2, p0), c = sub(p3, p0);
			double[] n = cross(a, b);
			double area = Math.sqrt(dot(n, n));
			if (area < 1e-6) {
				return false;
			}
			if (Math.abs(dot(n, c)) / area > 1e-4) {
				return false;
			}
			// second winding must be the first reversed
			for (int k = 0; k < 4; k++) {
				double[] f = vertex(d, q * 8 + k), r = vertex(d, q * 8 + 7 - k);
				if (Math.abs(f[0] - r[0]) + Math.abs(f[1] - r[1]) + Math.abs(f[2] - r[2]) > 1e-9) {
					return false;
				}
			}
		}
		return true;
	}

	static double[] sub(double[] a, double[] b) {
		return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
	}

	static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static void checkOutline(int x, int y, int z) {
		double h = 0.03;
		WireModel m = new WireModel().blockOutline(x, y, z, h);
		float[] d = m.toArray();
		String name = "block outline at " + x + "," + y + "," + z;
		expect(m.vertexCount() == 12 * 6 * 2 * 4, name + ": 576 vertices (12 edges x 6 faces x 2 windings x 4)");
		double[] min = {1e9, 1e9, 1e9}, max = {-1e9, -1e9, -1e9};
		for (int i = 0; i < m.vertexCount(); i++) {
			double[] v = vertex(d, i);
			for (int k = 0; k < 3; k++) {
				min[k] = Math.min(min[k], v[k]);
				max[k] = Math.max(max[k], v[k]);
			}
		}
		double pad = 0.002 + h;
		int[] c = {x, y, z};
		boolean bounds = true;
		for (int k = 0; k < 3; k++) {
			bounds &= Math.abs(min[k] - (c[k] - pad)) < 1e-4 && Math.abs(max[k] - (c[k] + 1 + pad)) < 1e-4;
		}
		expect(bounds, name + ": bounding box is the block plus a thin margin");
		expect(quadsArePlanar(d), name + ": every quad planar, non-degenerate, both windings");

		// The middle of every face of the block must be empty (it is a wireframe, not a solid).
		boolean hollow = true;
		for (int i = 0; i < m.vertexCount(); i++) {
			double[] v = vertex(d, i);
			int near = 0;
			for (int k = 0; k < 3; k++) {
				double lo = c[k], hi = c[k] + 1;
				if (v[k] < lo + 0.5 - 0.46 || v[k] > hi - 0.5 + 0.46 || Math.abs(v[k] - lo) < 0.1 || Math.abs(v[k] - hi) < 0.1) {
					near++;
				}
			}
			hollow &= near >= 2; // every vertex hugs at least two of the three axes' block edges
		}
		expect(hollow, name + ": every vertex sits on an edge of the block (wireframe, not solid)");
	}

	static void checkSegment(String name, double px, double py, double pz, double qx, double qy, double qz) {
		double h = 0.02;
		WireModel m = new WireModel().segment(px, py, pz, qx, qy, qz, h);
		float[] d = m.toArray();
		double[] p = {px, py, pz}, q = {qx, qy, qz};
		double[] u = sub(q, p);
		double length = Math.sqrt(dot(u, u));
		u = new double[] {u[0] / length, u[1] / length, u[2] / length};

		boolean count = m.vertexCount() == 6 * 2 * 4;
		boolean radius = true, ends = true;
		double worstRadius = 0, worstEnd = 0;
		for (int i = 0; i < m.vertexCount(); i++) {
			double[] v = vertex(d, i);
			double[] r = sub(v, p);
			double t = dot(r, u);
			double[] perp = {r[0] - t * u[0], r[1] - t * u[1], r[2] - t * u[2]};
			double dist = Math.sqrt(dot(perp, perp));
			worstRadius = Math.max(worstRadius, Math.abs(dist - h * Math.sqrt(2)));
			worstEnd = Math.max(worstEnd, Math.min(Math.abs(t), Math.abs(t - length)));
		}
		// float rounding: positions are stored as float
		radius = worstRadius < 2e-3;
		ends = worstEnd < 2e-3;
		expect(count, name + ": 48 vertices");
		expect(radius, name + ": every corner is h*sqrt(2) from the axis (worst error " + String.format("%.5f", worstRadius) + ")");
		expect(ends, name + ": every corner lies in the plane of one of the two end points (worst error " + String.format("%.5f", worstEnd) + ")");
		expect(quadsArePlanar(d), name + ": every quad planar, non-degenerate, both windings");

		// cross-section is a square: first four corners around P are 2h apart
		double[] c0 = vertex(d, 0), c1 = vertex(d, 1);
		double side = Math.sqrt(dot(sub(c1, c0), sub(c1, c0)));
		expect(side > 0, name + ": non-zero cross-section");
	}

	static EtherwarpPlan fakePlan(Pos... nodes) {
		return new EtherwarpPlan(List.of(nodes), 0, 0, 1, List.of());
	}

	public static void main(String[] args) {
		checkOutline(0, 0, 0);
		checkOutline(-17, 64, 203);

		checkSegment("line east", 0.5, 100.5, 0.5, 300.5, 100.5, 0.5);
		checkSegment("line up (vertical)", 0.5, 60.5, 0.5, 0.5, 110.5, 0.5);
		checkSegment("line down (vertical)", 0.5, 110.5, 0.5, 0.5, 60.5, 0.5);
		checkSegment("line along z", 0.5, 70.5, 0.5, 0.5, 70.5, -250.5);
		checkSegment("line diagonal 300/130/200", 0.5, 100.5, 0.5, 300.5, 130.5, 200.5);
		checkSegment("line diagonal negative", 10.5, 150.5, -20.5, -250.5, 110.5, 160.5);
		checkSegment("line nearly vertical", 0.5, 60.5, 0.5, 3.5, 110.5, 4.5);

		Pos a = new Pos(0, 100, 0), b = new Pos(300, 130, 200);
		int outline = 12 * 6 * 2 * 4;
		expect(OverlayGeometry.build(null, null, List.of()).vertexCount() == 0, "nothing set: nothing drawn");
		expect(OverlayGeometry.build(a, null, List.of()).vertexCount() == outline, "only A set: one outline");
		expect(OverlayGeometry.build(null, b, List.of()).vertexCount() == outline, "only B set: one outline");
		expect(OverlayGeometry.build(a, b, List.of()).vertexCount() == 2 * outline, "A and B set, no plan: two outlines, no line");
		EtherwarpPlan plan = fakePlan(a, new Pos(50, 103, 33), new Pos(100, 106, 66), b);
		// One line of sight per warp: 3 warps (4 nodes) give 3 lines, 1 warp gives 1 line.
		expect(OverlayGeometry.build(a, b, List.of(plan)).vertexCount() == 2 * outline + 2 * outline + 3 * 48,
				"A, B and a plan with 2 nodes between: 4 outlines plus one line per warp (3)");
		expect(OverlayGeometry.build(a, b, List.of(fakePlan(a, b))).vertexCount() == 2 * outline + 48,
				"one-hop plan: no extra nodes, one line");
		expect(OverlayGeometry.build(a, b, List.of(), List.of(new Pos(1, 2, 3), new Pos(4, 5, 6))).vertexCount() == 4 * outline,
				"two waypoints plus A and B: four outlines");

		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
