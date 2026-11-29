package com.example.client.etherwarp;

import java.util.List;

/**
 * Decides, from a block's registry name, whether it counts as "unbreakable" for route planning: a block that
 * must not sit on the line of sight of a warp. No Minecraft dependencies, so it can be tested with javac.
 * Change the lists here to change what counts.
 *
 * <p>Covered: every glass block (stained, tinted, panes), every prismarine block, the dirt family
 * (dirt, coarse dirt, rooted dirt, dirt path, grass block, podzol, mycelium), every sandstone block (anything with `sandstone` in the name: plain, chiseled, cut, smooth, red, and their slabs, stairs and walls; plain sand does not count) and everything made of wood
 * (logs, wood, planks, slabs, stairs, fences, fence gates, doors, trapdoors, signs, buttons, pressure plates,
 * also stripped, and the nether stems and hyphae), and every kind of leaves (anything ending in
 * {@code _leaves}, including azalea and mangrove). Saplings are NOT counted.
 */
public final class UnbreakableBlocks {
    private UnbreakableBlocks() {
    }

    private static final List<String> WOOD_TYPES = List.of(
            "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak",
            "bamboo", "crimson", "warped");

    private static final List<String> WOOD_SUFFIXES = List.of(
            "_log", "_wood", "_planks", "_slab", "_stairs", "_fence", "_fence_gate", "_stem", "_hyphae",
            "_door", "_trapdoor", "_sign", "_wall_sign", "_hanging_sign", "_wall_hanging_sign", "_button",
            "_pressure_plate", "_block", "_mosaic");

    private static final List<String> DIRT_NAMES = List.of("grass_block", "podzol", "mycelium");

    /** @param blockId a registry name such as {@code minecraft:red_stained_glass} (the namespace is optional). */
    public static boolean matches(String blockId) {
        String name = blockId.substring(blockId.indexOf(':') + 1);

        if (name.contains("glass") || name.contains("prismarine") || name.contains("dirt") || name.endsWith("_leaves")
                || name.contains("sandstone")) {
            return true;
        }
        if (DIRT_NAMES.contains(name)) {
            return true;
        }

        if (name.startsWith("stripped_")) {
            name = name.substring("stripped_".length());
        }
        for (String type : WOOD_TYPES) {
            if (!name.startsWith(type + "_")) {
                continue;
            }
            for (String suffix : WOOD_SUFFIXES) {
                if (name.endsWith(suffix)) {
                    return true;
                }
            }
        }
        return false;
    }
}