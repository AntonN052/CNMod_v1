package com.example.client;

import com.example.TemplateMod;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * TEMPORARY: test screen opened by the /CNM command. Safe to delete together
 * with {@link TempCnmCommand} once real UI exists.
 */
public class TempTestScreen extends Screen {
	private static final int BUTTON_WIDTH = 120;
	private static final int BUTTON_HEIGHT = 20; // 20 avoids button texture rendering issues

	public TempTestScreen() {
		super(Component.literal("CNM Test"));
	}

	@Override
	protected void init() {
		// Widgets are created in init() (not the constructor) because width/height are only valid here.
		Button button = Button.builder(Component.literal("Test Button"), clicked -> {
			TemplateMod.LOGGER.info("TEMPORARY: CNM test button clicked");
			clicked.setMessage(Component.literal("Clicked!"));
		}).bounds((this.width - BUTTON_WIDTH) / 2, (this.height - BUTTON_HEIGHT) / 2, BUTTON_WIDTH, BUTTON_HEIGHT).build();

		this.addRenderableWidget(button);
	}
}
