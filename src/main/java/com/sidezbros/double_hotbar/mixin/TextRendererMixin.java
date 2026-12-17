package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.hud.HudBounds;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Records text bounds while a wrapped foreign HUD callback is rendering.
 */
@Mixin(TextRenderer.class)
public abstract class TextRendererMixin {
    private TextRenderer quad$self() {
        return (TextRenderer) (Object) this;
    }

    private void quad$record(MatrixStack matrices, float x, float y, int width) {
        HudBounds.record(matrices, x, y, x + width, y + quad$self().fontHeight);
    }

    @Inject(method = "drawWithShadow(Lnet/minecraft/client/util/math/MatrixStack;Ljava/lang/String;FFI)I", at = @At("HEAD"))
    private void quad$recordShadowString(MatrixStack matrices, String text, float x, float y, int color,
                                         CallbackInfoReturnable<Integer> cir) {
        quad$record(matrices, x, y, quad$self().getWidth(text));
    }

    @Inject(method = "drawWithShadow(Lnet/minecraft/client/util/math/MatrixStack;Ljava/lang/String;FFIZ)I", at = @At("HEAD"))
    private void quad$recordShadowStringFlag(MatrixStack matrices, String text, float x, float y, int color,
                                             boolean shadow, CallbackInfoReturnable<Integer> cir) {
        quad$record(matrices, x, y, quad$self().getWidth(text));
    }

    @Inject(method = "draw(Lnet/minecraft/client/util/math/MatrixStack;Ljava/lang/String;FFI)I", at = @At("HEAD"))
    private void quad$recordString(MatrixStack matrices, String text, float x, float y, int color,
                                   CallbackInfoReturnable<Integer> cir) {
        quad$record(matrices, x, y, quad$self().getWidth(text));
    }

    @Inject(method = "drawWithShadow(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/text/OrderedText;FFI)I", at = @At("HEAD"))
    private void quad$recordShadowOrdered(MatrixStack matrices, OrderedText text, float x, float y, int color,
                                          CallbackInfoReturnable<Integer> cir) {
        quad$record(matrices, x, y, quad$self().getWidth(text));
    }

    @Inject(method = "drawWithShadow(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/text/Text;FFI)I", at = @At("HEAD"))
    private void quad$recordShadowText(MatrixStack matrices, Text text, float x, float y, int color,
                                       CallbackInfoReturnable<Integer> cir) {
        quad$record(matrices, x, y, quad$self().getWidth(text));
    }

    @Inject(method = "draw(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/text/OrderedText;FFI)I", at = @At("HEAD"))
    private void quad$recordOrdered(MatrixStack matrices, OrderedText text, float x, float y, int color,
                                    CallbackInfoReturnable<Integer> cir) {
        quad$record(matrices, x, y, quad$self().getWidth(text));
    }

    @Inject(method = "draw(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/text/Text;FFI)I", at = @At("HEAD"))
    private void quad$recordText(MatrixStack matrices, Text text, float x, float y, int color,
                                 CallbackInfoReturnable<Integer> cir) {
        quad$record(matrices, x, y, quad$self().getWidth(text));
    }
}
