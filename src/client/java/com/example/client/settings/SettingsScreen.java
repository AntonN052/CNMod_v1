package com.example.client.settings;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * The settings screen opened by /cnm. One row per registered {@link CnmFunction}; click a row, then press the key
 * to bind. Escape cancels, Delete or Backspace unbinds. A key that another function already uses is refused,
 * so two functions can never share a key from here.
 *
 * <p>Only keyboard keys can be bound here (not mouse buttons).
 */
public class SettingsScreen extends Screen {
	private static final int ROW_HEIGHT = 24;
	private static final int BUTTON_WIDTH = 330;
	private static final int BUTTON_HEIGHT = 20; // 20 avoids button texture rendering issues

	private final Map<CnmFunction, Button> rows = new LinkedHashMap<>();
	private CnmFunction listening;
	private String warning;
	private Button cameraLockButton;

	public SettingsScreen() {
		super(Component.literal("CNM Settings"));
	}

	@Override
	protected void init() {
		// init() runs again when the window is resized, so start from scratch.
		rows.clear();

		List<CnmFunction> functions = CnmFunctions.all();
		int left = (this.width - BUTTON_WIDTH) / 2;
		int top = Math.max(10, (this.height - (functions.size() + 4) * ROW_HEIGHT) / 2);

		// There is no label widget, so a disabled button is used as the heading.
		Button heading = Button.builder(Component.literal("CNM Settings: click a function, then press a key"), button -> {
		}).bounds(left, top, BUTTON_WIDTH, BUTTON_HEIGHT).build();
		heading.active = false;
		this.addRenderableWidget(heading);

		int y = top + ROW_HEIGHT;
		// An on/off setting, not a key binding: click to switch.
		cameraLockButton = Button.builder(cameraLockLabel(), clicked -> {
			CnmSettings.setCameraLock(!CnmSettings.cameraLock());
			clicked.setMessage(cameraLockLabel());
		}).bounds(left, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
		this.addRenderableWidget(cameraLockButton);
		y += ROW_HEIGHT;

		for (CnmFunction function : functions) {
			Button button = Button.builder(rowLabel(function), clicked -> startListening(function))
					.bounds(left, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
			rows.put(function, button);
			this.addRenderableWidget(button);
			y += ROW_HEIGHT;
		}

		this.addRenderableWidget(Button.builder(Component.literal("Done"), clicked -> this.onClose())
				.bounds(left, y + 6, BUTTON_WIDTH, BUTTON_HEIGHT).build());
	}

	private static Component cameraLockLabel() {
		return Component.literal("Camera lock: " + (CnmSettings.cameraLock() ? "ON" : "OFF") + " (click to switch)");
	}

	private Component rowLabel(CnmFunction function) {
		if (function == listening) {
			return Component.literal(function.label() + ": "
					+ (warning != null ? warning : "press a key (Esc = cancel, Delete = unbind)"));
		}
		Component label = Component.literal(function.label() + ": ").append(function.mapping().getTranslatedKeyMessage());
		return CnmFunctions.hasConflict(function) ? label.copy().append(Component.literal("  [CONFLICT]")) : label;
	}

	private void refresh() {
		rows.forEach((function, button) -> button.setMessage(rowLabel(function)));
	}

	private void startListening(CnmFunction function) {
		listening = function;
		warning = null;
		refresh();
	}

	private void stopListening() {
		listening = null;
		warning = null;
		refresh();
	}

	private void bind(CnmFunction function, InputConstants.Key key) {
		function.mapping().setKey(key);
		KeyMapping.resetMapping();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (listening == null) {
			return super.keyPressed(event);
		}

		int key = event.key();
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			stopListening();
			return true;
		}
		if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
			bind(listening, InputConstants.UNKNOWN);
			stopListening();
			return true;
		}

		CnmFunction clash = CnmFunctions.findOtherUsing(event, listening);
		if (clash != null) {
			warning = "already used by \"" + clash.label() + "\", press another key";
			refresh();
			return true;
		}

		bind(listening, InputConstants.Type.KEYSYM.getOrCreate(key));
		stopListening();
		return true;
	}

	@Override
	public void onClose() {
		// Persist the new bindings to options.txt.
		this.minecraft.options.save();
		super.onClose();
	}
}
