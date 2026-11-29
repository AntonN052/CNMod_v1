package com.example.client.etherwarp;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

/**
 * Client-side subcommands of /cnm (and /CNM) for the etherwarp route planner. They are added to the same literal
 * that SettingsCommand registers (Brigadier merges literals with the same name), so this class does not depend on it.
 * All behaviour is in {@link RouteActions}.
 *
 * <pre>
 * /cnm a | /cnm b                 set an end block to the block you are looking at (up to 300 blocks away)
 * /cnm a here | /cnm b here       set it to the block you are standing on
 * /cnm a x y z | /cnm b x y z     set it to exact coordinates (the block you stand on, not your feet)
 * /cnm plan                       work out the warp nodes and the view angle to hold
 * /cnm clear                      forget the points and the plan
 * /cnm save                       save the planned route; its angle gives the sound when you stand on its A
 * /cnm showall                   draw every saved route and every auto route (/cnm showall off hides them)
 * /cnm CLEAR                      delete ALL saved routes (capital letters on purpose)
 * </pre>
 */
public final class EtherwarpCommands {
	private EtherwarpCommands() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
			// Brigadier literals are case-sensitive, so register both spellings.
			for (String name : new String[] {"CNM", "cnm"}) {
				dispatcher.register(ClientCommands.literal(name)
						.then(pointCommand("a", true))
						.then(pointCommand("b", false))
						.then(ClientCommands.literal("plan").executes(context -> result(RouteActions.plan(context.getSource()::sendFeedback))))
						.then(ClientCommands.literal("clear").executes(context -> result(RouteActions.clear(context.getSource()::sendFeedback))))
						.then(ClientCommands.literal("showall")
								.executes(context -> result(ShowAll.show(context.getSource()::sendFeedback)))
								.then(ClientCommands.literal("off").executes(context -> result(ShowAll.hide(context.getSource()::sendFeedback)))))
						.then(ClientCommands.literal("save").executes(context -> result(SavedRoutes.save(context.getSource()::sendFeedback))))
						.then(ClientCommands.literal("CLEAR").executes(context -> result(SavedRoutes.clearAll(context.getSource()::sendFeedback)))));
			}
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> pointCommand(String literal, boolean isA) {
		return ClientCommands.literal(literal)
				.executes(context -> result(RouteActions.setPointLooked(isA, context.getSource()::sendFeedback)))
				.then(ClientCommands.literal("here")
						.executes(context -> result(RouteActions.setPointHere(isA, context.getSource()::sendFeedback))))
				.then(ClientCommands.argument("x", IntegerArgumentType.integer())
						.then(ClientCommands.argument("y", IntegerArgumentType.integer())
								.then(ClientCommands.argument("z", IntegerArgumentType.integer())
										.executes(context -> {
											Pos pos = new Pos(
													IntegerArgumentType.getInteger(context, "x"),
													IntegerArgumentType.getInteger(context, "y"),
													IntegerArgumentType.getInteger(context, "z"));
											return result(RouteActions.setPoint(isA, pos, context.getSource()::sendFeedback));
										}))));
	}

	/** Brigadier wants 1 for success and 0 for failure. */
	private static int result(boolean success) {
		return success ? 1 : 0;
	}
}