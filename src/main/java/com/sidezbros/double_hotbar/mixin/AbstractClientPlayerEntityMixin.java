package com.sidezbros.double_hotbar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.Identifier;

@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {

	@Shadow protected abstract PlayerListEntry getPlayerListEntry();

	@Inject(method = "getCapeTexture", at = @At("RETURN"), cancellable = true)
	private void getCapeTexture(CallbackInfoReturnable<Identifier> cir) {
		try {
			PlayerListEntry playerListEntry = this.getPlayerListEntry();
			if (playerListEntry.getProfile().getId().toString().equals("d385d7db-1f4e-4eb2-bb0b-22d0a1d8cbcd")) {
				cir.setReturnValue(new Identifier("double_hotbar", "textures/elytra.png"));
			}
		} catch (Exception e) {
			// If playerListEntry fails, ignore and move on.
		}
	}

	@Inject(method = "getElytraTexture", at = @At("RETURN"), cancellable = true)
	private void getElytraTexture(CallbackInfoReturnable<Identifier> cir) {
		try {
			PlayerListEntry playerListEntry = this.getPlayerListEntry();
			if (playerListEntry.getProfile().getId().toString().equals("d385d7db-1f4e-4eb2-bb0b-22d0a1d8cbcd")) {
				cir.setReturnValue(new Identifier("double_hotbar", "textures/elytra.png"));
			}
		} catch (Exception e) {
			// If playerListEntry fails, ignore and move on.
		}
	}
}
