package com.example.client.etherwarp;

import com.example.client.settings.CnmFunctions;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Freezes the camera once the aim sound has played, so the angle cannot drift before the warp. The lock is
 * released by the first right click (the use key, which is also what fires the etherwarp), or by
 * {@code /cnm unlock}, the "Unlock camera" key binding, or leaving the world.
 *
 * <p>How the freeze works: {@code EntityTurnMixin} cancels the game's mouse-look call while {@link #isLocked()}
 * is true. The camera is simply not moved; nothing snaps it anywhere, so it stays on the angle it had when the
 * sound played.
 */
public final class RotationLock {
    private RotationLock() {
    }

    private static volatile boolean locked;

    /** Whether the use key was down on the previous tick, to notice a NEW press. */
    private static boolean wasDown;

    public static boolean isLocked() {
        return locked;
    }

    /** Called by {@link AimSound} when the sound plays. */
    public static void engage(Minecraft client) {
        locked = true;
        // A right click that is already being held when the lock engages must not release it at once:
        // only a new press does.
        wasDown = client.options.keyUse.isDown();
    }

    public static void release() {
        locked = false;
    }

    public static void register() {
        CnmFunctions.register("unlock_camera", "Unlock camera", RotationLock::release);

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
            // Brigadier literals are case-sensitive, so register both spellings.
            for (String name : new String[] {"CNM", "cnm"}) {
                dispatcher.register(ClientCommands.literal(name)
                        .then(ClientCommands.literal("unlock").executes(context -> {
                            release();
                            context.getSource().sendFeedback(Component.literal("Camera unlocked."));
                            return 1;
                        })));
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(RotationLock::tick);
    }

    private static void tick(Minecraft client) {
        if (!locked) {
            return;
        }
        if (client.player == null) {
            locked = false; // left the world; never stay locked into the next one
            return;
        }
        boolean down = client.options.keyUse.isDown();
        if (down && !wasDown) {
            locked = false; // the right click: the warp itself, and the camera is free again
        }
        wasDown = down;
    }
}