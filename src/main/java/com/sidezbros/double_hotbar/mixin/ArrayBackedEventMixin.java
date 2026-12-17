package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.hud.ConflictHudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Intercepts listener registration for Fabric's {@link HudRenderCallback} so registered
 * callbacks can be wrapped with conflict avoidance.
 */
@Mixin(targets = "net.fabricmc.fabric.impl.base.event.ArrayBackedEvent")
public class ArrayBackedEventMixin {
    @ModifyVariable(
            method = "register(Lnet/minecraft/util/Identifier;Ljava/lang/Object;)V",
            at = @At("HEAD"),
            argsOnly = true,
            index = 2)
    private Object quad$wrapHudRenderListener(Object listener) {
        if ((Object) this == HudRenderCallback.EVENT && listener instanceof HudRenderCallback callback) {
            return ConflictHudRenderCallback.wrap(callback);
        }
        return listener;
    }
}
