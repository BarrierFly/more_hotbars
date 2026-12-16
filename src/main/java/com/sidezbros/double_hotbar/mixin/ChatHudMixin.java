package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.QuadHotbarLayout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Moves the whole chat overlay upwards when its bottom lines would overlap any
 * of the four quad-hotbar regions.
 */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {

    @Shadow
    public abstract int getWidth();

    @Shadow
    public abstract double getChatScale();

    @Shadow
    public abstract int getVisibleLineCount();

    @Shadow
    private List<ChatHudLine.Visible> visibleMessages;

    @Shadow
    private int scrolledLines;

    @Unique
    private boolean quad$chatShifted;

    @Unique
    private float quad$chatShift;

    @Inject(method = "render", at = @At("HEAD"))
    private void quad$shiftChat(MatrixStack matrices, int currentTick, int mouseX, int mouseY, CallbackInfo ci) {
        quad$chatShifted = false;
        float shift = quad$getAvoidShift();
        quad$chatShift = shift;
        if (shift > 0.0f) {
            matrices.push();
            matrices.translate(0.0f, -shift, 0.0f);
            quad$chatShifted = true;
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void quad$restoreChat(MatrixStack matrices, int currentTick, int mouseX, int mouseY, CallbackInfo ci) {
        if (quad$chatShifted) {
            matrices.pop();
            quad$chatShifted = false;
        }
    }

    @ModifyVariable(method = "toChatLineY", at = @At("HEAD"), argsOnly = true)
    private double quad$adjustChatHitY(double screenY) {
        // The whole chat was moved upwards by quad$chatShift; offset hit-testing too.
        return screenY + quad$chatShift;
    }

    @Unique
    private float quad$getAvoidShift() {
        if (!QuadHotbarLayout.isActive() || visibleMessages == null) {
            return 0.0f;
        }

        int lineCount = Math.min(Math.max(0, visibleMessages.size() - scrolledLines),
                getVisibleLineCount());
        if (lineCount <= 0) {
            return 0.0f;
        }

        float scale = (float) getChatScale();
        if (scale <= 0.0f) {
            scale = 1.0f;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        int scaledHeight = client.getWindow().getScaledHeight();
        int base = MathHelper.floor((scaledHeight - 40) / scale);
        int lineHeight = (int) (9.0 * (client.options.getChatLineSpacing().getValue() + 1.0));
        float bottom = base * scale;
        float top = (base - lineCount * lineHeight) * scale;
        int chatWidth = MathHelper.ceil(getWidth() / scale);
        float right = (chatWidth + 12) * scale;

        return QuadHotbarLayout.getAvoidShift(0.0f, top, right, bottom);
    }
}