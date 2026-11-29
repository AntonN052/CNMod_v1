package com.example.client.settings;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.example.TemplateMod;
import com.example.client.etherwarp.RotationLock;

import net.fabricmc.loader.api.FabricLoader;

/**
 * On/off settings that are not key bindings. Kept in {@code config/cnmod_settings.txt} as {@code name=on|off} lines
 * (plain text on purpose, like the saved routes), loaded at start-up and rewritten on every change.
 *
 * <p>Camera lock: when off, the aim sound still plays but the camera is never frozen.
 */
public final class CnmSettings {
    private CnmSettings() {
    }

    private static volatile boolean cameraLock = true;

    public static boolean cameraLock() {
        return cameraLock;
    }

    public static void setCameraLock(boolean on) {
        cameraLock = on;
        if (!on) {
            RotationLock.release(); // turning it off while frozen must free the camera at once
        }
        save();
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("cnmod_settings.txt");
    }

    /** Call once at start-up. A missing or unreadable file keeps the defaults (everything on). */
    public static void load() {
        Path path = file();
        if (!Files.exists(path)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("camera_lock=")) {
                    cameraLock = !trimmed.substring("camera_lock=".length()).trim().equalsIgnoreCase("off");
                }
            }
        } catch (IOException e) {
            TemplateMod.LOGGER.error("Could not read {}", path, e);
        }
    }

    private static void save() {
        try {
            Files.write(file(), List.of("# CNMod settings", "camera_lock=" + (cameraLock ? "on" : "off")), StandardCharsets.UTF_8);
        } catch (IOException e) {
            TemplateMod.LOGGER.error("Could not write {}", file(), e);
        }
    }
}
