package com.sidezbros.double_hotbar.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sidezbros.double_hotbar.DHModConfig;
import com.sidezbros.double_hotbar.DoubleHotbar;
import com.sidezbros.double_hotbar.QuadHotbarAnimation;
import com.sidezbros.double_hotbar.QuadHotbarLayout;
import com.sidezbros.double_hotbar.hud.HudBounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.JumpingMount;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin extends DrawableHelper {

	// 1.19.4 only has WIDGETS_TEXTURE + GUI_ICONS_TEXTURE, no separate hotbar sprites
	@Unique
	private static final Identifier WIDGETS_TEXTURE = new Identifier("textures/gui/widgets.png");

	@Shadow
	protected abstract PlayerEntity getCameraPlayer();
	@Shadow
	protected abstract void renderHotbarItem(MatrixStack matrices, int x, int y, float tickDelta, PlayerEntity player, ItemStack stack, int seed);
	@Shadow
	private int scaledWidth;
	@Shadow
	private int scaledHeight;

	// ============= 四行模式接管 =============
	@Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
	private void onRenderHotbar(float tickDelta, MatrixStack matrices, CallbackInfo ci) {
		if (DHModConfig.INSTANCE.displayDoubleHotbar
			&& !DHModConfig.INSTANCE.disableMod
			&& DHModConfig.INSTANCE.quadHotbar) {
			renderQuadHotbar(matrices, tickDelta);
			ci.cancel();
		}
	}

	@Unique
	private void renderQuadHotbar(MatrixStack matrices, float tickDelta) {
		if (DHModConfig.INSTANCE.quadFullColumnMode) {
			renderFullColumnQuadHotbar(matrices, tickDelta);
		} else {
			renderRingQuadHotbar(matrices, tickDelta);
		}
	}

	/** 两主两辅（环形）布局渲染。 */
	@Unique
	private void renderRingQuadHotbar(MatrixStack matrices, float tickDelta) {
		PlayerEntity player = getCameraPlayer();
		if (player == null || DHModConfig.INSTANCE.disableMod) return;

		MinecraftClient client = MinecraftClient.getInstance();
		Arm offhandArm = player.getMainArm().getOpposite();

		float hotbarX = QuadHotbarLayout.getHotbarX(scaledWidth);
		float bottomY = QuadHotbarLayout.getBottomY(scaledHeight);
		float topY = QuadHotbarLayout.getTopY(scaledHeight);
		float sideSize = QuadHotbarLayout.getSideSize();
		float cellSize = QuadHotbarLayout.getSideCellSize();
		float leftSideX = QuadHotbarLayout.getLeftSideX(scaledWidth);
		float rightSideX = QuadHotbarLayout.getRightSideX(scaledWidth);

		int hotbarXi = Math.round(hotbarX);
		int bottomYi = Math.round(bottomY);
		int topYi = Math.round(topY);
		int highlightSlot = DoubleHotbar.extendedHotbarSlot % 9;
		if (highlightSlot < 0) highlightSlot = 0;

		boolean animating = QuadHotbarAnimation.isActive();
		float animationProgress = animating ? QuadHotbarAnimation.getProgress() : 0.0f;

		// --- Draw hotbar and side backgrounds + selection ---
		RenderSystem.setShaderTexture(0, WIDGETS_TEXTURE);
		matrices.push();
		matrices.translate(0, 0, -90);

		renderSideGridBackground(matrices, leftSideX, topY, cellSize);
		renderSideGridBackground(matrices, rightSideX, topY, cellSize);
		DrawableHelper.drawTexture(matrices, hotbarXi, topYi, 0, 0, 182, 22);
		DrawableHelper.drawTexture(matrices, hotbarXi, bottomYi, 0, 0, 182, 22);

		// --- Offhand slot background, placed outside the side 3x3 grids ---
		ItemStack offhand = player.getOffHandStack();
		int offhandBgX = 0;
		int offhandItemX = 0;
		int offhandBgY = bottomYi - 1;
		if (!offhand.isEmpty()) {
			if (offhandArm == Arm.LEFT) {
				offhandBgX = Math.round(hotbarX - sideSize - 29);
				offhandItemX = offhandBgX + 3;
				DrawableHelper.drawTexture(matrices, offhandBgX, offhandBgY, 24, 22, 29, 24);
			} else {
				offhandBgX = Math.round(hotbarX + QuadHotbarLayout.ROW_WIDTH + sideSize);
				offhandItemX = offhandBgX + 10;
				DrawableHelper.drawTexture(matrices, offhandBgX, offhandBgY, 53, 22, 29, 24);
			}
		}

		// --- Coloured group markers around the outer edge of each region ---
		drawStaticRegionBorders(matrices, scaledWidth, scaledHeight, animating);
		if (animating && QuadHotbarAnimation.hasBorderFlights()) {
			drawAnimatedRegionBorders(matrices, animationProgress);
		}

		// fill() disables blending; restore it for alpha textures drawn afterwards.
		RenderSystem.enableBlend();

		// Selection highlight: only the bottom row is the real hotbar.
		DrawableHelper.drawTexture(matrices,
				hotbarXi + highlightSlot * 20 - 1, bottomYi - 1, 0, 22, 24, 22);
		drawDiscoSelectionBorder(matrices,
				hotbarXi + highlightSlot * 20 - 1, bottomYi - 1, 24, 22);

		matrices.pop();

		// --- Draw items (outside push/pop, like vanilla) ---
		RenderSystem.enableBlend();
		int seed = 1;
		seed = renderItems(matrices, tickDelta, player, QuadHotbarLayout.TOP_START,
				hotbarXi, topYi, false, -1, seed);
		seed = renderItems(matrices, tickDelta, player, QuadHotbarLayout.BOTTOM_START,
				hotbarXi, bottomYi, true, highlightSlot, seed);
		seed = renderSideItems(matrices, tickDelta, player, leftSideX, topY, cellSize,
				QuadHotbarLayout.LEFT_START, seed);
		seed = renderSideItems(matrices, tickDelta, player, rightSideX, topY, cellSize,
				QuadHotbarLayout.RIGHT_START, seed);

		if (animating) {
			seed = renderFlyingItems(matrices, tickDelta, player, seed);
		}

		if (!offhand.isEmpty()) {
			renderHotbarItem(matrices, offhandItemX, offhandBgY + 4, tickDelta, player, offhand, seed);
		}

		// --- Attack indicator (from GUI_ICONS_TEXTURE) ---
		if (client.options.getAttackIndicator().getValue() == AttackIndicator.HOTBAR) {
			float cooldown = player.getAttackCooldownProgress(0.0F);
			if (cooldown < 1.0F) {
				RenderSystem.enableBlend();
				RenderSystem.setShaderTexture(0, GUI_ICONS_TEXTURE);
				int indicatorY = bottomYi + 2;
				int indicatorX;
				if (offhandArm == Arm.RIGHT) {
					// Left-handed: indicator on the outer left side.
					indicatorX = Math.round(hotbarX - sideSize - 22);
				} else {
					// Right-handed: indicator on the outer right side.
					indicatorX = Math.round(hotbarX + QuadHotbarLayout.ROW_WIDTH + sideSize + 6);
				}
				int progressHeight = (int) (cooldown * 19.0F);
				DrawableHelper.drawTexture(matrices, indicatorX, indicatorY, 0, 94, 18, 18);
				DrawableHelper.drawTexture(matrices, indicatorX, indicatorY + 18 - progressHeight,
						18, 112 - progressHeight, 18, progressHeight);
			}
		}

		RenderSystem.disableBlend();
	}

	/** 全列两排布局渲染（2×2 四个完整 9 格行）。 */
	@Unique
	private void renderFullColumnQuadHotbar(MatrixStack matrices, float tickDelta) {
		PlayerEntity player = getCameraPlayer();
		if (player == null || DHModConfig.INSTANCE.disableMod) return;

		MinecraftClient client = MinecraftClient.getInstance();
		Arm offhandArm = player.getMainArm().getOpposite();
		DHModConfig config = DHModConfig.INSTANCE;

		int leftX = Math.round(QuadHotbarLayout.getFullLeftX(scaledWidth));
		int rightX = Math.round(QuadHotbarLayout.getFullRightX(scaledWidth));
		int bottomY = Math.round(QuadHotbarLayout.getBottomY(scaledHeight));
		int topY = Math.round(QuadHotbarLayout.getTopY(scaledHeight));
		int realHotbarY = config.reverseBars ? topY : bottomY;
		int extraY = config.reverseBars ? bottomY : topY;

		boolean leftReal = DoubleHotbar.leftIsRealHotbar;
		int highlightSlot = DoubleHotbar.extendedHotbarSlot % 9;
		if (highlightSlot < 0) highlightSlot = 0;

		int extraLeftStart = QuadHotbarLayout.TOP_START;
		int extraRightStart = QuadHotbarLayout.RIGHT_START;
		int dynamicLeftStart = leftReal ? QuadHotbarLayout.BOTTOM_START : QuadHotbarLayout.LEFT_START;
		int dynamicRightStart = leftReal ? QuadHotbarLayout.LEFT_START : QuadHotbarLayout.BOTTOM_START;

		boolean animating = QuadHotbarAnimation.isActive();
		float animationProgress = animating ? QuadHotbarAnimation.getProgress() : 0.0f;

		// --- Draw the four row backgrounds ---
		RenderSystem.setShaderTexture(0, WIDGETS_TEXTURE);
		matrices.push();
		matrices.translate(0, 0, -90);

		DrawableHelper.drawTexture(matrices, leftX, extraY, 0, 0, 182, 22);
		DrawableHelper.drawTexture(matrices, rightX, extraY, 0, 0, 182, 22);
		DrawableHelper.drawTexture(matrices, leftX, realHotbarY, 0, 0, 182, 22);
		DrawableHelper.drawTexture(matrices, rightX, realHotbarY, 0, 0, 182, 22);

		// --- Offhand slot background, outside the columns and aligned with the real hotbar row ---
		ItemStack offhand = player.getOffHandStack();
		int offhandBgX = 0;
		int offhandItemX = 0;
		int offhandBgY = realHotbarY - 1;
		if (!offhand.isEmpty()) {
			if (offhandArm == Arm.LEFT) {
				offhandBgX = leftX - 29;
				offhandItemX = offhandBgX + 3;
				DrawableHelper.drawTexture(matrices, offhandBgX, offhandBgY, 24, 22, 29, 24);
			} else {
				offhandBgX = rightX + QuadHotbarLayout.ROW_WIDTH;
				offhandItemX = offhandBgX + 10;
				DrawableHelper.drawTexture(matrices, offhandBgX, offhandBgY, 53, 22, 29, 24);
			}
		}

		// --- Coloured group markers around each row ---
		drawStaticRegionBorders(matrices, scaledWidth, scaledHeight, animating);
		if (animating && QuadHotbarAnimation.hasBorderFlights()) {
			drawAnimatedRegionBorders(matrices, animationProgress);
		}

		// fill() disables blending; restore it for alpha textures drawn afterwards.
		RenderSystem.enableBlend();

		// Selection highlight on the real hotbar row.
		int realRowX = leftReal ? leftX : rightX;
		DrawableHelper.drawTexture(matrices,
				realRowX + highlightSlot * 20 - 1, realHotbarY - 1, 0, 22, 24, 22);
		drawDiscoSelectionBorder(matrices,
				realRowX + highlightSlot * 20 - 1, realHotbarY - 1, 24, 22);

		matrices.pop();

		// --- Draw items (outside push/pop, like vanilla) ---
		RenderSystem.enableBlend();
		int seed = 1;
		seed = renderItems(matrices, tickDelta, player, extraLeftStart, leftX, extraY, false, -1, seed);
		seed = renderItems(matrices, tickDelta, player, extraRightStart, rightX, extraY, false, -1, seed);
		seed = renderItems(matrices, tickDelta, player, dynamicLeftStart, leftX, realHotbarY,
				leftReal, highlightSlot, seed);
		seed = renderItems(matrices, tickDelta, player, dynamicRightStart, rightX, realHotbarY,
				!leftReal, highlightSlot, seed);

		if (animating) {
			seed = renderFlyingItems(matrices, tickDelta, player, seed);
		}

		if (!offhand.isEmpty()) {
			renderHotbarItem(matrices, offhandItemX, offhandBgY + 4, tickDelta, player, offhand, seed);
		}

		// --- Attack indicator (from GUI_ICONS_TEXTURE) ---
		if (client.options.getAttackIndicator().getValue() == AttackIndicator.HOTBAR) {
			float cooldown = player.getAttackCooldownProgress(0.0F);
			if (cooldown < 1.0F) {
				RenderSystem.enableBlend();
				RenderSystem.setShaderTexture(0, GUI_ICONS_TEXTURE);
				int indicatorY = realHotbarY + 2;
				int indicatorX;
				if (offhandArm == Arm.RIGHT) {
					// Left-handed: indicator on the outer left side.
					indicatorX = leftX - 22;
				} else {
					// Right-handed: indicator on the outer right side.
					indicatorX = rightX + QuadHotbarLayout.ROW_WIDTH + 6;
				}
				int progressHeight = (int) (cooldown * 19.0F);
				DrawableHelper.drawTexture(matrices, indicatorX, indicatorY, 0, 94, 18, 18);
				DrawableHelper.drawTexture(matrices, indicatorX, indicatorY + 18 - progressHeight,
						18, 112 - progressHeight, 18, progressHeight);
			}
		}

		RenderSystem.disableBlend();
	}

	/** Draws a 3x3 grid of scaled vanilla hotbar-slot backgrounds. */
	@Unique
	private void renderSideGridBackground(MatrixStack matrices, float x, float y, float cellSize) {
		float scale = cellSize / 20.0f;
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int slot = row * 3 + col;
				matrices.push();
				matrices.translate(x + col * cellSize, y + row * cellSize, 0);
				matrices.scale(scale, scale, 1.0f);
				DrawableHelper.drawTexture(matrices, 0, 0, 1 + slot * 20, 1, 20, 20);
				matrices.pop();
			}
		}
	}

	/** Draw items for a hotbar row. */
	@Unique
	private int renderItems(MatrixStack matrices, float tickDelta, PlayerEntity player,
							int startIndex, int x, int y,
							boolean isActiveRow, int highlightSlot, int seed) {
		for (int slot = 0; slot < 9; slot++) {
			// Hotbar rows are inventory row 0/2 = bottom/top region.
			if (QuadHotbarAnimation.isTargetHidden(startIndex / 9, slot)) continue;
			int itemX = x + slot * 20 + 3;
			int itemY = y + 3;
			ItemStack stack = player.getInventory().getStack(startIndex + slot);
			if (!stack.isEmpty()) {
				renderHotbarItem(matrices, itemX, itemY, tickDelta, player, stack, seed++);
				// Cooldown overlay on active selected slot
				if (isActiveRow && slot == highlightSlot) {
					MinecraftClient client = MinecraftClient.getInstance();
					if (client.options.getAttackIndicator().getValue() == AttackIndicator.HOTBAR) {
						float cooldown = player.getItemCooldownManager().getCooldownProgress(
								stack.getItem(), tickDelta);
						if (cooldown > 0.0F) {
							int coverHeight = (int) (16 * cooldown);
							int top = itemY + 16 - coverHeight;
							fill(matrices, itemX, top, itemX + 16, itemY + 16, 0x80FFFFFF);
							RenderSystem.enableBlend();
						}
					}
				}
			}
		}
		return seed;
	}

	/** Draws items for one 3x3 side region, scaled down together with its slots. */
	@Unique
	private int renderSideItems(MatrixStack matrices, float tickDelta, PlayerEntity player,
								float x, float y, float cellSize, int startIndex, int seed) {
		float scale = cellSize / 20.0f;
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int slot = row * 3 + col;
				if (QuadHotbarAnimation.isTargetHidden(startIndex / 9, slot)) continue;
				ItemStack stack = player.getInventory().getStack(startIndex + slot);
				if (!stack.isEmpty()) {
					matrices.push();
					matrices.translate(x + col * cellSize, y + row * cellSize, 0);
					matrices.scale(scale, scale, 1.0f);
					renderHotbarItem(matrices, 3, 3, tickDelta, player, stack, seed++);
					matrices.pop();
				}
			}
		}
		return seed;
	}

	/** Renders all items that are currently travelling between two regions. */
	@Unique
	private int renderFlyingItems(MatrixStack matrices, float tickDelta, PlayerEntity player, int seed) {
		float progress = QuadHotbarAnimation.getProgress();
		for (QuadHotbarAnimation.ItemFlight flight : QuadHotbarAnimation.getItemFlights()) {
			if (flight.stack.isEmpty()) continue;

			// Use the coordinates/scales snapshotted when the animation started.
			float x = lerp(progress, flight.fromX, flight.toX);
			float y = lerp(progress, flight.fromY, flight.toY);
			float scale = lerp(progress, flight.fromScale, flight.toScale);

			matrices.push();
			matrices.translate(x, y, 0);
			matrices.scale(scale, scale, 1.0f);
			renderHotbarItem(matrices, 3, 3, tickDelta, player, flight.stack, seed++);
			matrices.pop();
		}
		return seed;
	}

	/**
	 * Draws the static coloured frames of all regions that are not currently represented
	 * by a border flight. Region indices follow the inventory groups
	 * (0=bottom, 1=right, 2=top, 3=left).
	 */
	@Unique
	private void drawStaticRegionBorders(MatrixStack matrices, int scaledWidth, int scaledHeight,
										 boolean animating) {
		DHModConfig config = DHModConfig.INSTANCE;
		int[] colors = {
				config.quadBottomColor,
				config.quadRightColor,
				config.quadTopColor,
				config.quadLeftColor
		};
		for (int region = 0; region < QuadHotbarAnimation.REGION_COUNT; region++) {
			if (animating && QuadHotbarAnimation.isBorderTargetRegion(region)) {
				continue;
			}
			QuadHotbarLayout.Rect rect = QuadHotbarLayout.getRegion(region, scaledWidth, scaledHeight);
			drawRegionBorder(matrices, rect.x1, rect.y1, rect.x2, rect.y2, colors[region]);
		}
	}

	/** Draws the coloured frames while they travel from source to target. */
	@Unique
	private void drawAnimatedRegionBorders(MatrixStack matrices, float progress) {
		int alpha = QuadHotbarAnimation.getBorderAlpha();
		for (QuadHotbarAnimation.BorderFlight flight : QuadHotbarAnimation.getBorderFlights()) {
			drawRegionBorder(matrices,
					lerp(progress, flight.fromX1, flight.toX1),
					lerp(progress, flight.fromY1, flight.toY1),
					lerp(progress, flight.fromX2, flight.toX2),
					lerp(progress, flight.fromY2, flight.toY2),
					flight.rgb, alpha);
		}
	}

	@Unique
	private static float lerp(float progress, float start, float end) {
		return start + (end - start) * progress;
	}

	/** Draws a 2px translucent frame just inside the outer edge of a region. */
	@Unique
	private void drawRegionBorder(MatrixStack matrices, float x1, float y1, float x2, float y2, int rgb) {
		drawRegionBorder(matrices, x1, y1, x2, y2, rgb, 0xB0);
	}

	@Unique
	private void drawRegionBorder(MatrixStack matrices, float x1, float y1, float x2, float y2,
								  int rgb, int alpha) {
		int color = ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
		int ix1 = Math.round(x1);
		int iy1 = Math.round(y1);
		int ix2 = Math.round(x2);
		int iy2 = Math.round(y2);
		if (ix2 <= ix1 || iy2 <= iy1) return;
		fill(matrices, ix1, iy1, ix2, iy1 + 2, color);
		fill(matrices, ix1, iy2 - 2, ix2, iy2, color);
		fill(matrices, ix1, iy1 + 2, ix1 + 2, iy2 - 2, color);
		fill(matrices, ix2 - 2, iy1 + 2, ix2, iy2 - 2, color);
	}

	/** 蹦迪灯效调色板：高饱和霓虹色，按节拍沿选中框平滑流动。 */
	@Unique
	private static final int[] QUAD_DISCO_COLORS = {
			0xFF2BD6, 0x2BFFEA, 0xE7FF2B, 0xFF7A2B, 0xB72BFF, 0x2BFF5E
	};

	/**
	 * 在选中槽位的高亮贴图上叠加一圈平滑流动的霓虹边框，带逆时针转动的
	 * 霓虹色块、节拍白闪与星点。坐标与尺寸必须与当前版本的原版选中贴图
	 * 完全一致（1.19.4 为 24x22）。
	 */
	@Unique
	private void drawDiscoSelectionBorder(MatrixStack matrices, int x, int y, int width, int height) {
		if (!DHModConfig.INSTANCE.quadDiscoSelection) return;
		double seconds = System.nanoTime() / 1_000_000_000.0;
		// 1.6~4.0 拍/秒：慢拍也保持推进力，快拍更密集。
		double phase = 2.8 * seconds + (1.2 / 0.9) * (1.0 - Math.cos(seconds * 0.9));
		int beat = (int) Math.floor(phase);
		float pulse = (float) Math.pow(1.0 - (phase - beat), 4.0);
		int alpha = 200 + Math.round(55.0f * pulse);

		// 平滑流动的霓虹底层，避免一格一格的色块。
		drawDiscoFrame(matrices, x, y, width, height, phase, alpha);
		// 节拍重击时整圈压上一层白光，形成明显的闪光。
		int flash = Math.round(100.0f * pulse);
		if (flash > 0) {
			drawDiscoFlash(matrices, x, y, width, height, flash);
		}
		// 沿边框逆时针移动的霓虹色块带。
		drawDiscoBlocks(matrices, x, y, width, height, phase);
		// 每拍闪出几颗小星点。
		drawDiscoSparkles(matrices, x, y, width, height, beat, pulse);
	}

	/** 2px 厚的平滑霓虹边框，颜色沿周长连续插值。 */
	@Unique
	private void drawDiscoFrame(MatrixStack matrices, int x, int y, int width, int height,
								double phase, int alpha) {
		int perimeter = 2 * (width + height) - 4;
		double colorOffset = phase * 0.25;
		int step = 2;
		// 上边：左 -> 右
		for (int i = 0; i < width; i += step) {
			int end = Math.min(i + step, width);
			fill(matrices, x + i, y, x + end, y + 2,
					discoColor(colorOffset + i * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
		// 右边：上 -> 下
		for (int i = 0; i < height - 4; i += step) {
			int end = Math.min(i + step, height - 4);
			fill(matrices, x + width - 2, y + 2 + i, x + width, y + 2 + end,
					discoColor(colorOffset + (width + i) * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
		// 下边：右 -> 左
		for (int i = 0; i < width; i += step) {
			int start = Math.max(width - i - step, 0);
			fill(matrices, x + start, y + height - 2, x + width - i, y + height,
					discoColor(colorOffset + (width + height - 4 + i) * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
		// 左边：下 -> 上
		for (int i = 0; i < height - 4; i += step) {
			int start = Math.max(height - 4 - i - step, 0);
			fill(matrices, x, y + 2 + start, x + 2, y + 2 + height - 4 - i,
					discoColor(colorOffset + (2 * width + height - 4 + i) * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
	}

	/** 节拍瞬间的白色闪光，只覆盖 2px 边框。 */
	@Unique
	private void drawDiscoFlash(MatrixStack matrices, int x, int y, int width, int height, int alpha) {
		int color = (alpha << 24) | 0xFFFFFF;
		fill(matrices, x, y, x + width, y + 2, color);
		fill(matrices, x, y + height - 2, x + width, y + height, color);
		fill(matrices, x, y + 2, x + 2, y + height - 2, color);
		fill(matrices, x + width - 2, y + 2, x + width, y + height - 2, color);
	}

	/** 沿边框逆时针移动的霓虹色块带，转速与原白点高光一致（0.7 圈/拍）。 */
	@Unique
	private void drawDiscoBlocks(MatrixStack matrices, int x, int y, int width, int height,
								 double phase) {
		int perimeter = 2 * width + 2 * (height - 4);
		int bandLength = 24;
		int blockSize = 4;
		int head = Math.floorMod((int) Math.floor(0.1 * perimeter - phase * 0.7 * perimeter), perimeter);
		int[] rect = new int[4];
		for (int i = 0; i < bandLength; i++) {
			int position = Math.floorMod(head + i, perimeter);
			int rgb = QUAD_DISCO_COLORS[Math.floorMod(position / blockSize, QUAD_DISCO_COLORS.length)];
			discoBorderRect(rect, position, x, y, width, height);
			fill(matrices, rect[0], rect[1], rect[2], rect[3], 0xFF000000 | rgb);
		}
	}

	/** 把外圈周长上的序号换算成 2px 边框上的填充矩形。 */
	@Unique
	private static void discoBorderRect(int[] out, int index, int x, int y, int width, int height) {
		int thickness = 2;
		int topLength = width;
		int sideLength = height - 2 * thickness;
		if (index < topLength) {
			out[0] = x + index;
			out[1] = y;
			out[2] = x + index + 1;
			out[3] = y + thickness;
		} else if ((index -= topLength) < sideLength) {
			out[0] = x + width - thickness;
			out[1] = y + thickness + index;
			out[2] = x + width;
			out[3] = y + thickness + index + 1;
		} else if ((index -= sideLength) < topLength) {
			out[0] = x + width - 1 - index;
			out[1] = y + height - thickness;
			out[2] = x + width - index;
			out[3] = y + height;
		} else {
			index -= topLength;
			out[0] = x;
			out[1] = y + height - thickness - 1 - index;
			out[2] = x + thickness;
			out[3] = y + height - thickness - index;
		}
	}

	/** 每拍在边框内圈闪出三颗小星点。 */
	@Unique
	private void drawDiscoSparkles(MatrixStack matrices, int x, int y, int width, int height,
								   int beat, float pulse) {
		int perimeter = 2 * (width - 2) + 2 * (height - 4);
		int alpha = Math.round(255.0f * pulse);
		if (alpha <= 20) return;
		int[] point = new int[2];
		for (int i = 0; i < 3; i++) {
			discoInnerPoint(point, Math.floorMod(beat * 37 + i * 29, perimeter),
					x, y, width, height);
			int px = point[0];
			int py = point[1];
			fill(matrices, px, py, px + 1, py + 1, (alpha << 24) | 0xFFFFFF);
			int glow = Math.round(alpha * 0.55f);
			fill(matrices, px - 1, py, px + 2, py + 1, (glow << 24) | 0xFFFFFF);
			fill(matrices, px, py - 1, px + 1, py + 2, (glow << 24) | 0xFFFFFF);
		}
	}

	/** 把内圈周长上的序号换算成屏幕坐标。 */
	@Unique
	private static void discoInnerPoint(int[] out, int index, int x, int y, int width, int height) {
		int topLength = width - 2;
		int sideLength = height - 4;
		if (index < topLength) {
			out[0] = x + 1 + index;
			out[1] = y + 1;
		} else if ((index -= topLength) < sideLength) {
			out[0] = x + width - 2;
			out[1] = y + 2 + index;
		} else if ((index -= sideLength) < topLength) {
			out[0] = x + width - 2 - index;
			out[1] = y + height - 2;
		} else {
			index -= topLength;
			out[0] = x + 1;
			out[1] = y + height - 3 - index;
		}
	}

	/** 在霓虹调色板中按连续位置取色。 */
	@Unique
	private static int discoColor(double position, int alpha) {
		double wrapped = position % QUAD_DISCO_COLORS.length;
		if (wrapped < 0) wrapped += QUAD_DISCO_COLORS.length;
		int index = (int) wrapped;
		float fraction = (float) (wrapped - index);
		int from = QUAD_DISCO_COLORS[index];
		int to = QUAD_DISCO_COLORS[(index + 1) % QUAD_DISCO_COLORS.length];
		int red = Math.round(((from >> 16) & 0xFF)
				+ (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * fraction);
		int green = Math.round(((from >> 8) & 0xFF)
				+ (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * fraction);
		int blue = Math.round((from & 0xFF)
				+ ((to & 0xFF) - (from & 0xFF)) * fraction);
		return (alpha << 24) | (red << 16) | (green << 8) | blue;
	}

	// ============= 双行模式（quadHotbar = false） =============

	@Inject(method = "renderHotbar", at = @At("TAIL"))
	private void renderHotbarTailDual(float tickDelta, MatrixStack matrices, CallbackInfo info) {
		if (!DHModConfig.INSTANCE.quadHotbar && DHModConfig.INSTANCE.displayDoubleHotbar && !DHModConfig.INSTANCE.disableMod) {
			int shiftY = 21 + DHModConfig.INSTANCE.shift;
			int y = scaledHeight - 22 - shiftY;
			if (DHModConfig.INSTANCE.reverseBars) {
				y = scaledHeight - 22;
			}

			// Second hotbar row background
			RenderSystem.setShaderTexture(0, WIDGETS_TEXTURE);
			DrawableHelper.drawTexture(matrices,
					scaledWidth / 2 - 91, y,
					0, 0,
					182, 22 - DHModConfig.INSTANCE.renderCrop);

			// Items from extra inventory row
			if (getCameraPlayer() != null) {
				int m = 1;
				for (int n2 = 0; n2 < 9; ++n2) {
					int o = scaledWidth / 2 - 90 + n2 * 20 + 2;
					int p = y + 3;
					this.renderHotbarItem(matrices, o, p, tickDelta, getCameraPlayer(),
							getCameraPlayer().getInventory().getStack(n2 + DHModConfig.INSTANCE.inventoryRow * 9), m++);
				}
			}
		}
	}

	// ============= 快捷栏上方 HUD 位置调整 =============
	/** 快捷栏上方所有 HUD 元素统一上移的像素数；未启用或旁观者模式下为 0。 */
	@Unique
	private int quad$getVerticalOffset() {
		if (DHModConfig.INSTANCE.displayDoubleHotbar && !DHModConfig.INSTANCE.disableMod
				&& getCameraPlayer() != null && !getCameraPlayer().isSpectator()) {
			if (DHModConfig.INSTANCE.quadHotbar) {
				return DHModConfig.INSTANCE.shift + 22;
			}
			return 21 + DHModConfig.INSTANCE.shift;
		}
		return 0;
	}

	@Inject(method = "renderStatusBars", at = @At("HEAD"))
	public void shiftStatusBars(MatrixStack matrices, CallbackInfo info) {
		int offset = quad$getVerticalOffset();
		if (offset > 0) {
			matrices.push();
			matrices.translate(0, -offset, 0);
		}
	}

	@Inject(method = "renderStatusBars", at = @At("RETURN"))
	public void returnStatusBars(MatrixStack matrices, CallbackInfo info) {
		if (quad$getVerticalOffset() > 0) {
			matrices.pop();
		}
	}

	@Inject(method = "renderMountHealth", at = @At("HEAD"))
	public void shiftMountHealth(MatrixStack matrices, CallbackInfo info) {
		int offset = quad$getVerticalOffset();
		if (offset > 0) {
			matrices.push();
			matrices.translate(0, -offset, 0);
		}
	}

	@Inject(method = "renderMountHealth", at = @At("RETURN"))
	public void returnMountHealth(MatrixStack matrices, CallbackInfo info) {
		if (quad$getVerticalOffset() > 0) {
			matrices.pop();
		}
	}

	@Inject(method = "renderMountJumpBar", at = @At("HEAD"))
	public void shiftMountJumpBar(JumpingMount mount, MatrixStack matrices, int x, CallbackInfo info) {
		int offset = quad$getVerticalOffset();
		if (offset > 0) {
			matrices.push();
			matrices.translate(0, -offset, 0);
		}
	}

	@Inject(method = "renderMountJumpBar", at = @At("RETURN"))
	public void returnMountJumpBar(JumpingMount mount, MatrixStack matrices, int x, CallbackInfo info) {
		if (quad$getVerticalOffset() > 0) {
			matrices.pop();
		}
	}

	@Inject(method = "renderExperienceBar", at = @At("HEAD"))
	public void shiftExperienceBar(MatrixStack matrices, int x, CallbackInfo info) {
		int offset = quad$getVerticalOffset();
		if (offset > 0) {
			matrices.push();
			matrices.translate(0, -offset, 0);
		}
	}

	@Inject(method = "renderExperienceBar", at = @At("RETURN"))
	public void returnExperienceBar(MatrixStack matrices, int x, CallbackInfo info) {
		if (quad$getVerticalOffset() > 0) {
			matrices.pop();
		}
	}

	@Inject(method = "render", at = @At("HEAD"))
	public void quad$beginHudFrame(MatrixStack matrices, float tickDelta, CallbackInfo info) {
		HudBounds.beginFrame();
	}

	@Inject(method = "render", at = @At("RETURN"))
	public void quad$endHudFrame(MatrixStack matrices, float tickDelta, CallbackInfo info) {
		HudBounds.endFrame();
	}

	@Inject(method = "renderHeldItemTooltip", at = @At("HEAD"))
	public void shiftHeldItemTooltip(MatrixStack matrices, CallbackInfo info) {
		HudBounds.beginOwner(HudBounds.TOOLTIP_OWNER);
		int offset = quad$getVerticalOffset();
		if (offset > 0) {
			matrices.push();
			matrices.translate(0, -offset, 0);
		}
	}

	@Inject(method = "renderHeldItemTooltip", at = @At("RETURN"))
	public void returnHeldItemTooltip(MatrixStack matrices, CallbackInfo info) {
		if (quad$getVerticalOffset() > 0) {
			matrices.pop();
		}
		HudBounds.endOwner();
	}

	/**
	 * 动作栏文字（overlayMessage）直接画在 render 方法里，其 Y 坐标为
	 * {@code scaledHeight - 68}；把常量 68 增大 offset 即可让文字与背景整体上移。
	 */
	@ModifyConstant(method = "render", constant = @Constant(intValue = 68))
	private int shiftOverlayMessageY(int yOffset) {
		int offset = quad$getVerticalOffset();
		return offset > 0 ? yOffset + offset : yOffset;
	}

}