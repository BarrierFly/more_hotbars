package com.sidezbros.double_hotbar;

/**
 * Shared geometry for the quad hotbar.
 *
 * <p>Two display modes are supported and selected by
 * {@link DHModConfig#quadFullColumnMode}:</p>
 *
 * <ul>
 *   <li><b>Full-column two-row mode (default)</b>: four complete 9-slot rows in
 *   a centred 2×2 grid. The top row is fixed (18..26 top-left, 9..17 top-right)
 *   while the bottom row is dynamic (0..8 and 27..35 swap sides depending on
 *   {@link DoubleHotbar#leftIsRealHotbar}).</li>
 *   <li><b>Ring mode</b>: the bottom row is always the real hotbar (0..8), the
 *   top row is 18..26 and the remaining rows are 3×3 grids on the left (27..35)
 *   and right (9..17).</li>
 * </ul>
 *
 * <p>Region indices always follow inventory groups: 0 = bottom (0..8),
 * 1 = right (9..17), 2 = top (18..26), 3 = left (27..35). All coordinates are
 * GUI-scaled screen pixels.</p>
 */
public final class QuadHotbarLayout {
    public static final int ROW_WIDTH = 182;
    public static final int ROW_HEIGHT = 22;
    public static final int SLOT_PITCH = 20;
    /** Distance between the top edge of the top row and the top edge of the bottom row. */
    public static final int ROW_GAP = 21;
    /** Horizontal distance between the two columns in full-column mode. */
    public static final int COLUMN_PITCH = 181;

    public static final int BOTTOM_START = 0;
    public static final int RIGHT_START = 9;
    public static final int TOP_START = 18;
    public static final int LEFT_START = 27;

    private QuadHotbarLayout() {
    }

    public static boolean isActive() {
        DHModConfig config = DHModConfig.INSTANCE;
        if (config == null || !config.displayDoubleHotbar || config.disableMod || !config.quadHotbar) {
            return false;
        }
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        return client.player != null && !client.player.isSpectator() && !client.options.hudHidden;
    }

    public static boolean isFullColumnMode() {
        DHModConfig config = DHModConfig.INSTANCE;
        return config != null && config.quadFullColumnMode;
    }

    /**
     * Vertical offset (in GUI-scaled pixels) applied to vanilla HUD elements above the
     * extra hotbar rows. Returns 0 when extra hotbars are disabled, the player is a
     * spectator, or the HUD is hidden.
     */
    public static int getHudVerticalOffset() {
        DHModConfig config = DHModConfig.INSTANCE;
        if (config == null || !config.displayDoubleHotbar || config.disableMod) {
            return 0;
        }
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (client == null || client.player == null || client.player.isSpectator() || client.options.hudHidden) {
            return 0;
        }
        return config.quadHotbar ? config.shift + 22 : config.shift + 21;
    }

    /**
     * Returns how far a HUD rectangle has to move upwards so that it sits above the
     * hotbar rows without colliding with them. Conflicting elements move by the same
     * offset as vanilla status bars so their relative layout stays intact; elements
     * already clear of the hotbar (or full-screen overlays) return 0.
     */
    public static float getForeignHudConflictShift(float x1, float y1, float x2, float y2) {
        int offset = getHudVerticalOffset();
        if (offset <= 0 || x1 >= x2 || y1 >= y2) {
            return 0.0f;
        }

        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        int scaledWidth = client.getWindow().getScaledWidth();
        int scaledHeight = client.getWindow().getScaledHeight();

        // Do not move full-screen overlays/vignettes as a whole.
        if ((x2 - x1) >= scaledWidth * 0.85f && (y2 - y1) >= scaledHeight * 0.85f) {
            return 0.0f;
        }

        float shift = 0.0f;
        if (DHModConfig.INSTANCE.quadHotbar) {
            boolean intersects = false;
            for (Rect region : getRegions(scaledWidth, scaledHeight)) {
                if (region.intersects(x1, y1, x2, y2)) {
                    intersects = true;
                    break;
                }
            }
            if (intersects) {
                shift = Math.max(offset, y2 - getTopY(scaledHeight));
            }
        } else {
            float hotbarX = getHotbarX(scaledWidth);
            float topY = getTopY(scaledHeight);
            boolean intersects = x1 < hotbarX + ROW_WIDTH && x2 > hotbarX
                    && y1 < scaledHeight && y2 > topY;
            if (intersects) {
                shift = Math.max(offset, y2 - topY);
            }
        }

        return shift;
    }

    public static float getHotbarX(int scaledWidth) {
        // Match vanilla's integer centring (scaledWidth / 2 - 91).
        return scaledWidth / 2 - ROW_WIDTH / 2;
    }

    /** Left column X of the full-column 2×2 layout. */
    public static float getFullLeftX(int scaledWidth) {
        return scaledWidth / 2 - COLUMN_PITCH;
    }

    /** Right column X of the full-column 2×2 layout. */
    public static float getFullRightX(int scaledWidth) {
        return getFullLeftX(scaledWidth) + COLUMN_PITCH;
    }

    public static float getBottomY(int scaledHeight) {
        DHModConfig config = DHModConfig.INSTANCE;
        int shift = config == null ? 0 : config.shift;
        if (config != null && config.quadFullColumnMode) {
            // Historical full-column layout: bottom row top edge at height - 21 - shift.
            return scaledHeight - 21.0f - shift;
        }
        // 与原版快捷栏底边对齐（原版背景 y = height - 22），保证整个区域（含 2px 边框）不越界。
        return scaledHeight - 22.0f - shift;
    }

    public static float getTopY(int scaledHeight) {
        return getBottomY(scaledHeight) - ROW_GAP;
    }

    /** Total height of a side 3x3 grid (and therefore its width, since the grid is square). */
    public static float getSideSize() {
        return ROW_HEIGHT + ROW_GAP;
    }

    public static float getSideCellSize() {
        return getSideSize() / 3.0f;
    }

    public static float getLeftSideX(int scaledWidth) {
        return getHotbarX(scaledWidth) - getSideSize();
    }

    public static float getRightSideX(int scaledWidth) {
        return getHotbarX(scaledWidth) + ROW_WIDTH;
    }

    /**
     * Returns the outer rectangles of the four displayed regions, in the order
     * bottom, right, top, left (matching inventory groups 0..8, 9..17, 18..26, 27..35).
     */
    public static Rect[] getRegions(int scaledWidth, int scaledHeight) {
        DHModConfig config = DHModConfig.INSTANCE;
        boolean full = config != null && config.quadFullColumnMode;
        int shift = config == null ? 0 : config.shift;
        boolean reverse = config != null && config.reverseBars;
        return computeRegions(scaledWidth, scaledHeight, full, DoubleHotbar.leftIsRealHotbar,
                shift, reverse);
    }

    /**
     * Returns the outer rectangle of one region. Region indices match the
     * order of {@link #getRegions(int, int)}: bottom, right, top, left.
     */
    public static Rect getRegion(int region, int scaledWidth, int scaledHeight) {
        Rect[] regions = getRegions(scaledWidth, scaledHeight);
        if (region < 0 || region >= regions.length) {
            region = 0;
        }
        return regions[region];
    }

    /** X coordinate of the top-left corner of a slot cell (region order bottom, right, top, left). */
    public static float getSlotCellX(int region, int slot, int scaledWidth) {
        DHModConfig config = DHModConfig.INSTANCE;
        if (config != null && config.quadFullColumnMode) {
            float leftX = getFullLeftX(scaledWidth);
            float rightX = getFullRightX(scaledWidth);
            boolean leftIsReal = DoubleHotbar.leftIsRealHotbar;
            float rowX;
            switch (region) {
                case 1:
                    rowX = rightX;
                    break;
                case 2:
                    rowX = leftX;
                    break;
                case 3:
                    rowX = leftIsReal ? rightX : leftX;
                    break;
                case 0:
                default:
                    rowX = leftIsReal ? leftX : rightX;
                    break;
            }
            return rowX + slot * SLOT_PITCH;
        }
        if (region == 1 || region == 3) {
            float sideX = region == 1 ? getRightSideX(scaledWidth) : getLeftSideX(scaledWidth);
            return sideX + (slot % 3) * getSideCellSize();
        }
        return getHotbarX(scaledWidth) + slot * SLOT_PITCH;
    }

    /** Y coordinate of the top-left corner of a slot cell (region order bottom, right, top, left). */
    public static float getSlotCellY(int region, int slot, int scaledHeight) {
        DHModConfig config = DHModConfig.INSTANCE;
        if (config != null && config.quadFullColumnMode) {
            float bottomY = scaledHeight - 21.0f - config.shift;
            float topY = bottomY - ROW_GAP;
            boolean reverse = config.reverseBars;
            float realY = reverse ? topY : bottomY;
            float extraY = reverse ? bottomY : topY;
            return (region == 0 || region == 3) ? realY : extraY;
        }
        if (region == 1 || region == 3) {
            return getTopY(scaledHeight) + (slot / 3) * getSideCellSize();
        }
        return region == 2 ? getTopY(scaledHeight) : getBottomY(scaledHeight);
    }

    /** Scale applied to a 20x20 slot cell in a region (side regions are scaled down). */
    public static float getSlotScale(int region) {
        DHModConfig config = DHModConfig.INSTANCE;
        if (config != null && config.quadFullColumnMode) {
            return 1.0f;
        }
        return (region == 1 || region == 3) ? getSideCellSize() / 20.0f : 1.0f;
    }

    /**
     * Freezes the geometry of the current layout state so that animations keep
     * using the coordinates that were valid when they started.
     */
    public static LayoutSnapshot captureSnapshot(int scaledWidth, int scaledHeight) {
        DHModConfig config = DHModConfig.INSTANCE;
        boolean full = config != null && config.quadFullColumnMode;
        int shift = config == null ? 0 : config.shift;
        boolean reverse = config != null && config.reverseBars;
        return new LayoutSnapshot(scaledWidth, scaledHeight, full, DoubleHotbar.leftIsRealHotbar,
                shift, reverse);
    }

    private static Rect[] computeRegions(int scaledWidth, int scaledHeight, boolean fullColumnMode,
                                         boolean leftIsRealHotbar, int shift, boolean reverseBars) {
        Rect[] regions = new Rect[4];
        if (fullColumnMode) {
            float leftX = getFullLeftX(scaledWidth);
            float rightX = getFullRightX(scaledWidth);
            float bottomY = scaledHeight - 21.0f - shift;
            float topY = bottomY - ROW_GAP;
            float realY = reverseBars ? topY : bottomY;
            float extraY = reverseBars ? bottomY : topY;

            float bottomLeftX = leftIsRealHotbar ? leftX : rightX;
            float bottomRightX = leftIsRealHotbar ? rightX : leftX;
            regions[0] = new Rect(bottomLeftX, realY, bottomLeftX + ROW_WIDTH, realY + ROW_HEIGHT);
            regions[1] = new Rect(rightX, extraY, rightX + ROW_WIDTH, extraY + ROW_HEIGHT);
            regions[2] = new Rect(leftX, extraY, leftX + ROW_WIDTH, extraY + ROW_HEIGHT);
            regions[3] = new Rect(bottomRightX, realY, bottomRightX + ROW_WIDTH, realY + ROW_HEIGHT);
            return regions;
        }

        float hotbarX = getHotbarX(scaledWidth);
        float bottomY = scaledHeight - 22.0f - shift;
        float topY = bottomY - ROW_GAP;
        float sideSize = getSideSize();

        regions[0] = new Rect(hotbarX, bottomY, hotbarX + ROW_WIDTH, bottomY + ROW_HEIGHT);
        regions[1] = new Rect(getRightSideX(scaledWidth), topY,
                getRightSideX(scaledWidth) + sideSize, topY + sideSize);
        regions[2] = new Rect(hotbarX, topY, hotbarX + ROW_WIDTH, topY + ROW_HEIGHT);
        regions[3] = new Rect(getLeftSideX(scaledWidth), topY,
                getLeftSideX(scaledWidth) + sideSize, topY + sideSize);
        return regions;
    }

    /**
     * Returns how far a rectangle has to move upwards so that it no longer
     * intersects any quad hotbar region.
     */
    public static float getAvoidShift(float x1, float y1, float x2, float y2) {
        if (!isActive() || x1 >= x2 || y1 >= y2) {
            return 0.0f;
        }

        MinecraftFacade facade = new MinecraftFacade();
        Rect[] regions = getRegions(facade.scaledWidth(), facade.scaledHeight());
        float highestTop = Float.MAX_VALUE;
        for (Rect region : regions) {
            if (region.intersects(x1, y1, x2, y2)) {
                highestTop = Math.min(highestTop, region.y1);
            }
        }
        if (highestTop == Float.MAX_VALUE) {
            return 0.0f;
        }
        return Math.max(0.0f, y2 - highestTop);
    }

    /** Tiny wrapper so the layout class does not need a Minecraft import. */
    private static final class MinecraftFacade {
        int scaledWidth() {
            return net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaledWidth();
        }

        int scaledHeight() {
            return net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaledHeight();
        }
    }

    /**
     * Frozen geometry of one layout state. Region indices follow inventory groups
     * (0 = bottom, 1 = right, 2 = top, 3 = left); slot cells are resolved using the
     * mode and {@code leftIsRealHotbar} state captured at creation time.
     */
    public static final class LayoutSnapshot {
        private final boolean fullColumnMode;
        private final boolean leftIsRealHotbar;
        private final Rect[] regions;

        private LayoutSnapshot(int scaledWidth, int scaledHeight, boolean fullColumnMode,
                               boolean leftIsRealHotbar, int shift, boolean reverseBars) {
            this.fullColumnMode = fullColumnMode;
            this.leftIsRealHotbar = leftIsRealHotbar;
            this.regions = computeRegions(scaledWidth, scaledHeight, fullColumnMode,
                    leftIsRealHotbar, shift, reverseBars);
        }

        public boolean isFullColumnMode() {
            return fullColumnMode;
        }

        public boolean isLeftIsRealHotbar() {
            return leftIsRealHotbar;
        }

        public Rect getRegion(int region) {
            if (region < 0 || region >= regions.length) {
                region = 0;
            }
            return regions[region];
        }

        public float getSlotCellX(int region, int slot) {
            if (!fullColumnMode && (region == 1 || region == 3)) {
                return regions[region].x1 + (slot % 3) * getSideCellSize();
            }
            return regions[region].x1 + slot * SLOT_PITCH;
        }

        public float getSlotCellY(int region, int slot) {
            if (!fullColumnMode && (region == 1 || region == 3)) {
                return regions[region].y1 + (slot / 3) * getSideCellSize();
            }
            return regions[region].y1;
        }

        public float getSlotScale(int region) {
            if (!fullColumnMode && (region == 1 || region == 3)) {
                return getSideCellSize() / 20.0f;
            }
            return 1.0f;
        }
    }

    public static final class Rect {
        public final float x1;
        public final float y1;
        public final float x2;
        public final float y2;

        public Rect(float x1, float y1, float x2, float y2) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }

        public boolean intersects(float otherX1, float otherY1, float otherX2, float otherY2) {
            return otherX1 < x2 && otherX2 > x1 && otherY1 < y2 && otherY2 > y1;
        }
    }
}
