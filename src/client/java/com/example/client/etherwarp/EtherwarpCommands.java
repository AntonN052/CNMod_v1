package com.example.client.etherwarp;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Client-side commands for the etherwarp route planner. They merge into the same /CNM (and /cnm) command
 * that the temporary test command uses, so this class does not depend on it.
 *
 * <pre>
 * /cnm a | /cnm b                 set an end block to the block you are looking at (up to 300 blocks away)
 * /cnm a here | /cnm b here       set it to the block you are standing on
 * /cnm a x y z | /cnm b x y z     set it to exact coordinates (the block you stand on, not your feet)
 * /cnm plan                       work out the warp nodes and the view angle to hold
 * /cnm clear                      forget the points and the plan
 * </pre>
 */
public final class EtherwarpCommands {
	private EtherwarpCommands() {
	}

	/** How far away "the block you are looking at" can be. Only loaded chunks can be hit. */
	private static final double LOOK_RANGE = 300.0;

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
			// Brigadier literals are case-sensitive, so register both spellings.
			for (String name : new String[] {"CNM", "cnm"}) {
				dispatcher.register(ClientCommands.literal(name)
						.then(pointCommand("a", true))
						.then(pointCommand("b", false))
						.then(ClientCommands.literal("plan").executes(context -> plan(context.getSource())))
						.then(ClientCommands.literal("clear").executes(context -> {
							RouteState.clear();
							context.getSource().sendFeedback(Component.literal("Route cleared."));
							return 1;
						})));
			}
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> pointCommand(String literal, boolean isA) {
		return ClientCommands.literal(literal)
				.executes(context -> setPoint(context.getSource(), isA, lookedAtBlock()))
				.then(ClientCommands.literal("here").executes(context -> setPoint(context.getSource(), isA, standingOnBlock())))
				.then(ClientCommands.argument("x", IntegerArgumentType.integer())
						.then(ClientCommands.argument("y", IntegerArgumentType.integer())
								.then(ClientCommands.argument("z", IntegerArgumentType.integer())
										.executes(context -> setPoint(context.getSource(), isA, coordinates(context))))));
	}

	// ---------------------------------------------------------------- picking blocks

	private static Pos coordinates(CommandContext<FabricClientCommandSource> context) {
		return new Pos(
				IntegerArgumentType.getInteger(context, "x"),
				IntegerArgumentType.getInteger(context, "y"),
				IntegerArgumentType.getInteger(context, "z"));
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

	// ---------------------------------------------------------------- command bodies

	private static int setPoint(FabricClientCommandSource source, boolean isA, Pos pos) {
		if (pos == null) {
			source.sendFeedback(Component.literal("No block found. Look at a loaded block, or use: here, or x y z."));
			return 0;
		}
		if (isA) {
			RouteState.a = pos;
		} else {
			RouteState.b = pos;
		}
		// Old plans no longer match the points.
		RouteState.plans = List.of();
		source.sendFeedback(Component.literal("Point " + (isA ? "A" : "B") + " set to " + pos + "."));
		return 1;
	}

	private static int plan(FabricClientCommandSource source) {
		Pos a = RouteState.a;
		Pos b = RouteState.b;
		if (a == null || b == null) {
			source.sendFeedback(Component.literal("Set both points first: /cnm a and /cnm b."));
			return 0;
		}
		if (a.equals(b)) {
			source.sendFeedback(Component.literal("Points A and B are the same block."));
			return 0;
		}

		source.sendFeedback(Component.literal("Planning " + a + " -> " + b + " ..."));

		// The search can take a few seconds on long routes, so it must not run on the game thread.
		CompletableFuture
				.supplyAsync(() -> EtherwarpPlanner.plans(a, b))
				.thenAccept(plans -> Minecraft.getInstance().execute(() -> report(source, a, b, plans)))
				.exceptionally(error -> {
					Minecraft.getInstance().execute(() -> source.sendFeedback(Component.literal("Planning failed: " + error)));
					return null;
				});
		return 1;
	}

	private static void report(FabricClientCommandSource source, Pos a, Pos b, List<EtherwarpPlan> plans) {
		// The points may have changed while planning; do not publish a plan for the wrong route.
		if (!a.equals(RouteState.a) || !b.equals(RouteState.b)) {
			return;
		}
		RouteState.plans = plans;

		if (plans.isEmpty()) {
			source.sendFeedback(Component.literal("No route found. Common reasons: the line is too steep (the ray would hit the block you stand on), or the points are too close together."));
			return;
		}

		EtherwarpPlan best = plans.get(0);
		describe(source, "Route", best);

		boolean hardToAim = best.toleranceDegrees() < EtherwarpConstants.COMFORTABLE_TOLERANCE_DEGREES;
		if (hardToAim) {
			source.sendFeedback(Component.literal("Warning: this route needs very precise aim. Try the alternative below, or move point A or B by a block or two."));
			if (plans.size() > 1) {
				describe(source, "Alternative", plans.get(1));
			}
		} else if (plans.size() > 1) {
			EtherwarpPlan alternative = plans.get(1);
			source.sendFeedback(Component.literal("Alternative: " + alternative.hops() + " hops, yaw " + angle(alternative.yaw())
					+ ", pitch " + angle(alternative.pitch()) + ", tolerance " + format(alternative.toleranceDegrees()) + " degrees."));
		}
	}

	private static void describe(FabricClientCommandSource source, String title, EtherwarpPlan plan) {
		source.sendFeedback(Component.literal(title + ": " + plan.hops() + " warps. Hold yaw " + angle(plan.yaw())
				+ ", pitch " + angle(plan.pitch()) + " (as shown on F3) for every warp. Aim tolerance about +-"
				+ format(plan.toleranceDegrees()) + " degrees."));
		source.sendFeedback(Component.literal("Stand on each block in turn; place the next one (if not solid already) before warping to it:"));
		for (int i = 0; i < plan.nodes().size(); i++) {
			String role = i == 0 ? " (start)" : (i == plan.nodes().size() - 1 ? " (end)" : "");
			source.sendFeedback(Component.literal("  " + i + ": " + plan.nodes().get(i) + role));
		}
		source.sendFeedback(Component.literal("Everything the warps pass through, plus two blocks of headroom above each block, must be air ("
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
