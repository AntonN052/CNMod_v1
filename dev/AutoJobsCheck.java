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

		boolean kingEnds = king.groups().size() == 1 + 7 * 7 * 2 - 1;
		Pos kingB = king.mainB();
		for (int i = 1; i < king.groups().size(); i++) {
			Pos b = king.groups().get(i).b();
			kingEnds &= Math.abs(b.x() - kingB.x()) <= 3 && Math.abs(b.z() - kingB.z()) <= 3 && b.y() >= kingB.y() && b.y() <= kingB.y() + 1 && !b.equals(kingB);
		}
		expect(kingEnds, "king B variants: x and z within 3, y from B up to 1 above, never below (" + (king.groups().size() - 1) + " variants)");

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
		// bases 13 blocks east, south, west of the king, one block higher; nearest to the queen first
		Pos east = kingScan.offset(13, 1, 0), south = kingScan.offset(0, 1, 13), west = kingScan.offset(-13, 1, 0);
		expect(queen.starts().get(0).equals(east), "the first queen start is the base 13 blocks east of the king, 1 higher (nearest to the queen)");
		boolean valid = true;
		int eastCount = 0, southCount = 0, westCount = 0;
		for (Pos p : queen.starts()) {
			boolean nearEast = Math.abs(p.x() - east.x()) <= 3 && Math.abs(p.z() - east.z()) <= 3 && p.y() >= east.y() && p.y() <= east.y() + 8;
			boolean nearSouth = Math.abs(p.x() - south.x()) <= 3 && Math.abs(p.z() - south.z()) <= 3 && p.y() >= south.y() && p.y() <= south.y() + 8;
			boolean nearWest = Math.abs(p.x() - west.x()) <= 3 && Math.abs(p.z() - west.z()) <= 3 && p.y() >= west.y() && p.y() <= west.y() + 8;
			valid &= (nearEast || nearSouth || nearWest);
			if (nearEast) eastCount++;
			if (nearSouth) southCount++;
			if (nearWest) westCount++;
		}
		expect(valid, "every queen start is within 3 in x and z and 0..8 up from one of the three bases");
		expect(southCount == 7 * 7 * 9 && eastCount == 7 * 7 * 9 && westCount == 7 * 7 * 9,
				"all three bases are covered in full (east " + eastCount + ", south " + southCount + ", west " + westCount + ", 441 each)");
		boolean basesInOrder = queen.starts().indexOf(east) < queen.starts().indexOf(south) && queen.starts().indexOf(south) < queen.starts().indexOf(west);
		expect(basesInOrder, "bases are tried east, then south, then west (nearest to the queen first)");
		expect(!queen.starts().contains(kingScan.offset(0, 1, -13)), "the north base is never used");
		expect(queen.pairs().size() == 6 * queen.starts().size(), "queen pairs: 6 B candidates x every start (" + queen.starts().size() + ")");
		AutoJobs.Pair firstPair = queen.pairs().get(0);
		expect(firstPair.b().equals(queen.mainB()) && firstPair.a().equals(east), "first pair is the nearest B with the east base");

		// ---- queen: centre of the four cauldrons (lobby 3: scanner 453 117 681, the player's six B points)
		Pos scan3 = new Pos(453, 117, 681);
		java.util.Set<Pos> cauldrons = new java.util.HashSet<>(List.of(
				new Pos(453, 117, 675), new Pos(459, 117, 675), new Pos(453, 117, 681), new Pos(459, 117, 681), new Pos(470, 117, 690)));
		Pos centre3 = QueenCentre.find(scan3, cauldrons::contains);
		expect(new Pos(456, 117, 678).equals(centre3), "cauldron square found: centre 456 117 678 (stray cauldron ignored)");
		expect(new Pos(456, 117, 678).equals(QueenCentre.find(new Pos(459, 117, 675), cauldrons::contains)), "same centre whichever of the four the scanner reports");
		cauldrons.remove(new Pos(459, 117, 675));
		expect(QueenCentre.find(scan3, cauldrons::contains) == null, "three cauldrons are not a square: no centre");
		AutoJobs.Job queen3 = AutoJobs.queen(new Pos(476, 146, 772), scan3, centre3);
		java.util.Set<Pos> got3 = new java.util.HashSet<>();
		for (AutoJobs.Group g : queen3.groups()) {
			got3.add(g.b());
		}
		java.util.Set<Pos> wanted3 = new java.util.HashSet<>(List.of(new Pos(437, 122, 674), new Pos(437, 122, 683), new Pos(460, 122, 659),
				new Pos(451, 122, 659), new Pos(474, 121, 682), new Pos(474, 121, 673)));
		expect(got3.equals(wanted3), "lobby 3: the six B points from the centre are exactly the ones the player measured");
		java.util.Set<Pos> got1 = new java.util.HashSet<>();
		for (AutoJobs.Group g : AutoJobs.queen(new Pos(294, 119, 563), new Pos(562, 117, 639), new Pos(559, 117, 642)).groups()) {
			got1.add(g.b());
		}
		expect(got1.contains(new Pos(577, 121, 646)) && got1.contains(new Pos(540, 122, 638)) && got1.size() == 6, "lobby 1 (centre 559 117 642) gives the same six as before");

		// ---- Bal
		Pos balScan = new Pos(702, 45, 748);
		AutoJobs.Job bal = AutoJobs.bal(balScan);
		Pos balB = new Pos(706, 80, 774);
		expect(bal.mainB().equals(balB), "Bal B from 702 45 748 is 706 80 774");
		expect(bal.starts().equals(List.of(AutoJobs.START_SOUTH_EAST)), "Bal at 702 748 is in the south-east: A is exactly 560 120 563, nothing searched around it");
		int discExpected = 0;
		for (int dx = -10; dx <= 10; dx++) {
			for (int dz = -10; dz <= 10; dz++) {
				if ((dx != 0 || dz != 0) && dx * dx + dz * dz <= 100) {
					discExpected++;
				}
			}
		}
		boolean disc = bal.groups().size() == 1 + discExpected;
		for (int i = 1; i < bal.groups().size(); i++) {
			Pos b = bal.groups().get(i).b();
			int dx = b.x() - balB.x(), dz = b.z() - balB.z();
			disc &= b.y() == balB.y() && dx * dx + dz * dz <= 100 && !b.equals(balB);
		}
		expect(disc, "Bal B candidates: a flat circle of radius 10 around B, y never changed (" + (bal.groups().size() - 1) + " variants)");
		expect(bal.pairs().size() == bal.groups().size() && bal.pairs().get(0).b().equals(balB) && bal.pairs().get(0).a().equals(AutoJobs.START_SOUTH_EAST),
				"Bal pairs: one per B, the exact B first, always with the quadrant start");
		expect(AutoJobs.quadrantStart(new Pos(302, 50, 300)).equals(JungleTemple.START), "north-west scan (x and z below 513) -> jungle start");
		expect(AutoJobs.quadrantStart(new Pos(700, 50, 300)).equals(AutoJobs.START_NORTH_EAST), "north-east scan -> 560 120 459");
		expect(AutoJobs.quadrantStart(new Pos(300, 50, 700)).equals(AutoJobs.START_SOUTH_WEST), "south-west scan -> 462 121 563");
		expect(AutoJobs.quadrantStart(new Pos(513, 50, 513)).equals(AutoJobs.START_SOUTH_EAST), "exactly on the middle line counts as east and south");

		// ---- the order of pairs: the whole first group before the next
		List<AutoJobs.Pair> cityPairs = city.pairs();
		expect(cityPairs.get(0).b().equals(cityB) && cityPairs.get(city.starts().size() - 1).b().equals(cityB)
				&& !cityPairs.get(city.starts().size()).b().equals(cityB), "city: every start with the exact B before any B variant");
		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
