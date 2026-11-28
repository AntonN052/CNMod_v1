package com.example.client.etherwarp;

import java.util.List;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;

/**
 * Plays a note block sound when the player stands on point A and looks along the planned view angle
 * (within the plan's aim tolerance). The sound plays once; it plays again only after the player has looked
 * away and then back.
 *
 * <p>"Looking right" is the angle between the real view direction and the planned one, so it is correct at
 * steep pitches too (a degree of yaw covers less ground there). Yaw and pitch use the same convention as the
 * F3 screen, which is what the plan stores.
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

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
    }

    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        Pos a = RouteState.a;
        List<EtherwarpPlan> plans = RouteState.plans;

        // Nothing to aim at: reset, so the sound can play as soon as there is a plan and the aim is right.
        if (player == null || a == null || plans.isEmpty()) {
            armed = true;
            return;
        }

        BlockPos below = player.blockPosition().below();
        if (below.getX() != a.x() || below.getY() != a.y() || below.getZ() != a.z()) {
            armed = true;
            return;
        }

        EtherwarpPlan plan = plans.get(0);
        double[] wanted = EtherwarpPlanner.directionOf(plan.yaw(), plan.pitch());
        double[] actual = EtherwarpPlanner.directionOf(player.getYRot(), player.getXRot());
        double dot = wanted[0] * actual[0] + wanted[1] * actual[1] + wanted[2] * actual[2];
        double offDegrees = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot))));

        double tolerance = Math.max(plan.toleranceDegrees(), MIN_TOLERANCE_DEGREES);
        if (offDegrees <= tolerance) {
            if (armed) {
                armed = false;
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, SOUND_PITCH));
            }
        } else if (offDegrees > tolerance * REARM_FACTOR) {
            armed = true;
        }
    }
}