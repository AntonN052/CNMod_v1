package com.example.client.settings;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;

/**
 * /cnm (and /CNM) with nothing after it opens the settings screen. The subcommands (a, b, plan, clear) are added
 * to the same literal by EtherwarpCommands; Brigadier merges literals with the same name.
 */
public final class SettingsCommand {
	private SettingsCommand() {
	}

	// The screen is opened on the next client tick, not inside the command callback. Running a command closes
	// the chat screen right after the callback returns, which would close a screen opened from inside it.
	private static boolean openRequested = false;

	public static void requestOpen() {
		openRequested = true;
	}

	public static void register() {
		CnmFunctions.register("settings", "Open settings", SettingsCommand::requestOpen);

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
			// Brigadier literals are case-sensitive, so register both spellings.
			for (String name : new String[] {"CNM", "cnm"}) {
				dispatcher.register(ClientCommands.literal(name).executes(context -> {
					requestOpen();
					return 1;
				}));
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (openRequested) {
				openRequested = false;
				Minecraft.getInstance().gui.setScreen(new SettingsScreen());
			}
		});
	}
}
