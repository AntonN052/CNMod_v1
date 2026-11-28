package com.example.client.etherwarp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import com.example.TemplateMod;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.network.chat.Component;

/**
 * The routes the player has saved with {@code /cnm save}. Each one remembers the start block A, the end block B
 * and the view angle to hold. {@link AimSound} plays its sound whenever the player stands on a saved route's A and
 * looks along its angle, so any number of routes can be kept.
 *
 * <p>The list is stored in {@code config/cnmod_routes.txt}, one route per line:
 * {@code ax ay az bx by bz yaw pitch tolerance}. Plain text on purpose: no library needed, easy to edit or delete
 * by hand. It is loaded at start-up and rewritten on every save and clear.
 */
public final class SavedRoutes {
    private SavedRoutes() {
    }

    /** A saved route. {@code toleranceDegrees} is how far the aim may be off and still count as right. */
    public record SavedRoute(Pos a, Pos b, double yaw, double pitch, double toleranceDegrees) {
    }

    /** Replaced as a whole, never changed in place, so readers on other threads always see a complete list. */
    private static volatile List<SavedRoute> routes = List.of();

    /** Overridable for tests. */
    private static Path file;

    private static Path file() {
        if (file == null) {
            file = FabricLoader.getInstance().getConfigDir().resolve("cnmod_routes.txt");
        }
        return file;
    }

    static void useFile(Path path) {
        file = path;
    }

    public static List<SavedRoute> all() {
        return routes;
    }

    /** Saved routes that start on this block. */
    public static List<SavedRoute> startingAt(Pos a) {
        List<SavedRoute> result = new ArrayList<>();
        for (SavedRoute route : routes) {
            if (route.a().equals(a)) {
                result.add(route);
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- commands

    /** Saves the route that was last planned and is drawn (the fewest-warps plan). */
    public static boolean save(Consumer<Component> feedback) {
        Pos a = RouteState.a;
        Pos b = RouteState.b;
        List<EtherwarpPlan> plans = RouteState.plans;
        if (a == null || b == null || plans.isEmpty()) {
            feedback.accept(Component.literal("Nothing to save. Set A and B and run /cnm plan first."));
            return false;
        }

        EtherwarpPlan plan = plans.get(0);
        SavedRoute route = new SavedRoute(a, b, plan.yaw(), plan.pitch(), plan.toleranceDegrees());

        // Saving the same A -> B again replaces the old entry instead of adding a duplicate.
        List<SavedRoute> updated = new ArrayList<>();
        boolean replaced = false;
        for (SavedRoute existing : routes) {
            if (existing.a().equals(a) && existing.b().equals(b)) {
                if (!replaced) {
                    updated.add(route);
                    replaced = true;
                }
            } else {
                updated.add(existing);
            }
        }
        if (!replaced) {
            updated.add(route);
        }
        routes = List.copyOf(updated);

        feedback.accept(Component.literal((replaced ? "Updated" : "Saved") + " route " + a + " -> " + b
                + ": yaw " + angle(route.yaw()) + ", pitch " + angle(route.pitch()) + ". You now have " + routes.size()
                + " saved route" + (routes.size() == 1 ? "" : "s") + "."));
        write(feedback);
        return true;
    }

    /** Forgets every saved route. Triggered by {@code /cnm CLEAR} (capital letters, so it is not typed by accident). */
    public static boolean clearAll(Consumer<Component> feedback) {
        int count = routes.size();
        routes = List.of();
        feedback.accept(Component.literal("Cleared " + count + " saved route" + (count == 1 ? "" : "s") + "."));
        write(feedback);
        return true;
    }

    // ---------------------------------------------------------------- file

    /** Call once at start-up. A missing file means no routes; unreadable lines are skipped. */
    public static void load() {
        Path path = file();
        if (!Files.exists(path)) {
            return;
        }
        List<SavedRoute> loaded = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                try {
                    String[] p = trimmed.split("\\s+");
                    loaded.add(new SavedRoute(
                            new Pos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])),
                            new Pos(Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5])),
                            Double.parseDouble(p[6]), Double.parseDouble(p[7]), Double.parseDouble(p[8])));
                } catch (RuntimeException e) {
                    TemplateMod.LOGGER.warn("Skipping bad line in {}: {}", path, line);
                }
            }
        } catch (IOException e) {
            TemplateMod.LOGGER.error("Could not read {}", path, e);
        }
        routes = List.copyOf(loaded);
    }

    private static void write(Consumer<Component> feedback) {
        List<String> lines = new ArrayList<>();
        lines.add("# CNMod saved routes: ax ay az bx by bz yaw pitch tolerance");
        for (SavedRoute r : routes) {
            lines.add(String.format(Locale.ROOT, "%d %d %d %d %d %d %.4f %.4f %.4f",
                    r.a().x(), r.a().y(), r.a().z(), r.b().x(), r.b().y(), r.b().z(),
                    r.yaw(), r.pitch(), r.toleranceDegrees()));
        }
        try {
            Path path = file();
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.write(path, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            TemplateMod.LOGGER.error("Could not write the saved routes", e);
            feedback.accept(Component.literal("Could not write the routes file (they still work until you quit the game): " + e.getMessage()));
        }
    }

    private static String angle(double degrees) {
        return String.format(Locale.ROOT, "%.1f", degrees);
    }
}