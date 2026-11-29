package com.example.client;

import com.example.client.etherwarp.AimSound;
import com.example.client.etherwarp.AutoRoute;
import com.example.client.etherwarp.EtherwarpCommands;
import com.example.client.etherwarp.EtherwarpFunctions;
import com.example.client.etherwarp.JungleWaypoints;
import com.example.client.etherwarp.RotationLock;
import com.example.client.etherwarp.ToolAlert;
import com.example.client.etherwarp.SavedRoutes;
import com.example.client.overlay.OverlayRenderer;
import com.example.client.settings.CnmFunctions;
import com.example.client.settings.CnmSettings;
import com.example.client.settings.SettingsCommand;

import net.fabricmc.api.ClientModInitializer;

public class TemplateModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// This entrypoint is suitable for setting up client-specific logic, such as rendering.

		CnmSettings.load(); // on/off settings from config/cnmod_settings.txt (camera lock)
		CnmFunctions.init(); // key handling for every registered function
		SettingsCommand.register(); // /cnm opens the settings screen; also registers the "Open settings" function
		EtherwarpCommands.register(); // /cnm a, b, plan, clear
		EtherwarpFunctions.register(); // the same functions as key bindings
		SavedRoutes.load(); // routes saved with /cnm save, from config/cnmod_routes.txt
		AutoRoute.register(); // /cnm auto: reads the scanner message and sets up the jungle temple route
		ToolAlert.register(); // always on: "All tools" when 4 different Metal Detector tools are found
		JungleWaypoints.register(); // /cnm jungle: temple waypoints relative to the Left guardian
		RotationLock.register(); // camera freeze after the sound, released by right click
		AimSound.register(); // note block sound when standing on A and aiming along the planned angle
		OverlayRenderer.register(); // in-world wireframes for A, B, the nodes and the line
	}
}
