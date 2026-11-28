package com.example.client.etherwarp;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the structure scanner's chat message. No Minecraft dependencies, so it can be tested with javac.
 *
 * <p>The scanner mod (Odin) writes lines like {@code Odin >> Temple found at 500, 112, 294} (the arrows are one double angle quote). Only lines that START
 * with the {@code Odin} prefix count. Reason: other players can type anything into chat, and a line such as
 * {@code [MVP+] Bob: Temple found at 1, 2, 3} must not be able to move the player's route.
 */
public final class ScanMessages {
    private ScanMessages() {
    }

    /** A structure the scanner reported: its name (for example "Temple") and the coordinates it printed. */
    public record StructureFound(String name, Pos pos) {
    }

    /** "Odin", then the separator (a right-pointing double angle quote and spaces), then the name, then "found at x, y, z". */
    private static final Pattern FOUND = Pattern.compile(
            "^\\s*Odin[^A-Za-z0-9]+(.+?)\\s+found at\\s+(-?\\d+)\\s*,\\s*(-?\\d+)\\s*,\\s*(-?\\d+)",
            Pattern.CASE_INSENSITIVE);

    /** Formatting codes (a section sign and one character, such as "\u00a7a") are removed first; they can appear if the text came from a legacy string. */
    public static Optional<StructureFound> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher matcher = FOUND.matcher(text.replaceAll("\u00a7.", ""));
        if (!matcher.find()) {
            return Optional.empty();
        }
        try {
            Pos pos = new Pos(
                    Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(3)),
                    Integer.parseInt(matcher.group(4)));
            return Optional.of(new StructureFound(matcher.group(1).trim(), pos));
        } catch (NumberFormatException e) {
            return Optional.empty(); // a number too large for an int
        }
    }
}
