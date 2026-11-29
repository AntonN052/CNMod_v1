package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.example.client.settings.CnmFunctions;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

/**
 * {@code /cnm auto}: reads the structure scanner's chat message and sets up the route by itself, so no blocks have
 * to be selected. So far only the jungle temple is supported (see {@link JungleTemple} for the rules).
 *
 * <p>Flow: the chat hook ({@code ChatComponentMixin}) passes every system message to {@link #onChatMessage}. A line
 * like {@code Odin >> Temple found at 500, 112, 294} (see {@link ScanMessages}) gives point B (the Fishing rod
 * waypoint, worked out from the scanner's coordinates). Point A is searched for among
 * {@link JungleTemple#startCandidates()}: each candidate is planned on a background thread, its line of sight is
 * checked for unbreakable blocks on the game thread (the same check as /cnm plan), and {@link AutoPick} decides which
 * one wins. The result goes into {@link RouteState}, so the overlay, the aim sound and /cnm save work as usual.
 *
 * <p>While auto is off, the coordinates are still remembered (for this world), so {@code /cnm auto} can use a
 * message that arrived earlier. The memory is dropped when the world changes (a new lobby).
 *
 * <p>Any manual change of A or B, /cnm plan, /cnm clear, /cnm auto off, or a world change stops a search that is
 * running ({@link #cancel()}).
 */
public final class AutoRoute {
    private AutoRoute() {
    }

    private static final Executor GAME_THREAD = task -> Minecraft.getInstance().execute(task);

    /** Print a progress line every this many candidates. */
    private static final int PROGRESS_EVERY = 50;

    /** The same scanner line can reach the hook more than once (chat methods that call each other). */
    private static final long DUPLICATE_WINDOW_NANOS = 2_000_000_000L;

    /** Whether a scanner message starts a search by itself. Game thread only. */
    private static boolean enabled;

    /** The scanner's Temple coordinates, and the world they were seen in. Game thread only. */
    private static Pos rememberedTemple;
    private static ClientLevel rememberedIn;

    private static Pos lastHandled;
    private static long lastHandledAt;

    /** Number of the newest search. An older one sees a different number and stops. Game thread only. */
    private static int generation;

    /** Chat messages that have reached the hook since start-up. Lets /cnm auto say if the hook is not working. */
    private static final AtomicInteger messagesSeen = new AtomicInteger();

    public static void register() {
        ChatEvents.register(AutoRoute::onChatMessage); // the chat hook reaches us through ChatEvents
        CnmFunctions.register("auto", "Auto route (jungle temple)", () -> enable(RouteActions::chat));
        CnmFunctions.register("auto_off", "Stop auto route", () -> disable(RouteActions::chat));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
            // Brigadier literals are case-sensitive, so register both spellings.
            for (String name : new String[] {"CNM", "cnm"}) {
                dispatcher.register(ClientCommands.literal(name)
                        .then(ClientCommands.literal("auto")
                                .executes(context -> enable(context.getSource()::sendFeedback) ? 1 : 0)
                                .then(ClientCommands.literal("off")
                                        .executes(context -> disable(context.getSource()::sendFeedback) ? 1 : 0))));
            }
        });

        // A new world (another lobby) has everything somewhere else: forget the old coordinates.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (rememberedIn != null && client.level != rememberedIn) {
                rememberedTemple = null;
                rememberedIn = null;
            }
        });
    }

    // ---------------------------------------------------------------- commands

    public static boolean enable(Consumer<Component> feedback) {
        enabled = true;
        Minecraft client = Minecraft.getInstance();

        if (rememberedTemple != null && client.level != null && rememberedIn == client.level) {
            feedback.accept(Component.literal("Auto is on. Using the Temple coordinates already seen in this world: " + rememberedTemple + "."));
            start(rememberedTemple, feedback);
            return true;
        }

        feedback.accept(Component.literal("Auto is on. Waiting for the scanner message (\"Odin >> Temple found at x, y, z\")."));
        if (messagesSeen.get() == 0) {
            feedback.accept(Component.literal("Note: no chat message has reached the mod's chat hook yet. If the scanner message never triggers anything, "
                    + "the hook does not work in this Minecraft version; set A and B by hand instead."));
        }
        return true;
    }

    public static boolean disable(Consumer<Component> feedback) {
        enabled = false;
        cancel();
        feedback.accept(Component.literal("Auto is off."));
        return true;
    }

    /** Stops a search that is running. Called when the player changes the route by hand. */
    public static void cancel() {
        generation++;
    }

    // ---------------------------------------------------------------- chat

    /**
     * Called by the chat hook for every message added to the chat by the client or by the server. May be called
     * from any thread; the work is moved to the game thread.
     */
    public static void onChatMessage(Component message) {
        messagesSeen.incrementAndGet();

        Optional<ScanMessages.StructureFound> found = ScanMessages.parse(message.getString());
        if (found.isEmpty()) {
            return;
        }
        // Other structures are not supported yet and are ignored without a word (the scanner reports several).
        if (!found.get().name().equalsIgnoreCase("Temple")) {
            return;
        }

        Pos scan = found.get().pos();
        Minecraft.getInstance().execute(() -> onTemple(scan));
    }

    private static void onTemple(Pos scan) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }

        long now = System.nanoTime();
        if (scan.equals(lastHandled) && now - lastHandledAt < DUPLICATE_WINDOW_NANOS) {
            return;
        }
        lastHandled = scan;
        lastHandledAt = now;

        rememberedTemple = scan;
        rememberedIn = client.level;
        if (enabled) {
            start(scan, RouteActions::chat);
        }
    }

    // ---------------------------------------------------------------- search

    /** Once a route with a comfortable aim is found, keep looking this many more tries for a fully verified one. */
    private static final int VERIFY_EXTRA = 100;

    private record Pair(Pos a, Pos b) {
    }

    private static void start(Pos scan, Consumer<Component> feedback) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }

        Pos guardian = JungleTemple.leftGuardian(scan);
        Pos b = JungleTemple.fishingRod(scan);
        List<Pos> starts = JungleTemple.startCandidates();

        // First the exact B with every start block; only if that gives nothing, B moved by up to 2 blocks
        // with the nearest start blocks.
        List<Pair> pairs = new ArrayList<>();
        for (Pos a : starts) {
            pairs.add(new Pair(a, b));
        }
        for (Pos end : JungleTemple.endVariants(b)) {
            for (int i = 0; i < Math.min(JungleTemple.END_VARIANT_STARTS, starts.size()); i++) {
                pairs.add(new Pair(starts.get(i), end));
            }
        }

        feedback.accept(Component.literal("Auto: scanner reported the Temple at " + scan + ". Left guardian " + guardian
                + ", Fishing rod (point B) " + b + "."));
        feedback.accept(Component.literal("Auto: searching " + starts.size() + " start blocks around " + JungleTemple.START
                + " (x and z never above it, y never below it), then B moved up to " + JungleTemple.END_REACH
                + " blocks if needed (" + pairs.size() + " tries at most) ..."));

        int mine = ++generation;
        next(feedback, level, pairs, 0, new AutoPick(), new AutoPick(), -1, mine);
    }

    private static void next(Consumer<Component> feedback, ClientLevel level, List<Pair> pairs, int index,
                             AutoPick strict, AutoPick lenient, int lenientFoundAt, int mine) {
        if (isStale(level, mine)) {
            return;
        }
        boolean enough = lenientFoundAt >= 0 && index - lenientFoundAt >= VERIFY_EXTRA;
        if (index >= pairs.size() || enough) {
            finish(feedback, index, strict, lenient);
            return;
        }
        if (index > 0 && index % PROGRESS_EVERY == 0) {
            feedback.accept(Component.literal("Auto: still searching ... " + index + " of " + pairs.size() + " tried."));
        }

        Pair pair = pairs.get(index);
        CompletableFuture
                .supplyAsync(() -> EtherwarpPlanner.plans(pair.a(), pair.b()))
                .thenAcceptAsync(plans -> {
                    if (isStale(level, mine)) {
                        return;
                    }
                    // Game thread: the world is read here. "Strict" counts a block in an unloaded chunk as an obstacle,
                    // "lenient" does not (the route is then clear everywhere it could be checked).
                    List<EtherwarpPlan> strictClear = new ArrayList<>();
                    List<EtherwarpPlan> lenientClear = new ArrayList<>();
                    for (EtherwarpPlan plan : plans) {
                        if (RouteObstacles.find(plan, RouteSearch::isObstacleIgnoringUnloaded).isEmpty()) {
                            lenientClear.add(plan);
                            if (RouteObstacles.find(plan, RouteSearch::isObstacle).isEmpty()) {
                                strictClear.add(plan);
                            }
                        }
                    }
                    if (!strictClear.isEmpty() && strict.offer(pair.a(), strictClear)) {
                        finish(feedback, index + 1, strict, lenient);
                        return;
                    }
                    int found = lenientFoundAt;
                    if (!lenientClear.isEmpty() && lenient.offer(pair.a(), lenientClear) && found < 0) {
                        found = index;
                    }
                    next(feedback, level, pairs, index + 1, strict, lenient, found, mine);
                }, GAME_THREAD)
                .exceptionally(error -> {
                    GAME_THREAD.execute(() -> feedback.accept(Component.literal("Auto: search failed: " + error)));
                    return null;
                });
    }

    private static void finish(Consumer<Component> feedback, int tried, AutoPick strict, AutoPick lenient) {
        // Preference: verified and comfortable, then comfortable but partly unverified, then the tight ones.
        AutoPick chosen;
        boolean verified;
        if (strict.isComfortable()) {
            chosen = strict;
            verified = true;
        } else if (lenient.isComfortable()) {
            chosen = lenient;
            verified = false;
        } else if (strict.best() != null) {
            chosen = strict;
            verified = true;
        } else {
            chosen = lenient;
            verified = false;
        }

        AutoPick.Choice choice = chosen.best();
        if (choice == null) {
            feedback.accept(Component.literal("Auto: no route found among " + tried + " tries (every one has an unbreakable block on the line of sight)."
                    + " Try /cnm auto again from another spot, or set A and B by hand."));
            return;
        }

        Pos a = choice.a();
        Pos b = choice.plans().get(0).nodes().getLast();
        RouteState.a = a;
        RouteState.b = b;
        feedback.accept(Component.literal("Auto: " + (chosen.isComfortable() ? "start block" : "best start block found (the aim is tight)")
                + " A = " + a + " after " + tried + " tries, B = " + b + "."));
        RouteActions.report(feedback, a, b, choice.plans());
        feedback.accept(Component.literal(verified
                ? "Line check: no unbreakable blocks on the line of sight."
                : "Line check: no unbreakable blocks where the world is loaded, but parts of the line are in chunks that are NOT loaded "
                        + "and could not be checked. Walk closer and run /cnm plan to verify."));
    }

    /** True if a newer search or /cnm auto off has started, or the world has changed. */
    private static boolean isStale(ClientLevel level, int mine) {
        return mine != generation || Minecraft.getInstance().level != level;
    }
}
