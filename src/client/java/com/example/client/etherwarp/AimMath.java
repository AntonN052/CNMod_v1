package com.example.client.etherwarp;

/**
 * The angle maths behind the aim sound and the camera lock. No Minecraft dependencies, so it is tested with javac
 * (dev/AimCheck.java). Yaw and pitch use the F3 convention, like the plans.
 */
public final class AimMath {
    private AimMath() {
    }

    /** What one unit of mouse movement turns the camera by (vanilla's constant in Entity.turn). */
    public static final double MOUSE_DEGREES_PER_UNIT = 0.15;

    /** Angle in degrees between two view directions. Right at steep pitches too (a degree of yaw covers less there). */
    public static double offBy(double yaw, double pitch, double targetYaw, double targetPitch) {
        double[] actual = EtherwarpPlanner.directionOf(yaw, pitch);
        double[] wanted = EtherwarpPlanner.directionOf(targetYaw, targetPitch);
        double dot = wanted[0] * actual[0] + wanted[1] * actual[1] + wanted[2] * actual[2];
        return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot))));
    }

    /**
     * True if the next mouse movement should be swallowed because the camera is at its best angle: it is inside
     * the tolerance now, and the movement would take it FARTHER from the target. Called for every mouse event
     * (not once per game tick), so the camera stops at the closest point instead of at the edge of the window.
     *
     * @param mouseYaw   the raw horizontal mouse movement of this event (what Entity.turn receives as yRot)
     * @param mousePitch the raw vertical mouse movement of this event (xRot)
     */
    public static boolean atBestAngle(double yaw, double pitch, double mouseYaw, double mousePitch,
                                      double targetYaw, double targetPitch, double toleranceDegrees) {
        double now = offBy(yaw, pitch, targetYaw, targetPitch);
        if (now > toleranceDegrees) {
            return false;
        }
        double nextYaw = yaw + mouseYaw * MOUSE_DEGREES_PER_UNIT;
        double nextPitch = Math.max(-90.0, Math.min(90.0, pitch + mousePitch * MOUSE_DEGREES_PER_UNIT));
        return offBy(nextYaw, nextPitch, targetYaw, targetPitch) > now + 1e-9;
    }

    /** True if the two positions are more than {@code limit} blocks apart (straight-line distance). */
    public static boolean movedFurtherThan(double x0, double y0, double z0, double x1, double y1, double z1, double limit) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        return dx * dx + dy * dy + dz * dz > limit * limit;
    }
}
