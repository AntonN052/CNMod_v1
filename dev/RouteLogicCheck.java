// Check of the pure route logic added after the planner: UnbreakableBlocks, ShiftCandidates, RouteObstacles.
// No Minecraft needed. Not part of the Gradle build; see CLAUDE.md for how to run it.
import com.example.client.etherwarp.*;

import java.util.*;

public class RouteLogicCheck {
	static int failures = 0;

	static void expect(boolean ok, String what) {
		if (!ok) {
			failures++;
		}
		System.out.println((ok ? "OK    " : "FAIL  ") + what);
	}

	static void blocks(boolean expected, String... ids) {
		for (String id : ids) {
			boolean actual = UnbreakableBlocks.matches(id);
			expect(actual == expected, id + (expected ? " counts as unbreakable" : " does not count") + (actual == expected ? "" : " (got " + actual + ")"));
		}
	}

	public static void main(String[] args) {
		// ---- UnbreakableBlocks
		blocks(true, "minecraft:glass", "minecraft:red_stained_glass", "minecraft:glass_pane", "minecraft:tinted_glass",
				"minecraft:prismarine", "minecraft:prismarine_bricks", "minecraft:dark_prismarine",
				"minecraft:dirt", "minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:dirt_path",
				"minecraft:grass_block", "minecraft:podzol", "minecraft:mycelium",
				"minecraft:oak_leaves", "minecraft:jungle_leaves", "minecraft:sandstone", "minecraft:chiseled_sandstone", "minecraft:cut_sandstone",
				"minecraft:smooth_sandstone", "minecraft:sandstone_slab", "minecraft:sandstone_stairs", "minecraft:sandstone_wall", "minecraft:red_sandstone",
				"minecraft:cut_red_sandstone", "minecraft:smooth_red_sandstone_stairs", "minecraft:chiseled_red_sandstone", "minecraft:cut_sandstone_slab", "minecraft:azalea_leaves", "minecraft:flowering_azalea_leaves", "minecraft:cherry_leaves",
				"minecraft:mangrove_leaves", "minecraft:pale_oak_leaves",
				"minecraft:oak_log", "minecraft:stripped_oak_log", "minecraft:spruce_planks", "minecraft:birch_slab",
				"minecraft:jungle_stairs", "minecraft:acacia_fence_gate", "minecraft:dark_oak_log", "minecraft:pale_oak_planks",
				"minecraft:mangrove_door", "minecraft:cherry_trapdoor", "minecraft:oak_sign", "minecraft:oak_wall_hanging_sign",
				"minecraft:oak_button", "minecraft:oak_pressure_plate", "minecraft:crimson_stem", "minecraft:stripped_warped_hyphae",
				"minecraft:bamboo_block", "minecraft:bamboo_mosaic", "oak_planks");
		blocks(false, "minecraft:stone", "minecraft:oak_sapling",
				"minecraft:netherrack", "minecraft:air", "minecraft:sand", "minecraft:bedrock", "minecraft:short_grass",
				"minecraft:farmland", "minecraft:glowstone", "minecraft:stone_button", "minecraft:heavy_weighted_pressure_plate",
				"minecraft:bamboo", "minecraft:bamboo_sapling", "minecraft:crimson_nylium", "minecraft:warped_roots",
				"minecraft:mud", "minecraft:obsidian");

		// ---- ShiftCandidates
		Pos a = new Pos(0, 100, 0), b = new Pos(300, 120, 200);
		List<ShiftCandidates.Candidate> c = ShiftCandidates.generate(a, b);
		expect(c.size() == ShiftCandidates.MAX_LEVELS * 12, "shift candidates: 12 per level, " + c.size() + " in total");
		boolean heights = true;
		for (ShiftCandidates.Candidate x : c) {
			heights &= x.a().y() == a.y() && x.b().y() == b.y();
		}
		expect(heights, "shift candidates never change heights");
		expect(c.get(0).a().equals(new Pos(5, 100, 0)) && c.get(0).b().equals(b), "first try: A moved +5 x, B unchanged");
		expect(c.get(1).a().equals(new Pos(0, 100, 5)) && c.get(2).a().equals(new Pos(-5, 100, 0)) && c.get(3).a().equals(new Pos(0, 100, -5)),
				"A is moved in the order +x, +z, -x, -z");
		expect(c.get(4).a().equals(a) && c.get(4).b().equals(new Pos(305, 120, 200)), "after A comes B: B moved +5 x, A unchanged");
		expect(c.get(8).a().equals(new Pos(5, 100, 0)) && c.get(8).b().equals(new Pos(305, 120, 200)), "then both moved +5 x together");
		expect(c.get(12).a().equals(new Pos(10, 100, 0)), "second level starts at 10 blocks");
		expect(!c.contains(null), "no null candidates");
		// A candidate that would make A and B the same block is skipped. Here two would: A moved +5 x lands on B,
		// and B moved -5 x lands on A.
		List<ShiftCandidates.Candidate> tight = ShiftCandidates.generate(new Pos(0, 64, 0), new Pos(5, 64, 0));
		boolean noSame = true;
		for (ShiftCandidates.Candidate x : tight) {
			noSame &= !x.a().equals(x.b());
		}
		expect(noSame && tight.size() == ShiftCandidates.MAX_LEVELS * 12 - 2, "candidates where A equals B are dropped (" + tight.size() + ")");

		// ---- RouteObstacles
		Optional<EtherwarpPlan> planned = EtherwarpPlanner.plan(new Pos(0, 100, 0), new Pos(300, 100, 0));
		expect(planned.isPresent(), "got a plan to test obstacles on");
		EtherwarpPlan plan = planned.get();
		Set<Pos> nodes = new HashSet<>(plan.nodes());

		expect(RouteObstacles.find(plan, p -> false).isEmpty(), "nothing is an obstacle: empty result");
		List<Pos> everything = RouteObstacles.find(plan, p -> true);
		expect(!everything.isEmpty(), "everything is an obstacle: something is found");
		boolean noNodes = true;
		for (Pos p : everything) {
			noNodes &= !nodes.contains(p);
		}
		expect(noNodes, "start, end and placed blocks are never reported as obstacles");

		double[] d = EtherwarpPlanner.directionOf(plan.yaw(), plan.pitch());
		Pos from = plan.nodes().get(0);
		double ex = from.x() + 0.5, ey = from.y() + 1 + EtherwarpConstants.SNEAK_EYE_HEIGHT, ez = from.z() + 0.5;
		Pos onLine = new Pos((int) Math.floor(ex + d[0] * 10), (int) Math.floor(ey + d[1] * 10), (int) Math.floor(ez + d[2] * 10));
		List<Pos> hit = RouteObstacles.find(plan, p -> p.equals(onLine));
		expect(hit.equals(List.of(onLine)), "a block 10 blocks along the first line of sight is found (" + onLine + ")");
		Pos farAway = onLine.offset(0, 6, 0);
		expect(RouteObstacles.find(plan, p -> p.equals(farAway)).isEmpty(), "a block 6 above the line is not found");

		// the two blocks above every node (start and end included) are checked; the node block itself is not
		for (Pos n : plan.nodes()) {
			expect(RouteObstacles.find(plan, p -> p.equals(n.offset(0, 1, 0))).contains(n.offset(0, 1, 0)), "block 1 above node " + n + " is found");
			expect(RouteObstacles.find(plan, p -> p.equals(n.offset(0, 2, 0))).contains(n.offset(0, 2, 0)), "block 2 above node " + n + " is found");
			expect(!RouteObstacles.find(plan, p -> p.equals(n)).contains(n), "the node block " + n + " itself is not checked");
		}

		Pos node0 = new Pos(10, 100, 10);
		expect(RouteObstacles.headroomBlocked(node0, p -> p.equals(node0.offset(0, 1, 0))), "headroomBlocked: block 1 above");
		expect(RouteObstacles.headroomBlocked(node0, p -> p.equals(node0.offset(0, 2, 0))), "headroomBlocked: block 2 above");
		expect(!RouteObstacles.headroomBlocked(node0, p -> p.equals(node0) || p.equals(node0.offset(0, 3, 0))), "headroomBlocked: the node itself and 3 above do not count");

		List<EtherwarpPlan> two = new ArrayList<>();
		two.add(plan);
		two.add(EtherwarpPlanner.plans(new Pos(0, 100, 0), new Pos(300, 100, 0)).get(1));
		expect(RouteObstacles.cleanFirst(two, p -> true) == null, "cleanFirst: every plan blocked gives null");
		List<EtherwarpPlan> kept = RouteObstacles.cleanFirst(two, p -> false);
		expect(kept != null && kept.size() == 2 && kept.get(0) == two.get(0), "cleanFirst: nothing blocked keeps the order");

		System.out.println(failures == 0 ? "ALL OK" : failures + " FAILURE(S)");
		System.exit(failures == 0 ? 0 : 1);
	}
}
