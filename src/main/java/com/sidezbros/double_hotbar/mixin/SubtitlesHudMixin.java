package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.QuadHotbarLayout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.SubtitlesHud;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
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
    private List<?> entries;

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
        if (!QuadHotbarLayout.isActive() || entries == null || entries.isEmpty()) {
            return 0.0f;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getSoundManager() == null || client.player == null) {
            return 0.0f;
        }
        TextRenderer textRenderer = client.textRenderer;
        // 与 vanilla 一样按当前监听者位置过滤可听见的条目，并在本帧渲染前清理过期声音，
        // 避免像直接读取上一帧的 audibleEntries 那样产生一帧的偏移延迟。
        Vec3d listenerPos = client.getSoundManager().getListenerTransform().position();
        double displayTime = client.options.getNotificationDisplayTime().getValue();
        int maxWidth = 0;
        int activeCount = 0;
        for (Object entryObject : entries) {
            if (!(entryObject instanceof SubtitleEntryAccessor accessor)) continue;
            if (!accessor.quad$canHearFrom(listenerPos)) continue;
            accessor.quad$removeExpired(3000.0 * displayTime);
            if (!accessor.quad$hasSounds()) continue;
            Text text = accessor.quad$getText();
            maxWidth = Math.max(maxWidth, textRenderer.getWidth(text));
            activeCount++;
        }
        if (activeCount == 0) {
            return 0.0f;
        }

        maxWidth += textRenderer.getWidth("<")
                + textRenderer.getWidth(" ")
                + textRenderer.getWidth(">")
                + textRenderer.getWidth(" ");

        int scaledWidth = client.getWindow().getScaledWidth();
        int scaledHeight = client.getWindow().getScaledHeight();
        float right = scaledWidth - 1.0f;
        float left = scaledWidth - maxWidth - 3.0f;
        float top = scaledHeight - 40.0f - 10.0f * (activeCount - 1);
        float bottom = scaledHeight - 30.0f;

        return QuadHotbarLayout.getAvoidShift(left, top, right, bottom);
    }
}