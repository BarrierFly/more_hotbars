package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.QuadHotbarLayout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.SubtitlesHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Moves the whole subtitle overlay upwards when it would overlap any of the
 * four quad-hotbar regions. Vanilla draws subtitles right-aligned, so the
 * bounds below mirror the vanilla position calculation.
 */
@Mixin(SubtitlesHud.class)
public abstract class SubtitlesHudMixin {

    @Shadow
    private List<?> audibleEntries;

    @Unique
    private boolean quad$subtitlesShifted;

    @Inject(method = "render", at = @At("HEAD"))
    private void quad$shiftSubtitles(DrawContext context, CallbackInfo ci) {
        quad$subtitlesShifted = false;
        float shift = quad$getAvoidShift();
        if (shift > 0.0f) {
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0.0f, -shift);
            quad$subtitlesShifted = true;
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void quad$restoreSubtitles(DrawContext context, CallbackInfo ci) {
        if (quad$subtitlesShifted) {
            context.getMatrices().popMatrix();
            quad$subtitlesShifted = false;
        }
    }

    @Unique
    private float quad$getAvoidShift() {
        if (!QuadHotbarLayout.isActive() || audibleEntries == null || audibleEntries.isEmpty()) {
            return 0.0f;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer textRenderer = client.textRenderer;
        int maxWidth = 0;
        for (Object entry : audibleEntries) {
            if (entry instanceof SubtitleEntryAccessor accessor) {
                Text text = accessor.quad$getText();
                maxWidth = Math.max(maxWidth, textRenderer.getWidth(text));
            }
        }
        maxWidth += textRenderer.getWidth("<")
                + textRenderer.getWidth(" ")
                + textRenderer.getWidth(">")
                + textRenderer.getWidth(" ");

        int activeCount = audibleEntries.size();
        int scaledWidth = client.getWindow().getScaledWidth();
        int scaledHeight = client.getWindow().getScaledHeight();
        float right = scaledWidth - 1.0f;
        float left = scaledWidth - maxWidth - 3.0f;
        float top = scaledHeight - 40.0f - 10.0f * (activeCount - 1);
        float bottom = scaledHeight - 30.0f;

        return QuadHotbarLayout.getAvoidShift(left, top, right, bottom);
    }
}