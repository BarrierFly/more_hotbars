package com.sidezbros.double_hotbar;

/**
 * Shared geometry for the quad hotbar.
 *
 * <p>Two display modes are supported:</p>
 * <ul>
 *   <li>full-column two-row mode ({@code quadFullColumnMode = true}, default):
 *       four complete 9-slot rows arranged as a centred 2x2 grid;</li>
 *   <li>ring mode ({@code quadFullColumnMode = false}): the bottom row is the real
 *       hotbar (inventory slots 0..8), the top row is centred above it (18..26) and the
 *       two remaining inventory rows are 3x3 grids on the left (27..35) and right (9..17).</li>
 * </ul>
 *
 * <p>Region indices always refer to inventory groups:
 * 0 = BOTTOM (0..8), 1 = RIGHT (9..17), 2 = TOP (18..26), 3 = LEFT (27..35).
 * All coordinates are GUI-scaled screen pixels.</p>
 */
public final class QuadHotbarLayout {
    public static final int ROW_WIDTH = 182;
    public static final int ROW_HEIGHT = 22;
    public static final int SLOT_PITCH = 20;
    /** Distance between the top edge of the top row and the top edge of the bottom row. */
    public static final int ROW_GAP = 21;
    /** Horizontal distance between the left column's left edge and the right column's left edge. */
    public static final int FULL_COLUMN_SPACING = 181;

    public static final int BOTTOM_START = 0;
    public static final int RIGHT_START = 9;
    public static final int TOP_START = 18;
    public static final int LEFT_START = 27;

    public static final int REGION_COUNT = 4;
    public static final int SLOTS_PER_REGION = 9;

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

    /** Whether the quad hotbar currently uses the full-column two-row layout. */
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

    /** Left edge of the left column in full-column two-row mode. */
    public static float getFullLeftX(int scaledWidth) {
        return scaledWidth / 2 - FULL_COLUMN_SPACING;
    }

    /** Left edge of the right column in full-column two-row mode. */
    public static float getFullRightX(int scaledWidth) {
        return getFullLeftX(scaledWidth) + FULL_COLUMN_SPACING;
    }

    public static float getBottomY(int scaledHeight) {
        DHModConfig config = DHModConfig.INSTANCE;
        int shift = config == null ? 0 : config.shift;
        if (config != null && config.quadFullColumnMode) {
            // Historical full-column layout: bottomY = scaledHeight - 21 - shift.
            return scaledHeight - 21.0f - shift;
        }
        // 与原版快捷栏底边对齐（原版背景 y = height - 22），保证整个区域（含 2px 边框）不越界。
        return scaledHeight - 22.0f - shift;
    }

    public static float getTopY(int scaledHeight) {
        return getBottomY(scaledHeight) - ROW_GAP;
    }

    /** Y coordinate of the real-hotbar row in full-column two-row mode. */
    public static float getFullRealHotbarY(int scaledHeight) {
        boolean reverse = DHModConfig.INSTANCE != null && DHModConfig.INSTANCE.reverseBars;
        return reverse ? getTopY(scaledHeight) : getBottomY(scaledHeight);
    }

    /** Y coordinate of the fixed extra row (inventory 18..26 / 9..17) in full-column mode. */
    public static float getFullExtraRowY(int scaledHeight) {
        boolean reverse = DHModConfig.INSTANCE != null && DHModConfig.INSTANCE.reverseBars;
        return reverse ? getBottomY(scaledHeight) : getTopY(scaledHeight);
    }

    /** X coordinate of an inventory region's row in full-column two-row mode. */
    private static float getFullRegionX(int region, int scaledWidth) {
        boolean leftReal = DoubleHotbar.leftIsRealHotbar;
        float leftX = getFullLeftX(scaledWidth);
        float rightX = getFullRightX(scaledWidth);
        switch (region) {
            case 0: // BOTTOM (0..8) is on the dynamic real-hotbar row
                return leftReal ? leftX : rightX;
            case 3: // LEFT (27..35) shares the dynamic row
                return leftReal ? rightX : leftX;
            case 2: // TOP (18..26) is fixed on the extra row, left column
                return leftX;
            case 1: // RIGHT (9..17) is fixed on the extra row, right column
            default:
                return rightX;
        }
    }

    /** Y coordinate of an inventory region's row in full-column two-row mode. */
    private static float getFullRegionY(int region, int scaledHeight) {
        if (region == 0 || region == 3) {
            return getFullRealHotbarY(scaledHeight);
        }
        return getFullExtraRowY(scaledHeight);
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
     * Returns the outer rectangles of the four displayed inventory regions, in the order
     * bottom, right, top, left.
     */
    public static Rect[] getRegions(int scaledWidth, int scaledHeight) {
        Rect[] regions = new Rect[REGION_COUNT];
        for (int region = 0; region < REGION_COUNT; region++) {
            regions[region] = getRegion(region, scaledWidth, scaledHeight);
        }
        return regions;
    }

    /**
     * Returns the outer rectangle of one inventory region. Region indices match the
     * order bottom (0..8), right (9..17), top (18..26), left (27..35).
     */
    public static Rect getRegion(int region, int scaledWidth, int scaledHeight) {
        if (isFullColumnMode()) {
            float x = getFullRegionX(region, scaledWidth);
            float y = getFullRegionY(region, scaledHeight);
            return new Rect(x, y, x + ROW_WIDTH, y + ROW_HEIGHT);
        }

        float hotbarX = getHotbarX(scaledWidth);
        float bottomY = getBottomY(scaledHeight);
        float topY = getTopY(scaledHeight);
        float sideSize = getSideSize();

        switch (region) {
            case 1:
                return new Rect(getRightSideX(scaledWidth), topY,
                        getRightSideX(scaledWidth) + sideSize, topY + sideSize);
            case 2:
                return new Rect(hotbarX, topY, hotbarX + ROW_WIDTH, topY + ROW_HEIGHT);
            case 3:
                return new Rect(getLeftSideX(scaledWidth), topY,
                        getLeftSideX(scaledWidth) + sideSize, topY + sideSize);
            case 0:
            default:
                return new Rect(hotbarX, bottomY, hotbarX + ROW_WIDTH, bottomY + ROW_HEIGHT);
        }
    }

    /** X coordinate of the top-left corner of a slot cell (region order bottom, right, top, left). */
    public static float getSlotCellX(int region, int slot, int scaledWidth) {
        if (isFullColumnMode()) {
            return getFullRegionX(region, scaledWidth) + slot * SLOT_PITCH;
        }
        if (region == 1 || region == 3) {
            float sideX = region == 1 ? getRightSideX(scaledWidth) : getLeftSideX(scaledWidth);
            return sideX + (slot % 3) * getSideCellSize();
        }
        return getHotbarX(scaledWidth) + slot * SLOT_PITCH;
    }

    /** Y coordinate of the top-left corner of a slot cell (region order bottom, right, top, left). */
    public static float getSlotCellY(int region, int slot, int scaledHeight) {
        if (isFullColumnMode()) {
            return getFullRegionY(region, scaledHeight);
        }
        if (region == 1 || region == 3) {
            return getTopY(scaledHeight) + (slot / 3) * getSideCellSize();
        }
        return region == 2 ? getTopY(scaledHeight) : getBottomY(scaledHeight);
    }

    /** Scale applied to a 20x20 slot cell in a region (side regions are scaled down in ring mode). */
    public static float getSlotScale(int region) {
        if (isFullColumnMode()) {
            return 1.0f;
        }
        return (region == 1 || region == 3) ? getSideCellSize() / 20.0f : 1.0f;
    }

    /**
     * Captures the current screen geometry of every region and slot. Animations take one
     * snapshot before and one after an operation so that flights are not affected by state
     * changes (such as {@code leftIsRealHotbar} flipping) while the animation is running.
     */
    public static Snapshot snapshot(int scaledWidth, int scaledHeight) {
        return new Snapshot(scaledWidth, scaledHeight);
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

    /** Immutable screen geometry of all regions and slots at one point in time. */
    public static final class Snapshot {
        private final Rect[] regions = new Rect[REGION_COUNT];
        private final float[][] slotX = new float[REGION_COUNT][SLOTS_PER_REGION];
        private final float[][] slotY = new float[REGION_COUNT][SLOTS_PER_REGION];
        private final float[] scales = new float[REGION_COUNT];

        private Snapshot(int scaledWidth, int scaledHeight) {
            for (int region = 0; region < REGION_COUNT; region++) {
                regions[region] = QuadHotbarLayout.getRegion(region, scaledWidth, scaledHeight);
                scales[region] = QuadHotbarLayout.getSlotScale(region);
                for (int slot = 0; slot < SLOTS_PER_REGION; slot++) {
                    slotX[region][slot] = QuadHotbarLayout.getSlotCellX(region, slot, scaledWidth);
                    slotY[region][slot] = QuadHotbarLayout.getSlotCellY(region, slot, scaledHeight);
                }
            }
        }

        public Rect getRegion(int region) {
            return regions[region];
        }

        public float getSlotX(int region, int slot) {
            return slotX[region][slot];
        }

        public float getSlotY(int region, int slot) {
            return slotY[region][slot];
        }

        public float getScale(int region) {
            return scales[region];
        }
    }
}
