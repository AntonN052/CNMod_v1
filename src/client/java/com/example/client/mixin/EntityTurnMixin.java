package com.example.client.mixin;

import com.example.client.etherwarp.RotationLock;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cancels camera turning (mouse look) while {@link RotationLock} is locked, and freezes the camera at the best aim angle (RotationLock.shouldSwallowTurn decides, per mouse event). {@code Entity.turn(yRot, xRot)} is
 * what the mouse handler calls to rotate the player. It is declared on Entity, not LocalPlayer, hence this
 * target; the check on the first line makes it affect only the local player.
 */
@Mixin(Entity.class)
public class EntityTurnMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void cnm$lockTurn(double yRot, double xRot, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && RotationLock.shouldSwallowTurn(yRot, xRot)) {
            ci.cancel();
        }
    }
}