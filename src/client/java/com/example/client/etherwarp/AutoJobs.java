package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The search jobs of /cnm auto, one per route, built from the scanner's coordinates. No Minecraft dependencies
 * (tested by dev/AutoJobsCheck.java).
 *
 * <p>A job is a list of start blocks (point A candidates, best first) and a list of end groups: each group is a
 * point B and how many of the start blocks to try with it. The search goes through the groups in order, so the
 * preferred B is tried with every start block before an alternative B is tried at all.
 *
 * <p>The Crystal Hollows is split in four quadrants around the middle (513, 513); every quadrant has one start
 * block (measured by the player) and the search for A always moves AWAY from the middle (and never down):
 * <pre>
 *   north-west  jungle temple       461 123 457   x and z lower
 *   north-east  (manual, no job)    560 120 459
 *   south-west  goblin holdout      462 121 563   x lower, z higher
 *   south-east  precursor city      560 120 563   x and z higher
 * </pre>
 * All the offsets below come from the player's measurements; the notes on each say from how many lobbies.
 */
public final class AutoJobs {
    private AutoJobs() {
    }

    public static final Pos START_NORTH_EAST = new Pos(560, 120, 459);
    public static final Pos START_SOUTH_WEST = new Pos(462, 121, 563);
    public static final Pos START_SOUTH_EAST = new Pos(560, 120, 563);

    /** The middle of the Crystal Hollows: decides which quadrant a position is in. */
    public static final int MIDDLE = 513;

    /**
     * Bal (the boss): B minus the scanner's coordinates (one lobby: scanner 702 45 748, B 706 80 774). B may be anywhere
     * in a flat circle of this radius around that point (the player: radius 10, the y level must NOT change).
     */
    public static final Pos BAL_B_FROM_SCAN = new Pos(4, 35, 26);
    public static final int BAL_RADIUS = 10;

    /** Goblin king: B minus the scanner's coordinates. One lobby: scanner 294 119 563, B 307 118 564. */
    public static final Pos KING_B_FROM_SCAN = new Pos(13, -1, 1);

    /** Alternative ends for the king: x and z within 3, y from the block itself up to 1 above it (the player's limits). */
    public static final int KING_XZ_REACH = 3;
    public static final int KING_Y_UP = 1;

    /** Precursor city: B minus the scanner's coordinates. ONE lobby only: scanner 684 114 738, B 700 130 728. */
    public static final Pos CITY_B_FROM_SCAN = new Pos(16, 16, -10);

    /**
     * Goblin queen: the six places the player can reach the queen from, relative to the CENTRE of the four cauldrons
     * (see {@link QueenCentre}). Measured in three lobbies; the scanner point itself is one of the four cauldrons and
     * varies, so these are the old scanner offsets (15,4,7), (15,4,-2), (1,5,-16), (-8,5,-16), (-22,5,8), (-22,5,-1)
     * plus (3,0,-3), because in the first two lobbies the scanner sat on the corner (+3, -3) from the centre.
     * The third lobby (scanner 453 117 681) gave B 474 121 682 and the rest, which fits the same numbers.
     */
    public static final List<Pos> QUEEN_B_FROM_CENTRE = List.of(
            new Pos(18, 4, 4), new Pos(18, 4, -5), new Pos(4, 5, -19),
            new Pos(-5, 5, -19), new Pos(-19, 5, 5), new Pos(-19, 5, -4));

    /** Without a found cauldron square the scanner is assumed to be on the corner it was on in the first two lobbies. */
    public static final Pos QUEEN_CENTRE_FROM_SCAN = new Pos(-3, 0, 3);

    /**
     * The route to the queen starts 13 blocks from the king's scanner point, straight east, south or west of it
     * (never north: that side is bad to traverse from), one block higher. Of these three bases the one nearest to
     * the queen is tried first. Around each base A may vary 3 blocks in x and z and up to 8 up in y, but never
     * north of the king (the base's x/z variation is cut off at the king's z).
     */
    public static final int QUEEN_A_DISTANCE = 13;
    public static final int QUEEN_A_Y_OFFSET = 1;
    public static final int QUEEN_A_XZ_REACH = 3;
    public static final int QUEEN_A_Y_UP = 8;

    /** For each queen B, every start block (3 bases x 441) is tried before the next B is. */
    public static final int QUEEN_STARTS_PER_B = Integer.MAX_VALUE;

    /** Alternative ends for the city: x and z within 2, y from 10 below to 30 above in steps of 5 (the player's limits). */
    public static final int CITY_XZ_REACH = 2;
    public static final int CITY_Y_DOWN = 10;
    public static final int CITY_Y_UP = 30;
    public static final int CITY_Y_STEP = 5;
    public static final int CITY_STARTS_PER_VARIANT = 10;

    /** For the temple the alternative ends are +-2 in every axis (the player's rule for it). */
    public static final int VARIANT_STARTS = 40;

    public record Pair(Pos a, Pos b) {
    }

    public record Group(Pos b, int startLimit) {
    }

    public record Job(String name, List<Pos> starts, List<Group> groups) {
        /** The preferred end block. */
        public Pos mainB() {
            return groups.get(0).b();
        }

        /** Every (A, B) pair to try, in order. */
        public List<Pair> pairs() {
            List<Pair> result = new ArrayList<>();
            for (Group group : groups) {
                for (int i = 0; i < Math.min(group.startLimit(), starts.size()); i++) {
                    result.add(new Pair(starts.get(i), group.b()));
                }
            }
            return result;
        }
    }

    /**
     * The start block of the quadrant a position is in: west is x below the middle, north is z below the middle
     * (north is -z). Used for Bal, who can spawn in any quadrant.
     */
    public static Pos quadrantStart(Pos pos) {
        boolean west = pos.x() < MIDDLE;
        boolean north = pos.z() < MIDDLE;
        if (north) {
            return west ? JungleTemple.START : START_NORTH_EAST;
        }
        return west ? START_SOUTH_WEST : START_SOUTH_EAST;
    }

    /**
     * Bal: A is exactly the start block of the quadrant he is in (the player's rule; nothing searches around it), and
     * B is searched in a flat circle of radius 10 around the point worked out from the scanner, the point itself
     * first, then the nearest blocks to it.
     */
    public static Job bal(Pos scan) {
        Pos b = scan.offset(BAL_B_FROM_SCAN.x(), BAL_B_FROM_SCAN.y(), BAL_B_FROM_SCAN.z());
        List<Group> groups = new ArrayList<>();
        groups.add(new Group(b, 1));
        for (Pos variant : AutoCandidates.disc(b, BAL_RADIUS)) {
            groups.add(new Group(variant, 1));
        }
        return new Job("Bal", List.of(quadrantStart(scan)), groups);
    }

    /** North-west: the jungle temple (rules in {@link JungleTemple}). */
    public static Job temple(Pos scan) {
        Pos b = JungleTemple.fishingRod(scan);
        List<Group> groups = new ArrayList<>();
        groups.add(new Group(b, Integer.MAX_VALUE));
        for (Pos variant : JungleTemple.endVariants(b)) {
            groups.add(new Group(variant, JungleTemple.END_VARIANT_STARTS));
        }
        return new Job("Jungle temple", JungleTemple.startCandidates(), groups);
    }

    /** South-east: the precursor city. */
    public static Job city(Pos scan) {
        Pos b = scan.offset(CITY_B_FROM_SCAN.x(), CITY_B_FROM_SCAN.y(), CITY_B_FROM_SCAN.z());
        List<Group> groups = new ArrayList<>();
        groups.add(new Group(b, Integer.MAX_VALUE));
        for (Pos variant : AutoCandidates.variants(b, CITY_XZ_REACH, CITY_Y_DOWN, CITY_Y_UP, CITY_Y_STEP)) {
            groups.add(new Group(variant, CITY_STARTS_PER_VARIANT));
        }
        return new Job("Precursor city", wideStarts(START_SOUTH_EAST, 1, 1), groups);
    }

    /** South-west, first leg: from the start to the goblin king. */
    public static Job king(Pos scan) {
        Pos b = scan.offset(KING_B_FROM_SCAN.x(), KING_B_FROM_SCAN.y(), KING_B_FROM_SCAN.z());
        List<Group> groups = new ArrayList<>();
        groups.add(new Group(b, Integer.MAX_VALUE));
        for (Pos variant : AutoCandidates.variants(b, KING_XZ_REACH, 0, KING_Y_UP, 1)) {
            groups.add(new Group(variant, VARIANT_STARTS));
        }
        return new Job("Goblin king", wideStarts(START_SOUTH_WEST, -1, 1), groups);
    }

    /**
     * South-west, second leg: from next to the king to the goblin queen. Needs both scanner results. A is around
     * one of three bases 13 blocks east, south or west of the king's scanner point and one block higher, the base
     * nearest to the queen first (see {@link #queenStarts}). The queen's end block is whichever of the six
     * candidates is nearest to the king, and if no route is found for it the next nearest is tried, and so on.
     */
    public static Job queen(Pos kingScan, Pos queenScan) {
        return queen(kingScan, queenScan, queenScan.offset(QUEEN_CENTRE_FROM_SCAN.x(), 0, QUEEN_CENTRE_FROM_SCAN.z()));
    }

    /** Same, with the centre of the four cauldrons known (see {@link QueenCentre#find}). */
    public static Job queen(Pos kingScan, Pos queenScan, Pos centre) {
        List<Pos> candidates = new ArrayList<>();
        for (Pos offset : QUEEN_B_FROM_CENTRE) {
            candidates.add(centre.offset(offset.x(), offset.y(), offset.z()));
        }
        candidates.sort(Comparator.comparingLong((Pos p) -> squaredDistance(p, kingScan)));

        List<Group> groups = new ArrayList<>();
        for (Pos b : candidates) {
            groups.add(new Group(b, QUEEN_STARTS_PER_B));
        }
        return new Job("Goblin queen", queenStarts(kingScan, queenScan), groups);
    }

    /** The three bases (east, south, west of the king, nearest to the queen first), each followed by its variations. The NORTH base is never used; the +-3 variation of the east and west bases may reach a little north of the king (the player confirmed this is fine). */
    public static List<Pos> queenStarts(Pos kingScan, Pos queenScan) {
        List<Pos> bases = new ArrayList<>(List.of(
                kingScan.offset(QUEEN_A_DISTANCE, QUEEN_A_Y_OFFSET, 0),
                kingScan.offset(0, QUEEN_A_Y_OFFSET, QUEEN_A_DISTANCE),
                kingScan.offset(-QUEEN_A_DISTANCE, QUEEN_A_Y_OFFSET, 0)));
        bases.sort(Comparator.comparingLong((Pos p) -> squaredDistance(p, queenScan)));

        List<Pos> starts = new ArrayList<>();
        for (Pos base : bases) {
            List<Pos> around = new ArrayList<>();
            around.add(base);
            around.addAll(AutoCandidates.variants(base, QUEEN_A_XZ_REACH, 0, QUEEN_A_Y_UP, 1));
            for (Pos p : around) {
                if (!starts.contains(p)) {
                    starts.add(p);
                }
            }
        }
        return List.copyOf(starts);
    }

    /** A fine grid near the corner's start and a coarse one further out, both moving away from the middle and never down. */
    public static List<Pos> wideStarts(Pos start, int xDir, int zDir) {
        return AutoCandidates.merge(start,
                AutoCandidates.startsOutward(start, xDir, zDir, JungleTemple.START_STEP, JungleTemple.START_REACH,
                        JungleTemple.START_VERTICAL_STEP, JungleTemple.START_VERTICAL_UP),
                AutoCandidates.startsOutward(start, xDir, zDir, JungleTemple.FAR_STEP, JungleTemple.FAR_REACH,
                        JungleTemple.FAR_VERTICAL_STEP, JungleTemple.FAR_VERTICAL_UP));
    }

    private static long squaredDistance(Pos a, Pos b) {
        long dx = a.x() - b.x();
        long dy = a.y() - b.y();
        long dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz;
    }
}
