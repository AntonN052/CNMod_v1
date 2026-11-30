package com.example.client.etherwarp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.example.client.settings.CnmFunctions;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

/**
 * {@code /cnm auto}: reads the structure scanner's chat messages and sets up the routes by itself, so no blocks
 * have to be selected. Supported so far (see {@link AutoJobs} for the rules of each):
 * the jungle temple ({@code Temple}), the goblin king and the goblin queen ({@code King}, {@code Queen}; the
 * route to the queen starts next to the king, so it needs both), the precursor city ({@code City}) and the boss Bal
 * ({@code Bal}, in any quadrant). The
 * north-east corner is done by hand.
 *
 * <p>Flow: the chat hook passes every system message to {@link #onChatMessage} (through {@link ChatEvents}). A line
 * like {@code Odin >> Temple found at 500, 112, 294} (see {@link ScanMessages}) is remembered for this world and,
 * while auto is on, turns into a {@link AutoJobs.Job}. Jobs run ONE AT A TIME (planning is the heavy part), the
 * one whose end block is nearest to the player first, because the world around the player is loaded and so the
 * line of sight can be verified. Several scanner results can arrive in any order and are all handled.
 *
 * <p>Each job tries its (A, B) pairs in order: a plan is made on a background thread, its line of sight is checked
 * for unbreakable blocks on the game thread (the same check as /cnm plan), and {@link AutoPick} decides which wins.
 * Every finished route stays: the first is the main route (so /cnm save and the aim sound work as for a hand-made
 * route), every later one goes into {@link RouteState#extras}, and ALL of them are drawn at the same time.
 *
 * <p>While auto is off, the scanner results are still remembered (for this world), so {@code /cnm auto} can use
 * messages that arrived earlier. The memory is dropped when the world changes (a new lobby).
 *
 * <p>Any manual change of A or B, /cnm plan, /cnm clear, /cnm auto off, or a world change stops what is running
 * and empties the queue ({@link #cancel()}); /cnm clear also drops the finished routes ({@link #forget()}).
 */
public final class AutoRoute {
    private AutoRoute() {
    }

    private static final Executor GAME_THREAD = task -> Minecraft.getInstance().execute(task);

    /**
     * Where the planning runs. Why not the common pool (the default): the planner uses a parallel stream, which
     * then takes EVERY core at normal priority for minutes, and the game's render thread has to compete with it
     * (the player saw heavy lag). This pool has half the cores (at least one) and lowest priority threads, so
     * the game keeps its share; the search just takes somewhat longer. A parallel stream started from a worker of
     * this pool stays inside it.
     */
    private static final ForkJoinPool PLAN_POOL = new ForkJoinPool(
            Math.max(1, Runtime.getRuntime().availableProcessors() / 2),
            pool -> {
                ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
                thread.setName("cnm-plan-" + thread.getPoolIndex());
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                return thread;
            }, null, false);

    /** Per job: whether the blocks above a node are blocked (the same A and B come up many times). Game thread only. */
    private static final Map<Pos, Boolean> blockedAbove = new HashMap<>();

    /** Print a progress line every this many pairs. */
    private static final int PROGRESS_EVERY = 50;

    /** Once a route with a comfortable aim is found but not fully verified, keep looking this many more tries for a verified one. */
    private static final int VERIFY_EXTRA = 100;

    /** The same scanner line can reach the hook more than once (chat methods that call each other). */
    private static final long DUPLICATE_WINDOW_NANOS = 2_000_000_000L;

    /** The scanner names that have a job (lower case). */
    private static final Set<String> SUPPORTED = Set.of("temple", "king", "queen", "city", "bal");

    /** Whether a scanner message starts a search by itself. Game thread only. */
    private static boolean enabled;

    /** The scanner's coordinates per structure (lower case name), and the world they were seen in. Game thread only. */
    private static final Map<String, Pos> scans = new HashMap<>();
    private static ClientLevel scansIn;

    private record Result(String name, Pos a, Pos b, List<EtherwarpPlan> plans, boolean verified, boolean comfortable) {
    }

    /** Finished routes in the order they finished; the first one is the main route. Game thread only. */
    private static final Map<String, Result> results = new LinkedHashMap<>();

    /** Jobs waiting for their turn, and whether one is running now. Game thread only. */
    private static final List<AutoJobs.Job> pending = new ArrayList<>();
    private static boolean running;
    private static String runningName;

    private static String lastHandled;
    private static long lastHandledAt;

    /** Number of the newest search state. Older chains see a different number and stop. Game thread only. */
    private static int generation;

    /** Chat messages that have reached the hook since start-up. Lets /cnm auto say if the hook is not working. */
    private static final AtomicInteger messagesSeen = new AtomicInteger();

    public static void register() {
        ChatEvents.register(AutoRoute::onChatMessage); // the chat hook reaches us through ChatEvents

        CnmFunctions.register("auto", "Auto route (scanner structures)", () -> enable(RouteActions::chat));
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

        // A new world (another lobby) has everything somewhere else: forget the old coordinates and routes.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (scansIn != null && client.level != scansIn) {
                resetWorld();
            }
        });
    }

    // ---------------------------------------------------------------- commands

    public static boolean enable(Consumer<Component> feedback) {
        enabled = true;
        Minecraft client = Minecraft.getInstance();

        if (!scans.isEmpty() && client.level != null && scansIn == client.level) {
            feedback.accept(Component.literal("Auto is on. Using what the scanner already reported in this world: " + describeScans() + "."));
            scheduleKnown(feedback);
            return true;
        }

        feedback.accept(Component.literal("Auto is on. Waiting for scanner messages (\"Odin >> Temple/King/Queen/City/Bal found at x, y, z\")."));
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

    /** Stops what is running and empties the queue. Called when the player changes the route by hand. */
    public static void cancel() {
        generation++;
        pending.clear();
        running = false;
        runningName = null;
    }

    /** Drops the finished routes (the player cleared the route). The scanner results are kept. */
    public static void forget() {
        results.clear();
        RouteState.extras = List.of();
    }

    /** Every finished route, in the order they finished (for /cnm showall). Game thread only. */
    public static List<RouteState.Extra> finished() {
        List<RouteState.Extra> all = new ArrayList<>();
        for (Result result : results.values()) {
            all.add(new RouteState.Extra(result.name(), result.a(), result.b(), result.plans()));
        }
        return all;
    }

    private static void resetWorld() {
        RouteState.showAll = List.of();
        scans.clear();
        scansIn = null;
        results.clear();
        RouteState.extras = List.of();
        cancel();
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
        String name = found.get().name().toLowerCase(Locale.ROOT);
        // Other structures are not supported and are ignored without a word (the scanner reports several).
        if (!SUPPORTED.contains(name)) {
            return;
        }

        Pos pos = found.get().pos();
        Minecraft.getInstance().execute(() -> onScan(name, pos));
    }

    private static void onScan(String name, Pos pos) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }

        long now = System.nanoTime();
        String key = name + " " + pos;
        if (key.equals(lastHandled) && now - lastHandledAt < DUPLICATE_WINDOW_NANOS) {
            return;
        }
        lastHandled = key;
        lastHandledAt = now;

        if (scansIn != null && scansIn != client.level) {
            resetWorld();
        }
        scansIn = client.level;
        scans.put(name, pos);

        if (enabled) {
            Consumer<Component> feedback = RouteActions::chat;
            feedback.accept(Component.literal("Auto: scanner reported the " + label(name) + " at " + pos + "."));
            scheduleFor(name, feedback);
        }
    }

    // ---------------------------------------------------------------- queue

    /** Queues everything that can be worked out from what the scanner has reported so far. */
    private static void scheduleKnown(Consumer<Component> feedback) {
        for (String name : new String[] {"temple", "city", "bal", "king", "queen"}) {
            if (scans.containsKey(name)) {
                scheduleFor(name, feedback);
            }
        }
    }

    private static void scheduleFor(String name, Consumer<Component> feedback) {
        switch (name) {
            case "temple" -> schedule(AutoJobs.temple(scans.get("temple")), feedback);
            case "city" -> schedule(AutoJobs.city(scans.get("city")), feedback);
            case "bal" -> schedule(AutoJobs.bal(scans.get("bal")), feedback);
            case "king" -> {
                schedule(AutoJobs.king(scans.get("king")), feedback);
                if (scans.containsKey("queen")) {
                    schedule(queenJob(feedback), feedback);
                }
            }
            case "queen" -> {
                if (scans.containsKey("king")) {
                    schedule(queenJob(feedback), feedback);
                } else {
                    feedback.accept(Component.literal("Auto: the route to the Goblin queen starts next to the Goblin king, so it waits for the King scan."));
                }
            }
            default -> {
            }
        }
    }

    /**
     * The queen job. B is measured from the centre of the four cauldrons if they can be found in the loaded world
     * (the scanner reports a different one of the four in different lobbies, see QueenCentre), otherwise from the
     * scanner point as before. Game thread.
     */
    private static AutoJobs.Job queenJob(Consumer<Component> feedback) {
        Pos king = scans.get("king");
        Pos queen = scans.get("queen");
        Pos centre = QueenCentre.find(queen, AutoRoute::isCauldron);
        if (centre == null) {
            feedback.accept(Component.literal("Auto: did not find the four cauldrons by the Goblin queen in the loaded world, so B is worked out from the scanner point alone (may be 6 blocks off)."));
            return AutoJobs.queen(king, queen);
        }
        return AutoJobs.queen(king, queen, centre);
    }

    private static boolean isCauldron(Pos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        BlockPos blockPos = new BlockPos(pos.x(), pos.y(), pos.z());
        return level != null && level.hasChunkAt(blockPos)
                && BuiltInRegistries.BLOCK.getKey(level.getBlockState(blockPos).getBlock()).toString().endsWith("cauldron");
    }

    private static void schedule(AutoJobs.Job job, Consumer<Component> feedback) {
        if (running && job.name().equals(runningName)) {
            return; // already being worked on
        }
        pending.removeIf(other -> other.name().equals(job.name()));
        pending.add(job);
        pump(feedback);
    }

    /** Starts the next job if none is running: the one whose end block is nearest to the player. */
    private static void pump(Consumer<Component> feedback) {
        ClientLevel level = Minecraft.getInstance().level;
        if (running || pending.isEmpty() || level == null) {
            return;
        }

        AutoJobs.Job next = pending.get(0);
        BlockPos player = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.blockPosition();
        if (player != null) {
            long best = Long.MAX_VALUE;
            for (AutoJobs.Job job : pending) {
                Pos b = job.mainB();
                long dx = b.x() - player.getX();
                long dy = b.y() - player.getY();
                long dz = b.z() - player.getZ();
                long distance = dx * dx + dy * dy + dz * dz;
                if (distance < best) {
                    best = distance;
                    next = job;
                }
            }
        }
        pending.remove(next);
        running = true;
        runningName = next.name();
        startJob(next, level, feedback);
    }

    // ---------------------------------------------------------------- search

    private static void startJob(AutoJobs.Job job, ClientLevel level, Consumer<Component> feedback) {
        List<AutoJobs.Pair> pairs = job.pairs();
        feedback.accept(Component.literal("Auto: " + job.name() + ": B = " + job.mainB() + ", searching " + job.starts().size()
                + " start blocks (" + pairs.size() + " tries at most) ..."));
        blockedAbove.clear(); // the world may have loaded more since the last job
        next(feedback, level, job, pairs, 0, new AutoPick(), new AutoPick(), -1, generation);
    }

    /** True if the blocks above A or B are unbreakable (even ignoring unloaded chunks): no plan can be clear, so do not plan. */
    private static boolean cannotWork(AutoJobs.Pair pair) {
        return blockedAbove.computeIfAbsent(pair.a(), p -> RouteObstacles.headroomBlocked(p, RouteSearch::isObstacleIgnoringUnloaded))
                || blockedAbove.computeIfAbsent(pair.b(), p -> RouteObstacles.headroomBlocked(p, RouteSearch::isObstacleIgnoringUnloaded));
    }

    private static void next(Consumer<Component> feedback, ClientLevel level, AutoJobs.Job job, List<AutoJobs.Pair> pairs,
                             int from, AutoPick strict, AutoPick lenient, int lenientFoundAt, int mine) {
        if (isStale(level, mine)) {
            return;
        }
        // Pairs that can never work are skipped without planning (a plan takes seconds, this check is instant).
        int first = from;
        while (first < pairs.size() && cannotWork(pairs.get(first))) {
            first++;
        }
        final int index = first;
        boolean enough = lenientFoundAt >= 0 && index - lenientFoundAt >= VERIFY_EXTRA;
        if (index >= pairs.size() || enough) {
            finish(feedback, level, job, index, strict, lenient, mine);
            return;
        }
        if (index > 0 && index % PROGRESS_EVERY == 0) {
            feedback.accept(Component.literal("Auto: " + job.name() + ": still searching ... " + index + " of " + pairs.size() + " tried."));
        }

        AutoJobs.Pair pair = pairs.get(index);
        CompletableFuture
                .supplyAsync(() -> EtherwarpPlanner.plans(pair.a(), pair.b()), PLAN_POOL)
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
                        finish(feedback, level, job, index + 1, strict, lenient, mine);
                        return;
                    }
                    int found = lenientFoundAt;
                    if (!lenientClear.isEmpty() && lenient.offer(pair.a(), lenientClear) && found < 0) {
                        found = index;
                    }
                    next(feedback, level, job, pairs, index + 1, strict, lenient, found, mine);
                }, GAME_THREAD)
                .exceptionally(error -> {
                    GAME_THREAD.execute(() -> {
                        feedback.accept(Component.literal("Auto: " + job.name() + ": search failed: " + error));
                        done(feedback, mine);
                    });
                    return null;
                });
    }

    private static void finish(Consumer<Component> feedback, ClientLevel level, AutoJobs.Job job, int tried,
                               AutoPick strict, AutoPick lenient, int mine) {
        if (isStale(level, mine)) {
            return;
        }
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
            feedback.accept(Component.literal("Auto: " + job.name() + ": no route found among " + tried + " tries (every one has an unbreakable block on the line of sight)."
                    + " Try /cnm auto again from another spot, or set A and B by hand."));
        } else {
            publish(feedback, new Result(job.name(), choice.a(), choice.plans().get(0).nodes().getLast(), choice.plans(),
                    verified, chosen.isComfortable()), tried);
        }
        done(feedback, mine);
    }

    /** The job is over (found something or not): let the next one in the queue start. */
    private static void done(Consumer<Component> feedback, int mine) {
        if (mine != generation) {
            return;
        }
        running = false;
        runningName = null;
        pump(feedback);
    }

    /** Stores a finished route and draws it: the first one as the main route, every later one as an extra. */
    private static void publish(Consumer<Component> feedback, Result result, int tried) {
        results.put(result.name(), result);
        List<Result> all = new ArrayList<>(results.values());
        boolean isMain = all.get(0) == result;

        List<RouteState.Extra> extras = new ArrayList<>();
        for (int i = 1; i < all.size(); i++) {
            Result other = all.get(i);
            extras.add(new RouteState.Extra(other.name(), other.a(), other.b(), other.plans()));
        }
        RouteState.extras = List.copyOf(extras);

        feedback.accept(Component.literal("Auto: " + result.name() + ": " + (result.comfortable() ? "start block" : "best start block found (the aim is tight)")
                + " A = " + result.a() + " after " + tried + " tries, B = " + result.b() + "."));
        if (isMain) {
            RouteState.a = result.a();
            RouteState.b = result.b();
            RouteActions.report(feedback, result.a(), result.b(), result.plans());
        } else {
            RouteActions.describe(feedback, result.name() + " (drawn together with the others)", result.plans().get(0));
        }
        feedback.accept(Component.literal(result.verified()
                ? "Line check: no unbreakable blocks on the line of sight."
                : "Line check: no unbreakable blocks where the world is loaded, but parts of the line are in chunks that are NOT loaded "
                        + "and could not be checked. Walk closer and run /cnm plan to verify."));
    }

    /** True if a newer search state has started (cancel or world change), or the world has changed. */
    private static boolean isStale(ClientLevel level, int mine) {
        return mine != generation || Minecraft.getInstance().level != level;
    }

    // ---------------------------------------------------------------- text

    private static String label(String name) {
        return switch (name) {
            case "temple" -> "Temple";
            case "king" -> "Goblin king";
            case "queen" -> "Goblin queen";
            case "city" -> "Precursor city";
            case "bal" -> "Bal";
            default -> name;
        };
    }

    private static String describeScans() {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Pos> entry : scans.entrySet()) {
            parts.add(label(entry.getKey()) + " " + entry.getValue());
        }
        return String.join(", ", parts);
    }
}
