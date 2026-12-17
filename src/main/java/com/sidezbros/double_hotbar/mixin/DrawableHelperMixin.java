package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.hud.HudBounds;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the bounds of vanilla GUI drawing helpers while a wrapped foreign HUD callback
 * is rendering.
 */
@Mixin(DrawableHelper.class)
public abstract class DrawableHelperMixin {
    @Inject(method = "fill(Lnet/minecraft/client/util/math/MatrixStack;IIIIII)V", at = @At("HEAD"))
    private static void quad$recordFill(MatrixStack matrices, int x1, int y1, int x2, int y2,
                                        int color, int z, CallbackInfo ci) {
        HudBounds.record(matrices, x1, y1, x2, y2);
    }

    @Inject(method = "fillGradient(Lnet/minecraft/client/util/math/MatrixStack;IIIIIII)V", at = @At("HEAD"))
    private static void quad$recordFillGradient(MatrixStack matrices, int x1, int y1, int x2, int y2,
                                                int colorStart, int colorEnd, int z, CallbackInfo ci) {
        HudBounds.record(matrices, x1, y1, x2, y2);
    }

    @Inject(method = "drawTexturedQuad(Lorg/joml/Matrix4f;IIIIIFFFF)V", at = @At("HEAD"))
    private static void quad$recordTexturedQuad(Matrix4f matrix, int x1, int x2, int y1, int y2, int z,
                                                float u1, float u2, float v1, float v2, CallbackInfo ci) {
        HudBounds.recordMatrix(matrix, x1, y1, x2, y2);
    }

    @Inject(method = "drawTexturedQuad(Lorg/joml/Matrix4f;IIIIIFFFFFFFF)V", at = @At("HEAD"))
    private static void quad$recordColoredTexturedQuad(Matrix4f matrix, int x1, int x2, int y1, int y2, int z,
                                                       float u1, float u2, float v1, float v2,
                                                       float r, float g, float b, float a, CallbackInfo ci) {
        HudBounds.recordMatrix(matrix, x1, y1, x2, y2);
    }
}
