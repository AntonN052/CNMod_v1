package com.example.client.etherwarp;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Metal Detector chat lines ({@code You found Scavenged Emerald Hammer with your Metal Detector!}).
 * No Minecraft dependencies, so it can be tested with javac. Only lines that START with "You found Scavenged"
 * count, so a player's chat line (which always starts with a name or rank) cannot trigger it.
 */
public final class ToolMessages {
    private ToolMessages() {
    }

    private static final Pattern FOUND = Pattern.compile(
            "^\\s*You found Scavenged (.+?) with your Metal Detector!?\\s*$", Pattern.CASE_INSENSITIVE);

    /** The tool's name (for example "Emerald Hammer"), or empty if the line is something else. */
    public static Optional<String> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher matcher = FOUND.matcher(text.replaceAll("\u00a7.", "").trim());
        return matcher.find() ? Optional.of(matcher.group(1).trim()) : Optional.empty();
    }
}
