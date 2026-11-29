// Check of the /cnm auto jobs for every structure (AutoJobs). No Minecraft needed.
import com.example.client.etherwarp.*;

import java.util.*;

public class AutoJobsCheck {
	static int failures = 0;

	static void expect(boolean ok, String what) {
		if (!ok) {
			failures++;
		}
		System.out.println((ok ? "OK    " : "FAIL  ") + what);
	}

	public static void main(String[] args) {
		// ---- temple (unchanged behaviour)
		AutoJobs.Job temple = AutoJobs.temple(new Pos(218, 116, 307));
		expect(temple.mainB().equals(new Pos(253, 149, 350)), "temple B from 218 116 307 is 253 149 350");
		expect(temple.starts().size() == 1271 && temple.groups().size() == 1 + 124, "temple: 1271 starts, exact B plus 124 variants");

		// ---- goblin king
		Pos kingScan = new Pos(294, 119, 563);
		AutoJobs.Job king = AutoJobs.king(kingScan);
		expect(king.mainB().equals(new Pos(307, 118, 564)), "king B from 294 119 563 is 307 118 564");
		boolean sw = true;
		for (Pos p : king.starts()) {
			sw &= p.x() <= 462 && p.z() >= 563 && p.y() >= 121;
		}
		expect(sw && king.starts().get(0).equals(AutoJobs.START_SOUTH_WEST), "king starts: south-west start first, x only lower, z only higher, y only up");

		// ---- precursor city
		Pos cityScan = new Pos(684, 114, 738);
		AutoJobs.Job city = AutoJobs.city(cityScan);
		Pos cityB = new Pos(700, 130, 728);
		expect(city.mainB().equals(cityB), "city B from 684 114 738 is 700 130 728");
		boolean se = true;
		for (Pos p : city.starts()) {
			se &= p.x() >= 560 && p.z() >= 563 && p.y() >= 120;
		}
		expect(se && city.starts().get(0).equals(AutoJobs.START_SOUTH_EAST), "city starts: south-east start first, x and z only higher, y only up");
		boolean ends = true;
		int maxUp = Integer.MIN_VALUE, maxDown = Integer.MIN_VALUE;
		for (int i = 1; i < city.groups().size(); i++) {
			Pos b = city.groups().get(i).b();
			ends &= Math.abs(b.x() - cityB.x()) <= 2 && Math.abs(b.z() - cityB.z()) <= 2 && !b.equals(cityB);
			maxUp = Math.max(maxUp, b.y() - cityB.y());
			maxDown = Math.max(maxDown, cityB.y() - b.y());
		}
		expect(ends && maxUp == 30 && maxDown == 10, "city B variants: x and z within 2, up to 30 up and 10 down (" + (city.groups().size() - 1) + " variants)");

		// ---- goblin queen
		Pos queenScan = new Pos(562, 117, 639);
		AutoJobs.Job queen = AutoJobs.queen(kingScan, queenScan);
		Set<Pos> wanted = new HashSet<>(List.of(new Pos(577, 121, 646), new Pos(577, 121, 637), new Pos(563, 122, 623),
				new Pos(554, 122, 623), new Pos(540, 122, 647), new Pos(540, 122, 638)));
		Set<Pos> got = new HashSet<>();
		for (AutoJobs.Group g : queen.groups()) {
			got.add(g.b());
		}
		expect(got.equals(wanted) && queen.groups().size() == 6, "queen B candidates are the player's six points");
		expect(queen.mainB().equals(new Pos(540, 122, 638)), "queen: nearest candidate to the king (540 122 638) is tried first");
		boolean notNorth = true;
		for (Pos p : queen.starts()) {
			notNorth &= p.z() >= kingScan.z() && p.y() >= kingScan.y() && p.y() <= kingScan.y() + 8;
		}
		expect(notNorth, "queen starts are never north of the king and never below its y");
		Pos first = queen.starts().get(0);
		expect(first.y() == kingScan.y() && Math.abs(first.x() - kingScan.x()) + (first.z() - kingScan.z()) == 11
				&& (first.x() == kingScan.x() || first.z() == kingScan.z()), "the first queen start is 11 blocks straight east, south or west of the king, same y");
		int radiusMax = 0, radiusMin = Integer.MAX_VALUE;
		for (Pos p : queen.starts()) {
			int r = Math.max(Math.abs(p.x() - kingScan.x()), p.z() - kingScan.z());
			radiusMax = Math.max(radiusMax, r);
			radiusMin = Math.min(radiusMin, r);
		}
		expect(radiusMin == 11 && radiusMax == 31, "queen start rings run from radius 11 to 31");
		boolean ordered = true;
		int previous = 0;
		for (Pos p : queen.starts()) {
			int r = Math.max(Math.abs(p.x() - kingScan.x()), p.z() - kingScan.z());
			ordered &= r >= previous;
			previous = r;
		}
		expect(ordered, "inner rings are tried first (" + queen.starts().size() + " starts)");
		expect(queen.pairs().size() == 6 * Math.min(AutoJobs.QUEEN_STARTS_PER_B, queen.starts().size()), "queen pairs: 6 B candidates x 400 starts");
		AutoJobs.Pair firstPair = queen.pairs().get(0);
		expect(firstPair.b().equals(queen.mainB()) && firstPair.a().equals(first), "first pair is the nearest B with the first start");

		// ---- the order of pairs: the whole first group before the next
		List<AutoJobs.Pair> cityPairs = city.pairs();
		expect(cityPairs.get(0).b().equals(cityB) && cityPairs.get(city.starts().size() - 1).b().equals(cityB)
				&& !cityPairs.get(city.starts().size()).b().equals(cityB), "city: every start with the exact B before any B variant");
		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
