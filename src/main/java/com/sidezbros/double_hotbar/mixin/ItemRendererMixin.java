package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.hud.HudBounds;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records 16x16 item icon bounds while a wrapped foreign HUD callback is rendering.
 */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
    @Inject(method = "renderGuiItemIcon(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/item/ItemStack;II)V", at = @At("HEAD"))
    private void quad$recordItemIcon(MatrixStack matrices, ItemStack stack, int x, int y, CallbackInfo ci) {
        HudBounds.record(matrices, x, y, x + 16, y + 16);
    }

    @Inject(method = "renderInGuiWithOverrides(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/item/ItemStack;II)V", at = @At("HEAD"))
    private void quad$recordItemWithOverrides(MatrixStack matrices, ItemStack stack, int x, int y, CallbackInfo ci) {
        HudBounds.record(matrices, x, y, x + 16, y + 16);
    }
}
