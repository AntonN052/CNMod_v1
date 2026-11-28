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

    private static void start(Pos scan, Consumer<Component> feedback) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }

        Pos guardian = JungleTemple.leftGuardian(scan);
        Pos b = JungleTemple.fishingRod(scan);
        List<Pos> starts = JungleTemple.startCandidates();

        feedback.accept(Component.literal("Auto: scanner reported the Temple at " + scan + ". Left guardian " + guardian
                + ", Fishing rod (point B) " + b + "."));
        feedback.accept(Component.literal("Auto: searching " + starts.size() + " start blocks near " + JungleTemple.START
                + " (x and z never above it, y within " + JungleTemple.START_VERTICAL_REACH + ") ..."));

        int mine = ++generation;
        next(feedback, level, b, starts, 0, new AutoPick(), mine);
    }

    private static void next(Consumer<Component> feedback, ClientLevel level, Pos b, List<Pos> starts, int index,
                             AutoPick pick, int mine) {
        if (isStale(level, mine)) {
            return;
        }
        if (index >= starts.size()) {
            finish(feedback, b, starts.size(), pick);
            return;
        }
        if (index > 0 && index % PROGRESS_EVERY == 0) {
            feedback.accept(Component.literal("Auto: still searching ... " + index + " of " + starts.size() + " tried."));
        }

        Pos a = starts.get(index);
        CompletableFuture
                .supplyAsync(() -> EtherwarpPlanner.plans(a, b))
                .thenAcceptAsync(plans -> {
                    if (isStale(level, mine)) {
                        return;
                    }
                    // Game thread: the world is read here. Only plans whose line of sight is free of unbreakable blocks count.
                    List<EtherwarpPlan> clear = new ArrayList<>();
                    for (EtherwarpPlan plan : plans) {
                        if (RouteObstacles.find(plan, RouteSearch::isObstacle).isEmpty()) {
                            clear.add(plan);
                        }
                    }
                    if (!clear.isEmpty() && pick.offer(a, clear)) {
                        finish(feedback, b, index + 1, pick);
                        return;
                    }
                    next(feedback, level, b, starts, index + 1, pick, mine);
                }, GAME_THREAD)
                .exceptionally(error -> {
                    GAME_THREAD.execute(() -> feedback.accept(Component.literal("Auto: search failed: " + error)));
                    return null;
                });
    }

    private static void finish(Consumer<Component> feedback, Pos b, int tried, AutoPick pick) {
        AutoPick.Choice choice = pick.best();
        if (choice == null) {
            feedback.accept(Component.literal("Auto: none of the " + tried + " start blocks has a clear line of sight to " + b
                    + ". Blocks in chunks that are not loaded count as obstacles, so get closer and run /cnm auto again."));
            return;
        }

        RouteState.a = choice.a();
        RouteState.b = b;
        feedback.accept(Component.literal("Auto: " + (pick.isComfortable() ? "start block" : "best start block found (the aim is tight)")
                + " A = " + choice.a() + " after " + tried + " tries, B = " + b + "."));
        RouteActions.report(feedback, choice.a(), b, choice.plans());
        feedback.accept(Component.literal("Line check: no unbreakable blocks on the line of sight."));
    }

    /** True if a newer search or /cnm auto off has started, or the world has changed. */
    private static boolean isStale(ClientLevel level, int mine) {
        return mine != generation || Minecraft.getInstance().level != level;
    }
}
