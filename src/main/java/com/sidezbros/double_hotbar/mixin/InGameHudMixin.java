package com.sidezbros.double_hotbar.mixin;

import com.sidezbros.double_hotbar.DHModConfig;
import com.sidezbros.double_hotbar.DoubleHotbar;
import com.sidezbros.double_hotbar.QuadHotbarAnimation;
import com.sidezbros.double_hotbar.QuadHotbarLayout;
import com.sidezbros.double_hotbar.hud.HudBounds;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.Arm;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.attribute.EntityAttributes;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {

    @Shadow
    private static Identifier HOTBAR_TEXTURE;
    @Shadow
    protected abstract PlayerEntity getCameraPlayer();
	@Shadow 
	private static Identifier HOTBAR_SELECTION_TEXTURE; // 新增
	@Shadow 
	private static Identifier HOTBAR_OFFHAND_LEFT_TEXTURE;
	@Shadow 
	private static Identifier HOTBAR_OFFHAND_RIGHT_TEXTURE;
	@Shadow 
	private static Identifier HOTBAR_ATTACK_INDICATOR_BACKGROUND_TEXTURE;
	@Shadow 
	private static Identifier HOTBAR_ATTACK_INDICATOR_PROGRESS_TEXTURE;
    @Shadow
    protected abstract void renderHotbarItem(DrawContext context, int x, int y, RenderTickCounter tickCounter, PlayerEntity player, ItemStack stack, int seed);

	private boolean reverseShifted = false;

    // ============= 四行模式渲染接管 =============
    @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
    private void onRenderHotbar(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		if (DHModConfig.INSTANCE.displayDoubleHotbar
            && !DHModConfig.INSTANCE.disableMod
            && DHModConfig.INSTANCE.quadHotbar) {
			renderQuadHotbar(context, tickCounter);
			ci.cancel();
		}
	}

	/**
	 * 绘制四重快捷栏：按配置分派到全列两排模式或两主两辅环形模式。
	 */
	private void renderQuadHotbar(DrawContext context, RenderTickCounter tickCounter) {
		PlayerEntity player = getCameraPlayer();
		if (player == null || DHModConfig.INSTANCE.disableMod) return;
		if (DHModConfig.INSTANCE.quadFullColumnMode) {
			renderQuadHotbarFullColumn(context, tickCounter, player);
		} else {
			renderQuadHotbarRing(context, tickCounter, player);
		}
	}

	/**
	 * 绘制两主两辅环形快捷栏：
	 * 下方 0~8、上方 18~26，左右各一个 3×3 的侧边区域（左 27~35、右 9~17）。
	 * 下方 0~8 永远是真实快捷栏，高亮始终在下方。
	 */
	private void renderQuadHotbarRing(DrawContext context, RenderTickCounter tickCounter, PlayerEntity player) {
		MinecraftClient client = MinecraftClient.getInstance();
		Arm offhandArm = player.getMainArm().getOpposite();
		int screenWidth = context.getScaledWindowWidth();
		int screenHeight = context.getScaledWindowHeight();

		float hotbarX = QuadHotbarLayout.getHotbarX(screenWidth);
		float bottomY = QuadHotbarLayout.getBottomY(screenHeight);
		float topY = QuadHotbarLayout.getTopY(screenHeight);
		float sideSize = QuadHotbarLayout.getSideSize();
		float cellSize = QuadHotbarLayout.getSideCellSize();
		float leftSideX = QuadHotbarLayout.getLeftSideX(screenWidth);
		float rightSideX = QuadHotbarLayout.getRightSideX(screenWidth);

		int hotbarXi = Math.round(hotbarX);
		int bottomYi = Math.round(bottomY);
		int topYi = Math.round(topY);

		int highlightSlot = DoubleHotbar.extendedHotbarSlot % 9;
		if (highlightSlot < 0) highlightSlot = 0;

		boolean animating = QuadHotbarAnimation.isActive();
		float animationProgress = animating ? QuadHotbarAnimation.getProgress() : 0.0f;

		// ---- 背景：侧边 3×3 与中间上下两行 ----
		renderSideGridBackground(context, leftSideX, topY, cellSize);
		renderSideGridBackground(context, rightSideX, topY, cellSize);
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE, hotbarXi, topYi, 182, 22);
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE, hotbarXi, bottomYi, 182, 22);

		// ---- 副手槽位背景（放在左右 3×3 区域之外） ----
		ItemStack offhand = player.getOffHandStack();
		int offhandBgX = 0;
		int offhandItemX = 0;
		int offhandBgY = bottomYi - 1;
		if (!offhand.isEmpty()) {
			if (offhandArm == Arm.LEFT) {
				// 副手在左侧：紧贴左侧 3×3 区域的左边缘
				offhandBgX = Math.round(leftSideX) - 29;
				offhandItemX = offhandBgX + 3;
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_OFFHAND_LEFT_TEXTURE,
						offhandBgX, offhandBgY, 29, 24);
			} else {
				// 副手在右侧：紧贴右侧 3×3 区域的右边缘
				offhandBgX = Math.round(rightSideX + sideSize);
				offhandItemX = offhandBgX + 10;
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_OFFHAND_RIGHT_TEXTURE,
						offhandBgX, offhandBgY, 29, 24);
			}
		}

		// ---- 区域外圈彩色边框（颜色是物品组标记） ----
		DHModConfig config = DHModConfig.INSTANCE;
		boolean borderFlights = animating && QuadHotbarAnimation.hasBorderFlights();
		for (int region = 0; region < QuadHotbarAnimation.REGION_COUNT; region++) {
			if (borderFlights && QuadHotbarAnimation.isTargetRegionAnimated(region)) continue;
			QuadHotbarLayout.Rect rect = QuadHotbarLayout.getRegion(region, screenWidth, screenHeight);
			drawRegionBorder(context, rect.x1, rect.y1, rect.x2, rect.y2,
					colorForRegion(config, region));
		}
		if (borderFlights) {
			drawAnimatedRegionBorders(context, animationProgress);
		}

		// 高亮只画在下方真实快捷栏
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_SELECTION_TEXTURE,
				hotbarXi + highlightSlot * 20 - 1, bottomYi - 1, 24, 23);
		drawDiscoSelectionBorder(context,
				hotbarXi + highlightSlot * 20 - 1, bottomYi - 1, 24, 23);

		// ---- 物品 ----
		int seed = 1;
		seed = renderItems(context, tickCounter, player, QuadHotbarLayout.TOP_START,
				hotbarXi, topYi, false, -1, seed);
		seed = renderItems(context, tickCounter, player, QuadHotbarLayout.BOTTOM_START,
				hotbarXi, bottomYi, true, highlightSlot, seed);
		seed = renderSideItems(context, tickCounter, player, leftSideX, topY, cellSize,
				QuadHotbarLayout.LEFT_START, seed);
		seed = renderSideItems(context, tickCounter, player, rightSideX, topY, cellSize,
				QuadHotbarLayout.RIGHT_START, seed);

		if (animating) {
			seed = renderFlyingItems(context, tickCounter, player, seed);
		}

		if (!offhand.isEmpty()) {
			renderHotbarItem(context, offhandItemX, offhandBgY + 4, tickCounter, player, offhand, seed);
		}

		// ---- 攻击指示器（放在左右 3×3 区域之外） ----
		if (client.options.getAttackIndicator().getValue() == AttackIndicator.HOTBAR) {
			float cooldown = player.getAttackCooldownProgress(0.0F);
			if (cooldown < 1.0F) {
				int indicatorX;
				if (offhandArm == Arm.RIGHT) {
					// 左手持械：指示器在最左侧
					indicatorX = Math.round(leftSideX) - 22;
				} else {
					indicatorX = Math.round(rightSideX + sideSize) + 6;
				}
				int indicatorY = bottomYi + 2;
				int progressHeight = (int) (cooldown * 19.0F);
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_ATTACK_INDICATOR_BACKGROUND_TEXTURE,
						indicatorX, indicatorY, 18, 18);
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_ATTACK_INDICATOR_PROGRESS_TEXTURE,
						18, 18,
						0, 18 - progressHeight,
						indicatorX, indicatorY + 18 - progressHeight,
						18, progressHeight);
			}
		}
	}

	/**
	 * 绘制全列两排 2×2 快捷栏（默认模式）：
	 * 左上固定 18~26、右上固定 9~17；下方动态行按 leftIsRealHotbar 显示
	 * 0~8 与 27~35。reverseBars 交换上下两排位置。
	 */
	@Unique
	private void renderQuadHotbarFullColumn(DrawContext context, RenderTickCounter tickCounter,
											PlayerEntity player) {
		MinecraftClient client = MinecraftClient.getInstance();
		DHModConfig config = DHModConfig.INSTANCE;
		Arm offhandArm = player.getMainArm().getOpposite();
		int screenWidth = context.getScaledWindowWidth();
		int screenHeight = context.getScaledWindowHeight();

		int leftX = screenWidth / 2 - QuadHotbarLayout.COLUMN_PITCH;
		int rightX = leftX + QuadHotbarLayout.COLUMN_PITCH;
		int bottomY = screenHeight - 21 - config.shift;
		int topY = bottomY - QuadHotbarLayout.ROW_GAP;
		int realHotbarY = config.reverseBars ? topY : bottomY;
		int extraY = config.reverseBars ? bottomY : topY;

		// 区域索引对应 inventory 组：0=底部动态行，1=右上固定行，2=左上固定行，3=另一底部动态行。
		QuadHotbarLayout.Rect[] regions = QuadHotbarLayout.getRegions(screenWidth, screenHeight);

		int highlightSlot = DoubleHotbar.extendedHotbarSlot % 9;
		if (highlightSlot < 0) highlightSlot = 0;

		boolean animating = QuadHotbarAnimation.isActive();
		float animationProgress = animating ? QuadHotbarAnimation.getProgress() : 0.0f;

		// ---- 四行 182×22 背景 ----
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE, leftX, extraY, 182, 22);
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE, rightX, extraY, 182, 22);
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE, leftX, realHotbarY, 182, 22);
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE, rightX, realHotbarY, 182, 22);

		// ---- 副手槽位背景（放在左右两列外侧，与真实快捷栏行对齐） ----
		ItemStack offhand = player.getOffHandStack();
		int offhandBgX = 0;
		int offhandItemX = 0;
		int offhandBgY = realHotbarY - 1;
		if (!offhand.isEmpty()) {
			if (offhandArm == Arm.LEFT) {
				offhandBgX = leftX - 29;
				offhandItemX = offhandBgX + 3;
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_OFFHAND_LEFT_TEXTURE,
						offhandBgX, offhandBgY, 29, 24);
			} else {
				offhandBgX = rightX + QuadHotbarLayout.ROW_WIDTH;
				offhandItemX = offhandBgX + 10;
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_OFFHAND_RIGHT_TEXTURE,
						offhandBgX, offhandBgY, 29, 24);
			}
		}

		// ---- 四行彩色边框（每行按当前显示的 inventory 组取色；静态/动画分开绘制） ----
		boolean borderFlights = animating && QuadHotbarAnimation.hasBorderFlights();
		for (int region = 0; region < QuadHotbarAnimation.REGION_COUNT; region++) {
			if (borderFlights && QuadHotbarAnimation.isTargetRegionAnimated(region)) continue;
			QuadHotbarLayout.Rect rect = regions[region];
			drawRegionBorder(context, rect.x1, rect.y1, rect.x2, rect.y2,
					colorForRegion(config, region));
		}
		if (borderFlights) {
			drawAnimatedRegionBorders(context, animationProgress);
		}

		// ---- 选中高亮：只画在真实快捷栏所在行（区域 0） ----
		QuadHotbarLayout.Rect realRow = regions[QuadHotbarAnimation.REGION_BOTTOM];
		context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_SELECTION_TEXTURE,
				Math.round(realRow.x1) + highlightSlot * QuadHotbarLayout.SLOT_PITCH - 1,
				Math.round(realRow.y1) - 1, 24, 23);
		drawDiscoSelectionBorder(context,
				Math.round(realRow.x1) + highlightSlot * QuadHotbarLayout.SLOT_PITCH - 1,
				Math.round(realRow.y1) - 1, 24, 23);

		// ---- 四行物品（隐藏动画目标槽，含选中格冷却遮罩） ----
		int seed = 1;
		for (int region = 0; region < QuadHotbarAnimation.REGION_COUNT; region++) {
			QuadHotbarLayout.Rect rect = regions[region];
			seed = renderItems(context, tickCounter, player, region * 9,
					Math.round(rect.x1), Math.round(rect.y1),
					region == QuadHotbarAnimation.REGION_BOTTOM, highlightSlot, seed);
		}

		if (animating) {
			seed = renderFlyingItems(context, tickCounter, player, seed);
		}

		if (!offhand.isEmpty()) {
			renderHotbarItem(context, offhandItemX, offhandBgY + 4, tickCounter, player, offhand, seed);
		}

		// ---- 攻击指示器（放在左右两列外侧，与真实快捷栏行对齐） ----
		if (client.options.getAttackIndicator().getValue() == AttackIndicator.HOTBAR) {
			float cooldown = player.getAttackCooldownProgress(0.0F);
			if (cooldown < 1.0F) {
				int indicatorX;
				if (offhandArm == Arm.RIGHT) {
					// 左手持械：指示器在最左侧
					indicatorX = leftX - 22;
				} else {
					indicatorX = rightX + QuadHotbarLayout.ROW_WIDTH + 6;
				}
				int indicatorY = realHotbarY + 2;
				int progressHeight = (int) (cooldown * 19.0F);
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_ATTACK_INDICATOR_BACKGROUND_TEXTURE,
						indicatorX, indicatorY, 18, 18);
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_ATTACK_INDICATOR_PROGRESS_TEXTURE,
						18, 18,
						0, 18 - progressHeight,
						indicatorX, indicatorY + 18 - progressHeight,
						18, progressHeight);
			}
		}
	}

	/** 区域索引（inventory 组）对应的颜色字段。 */
	@Unique
	private static int colorForRegion(DHModConfig config, int region) {
		switch (region) {
			case QuadHotbarAnimation.REGION_RIGHT:
				return config.quadRightColor;
			case QuadHotbarAnimation.REGION_TOP:
				return config.quadTopColor;
			case QuadHotbarAnimation.REGION_LEFT:
				return config.quadLeftColor;
			case QuadHotbarAnimation.REGION_BOTTOM:
			default:
				return config.quadBottomColor;
		}
	}

	/**
	 * 画一个 3×3 的侧边格子背景。
	 * 1.21.9 的快捷栏是一整张 182×22 精灵，这里按格子次序从精灵里取出对应的
	 * 单个 20×20 格子，再按格子大小缩放绘制，避免压缩整条 9 格快捷栏。
	 */
	@Unique
	private void renderSideGridBackground(DrawContext context, float x, float y, float cellSize) {
		float scale = cellSize / 20.0f;
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int slot = row * 3 + col;
				context.getMatrices().pushMatrix();
				context.getMatrices().translate(x + col * cellSize, y + row * cellSize);
				context.getMatrices().scale(scale, scale);
				context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE,
						182, 22,
						1 + slot * 20, 1,
						0, 0,
						20, 20);
				context.getMatrices().popMatrix();
			}
		}
	}

	/** Draw items for a hotbar row. */
	@Unique
	private int renderItems(DrawContext context, RenderTickCounter tickCounter, PlayerEntity player,
							int startIndex, int x, int y,
							boolean isActiveRow, int highlightSlot, int seed) {
		for (int slot = 0; slot < 9; slot++) {
			// Hotbar rows are inventory row 0/2 = bottom/top region.
			if (QuadHotbarAnimation.isTargetHidden(startIndex / 9, slot)) continue;
			int itemX = x + slot * 20 + 3;
			int itemY = y + 3;
			ItemStack stack = player.getInventory().getStack(startIndex + slot);
			if (!stack.isEmpty()) {
				renderHotbarItem(context, itemX, itemY, tickCounter, player, stack, seed++);
				// 选中格的冷却遮罩
				if (isActiveRow && slot == highlightSlot) {
					MinecraftClient client = MinecraftClient.getInstance();
					if (client.options.getAttackIndicator().getValue() == AttackIndicator.HOTBAR) {
						float cooldown = player.getItemCooldownManager().getCooldownProgress(
								stack, tickCounter.getDynamicDeltaTicks());
						if (cooldown > 0.0F) {
							int coverHeight = (int) (16 * cooldown);
							int top = itemY + 16 - coverHeight;
							context.fill(itemX, top, itemX + 16, itemY + 16, 0x80FFFFFF);
						}
					}
				}
			}
		}
		return seed;
	}

	/** Draws items for one 3x3 side region, scaled down together with its slots. */
	@Unique
	private int renderSideItems(DrawContext context, RenderTickCounter tickCounter, PlayerEntity player,
								float x, float y, float cellSize, int startIndex, int seed) {
		float scale = cellSize / 20.0f;
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int slot = row * 3 + col;
				if (QuadHotbarAnimation.isTargetHidden(startIndex / 9, slot)) continue;
				ItemStack stack = player.getInventory().getStack(startIndex + slot);
				if (!stack.isEmpty()) {
					context.getMatrices().pushMatrix();
					context.getMatrices().translate(x + col * cellSize, y + row * cellSize);
					context.getMatrices().scale(scale, scale);
					renderHotbarItem(context, 3, 3, tickCounter, player, stack, seed++);
					context.getMatrices().popMatrix();
				}
			}
		}
		return seed;
	}

	/** Renders all items that are currently travelling between two regions. */
	@Unique
	private int renderFlyingItems(DrawContext context, RenderTickCounter tickCounter,
								  PlayerEntity player, int seed) {
		float progress = QuadHotbarAnimation.getProgress();
		for (QuadHotbarAnimation.ItemFlight flight : QuadHotbarAnimation.getItemFlights()) {
			if (flight.stack.isEmpty()) continue;

			// 坐标、缩放均使用动画开始时快照的旧/新布局值
			float x = lerp(progress, flight.fromX, flight.toX);
			float y = lerp(progress, flight.fromY, flight.toY);
			float scale = lerp(progress, flight.fromScale, flight.toScale);

			context.getMatrices().pushMatrix();
			context.getMatrices().translate(x, y);
			context.getMatrices().scale(scale, scale);
			renderHotbarItem(context, 3, 3, tickCounter, player, flight.stack, seed++);
			context.getMatrices().popMatrix();
		}
		return seed;
	}

	/** Draws the coloured frames that are currently travelling from source to target. */
	@Unique
	private void drawAnimatedRegionBorders(DrawContext context, float progress) {
		int alpha = QuadHotbarAnimation.getBorderAlpha();
		for (QuadHotbarAnimation.BorderFlight flight : QuadHotbarAnimation.getBorderFlights()) {
			QuadHotbarLayout.Rect from = flight.fromRect;
			QuadHotbarLayout.Rect to = flight.toRect;
			drawRegionBorder(context,
					lerp(progress, from.x1, to.x1),
					lerp(progress, from.y1, to.y1),
					lerp(progress, from.x2, to.x2),
					lerp(progress, from.y2, to.y2),
					flight.rgb, alpha);
		}
	}

	@Unique
	private static float lerp(float progress, float start, float end) {
		return start + (end - start) * progress;
	}

	/** Draws a 2px translucent frame just inside the outer edge of a region. */
	@Unique
	private void drawRegionBorder(DrawContext context, float x1, float y1, float x2, float y2, int rgb) {
		drawRegionBorder(context, x1, y1, x2, y2, rgb, 0xB0);
	}

	@Unique
	private void drawRegionBorder(DrawContext context, float x1, float y1, float x2, float y2,
								  int rgb, int alpha) {
		int color = ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
		int ix1 = Math.round(x1);
		int iy1 = Math.round(y1);
		int ix2 = Math.round(x2);
		int iy2 = Math.round(y2);
		if (ix2 <= ix1 || iy2 <= iy1) return;
		context.fill(ix1, iy1, ix2, iy1 + 2, color);
		context.fill(ix1, iy2 - 2, ix2, iy2, color);
		context.fill(ix1, iy1 + 2, ix1 + 2, iy2 - 2, color);
		context.fill(ix2 - 2, iy1 + 2, ix2, iy2 - 2, color);
	}

	/** 蹦迪灯效调色板：高饱和霓虹色，按节拍沿选中框平滑流动。 */
	@Unique
	private static final int[] QUAD_DISCO_COLORS = {
			0xFF2BD6, 0x2BFFEA, 0xE7FF2B, 0xFF7A2B, 0xB72BFF, 0x2BFF5E
	};

	/**
	 * 在选中槽位的高亮贴图上叠加一圈平滑流动的霓虹边框，带逆时针转动的
	 * 霓虹色块、节拍白闪与星点。坐标与尺寸必须与当前版本的原版选中贴图
	 * 完全一致（1.21.9 为 24x23）。
	 */
	@Unique
	private void drawDiscoSelectionBorder(DrawContext context, int x, int y, int width, int height) {
		if (!DHModConfig.INSTANCE.quadDiscoSelection) return;
		double seconds = System.nanoTime() / 1_000_000_000.0;
		// 1.6~4.0 拍/秒：慢拍也保持推进力，快拍更密集。
		double phase = 2.8 * seconds + (1.2 / 0.9) * (1.0 - Math.cos(seconds * 0.9));
		int beat = (int) Math.floor(phase);
		float pulse = (float) Math.pow(1.0 - (phase - beat), 4.0);
		int alpha = 200 + Math.round(55.0f * pulse);

		// 平滑流动的霓虹底层，避免一格一格的色块。
		drawDiscoFrame(context, x, y, width, height, phase, alpha);
		// 节拍重击时整圈压上一层白光，形成明显的闪光。
		int flash = Math.round(100.0f * pulse);
		if (flash > 0) {
			drawDiscoFlash(context, x, y, width, height, flash);
		}
		// 沿边框逆时针移动的霓虹色块带。
		drawDiscoBlocks(context, x, y, width, height, phase);
		// 每拍闪出几颗小星点。
		drawDiscoSparkles(context, x, y, width, height, beat, pulse);
	}

	/** 2px 厚的平滑霓虹边框，颜色沿周长连续插值。 */
	@Unique
	private void drawDiscoFrame(DrawContext context, int x, int y, int width, int height,
								double phase, int alpha) {
		int perimeter = 2 * (width + height) - 4;
		double colorOffset = phase * 0.25;
		int step = 2;
		// 上边：左 -> 右
		for (int i = 0; i < width; i += step) {
			int end = Math.min(i + step, width);
			context.fill(x + i, y, x + end, y + 2,
					discoColor(colorOffset + i * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
		// 右边：上 -> 下
		for (int i = 0; i < height - 4; i += step) {
			int end = Math.min(i + step, height - 4);
			context.fill(x + width - 2, y + 2 + i, x + width, y + 2 + end,
					discoColor(colorOffset + (width + i) * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
		// 下边：右 -> 左
		for (int i = 0; i < width; i += step) {
			int start = Math.max(width - i - step, 0);
			context.fill(x + start, y + height - 2, x + width - i, y + height,
					discoColor(colorOffset + (width + height - 4 + i) * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
		// 左边：下 -> 上
		for (int i = 0; i < height - 4; i += step) {
			int start = Math.max(height - 4 - i - step, 0);
			context.fill(x, y + 2 + start, x + 2, y + 2 + height - 4 - i,
					discoColor(colorOffset + (2 * width + height - 4 + i) * QUAD_DISCO_COLORS.length / perimeter, alpha));
		}
	}

	/** 节拍瞬间的白色闪光，只覆盖 2px 边框。 */
	@Unique
	private void drawDiscoFlash(DrawContext context, int x, int y, int width, int height, int alpha) {
		int color = (alpha << 24) | 0xFFFFFF;
		context.fill(x, y, x + width, y + 2, color);
		context.fill(x, y + height - 2, x + width, y + height, color);
		context.fill(x, y + 2, x + 2, y + height - 2, color);
		context.fill(x + width - 2, y + 2, x + width, y + height - 2, color);
	}

	/** 沿边框逆时针移动的霓虹色块带，转速与原白点高光一致（0.7 圈/拍）。 */
	@Unique
	private void drawDiscoBlocks(DrawContext context, int x, int y, int width, int height,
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
			context.fill(rect[0], rect[1], rect[2], rect[3], 0xFF000000 | rgb);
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
	private void drawDiscoSparkles(DrawContext context, int x, int y, int width, int height,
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
			context.fill(px, py, px + 1, py + 1, (alpha << 24) | 0xFFFFFF);
			int glow = Math.round(alpha * 0.55f);
			context.fill(px - 1, py, px + 2, py + 1, (glow << 24) | 0xFFFFFF);
			context.fill(px, py - 1, px + 1, py + 2, (glow << 24) | 0xFFFFFF);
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

    // ============= 快捷栏上方 HUD 位置调整与冲突检测 =============
	@Inject(method = "render", at = @At("HEAD"))
	private void quad$beginHudFrame(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		HudBounds.beginFrame();
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void quad$endHudFrame(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		HudBounds.endFrame();
	}

	@Inject(method = "renderHeldItemTooltip", at = @At("HEAD"))
	private void quad$beginTooltipCapture(DrawContext context, CallbackInfo ci) {
		HudBounds.beginOwner(HudBounds.TOOLTIP_OWNER);
	}

	@Inject(method = "renderHeldItemTooltip", at = @At("RETURN"))
	private void quad$endTooltipCapture(DrawContext context, CallbackInfo ci) {
		HudBounds.endOwner();
	}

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

    @Inject(method = "renderMainHud", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;hasStatusBars()Z"))
	public void shiftStatusBars(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info) {
		int offset = quad$getVerticalOffset();
		if (offset > 0) {
			// 快捷栏向上移动了 shift 像素，同时快捷栏本身增高了 22 像素（多出一行），
			// 所以状态栏、经验条/坐骑条、物品名称提示必须整体上移 shift + 22。
			context.getMatrices().translate(0, -offset);
		}
	}

    @Inject(method = "renderMainHud", at = @At("TAIL"))
	public void returnStatusBars(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info) {
		int offset = quad$getVerticalOffset();
		if (offset > 0) {
			context.getMatrices().translate(0, offset);
		}
	}

	/**
	 * 动作栏文字在 renderMainHud 之外单独绘制，其 Y 坐标为
	 * {@code scaledHeight - 68}；把常量 68 增大 offset 即可让文字与背景整体上移，
	 * 避免与已经上移的状态栏重叠。
	 */
	@ModifyConstant(method = "renderOverlayMessage", constant = @Constant(intValue = 68))
	private int quad$shiftOverlayMessageY(int yOffset) {
		int offset = quad$getVerticalOffset();
		return offset > 0 ? yOffset + offset : yOffset;
	}

	// ==================== 双行模式渲染（quadHotbar = false 时工作） ====================

	@Inject(method = "renderHotbar", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V", ordinal = 0))
	private void renderHotbarFrame(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info) {
		if (!DHModConfig.INSTANCE.quadHotbar && DHModConfig.INSTANCE.displayDoubleHotbar && !DHModConfig.INSTANCE.disableMod) {
			int shiftY = 21 + DHModConfig.INSTANCE.shift;
			int y = context.getScaledWindowHeight() - 22 - shiftY;
			context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR_TEXTURE,
					context.getScaledWindowWidth() / 2 - 91,
					y,
					182, 22 - DHModConfig.INSTANCE.renderCrop);
		}
	}

	@Inject(method = "renderHotbar", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V", ordinal = 1))
	private void shiftHotbarSelector(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info) {
		if (!DHModConfig.INSTANCE.quadHotbar && DHModConfig.INSTANCE.displayDoubleHotbar
				&& DHModConfig.INSTANCE.reverseBars && !DHModConfig.INSTANCE.disableMod) {
			context.getMatrices().translate(0, -21);
		}
	}

	@Inject(method = "renderHotbar", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/item/ItemStack;isEmpty()Z", ordinal = 0))
	private void returnHotbarSelector(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info) {
		if (!DHModConfig.INSTANCE.quadHotbar && DHModConfig.INSTANCE.displayDoubleHotbar
				&& DHModConfig.INSTANCE.reverseBars && !DHModConfig.INSTANCE.disableMod) {
			context.getMatrices().translate(0, 21);
		}
	}

	@Inject(method = "renderHotbar", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/DrawContext;getScaledWindowHeight()I", ordinal = 4))
	private void shiftHotbarItems(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info) {
		if (!DHModConfig.INSTANCE.quadHotbar && DHModConfig.INSTANCE.displayDoubleHotbar
				&& DHModConfig.INSTANCE.reverseBars && !DHModConfig.INSTANCE.disableMod && !reverseShifted) {
			context.getMatrices().translate(0, -21);
			reverseShifted = true;
		}
	}

	@Inject(method = "renderHotbar", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/item/ItemStack;isEmpty()Z", ordinal = 1))
	private void renderHotbarItems(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info) {
		if (!DHModConfig.INSTANCE.quadHotbar && DHModConfig.INSTANCE.displayDoubleHotbar && !DHModConfig.INSTANCE.disableMod) {
			int shiftY = 21 + DHModConfig.INSTANCE.shift;
			// 临时恢复矩阵：画底部物品时禁用上移
			if (DHModConfig.INSTANCE.reverseBars) {
				context.getMatrices().translate(0, shiftY);
			}
			if (getCameraPlayer() != null) {
				int m = 1;
				for (int n2 = 0; n2 < 9; ++n2) {
					int o = context.getScaledWindowWidth() / 2 - 90 + n2 * 20 + 2;
					int p = context.getScaledWindowHeight() - 19 - (DHModConfig.INSTANCE.reverseBars ? 0 : shiftY);
					this.renderHotbarItem(context, o, p, tickCounter, getCameraPlayer(),
							getCameraPlayer().getInventory().getMainStacks().get(n2 + DHModConfig.INSTANCE.inventoryRow * 9), m++);
				}
			}
			if (DHModConfig.INSTANCE.reverseBars) {
				reverseShifted = false;
			}
		}
	}

	//------------------额外功能：修复原版MC状态栏工具提示有时可能和血条或护甲值重合的BUG-------------------------------------
	
	// 手持物品名称最大上移量：tooltip 顶部距离状态栏底部最多向上多少像素

	@ModifyArg(method = "renderHeldItemTooltip",
		at = @At(value = "INVOKE",
				target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithBackground(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIII)V"),
		index = 3)
	private int fixTooltipYForStatusBars(int originalY) {
		if (DHModConfig.INSTANCE.disableMod) return originalY;
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.interactionManager == null) return originalY;
		if (!client.interactionManager.hasStatusBars()) return originalY;

		PlayerEntity player = client.player;
		int scaledHeight = client.getWindow().getScaledHeight();

		// 状态栏底部 Y 坐标（生命值底部，原版 baseY）
		int barBottomY = scaledHeight - 39;

		// 计算生命值 + 吸收值所占行数
		float maxHealth = (float) player.getAttributeValue(EntityAttributes.MAX_HEALTH);
		float absorption = player.getAbsorptionAmount();
		int healthRows = MathHelper.ceil((maxHealth + absorption) / 2.0F / 10.0F);
		int lineHeight = Math.max(10 - (healthRows - 2), 3);
		int healthTop = barBottomY - (healthRows - 1) * lineHeight;

		// 护甲条在生命值上方
		int armor = player.getArmor();
		int statusTop = (armor > 0) ? (healthTop - 10) : healthTop;

		int tooltipBottom = originalY + 9; // 原始 tooltip 底部
		if (tooltipBottom > statusTop) {
			// 紧贴状态栏上方
			int newY = statusTop - 9 - 2;
			// 限制：不能比 (状态栏底部 - MAX_OFFSET) 更靠上
			int minY = barBottomY - DHModConfig.INSTANCE.tooltipOffset;
			if (newY < minY) {
				newY = minY;
			}
			return newY;
		}
		return originalY;
	}
}