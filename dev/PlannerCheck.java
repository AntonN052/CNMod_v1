// Independent check of the etherwarp planner. Not part of the Gradle build; see CLAUDE.md for how to run it.
import com.example.client.etherwarp.*;

import java.util.*;

/** Independent check of plans: slab ray-box intersection against ONLY the placed nodes. */
public class PlannerCheck {
	static int failures = 0;

	// Entry distance of the ray into the unit cube at (cx,cy,cz), or -1 if it misses.
	static double slab(double ox, double oy, double oz, double[] d, int cx, int cy, int cz) {
		double[] o = {ox, oy, oz};
		double[] lo = {cx, cy, cz};
		double tMin = 0, tMax = Double.MAX_VALUE;
		for (int i = 0; i < 3; i++) {
			if (Math.abs(d[i]) < 1e-12) {
				if (o[i] < lo[i] || o[i] > lo[i] + 1) return -1;
			} else {
				double t1 = (lo[i] - o[i]) / d[i];
				double t2 = (lo[i] + 1 - o[i]) / d[i];
				tMin = Math.max(tMin, Math.min(t1, t2));
				tMax = Math.min(tMax, Math.max(t1, t2));
			}
		}
		return tMax >= tMin ? tMin : -1;
	}

	static void expectNone(String name, Pos a, Pos b) {
		boolean none = EtherwarpPlanner.plans(a, b).isEmpty();
		System.out.printf("%s  expected no plan: %s%n", name, none ? "OK" : "FAIL (a plan was returned)");
		if (!none) failures++;
	}

	static void check(String name, Pos a, Pos b) {
		long start = System.nanoTime();
		List<EtherwarpPlan> all = EtherwarpPlanner.plans(a, b);
		long ms = (System.nanoTime() - start) / 1_000_000;

		if (all.isEmpty()) {
			System.out.printf("%-28s NO PLAN (%d ms)%n", name, ms);
			failures++;
			return;
		}
		System.out.printf("%s  (%d ms total)%n", name, ms);
		for (EtherwarpPlan plan : all) verify(a, b, plan);
	}

	static void verify(Pos a, Pos b, EtherwarpPlan plan) {
		String name = "   ";
		double[] d = EtherwarpPlanner.directionOf(plan.yaw(), plan.pitch());
		List<Pos> nodes = plan.nodes();

		boolean ok = nodes.get(0).equals(a) && nodes.get(nodes.size() - 1).equals(b);
		double longest = 0;
		for (int k = 0; k < nodes.size() - 1; k++) {
			Pos from = nodes.get(k);
			double ex = from.x() + 0.5, ey = from.y() + 1 + EtherwarpConstants.SNEAK_EYE_HEIGHT, ez = from.z() + 0.5;
			double bestT = Double.MAX_VALUE;
			Pos hit = null;
			for (int j = 0; j < nodes.size(); j++) {
				Pos n = nodes.get(j);
				double t = slab(ex, ey, ez, d, n.x(), n.y(), n.z());
				if (t >= 0 && t < bestT) {
					bestT = t;
					hit = n;
				}
			}
			longest = Math.max(longest, bestT);
			if (hit == null || !hit.equals(nodes.get(k + 1)) || bestT > EtherwarpConstants.MAX_RANGE) {
				ok = false;
				System.out.printf("   hop %d wrong: expected %s, got %s at t=%.2f%n", k, nodes.get(k + 1), hit, bestT);
			}
		}
		if (!ok) failures++;
		double wy = (b.y() - a.y()) - plan.hops() * (0.5 + EtherwarpConstants.SNEAK_EYE_HEIGHT);
		double iy = EtherwarpPlanner.yawOf(b.x() - a.x(), b.z() - a.z());
		double ip = EtherwarpPlanner.pitchOf(b.x() - a.x(), wy, b.z() - a.z());
		double dyaw = plan.yaw() - iy; if (dyaw > 180) dyaw -= 360; if (dyaw < -180) dyaw += 360;
		System.out.printf("%s %s hops=%d yaw=%.1f pitch=%.1f tol=+-%.2f deg longest=%.1f corridor=%d  (off ideal: yaw %+.1f pitch %+.1f)%n",
				name, ok ? "OK  " : "FAIL", plan.hops(), plan.yaw(), plan.pitch(), plan.toleranceDegrees(), longest,
				plan.corridor().size(), dyaw, plan.pitch() - ip);
	}

	public static void main(String[] args) {
		check("short, one hop", new Pos(0, 100, 0), new Pos(30, 104, 20));
		check("exactly ~60 away", new Pos(0, 100, 0), new Pos(60, 100, 0));
		check("300 flat east", new Pos(0, 100, 0), new Pos(300, 100, 0));
		check("300 diag + up 30", new Pos(0, 100, 0), new Pos(300, 130, 200));
		check("300 diag + down 40", new Pos(10, 150, -20), new Pos(-250, 110, 160));
		check("straight up 50", new Pos(0, 60, 0), new Pos(3, 110, 4));
		expectNone("straight down 50 (own block)", new Pos(0, 110, 0), new Pos(-4, 60, 3));
		check("steep down 50, 36 sideways", new Pos(0, 110, 0), new Pos(-30, 60, 20));
		check("steep up 60, 40 sideways", new Pos(0, 50, 0), new Pos(25, 110, -30));
		check("north 200", new Pos(100, 80, 100), new Pos(100, 85, -100));
		check("odd 123/-17/211", new Pos(5, 90, 5), new Pos(128, 73, 216));
		check("400 far", new Pos(0, 100, 0), new Pos(-350, 120, 250));
		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
