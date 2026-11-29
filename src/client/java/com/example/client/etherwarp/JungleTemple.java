package com.example.client.etherwarp;

import java.util.List;

/**
 * The numbers that describe the Crystal Hollows jungle temple for /cnm auto. No Minecraft dependencies.
 *
 * <p>The temple is somewhere else in every lobby, but the scanner mod's coordinates and the temple's own
 * waypoints are always the same distance apart. Everything is derived from the scanner's "Temple found at"
 * coordinates.
 */
public final class JungleTemple {
    private JungleTemple() {
    }

    /**
     * Left guardian minus the scanner's coordinates. Measured in three lobbies (scanner -> /cnm jungle on the Left
     * guardian): 218 116 307 -> 251 114 287, 315 113 461 -> 348 111 441 (both +33 -2 -20). A first measurement
     * (500 112 294 -> 513 116 353) disagreed and was found to be wrong by the player, so it is not used.
     */
    public static final Pos LEFT_GUARDIAN_FROM_SCAN = new Pos(33, -2, -20);

    /** The "Fishing rod" waypoint minus the Left guardian. This is point B. Also used by JungleWaypoints. */
    public static final Pos FISHING_ROD_FROM_GUARDIAN = new Pos(2, 35, 63);

    /**
     * Where the search for the start block (point A) begins. These are ABSOLUTE coordinates (near the middle of the
     * Crystal Hollows, by the nucleus), the same in every lobby; they are not relative to the temple.
     * Interpretation of the player's description: see CLAUDE.md.
     */
    public static final Pos START = new Pos(461, 123, 457);

    /**
     * The search never goes above START in x or z, only below, and never below it in y, only up. Close to START it
     * is fine-grained, further away coarser, because the player allows A to move a lot (jungle leaves and
     * unloaded chunks often block the nearest blocks).
     */
    public static final int START_STEP = 4;
    public static final int START_REACH = 24;
    public static final int START_VERTICAL_STEP = 4;
    public static final int START_VERTICAL_UP = 8;
    public static final int FAR_STEP = 8;
    public static final int FAR_REACH = 128;
    public static final int FAR_VERTICAL_STEP = 8;
    public static final int FAR_VERTICAL_UP = 24;

    /** B may move at most this far in each axis (the player's limit), and is only moved when A alone is not enough. */
    public static final int END_REACH = 2;

    /** When B is moved, only this many of the nearest start blocks are tried for each B (keeps the search short). */
    public static final int END_VARIANT_STARTS = 40;

    public static Pos leftGuardian(Pos scan) {
        return scan.offset(LEFT_GUARDIAN_FROM_SCAN.x(), LEFT_GUARDIAN_FROM_SCAN.y(), LEFT_GUARDIAN_FROM_SCAN.z());
    }

    /** Point B: the Fishing rod waypoint. */
    public static Pos fishingRod(Pos scan) {
        Pos guardian = leftGuardian(scan);
        return guardian.offset(FISHING_ROD_FROM_GUARDIAN.x(), FISHING_ROD_FROM_GUARDIAN.y(), FISHING_ROD_FROM_GUARDIAN.z());
    }

    /** Start blocks to try for point A, nearest to START first: a fine grid close by and a coarse one further out. */
    public static List<Pos> startCandidates() {
        return AutoCandidates.merge(START,
                AutoCandidates.startsAbove(START, START_STEP, START_REACH, START_VERTICAL_STEP, START_VERTICAL_UP),
                AutoCandidates.startsAbove(START, FAR_STEP, FAR_REACH, FAR_VERTICAL_STEP, FAR_VERTICAL_UP));
    }

    /** Alternatives for point B within {@link #END_REACH} blocks of it in each axis, nearest first. */
    public static List<Pos> endVariants(Pos b) {
        return AutoCandidates.around(b, END_REACH);
    }
}
