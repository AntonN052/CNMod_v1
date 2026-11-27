package com.example.client;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;

/**
 * TEMPORARY: registers the client-side /CNM command, which opens {@link TempTestScreen}.
 * Safe to delete (and remove the register() call in TemplateModClient) once real UI exists.
 */
public final class TempCnmCommand {
	// The screen is opened on the next client tick, not inside the command callback.
	// Running a command closes the chat screen right after the callback returns, which
	// would immediately close a screen opened from inside it.
	private static boolean openRequested = false;

	private TempCnmCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
			// Brigadier literals are case-sensitive, so register both spellings.
			for (String name : new String[] {"CNM", "cnm"}) {
				dispatcher.register(ClientCommands.literal(name).executes(context -> {
					openRequested = true;
					return 1;
				}));
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (openRequested) {
				openRequested = false;
				Minecraft.getInstance().gui.setScreen(new TempTestScreen());
			}
		});
	}
}
