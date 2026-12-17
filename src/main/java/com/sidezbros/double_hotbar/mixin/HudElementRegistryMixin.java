package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.hud.ConflictHudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.impl.client.rendering.hud.HudElementRegistryImpl;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Function;

/**
 * Wraps elements registered through Fabric's HUD API so they can be moved out of the way
 * when they overlap the expanded hotbar.
 */
@Mixin(HudElementRegistry.class)
public interface HudElementRegistryMixin {
    @Redirect(
            method = "addFirst",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/fabricmc/fabric/impl/client/rendering/hud/HudElementRegistryImpl;addFirst(Lnet/minecraft/util/Identifier;Lnet/fabricmc/fabric/api/client/rendering/v1/hud/HudElement;)V"))
    private static void quad$wrapAddFirst(Identifier id, HudElement element) {
        HudElementRegistryImpl.addFirst(id, ConflictHudElement.wrap(element));
    }

    @Redirect(
            method = "addLast",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/fabricmc/fabric/impl/client/rendering/hud/HudElementRegistryImpl;addLast(Lnet/minecraft/util/Identifier;Lnet/fabricmc/fabric/api/client/rendering/v1/hud/HudElement;)V"))
    private static void quad$wrapAddLast(Identifier id, HudElement element) {
        HudElementRegistryImpl.addLast(id, ConflictHudElement.wrap(element));
    }

    @Redirect(
            method = "attachElementBefore",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/fabricmc/fabric/impl/client/rendering/hud/HudElementRegistryImpl;attachElementBefore(Lnet/minecraft/util/Identifier;Lnet/minecraft/util/Identifier;Lnet/fabricmc/fabric/api/client/rendering/v1/hud/HudElement;)V"))
    private static void quad$wrapAttachBefore(Identifier beforeThis, Identifier id, HudElement element) {
        HudElementRegistryImpl.attachElementBefore(beforeThis, id, ConflictHudElement.wrap(element));
    }

    @Redirect(
            method = "attachElementAfter",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/fabricmc/fabric/impl/client/rendering/hud/HudElementRegistryImpl;attachElementAfter(Lnet/minecraft/util/Identifier;Lnet/minecraft/util/Identifier;Lnet/fabricmc/fabric/api/client/rendering/v1/hud/HudElement;)V"))
    private static void quad$wrapAttachAfter(Identifier afterThis, Identifier id, HudElement element) {
        HudElementRegistryImpl.attachElementAfter(afterThis, id, ConflictHudElement.wrap(element));
    }

    @Redirect(
            method = "replaceElement",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/fabricmc/fabric/impl/client/rendering/hud/HudElementRegistryImpl;replaceElement(Lnet/minecraft/util/Identifier;Ljava/util/function/Function;)V"))
    private static void quad$wrapReplace(Identifier id, Function<HudElement, HudElement> replacer) {
        HudElementRegistryImpl.replaceElement(id, original -> {
            HudElement replacement = replacer.apply(original);
            return replacement == original ? original : ConflictHudElement.wrap(replacement);
        });
    }
}
