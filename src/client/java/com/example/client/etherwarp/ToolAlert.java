package com.example.client.etherwarp;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import com.example.TemplateMod;

/**
 * Always on (no command, nothing to switch): watches the chat for the Metal Detector's "You found Scavenged ...
 * with your Metal Detector!" lines, and when four DIFFERENT tools have been found (see {@link ToolTracker}) shows a
 * big "All tools" in the middle of the screen for 0.2 seconds and plays a sound. Counting starts over after the
 * alert and when the world changes.
 *
 * <p>Reads chat through {@link ChatEvents}, so it depends on the same chat hook as /cnm auto.
 */
public final class ToolAlert {
    private ToolAlert() {
    }

    /** How long the message stays on screen: 0.2 seconds, measured in real time, not game ticks. */
    private static final long SHOW_MILLIS = 200;
    private static final String TEXT = "All tools";
    private static final float SCALE = 5.0F;
    private static final float SOUND_PITCH = 1.0F;

    private static final ToolTracker TRACKER = new ToolTracker();

    /** When the message should disappear, in System.nanoTime terms; 0 = not showing. */
    private static volatile long hideAtNanos;
    private static ClientLevel trackedLevel;

    public static void register() {
        ChatEvents.register(message -> {
            String text = message.getString();
            if (ToolMessages.parse(text).isPresent()) {
                Minecraft.getInstance().execute(() -> onToolLine(text));
            }
        });

        // New world: the tools found in the last one do not count any more.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != trackedLevel) {
                trackedLevel = client.level;
                TRACKER.reset();
            }
        });

        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, TemplateMod.id("tool_alert"), ToolAlert::draw);
    }

    private static void onToolLine(String text) {
        if (!TRACKER.onChatLine(text)) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        hideAtNanos = System.nanoTime() + SHOW_MILLIS * 1_000_000L;
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_BREAK, SOUND_PITCH));
    }

    private static void draw(GuiGraphicsExtractor graphics, DeltaTracker tickCounter) {
        if (System.nanoTime() >= hideAtNanos) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        int textWidth = client.font.width(TEXT);

        // Scaled around the middle of the screen. The text is drawn at (0, 0) in its own scaled space.
        graphics.pose().pushMatrix();
        graphics.pose().translate(width / 2.0F, height / 3.0F);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(client.font, Component.literal(TEXT), -textWidth / 2, -4, 0xFF55FF55, true);
        graphics.pose().popMatrix();
    }
}
