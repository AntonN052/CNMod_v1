package com.example.client.mixin;

import com.example.client.etherwarp.ChatEvents;

import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Passes every system message that is added to the chat to {@link ChatEvents}, which hands it to /cnm auto and the
 * tool alert. This is how /cnm auto hears the
 * structure scanner: the scanner mod writes its lines straight into the chat on the client, and Fabric's message
 * events only fire for messages that arrive from the server, so they would never see it.
 *
 * <p>In Minecraft 26.1 and later the chat has three entry points (checked against a mod that hooks them):
 * {@code addPlayerMessage} (player chat), {@code addClientSystemMessage} (this replaced {@code addMessage};
 * mods writing to the chat use it) and a server system message method. The names of the last one were NOT
 * confirmed; if it does not exist the injection for it is simply skipped.
 *
 * <p>Safety: this mixin lives in its own config (template-mod.chat.mixins.json) with {@code required: false}, and
 * {@code require = 0} here, so a wrong method name does not crash the game; /cnm auto then reports that the
 * chat hook has seen no messages. The target is given as a string so a moved class does not break compiling.
 */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent")
public class ChatComponentMixin {
    @Inject(method = {"addClientSystemMessage", "addServerSystemMessage"}, at = @At("HEAD"), require = 0)
    private void cnm$onSystemMessage(Component message, CallbackInfo ci) {
        ChatEvents.dispatch(message);
    }
}
