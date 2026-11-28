package com.example.client;

import com.example.client.etherwarp.EtherwarpCommands;

import net.fabricmc.api.ClientModInitializer;

public class TemplateModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// This entrypoint is suitable for setting up client-specific logic, such as rendering.

		TempCnmCommand.register(); // TEMPORARY: /CNM test command, delete with TempCnmCommand/TempTestScreen
		EtherwarpCommands.register();
	}
}