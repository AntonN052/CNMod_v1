package com.example.client.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.example.TemplateMod;

import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.glfw.GLFW;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;

/**
 * Registry of every function the mod offers. EVERY new feature that the player can trigger must be registered
 * here with {@link #register}: the settings screen lists whatever is in this registry, so a registered
 * function automatically gets its key-binding row.
 *
 * <p>New functions start unbound. Bindings are ordinary Minecraft key mappings, so they are also visible in
 * Options > Controls and are saved by the game.
 */
public final class CnmFunctions {
	private CnmFunctions() {
	}

	private static final List<CnmFunction> ALL = new ArrayList<>();
	private static KeyMapping.Category category;

	/** Call once during client start-up, before the first key press. */
	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			for (CnmFunction function : ALL) {
				while (function.mapping().consumeClick()) {
					function.action().run();
				}
			}
		});
	}

	/**
	 * Registers a function. Remember to add {@code "key.template-mod.<id>"} to the lang file
	 * (src/client/resources/assets/template-mod/lang/en_us.json) so Options > Controls shows a readable name.
	 */
	public static void register(String id, String label, Runnable action) {
		for (CnmFunction existing : ALL) {
			if (existing.id().equals(id)) {
				throw new IllegalArgumentException("Function id registered twice: " + id);
			}
		}
		if (category == null) {
			category = KeyMapping.Category.register(TemplateMod.id("main"));
		}
		KeyMapping mapping = new KeyMapping(
				"key." + TemplateMod.MOD_ID + "." + id, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, category);
		KeyMappingHelper.registerKeyMapping(mapping);
		ALL.add(new CnmFunction(id, label, mapping, action));
	}

	public static List<CnmFunction> all() {
		return Collections.unmodifiableList(ALL);
	}

	/**
	 * Another function (not {@code except}) that is currently bound to the key in this event, or null.
	 * Used so that two functions can never be given the same key from the settings screen.
	 */
	public static CnmFunction findOtherUsing(KeyEvent event, CnmFunction except) {
		for (CnmFunction function : ALL) {
			if (function != except && !function.mapping().isUnbound() && function.mapping().matches(event)) {
				return function;
			}
		}
		return null;
	}

	/** True if some other function has the same key (possible if the key was changed in Options > Controls). */
	public static boolean hasConflict(CnmFunction function) {
		if (function.mapping().isUnbound()) {
			return false;
		}
		for (CnmFunction other : ALL) {
			if (other != function && other.mapping().saveString().equals(function.mapping().saveString())) {
				return true;
			}
		}
		return false;
	}
}
