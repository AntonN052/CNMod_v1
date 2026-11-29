package com.example.client.etherwarp;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Everything the route planner can do, in one place. Both the chat commands and the key bindings call these, so
 * they always behave the same. Each action reports to the player through the {@code feedback} callback: commands
 * pass their command source, key bindings pass {@link #chat}.
 *
 * <p>Changing {@link RouteState} here is also what makes the in-world overlay update.
 */
public final class RouteActions {
	private RouteActions() {
	}

	/** How far away "the block you are looking at" can be. Only loaded chunks can be hit. */
	private static final double LOOK_RANGE = 300.0;

	/** Feedback for actions started by a key (there is no command source): print to the player's chat. */
	public static void chat(Component message) {
		Minecraft.getInstance().gui.hud.getChat().addPlayerMessage(message, null, null);
	}

	// ---------------------------------------------------------------- setting points

	public static boolean setPointLooked(boolean isA, Consumer<Component> feedback) {
		return setPoint(isA, lookedAtBlock(), feedback, "No block found. Look at a loaded block within 300 blocks.");
	}

	public static boolean setPointHere(boolean isA, Consumer<Component> feedback) {
		return setPoint(isA, standingOnBlock(), feedback, "Could not find the block you are standing on.");
	}

	public static boolean setPoint(boolean isA, Pos pos, Consumer<Component> feedback) {
		return setPoint(isA, pos, feedback, "No block found.");
	}

	private static boolean setPoint(boolean isA, Pos pos, Consumer<Component> feedback, String missing) {
		if (pos == null) {
			feedback.accept(Component.literal(missing));
			return false;
		}
		AutoRoute.cancel(); // a manual change stops a running /cnm auto search
		if (isA) {
			RouteState.a = pos;
		} else {
			RouteState.b = pos;
		}
		// Old plans no longer match the points.
		RouteState.plans = List.of();
		feedback.accept(Component.literal("Point " + (isA ? "A" : "B") + " set to " + pos + "."));
		return true;
	}

	private static Pos standingOnBlock() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return null;
		}
		BlockPos below = player.blockPosition().below();
		return new Pos(below.getX(), below.getY(), below.getZ());
	}

	private static Pos lookedAtBlock() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return null;
		}
		HitResult hit = player.pick(LOOK_RANGE, 1.0F, false);
		if (hit.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		BlockPos pos = ((BlockHitResult) hit).getBlockPos();
		return new Pos(pos.getX(), pos.getY(), pos.getZ());
	}

	// ---------------------------------------------------------------- clear

	public static boolean clear(Consumer<Component> feedback) {
		AutoRoute.cancel(); // also stops a running /cnm auto search
		AutoRoute.forget(); // and drops its finished routes
		RouteState.clear();
		feedback.accept(Component.literal("Route cleared."));
		return true;
	}

	// ---------------------------------------------------------------- plan

	public static boolean plan(Consumer<Component> feedback) {
		Pos a = RouteState.a;
		Pos b = RouteState.b;
		if (a == null || b == null) {
			feedback.accept(Component.literal("Set both points first (A and B)."));
			return false;
		}
		if (a.equals(b)) {
			feedback.accept(Component.literal("Points A and B are the same block."));
			return false;
		}

		AutoRoute.cancel(); // a manual plan replaces a running /cnm auto search
		feedback.accept(Component.literal("Planning " + a + " -> " + b + " ..."));

		// The search can take a few seconds on long routes, so it must not run on the game thread.
		CompletableFuture
				.supplyAsync(() -> EtherwarpPlanner.plans(a, b))
				.thenAccept(plans -> Minecraft.getInstance().execute(() -> RouteSearch.onPlanned(feedback, a, b, plans)))
				.exceptionally(error -> {
					Minecraft.getInstance().execute(() -> feedback.accept(Component.literal("Planning failed: " + error)));
					return null;
				});
		return true;
	}

	static void report(Consumer<Component> feedback, Pos a, Pos b, List<EtherwarpPlan> plans) {
		// The points may have changed while planning; do not publish a plan for the wrong route.
		if (!a.equals(RouteState.a) || !b.equals(RouteState.b)) {
			return;
		}
		RouteState.plans = plans;

		if (plans.isEmpty()) {
			feedback.accept(Component.literal("No route found. Common reasons: the line is too steep (the ray would hit the block you stand on), or the points are too close together."));
			return;
		}

		EtherwarpPlan best = plans.get(0);
		describe(feedback, "Route", best);
		feedback.accept(Component.literal("The overlay shows the blocks to place (yellow) and the line of sight for each warp (cyan)."));

		boolean hardToAim = best.toleranceDegrees() < EtherwarpConstants.COMFORTABLE_TOLERANCE_DEGREES;
		if (hardToAim) {
			feedback.accept(Component.literal("Warning: this route needs very precise aim. Try the alternative below, or move point A or B by a block or two."));
			if (plans.size() > 1) {
				describe(feedback, "Alternative (not drawn)", plans.get(1));
			}
		} else if (plans.size() > 1) {
			EtherwarpPlan alternative = plans.get(1);
			feedback.accept(Component.literal("Alternative: " + alternative.hops() + " hops, yaw " + angle(alternative.yaw())
					+ ", pitch " + angle(alternative.pitch()) + ", tolerance " + format(alternative.toleranceDegrees()) + " degrees."));
		}
	}

	static void describe(Consumer<Component> feedback, String title, EtherwarpPlan plan) {
		feedback.accept(Component.literal(title + ": " + plan.hops() + " warps. Hold yaw " + angle(plan.yaw())
				+ ", pitch " + angle(plan.pitch()) + " (as shown on F3) for every warp. Aim tolerance about +-"
				+ format(plan.toleranceDegrees()) + " degrees."));
		feedback.accept(Component.literal("Stand on each block in turn; place the next one (if not solid already) before warping to it:"));
		for (int i = 0; i < plan.nodes().size(); i++) {
			String role = i == 0 ? " (start)" : (i == plan.nodes().size() - 1 ? " (end)" : "");
			feedback.accept(Component.literal("  " + i + ": " + plan.nodes().get(i) + role));
		}
		feedback.accept(Component.literal("Everything the warps pass through, plus two blocks of headroom above each block, must be air ("
				+ plan.corridor().size() + " blocks). Unmined stone on that line blocks the warp."));
	}

	/** One decimal, like the F3 screen. Locale.ROOT keeps the decimal point a point. */
	private static String angle(double degrees) {
		return String.format(Locale.ROOT, "%.1f", degrees);
	}

	private static String format(double value) {
		return String.format(Locale.ROOT, "%.2f", value);
	}
}