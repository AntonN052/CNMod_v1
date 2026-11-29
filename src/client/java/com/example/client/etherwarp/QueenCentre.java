package com.example.client.etherwarp;

import java.util.function.Predicate;

/**
 * Finds the centre of the four cauldrons around the goblin queen. Pure logic, no Minecraft imports.
 *
 * <p>Why: the scanner reports ONE of four identical cauldrons, apparently a different one in different lobbies
 * (one lobby was exactly (+6, 0, -6) off the other two), so "scanner point plus a fixed offset" is only right when
 * it picks the same cauldron. The four sit in a square, 6 apart (5 blocks between). Their centre is the same in
 * every lobby, so the queen's end blocks are measured from it instead.
 */
public final class QueenCentre {
    /** Distance between two neighbouring cauldrons (5 blocks between them). */
    public static final int SPACING = 6;
    /** How far from the scanner point a square's corner may be (horizontally) and (vertically). */
    public static final int REACH = 12;
    public static final int REACH_Y = 3;

    private QueenCentre() {
    }

    /**
     * The centre (x and z of the square's middle, y of the scanner point) of the nearest square of four cauldrons
     * near {@code scan}, or null if none is found, for example because the chunks are not loaded.
     */
    public static Pos find(Pos scan, Predicate<Pos> isCauldron) {
        Pos best = null;
        long bestDistance = Long.MAX_VALUE;
        for (int dy = -REACH_Y; dy <= REACH_Y; dy++) {
            for (int dx = -REACH; dx <= REACH; dx++) {
                for (int dz = -REACH; dz <= REACH; dz++) {
                    Pos corner = scan.offset(dx, dy, dz); // the corner with the lowest x and z
                    if (isCauldron.test(corner)
                            && isCauldron.test(corner.offset(SPACING, 0, 0))
                            && isCauldron.test(corner.offset(0, 0, SPACING))
                            && isCauldron.test(corner.offset(SPACING, 0, SPACING))) {
                        long distance = (long) dx * dx + (long) dy * dy + (long) dz * dz;
                        if (distance < bestDistance) {
                            bestDistance = distance;
                            best = new Pos(corner.x() + SPACING / 2, scan.y(), corner.z() + SPACING / 2);
                        }
                    }
                }
            }
        }
        return best;
    }
}
