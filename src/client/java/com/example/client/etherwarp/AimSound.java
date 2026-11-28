package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;

/**
 * Plays a note block sound when the player stands on the start block of a route and looks along that route's
 * angle (within its aim tolerance). The routes checked are every route saved with {@code /cnm save} that starts
 * on this block, plus the route currently being planned. The sound plays once; it plays again only after the
 * player has looked away and then back.
 *
 * <p>"Looking right" is the angle between the real view direction and the planned one, so it is correct at
 * steep pitches too (a degree of yaw covers less ground there). Yaw and pitch use the same convention as the
 * F3 screen, which is what the plans store.
 */
public final class AimSound {
    private AimSound() {
    }

    /** The F3 screen shows angles with one decimal, so a tolerance smaller than half a step could never be hit. */
    private static final double MIN_TOLERANCE_DEGREES = 0.05;

    /** Looking away means leaving this many times the tolerance. Stops the sound from re-triggering on mouse jitter at the edge. */
    private static final double REARM_FACTOR = 2.0;

    private static final float SOUND_PITCH = 1.2F;

    /** True when the sound may play the next time the aim is right. */
    private static boolean armed = true;

    /** One angle to check against. */
    private record Target(double yaw, double pitch, double toleranceDegrees) {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
    }

    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null) {
            armed = true;
            return;
        }

        BlockPos below = player.blockPosition().below();
        Pos standing = new Pos(below.getX(), below.getY(), below.getZ());

        List<Target> targets = new ArrayList<>();
        for (SavedRoutes.SavedRoute route : SavedRoutes.startingAt(standing)) {
            targets.add(new Target(route.yaw(), route.pitch(), route.toleranceDegrees()));
        }
        // The route being planned right now also counts (while standing on its A), so it can be tried before saving.
        List<EtherwarpPlan> plans = RouteState.plans;
        if (standing.equals(RouteState.a) && !plans.isEmpty()) {
            EtherwarpPlan plan = plans.get(0);
            targets.add(new Target(plan.yaw(), plan.pitch(), plan.toleranceDegrees()));
        }

        // Not standing on any route's start block: reset, so the sound plays as soon as you step on one and aim right.
        if (targets.isEmpty()) {
            armed = true;
            return;
        }

        double[] actual = EtherwarpPlanner.directionOf(player.getYRot(), player.getXRot());
        boolean onTarget = false;
        boolean nearTarget = false;
        for (Target target : targets) {
            double offDegrees = offBy(target, actual);
            double tolerance = Math.max(target.toleranceDegrees(), MIN_TOLERANCE_DEGREES);
            if (offDegrees <= tolerance) {
                onTarget = true;
            }
            if (offDegrees <= tolerance * REARM_FACTOR) {
                nearTarget = true;
            }
        }

        if (onTarget) {
            if (armed) {
                armed = false;
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, SOUND_PITCH));
                RotationLock.engage(client); // freeze the camera until the next right click
            }
        } else if (!nearTarget) {
            armed = true;
        }
    }

    /** Angle in degrees between the view direction and the target's planned direction. */
    private static double offBy(Target target, double[] actual) {
        double[] wanted = EtherwarpPlanner.directionOf(target.yaw(), target.pitch());
        double dot = wanted[0] * actual[0] + wanted[1] * actual[1] + wanted[2] * actual[2];
        return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot))));
    }
}