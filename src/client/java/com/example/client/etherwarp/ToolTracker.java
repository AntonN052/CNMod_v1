package com.example.client.etherwarp;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Counts the different tools found with the Metal Detector. No Minecraft dependencies (tested by
 * dev/ToolCheck.java). The same tool twice never counts twice ("you cannot get dupes"). When all
 * {@link #NEEDED} different tools have been found, {@link #found} returns true once and the set starts over.
 */
public final class ToolTracker {
    public static final int NEEDED = 4;

    private final Set<String> tools = new LinkedHashSet<>();

    /** @return true exactly when this line completed the set (the 4th different tool). */
    public boolean onChatLine(String text) {
        Optional<String> tool = ToolMessages.parse(text);
        return tool.isPresent() && found(tool.get());
    }

    public boolean found(String tool) {
        tools.add(tool.toLowerCase(java.util.Locale.ROOT));
        if (tools.size() >= NEEDED) {
            tools.clear();
            return true;
        }
        return false;
    }

    public int count() {
        return tools.size();
    }

    /** Forget everything found so far (new world). */
    public void reset() {
        tools.clear();
    }
}
