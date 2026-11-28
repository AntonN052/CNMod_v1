package com.example.client.settings;

import net.minecraft.client.KeyMapping;

/**
 * One thing the mod can do that the player can bind a key to.
 *
 * @param id      short unique name, also part of the key's translation key ({@code key.template-mod.<id>}).
 * @param label   what the settings screen shows.
 * @param mapping the Minecraft key mapping that stores the bound key (saved in options.txt by the game).
 * @param action  what to run when the key is pressed. Runs on the game thread.
 */
public record CnmFunction(String id, String label, KeyMapping mapping, Runnable action) {
}
