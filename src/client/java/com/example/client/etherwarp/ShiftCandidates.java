package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.List;

/**
 * The order in which new start/end points are tried when a route crosses an obstacle. No Minecraft
 * dependencies.
 *
 * <p>For each distance (5, 10, 15, ... blocks) four directions are used (+x, +z, -x, -z), and for each of them
 * first A is moved alone, then B alone, then both together (the same route, just translated). So the order is:
 * A +5 in four directions, B +5 in four directions, both +5 in four directions, then the same at 10, and so on.
 * Heights never change: points are moved to the side only.
 */
public final class ShiftCandidates {
    private ShiftCandidates() {
    }

    /** Distance between levels, in blocks. */
    public static final int STEP = 5;

    /** How many levels are tried: STEP, 2 * STEP, ... MAX_LEVELS * STEP blocks away. */
    public static final int MAX_LEVELS = 6;

    public record Candidate(Pos a, Pos b, String description) {
    }

    public static List<Candidate> generate(Pos a, Pos b) {
        List<Candidate> result = new ArrayList<>();
        for (int level = 1; level <= MAX_LEVELS; level++) {
            int d = STEP * level;
            int[][] directions = {{d, 0}, {0, d}, {-d, 0}, {0, -d}};

            for (int[] dir : directions) {
                add(result, a.offset(dir[0], 0, dir[1]), b, "A moved " + shift(dir));
            }
            for (int[] dir : directions) {
                add(result, a, b.offset(dir[0], 0, dir[1]), "B moved " + shift(dir));
            }
            for (int[] dir : directions) {
                add(result, a.offset(dir[0], 0, dir[1]), b.offset(dir[0], 0, dir[1]), "A and B both moved " + shift(dir));
            }
        }
        return result;
    }

    private static void add(List<Candidate> list, Pos a, Pos b, String description) {
        if (!a.equals(b)) {
            list.add(new Candidate(a, b, description));
        }
    }

    private static String shift(int[] dir) {
        return "(" + dir[0] + " x, " + dir[1] + " z)";
    }
}