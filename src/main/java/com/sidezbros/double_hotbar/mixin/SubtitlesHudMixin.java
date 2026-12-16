package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.QuadHotbarLayout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.SubtitlesHud;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Util;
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
    private List<SubtitlesHud.SubtitleEntry> entries;

    @Unique
    private boolean quad$subtitlesShifted;

    @Inject(method = "render", at = @At("HEAD"))
    private void quad$shiftSubtitles(MatrixStack matrices, CallbackInfo ci) {
        quad$subtitlesShifted = false;
        float shift = quad$getAvoidShift();
        if (shift > 0.0f) {
            matrices.push();
            matrices.translate(0.0f, -shift, 0.0f);
            quad$subtitlesShifted = true;
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void quad$restoreSubtitles(MatrixStack matrices, CallbackInfo ci) {
        if (quad$subtitlesShifted) {
            matrices.pop();
            quad$subtitlesShifted = false;
        }
    }

    @Unique
    private float quad$getAvoidShift() {
        if (!QuadHotbarLayout.isActive() || entries == null || entries.isEmpty()) {
            return 0.0f;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        long now = Util.getMeasuringTimeMs();
        double displayTime = client.options.getNotificationDisplayTime().getValue();
        int maxWidth = 0;
        int activeCount = 0;
        for (SubtitlesHud.SubtitleEntry entry : entries) {
            if ((double) entry.getTime() + 3000.0 * displayTime > (double) now) {
                activeCount++;
                maxWidth = Math.max(maxWidth, client.textRenderer.getWidth(entry.getText()));
            }
        }
        if (activeCount == 0) {
            return 0.0f;
        }

        maxWidth += client.textRenderer.getWidth("<")
                + client.textRenderer.getWidth(" ")
                + client.textRenderer.getWidth(">")
                + client.textRenderer.getWidth(" ");

        int scaledWidth = client.getWindow().getScaledWidth();
        int scaledHeight = client.getWindow().getScaledHeight();
        float right = scaledWidth - 1.0f;
        float left = scaledWidth - maxWidth - 3.0f;
        float top = scaledHeight - 40.0f - 10.0f * (activeCount - 1);
        float bottom = scaledHeight - 30.0f;

        return QuadHotbarLayout.getAvoidShift(left, top, right, bottom);
    }
}