// Check of the pure parts of /cnm auto: scanner message parsing, the temple maths, start candidates and the
// choice between them. No Minecraft needed. Not part of the Gradle build; see CLAUDE.md for how to run it.
import com.example.client.etherwarp.*;

import java.util.*;

public class AutoCheck {
	static int failures = 0;

	static void expect(boolean ok, String what) {
		if (!ok) {
			failures++;
		}
		System.out.println((ok ? "OK    " : "FAIL  ") + what);
	}

	static void parses(String text, String name, int x, int y, int z) {
		Optional<ScanMessages.StructureFound> r = ScanMessages.parse(text);
		expect(r.isPresent() && r.get().name().equals(name) && r.get().pos().equals(new Pos(x, y, z)),
				"parses: " + text + (r.isPresent() ? "  ->  " + r.get() : "  ->  nothing"));
	}

	static void ignored(String text) {
		expect(ScanMessages.parse(text).isEmpty(), "ignored: " + text);
	}

	static EtherwarpPlan plan(double tolerance) {
		return new EtherwarpPlan(List.of(new Pos(0, 0, 0), new Pos(1, 0, 0)), 0, 0, tolerance, List.of());
	}

	public static void main(String[] args) {
		// ---- the scanner message
		parses("Odin \u00bb Temple found at 500, 112, 294", "Temple", 500, 112, 294);
		parses("\u00a73Odin \u00a78\u00bb\u00a7r Temple found at \u00a7b500, 112, 294", "Temple", 500, 112, 294);
		parses("Odin \u00bb Temple found at -5, 112, -294", "Temple", -5, 112, -294);
		parses("Odin \u00bb Temple found at 500,112,294", "Temple", 500, 112, 294);
		parses("  Odin >> Temple found at 500, 112, 294 (distance 12)", "Temple", 500, 112, 294);
		parses("Odin \u00bb Goblin Queen's Den found at 1, 2, 3", "Goblin Queen's Den", 1, 2, 3);
		ignored("[MVP+] Bob: Odin \u00bb Temple found at 1, 2, 3");
		ignored("[MVP+] Bob: Temple found at 1, 2, 3");
		ignored("Temple found at 500, 112, 294");
		ignored("Odin \u00bb Temple found at 500, 112");
		ignored("Odin \u00bb Temple found at 99999999999, 1, 1");
		ignored("");
		ignored(null);
		// the mod's own chat lines must never be read back as scanner messages
		ignored("Auto: scanner reported the Temple at 500 112 294. Left guardian 251 114 287.");
		ignored("Left guardian set to 251 114 287. Showing 4 waypoints:");

		// ---- the temple maths, with the lobby the player measured
		Pos scan = new Pos(218, 116, 307);
		expect(JungleTemple.leftGuardian(scan).equals(new Pos(251, 114, 287)), "Left guardian from 218 116 307 is 251 114 287");
		expect(JungleTemple.leftGuardian(new Pos(315, 113, 461)).equals(new Pos(348, 111, 441)), "Left guardian from 315 113 461 is 348 111 441");
		expect(JungleTemple.fishingRod(scan).equals(new Pos(253, 149, 350)), "Fishing rod (B) from 218 116 307 is 253 149 350");
		expect(JungleTemple.fishingRod(new Pos(0, 0, 0)).equals(new Pos(35, 33, 43)), "Fishing rod is always scan + 35 33 43");

		// ---- start candidates
		List<Pos> starts = JungleTemple.startCandidates();
		Pos start = JungleTemple.START;
		expect(starts.get(0).equals(start), "the first candidate is the start block itself");
		expect(starts.size() == 1271, "candidate count is " + starts.size() + " (expected 1271: fine grid 147 + coarse grid 1156 - 32 shared)");
		expect(new HashSet<>(starts).size() == starts.size(), "no duplicate candidates");
		boolean rules = true;
		for (Pos p : starts) {
			rules &= p.x() <= start.x() && p.z() <= start.z() && p.y() >= start.y() && p.y() <= start.y() + 24;
		}
		expect(rules, "every candidate has x <= 461, z <= 457 and y from 123 up to 147 (never below)");
		boolean sorted = true;
		long previous = -1;
		for (Pos p : starts) {
			long d = (long) (p.x() - start.x()) * (p.x() - start.x()) + (long) (p.y() - start.y()) * (p.y() - start.y())
					+ (long) (p.z() - start.z()) * (p.z() - start.z());
			sorted &= d >= previous;
			previous = d;
		}
		expect(sorted, "candidates are ordered nearest to the start first");
		expect(starts.equals(JungleTemple.startCandidates()), "the order is the same every time");
		expect(starts.stream().anyMatch(p -> p.x() <= start.x() - 100), "the search reaches at least 100 blocks away in x");
		Pos endB = JungleTemple.fishingRod(new Pos(218, 116, 307));
		List<Pos> ends = JungleTemple.endVariants(endB);
		boolean endsOk = ends.size() == 124 && !ends.contains(endB);
		for (Pos e : ends) {
			endsOk &= Math.abs(e.x() - endB.x()) <= 2 && Math.abs(e.y() - endB.y()) <= 2 && Math.abs(e.z() - endB.z()) <= 2;
		}
		expect(endsOk, "B variants: 124 blocks within 2 of B in each axis, never B itself");
		expect(ends.get(0).equals(endB.offset(0, 0, -1)) || Math.abs(ends.get(0).x() - endB.x()) + Math.abs(ends.get(0).y() - endB.y()) + Math.abs(ends.get(0).z() - endB.z()) == 1,
				"the nearest B variant is one block away");
		expect(AutoCandidates.startsNear(new Pos(10, 64, 10), 4, 0, 4, 0).equals(List.of(new Pos(10, 64, 10))), "reach 0 gives only the start");

		// ---- the choice between candidates
		Pos a1 = new Pos(1, 1, 1), a2 = new Pos(2, 2, 2), a3 = new Pos(3, 3, 3);
		AutoPick none = new AutoPick();
		expect(!none.offer(a1, List.of()) && none.best() == null && !none.isComfortable(), "no clear plans: nothing chosen, keep going");

		AutoPick first = new AutoPick();
		expect(first.offer(a1, List.of(plan(0.5))) && first.best().a().equals(a1) && first.isComfortable(),
				"a comfortable plan stops the search at once");

		AutoPick fallback = new AutoPick();
		boolean s1 = fallback.offer(a1, List.of(plan(0.05)));
		boolean s2 = fallback.offer(a2, List.of(plan(0.12)));
		boolean s3 = fallback.offer(a3, List.of(plan(0.08)));
		expect(!s1 && !s2 && !s3 && fallback.best().a().equals(a2) && !fallback.isComfortable(),
				"nothing comfortable: the largest tolerance wins (0.12 at the second candidate), not comfortable");

		AutoPick later = new AutoPick();
		later.offer(a1, List.of(plan(0.05)));
		expect(later.offer(a2, List.of(plan(0.4))) && later.best().a().equals(a2) && later.isComfortable(),
				"a later comfortable candidate replaces an earlier weak one and stops");

		AutoPick tie = new AutoPick();
		tie.offer(a1, List.of(plan(0.1)));
		tie.offer(a2, List.of(plan(0.1)));
		expect(tie.best().a().equals(a1), "equal tolerance: the nearer (earlier) candidate stays");

		AutoPick extraHop = new AutoPick();
		EtherwarpPlan weak = plan(0.05), strong = plan(0.3);
		boolean stopped = extraHop.offer(a1, List.of(weak, strong));
		expect(stopped && extraHop.best().plans().get(0) == strong && extraHop.best().plans().get(1) == weak,
				"if the second (extra warp) plan is comfortable it is chosen and put first, the other kept after it");

		// ---- the whole thing on the lobby the player measured, with an empty world (no obstacles)
		Pos b = JungleTemple.fishingRod(scan);
		long t0 = System.nanoTime();
		AutoPick pick = new AutoPick();
		int tried = 0;
		for (Pos a : starts) {
			tried++;
			if (pick.offer(a, EtherwarpPlanner.plans(a, b))) {
				break;
			}
		}
		long ms = (System.nanoTime() - t0) / 1_000_000;
		expect(pick.best() != null, "an empty world gives a route to " + b);
		if (pick.best() != null) {
			EtherwarpPlan chosen = pick.best().plans().get(0);
			System.out.printf("      chosen A = %s after %d tries (%d ms): %d warps, yaw %.1f, pitch %.1f, tolerance %.2f, comfortable %b%n",
					pick.best().a(), tried, ms, chosen.hops(), chosen.yaw(), chosen.pitch(), chosen.toleranceDegrees(), pick.isComfortable());
			expect(pick.best().a().x() <= start.x() && pick.best().a().z() <= start.z(), "the chosen A obeys the x and z limits");
		}

		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
