package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import com.example.client.settings.CnmFunctions;

/**
 * The Crystal Hollows jungle temple waypoints (from a Skyblocker "Temple" waypoint list), stored RELATIVE to the
 * Left guardian, because the temple is somewhere else in every lobby.
 *
 * <p>{@code /cnm jungle} while standing on the Left guardian's block makes that block the origin and draws a
 * wireframe on every other waypoint. {@code /cnm jungle off} hides them. They are hidden automatically when
 * the world changes (a new lobby), since the old origin would be wrong there.
 *
 * <p>The overlay reads {@link #shown}; see OverlayGeometry for how it is drawn.
 */
public final class JungleWaypoints {
    private JungleWaypoints() {
    }

    /** A waypoint as an offset from the Left guardian. */
    private record Waypoint(String name, int dx, int dy, int dz) {
    }

    /**
     * Offsets from the Left guardian (339, 112, 454 in the list this came from). The Left guardian itself is the
     * origin and is not drawn.
     */
    private static final List<Waypoint> WAYPOINTS = List.of(
            new Waypoint("Fishing rod", JungleTemple.FISHING_ROD_FROM_GUARDIAN.x(), JungleTemple.FISHING_ROD_FROM_GUARDIAN.y(),
                    JungleTemple.FISHING_ROD_FROM_GUARDIAN.z()),
            new Waypoint("Etherwarp", 1, 13, 63),
            new Waypoint("Edge", 35, -16, 63),
            new Waypoint("Armadillo shute", 35, -31, 48));

    /** Absolute blocks to draw. Replaced as a whole (never changed in place), so the overlay can compare by identity. */
    public static volatile List<Pos> shown = List.of();

    /** The world the waypoints were placed in. */
    private static ClientLevel shownIn;

    public static void register() {
        CnmFunctions.register("jungle", "Show jungle temple waypoints", () -> show(RouteActions::chat));
        CnmFunctions.register("jungle_off", "Hide jungle temple waypoints", () -> hide(RouteActions::chat));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
            // Brigadier literals are case-sensitive, so register both spellings.
            for (String name : new String[] {"CNM", "cnm"}) {
                dispatcher.register(ClientCommands.literal(name)
                        .then(ClientCommands.literal("jungle")
                                .executes(context -> show(context.getSource()::sendFeedback) ? 1 : 0)
                                .then(ClientCommands.literal("off")
                                        .executes(context -> hide(context.getSource()::sendFeedback) ? 1 : 0))));
            }
        });

        // A new world (another lobby) has the temple somewhere else: hide, so the old origin is never trusted.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!shown.isEmpty() && client.level != shownIn) {
                shown = List.of();
                shownIn = null;
            }
        });
    }

    /** Uses the block the player stands on as the Left guardian. */
    public static boolean show(Consumer<Component> feedback) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            feedback.accept(Component.literal("You are not in a world."));
            return false;
        }

        BlockPos below = player.blockPosition().below();
        Pos origin = new Pos(below.getX(), below.getY(), below.getZ());

        List<Pos> blocks = new ArrayList<>();
        feedback.accept(Component.literal("Left guardian set to " + origin + ". Showing " + WAYPOINTS.size() + " waypoints:"));
        for (Waypoint waypoint : WAYPOINTS) {
            Pos pos = origin.offset(waypoint.dx(), waypoint.dy(), waypoint.dz());
            blocks.add(pos);
            feedback.accept(Component.literal("  " + waypoint.name() + ": " + pos));
        }
        shownIn = client.level;
        shown = List.copyOf(blocks);
        return true;
    }

    public static boolean hide(Consumer<Component> feedback) {
        shown = List.of();
        shownIn = null;
        feedback.accept(Component.literal("Jungle waypoints hidden."));
        return true;
    }
}