package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.hud.HudBounds;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.gui.render.state.TexturedQuadGuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes draw-state bounds emitted while a wrapped foreign HUD element is rendering.
 */
@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin {
    @Inject(method = "onElementAdded", at = @At("HEAD"))
    private void quad$recordElementBounds(ScreenRect bounds, CallbackInfo ci) {
        HudBounds.record(bounds);
    }

    @Inject(method = "addSimpleElementToCurrentLayer", at = @At("HEAD"))
    private void quad$recordCurrentLayerElement(TexturedQuadGuiElementRenderState state, CallbackInfo ci) {
        HudBounds.record(state);
    }

    @Inject(method = "addPreparedTextElement", at = @At("HEAD"))
    private void quad$recordPreparedText(SimpleGuiElementRenderState state, CallbackInfo ci) {
        HudBounds.record(state);
    }
}
