package com.example.client.etherwarp;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import net.minecraft.network.chat.Component;

/**
 * One place that receives every system message the chat hook ({@code ChatComponentMixin}) sees, and hands it to
 * everything that wants to read chat (/cnm auto, the tool tracker). Reason: the mixin should not have to know
 * each feature. May be called from any thread; listeners must move to the game thread themselves.
 */
public final class ChatEvents {
    private ChatEvents() {
    }

    private static final List<Consumer<Component>> LISTENERS = new CopyOnWriteArrayList<>();

    public static void register(Consumer<Component> listener) {
        LISTENERS.add(listener);
    }

    public static void dispatch(Component message) {
        for (Consumer<Component> listener : LISTENERS) {
            listener.accept(message);
        }
    }
}
