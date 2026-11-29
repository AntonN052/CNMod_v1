package com.example.client.etherwarp;

import com.example.client.settings.CnmFunctions;
import com.example.client.settings.CnmSettings;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Freezes the camera once the aim sound has played, so the angle cannot drift before the warp. The lock is
 * released by the first right click (the use key, which is also what fires the etherwarp), or by
 * moving more than {@link #AUTO_RELEASE_DISTANCE} blocks from where it engaged, or by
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

    /**
     * How far (in blocks) the player may move from where the lock engaged before it lets go by itself. Why: holding
     * the use key after an etherwarp is not a NEW press, so without this the camera stays frozen until the key is
     * released and pressed again; the warp itself moves the player far more than this.
     */
    static final double AUTO_RELEASE_DISTANCE = 12.0;

    /** Where the player stood when the lock engaged. */
    private static double lockX, lockY, lockZ;

    public static boolean isLocked() {
        return locked;
    }

    /** Called by {@link AimSound} when the sound plays. */
    public static void engage(Minecraft client) {
        if (!CnmSettings.cameraLock()) {
            return; // the "Camera lock" setting is off: the sound still plays, the camera is never frozen
        }
        locked = true;
        if (client.player != null) {
            lockX = client.player.getX();
            lockY = client.player.getY();
            lockZ = client.player.getZ();
        }
        // A right click that is already being held when the lock engages must not release it at once:
        // only a new press does.
        wasDown = client.options.keyUse.isDown();
    }

    /**
     * Called by {@code EntityTurnMixin} for EVERY mouse movement (many times per game tick). Returns true if the
     * movement must be swallowed: the camera is already locked, or it is inside a target's tolerance and this
     * movement would take it farther from the target, i.e. it has just reached its best angle. Checking per mouse
     * event, not per tick, is what makes the freeze land at the best angle instead of at the edge of the window
     * or a few ticks late.
     */
    public static boolean shouldSwallowTurn(double yRot, double xRot) {
        if (!CnmSettings.cameraLock()) {
            return false;
        }
        if (locked) {
            return true;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return false;
        }
        for (AimSound.Target target : AimSound.activeTargets()) {
            if (AimMath.atBestAngle(client.player.getYRot(), client.player.getXRot(), yRot, xRot,
                    target.yaw(), target.pitch(), target.tolerance()) && AimSound.consumeLockArm()) {
                engage(client);
                return true;
            }
        }
        return false;
    }

    public static void release() {
        locked = false;
    }

    public static void register() {
        CnmFunctions.register("unlock_camera", "Unlock camera", RotationLock::release);
        CnmFunctions.register("toggle_camera_lock", "Camera lock on/off", () -> {
            CnmSettings.setCameraLock(!CnmSettings.cameraLock());
            RouteActions.chat(net.minecraft.network.chat.Component.literal("Camera lock: " + (CnmSettings.cameraLock() ? "on" : "off") + "."));
        });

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
        if (AimMath.movedFurtherThan(lockX, lockY, lockZ, client.player.getX(), client.player.getY(), client.player.getZ(), AUTO_RELEASE_DISTANCE)) {
            locked = false; // warped (or walked) away while the key was held: nothing to hold the angle for any more
            return;
        }
        boolean down = client.options.keyUse.isDown();
        if (down && !wasDown) {
            locked = false; // the right click: the warp itself, and the camera is free again
        }
        wasDown = down;
    }
}