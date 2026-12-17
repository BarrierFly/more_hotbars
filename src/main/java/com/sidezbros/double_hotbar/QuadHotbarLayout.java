package com.sidezbros.double_hotbar;

/**
 * Shared geometry for the quad hotbar.
 *
 * <p>The bottom row is always the real hotbar (inventory slots 0..8). The
 * remaining inventory rows are displayed as a ring around it:</p>
 *
 * <pre>
 *              top (18..26)
 *   left (27..35)  bottom (0..8)  right (9..17)
 * </pre>
 *
 * <p>The two side regions are 3x3 grids whose total height matches the two
 * centred hotbar rows. All coordinates are GUI-scaled screen pixels.</p>
 */
public final class QuadHotbarLayout {
    public static final int ROW_WIDTH = 182;
    public static final int ROW_HEIGHT = 22;
    public static final int SLOT_PITCH = 20;
    /** Distance between the top edge of the top row and the top edge of the bottom row. */
    public static final int ROW_GAP = 21;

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

        // In gamemodes without status bars (creative), vanilla draws the held item
        // tooltip 14px lower than in survival. After our HUD offset it can collide with
        // foreign HUDs sitting above the hotbar, so reserve its actual screen area too.
        if (client.interactionManager != null && !client.interactionManager.hasStatusBars()) {
            float tooltipTop = scaledHeight - 47.0f - offset;
            float tooltipBottom = tooltipTop + 13.0f;
            float hotbarX = getHotbarX(scaledWidth);
            boolean horizontalOverlap = x1 < hotbarX + ROW_WIDTH && x2 > hotbarX;
            if (horizontalOverlap) {
                float finalTop = y1 - shift;
                float finalBottom = y2 - shift;
                if (finalTop < tooltipBottom && finalBottom > tooltipTop) {
                    // Move above the tooltip background with a 2px gap.
                    shift = Math.max(shift, y2 - tooltipTop + 2.0f);
                }
            }
        }
        return shift;
    }

    public static float getHotbarX(int scaledWidth) {
        // Match vanilla's integer centring (scaledWidth / 2 - 91).
        return scaledWidth / 2 - ROW_WIDTH / 2;
    }

    public static float getBottomY(int scaledHeight) {
        int shift = DHModConfig.INSTANCE == null ? 0 : DHModConfig.INSTANCE.shift;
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
     * bottom, right, top, left.
     */
    public static Rect[] getRegions(int scaledWidth, int scaledHeight) {
        float hotbarX = getHotbarX(scaledWidth);
        float bottomY = getBottomY(scaledHeight);
        float topY = getTopY(scaledHeight);
        float sideSize = getSideSize();

        return new Rect[] {
                new Rect(hotbarX, bottomY, hotbarX + ROW_WIDTH, bottomY + ROW_HEIGHT),
                new Rect(getRightSideX(scaledWidth), topY, getRightSideX(scaledWidth) + sideSize, topY + sideSize),
                new Rect(hotbarX, topY, hotbarX + ROW_WIDTH, topY + ROW_HEIGHT),
                new Rect(getLeftSideX(scaledWidth), topY, getLeftSideX(scaledWidth) + sideSize, topY + sideSize)
        };
    }

    /**
     * Returns the outer rectangle of one region. Region indices match the
     * order of {@link #getRegions(int, int)}: bottom, right, top, left.
     */
    public static Rect getRegion(int region, int scaledWidth, int scaledHeight) {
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
        if (region == 1 || region == 3) {
            float sideX = region == 1 ? getRightSideX(scaledWidth) : getLeftSideX(scaledWidth);
            return sideX + (slot % 3) * getSideCellSize();
        }
        return getHotbarX(scaledWidth) + slot * SLOT_PITCH;
    }

    /** Y coordinate of the top-left corner of a slot cell (region order bottom, right, top, left). */
    public static float getSlotCellY(int region, int slot, int scaledHeight) {
        if (region == 1 || region == 3) {
            return getTopY(scaledHeight) + (slot / 3) * getSideCellSize();
        }
        return region == 2 ? getTopY(scaledHeight) : getBottomY(scaledHeight);
    }

    /** Scale applied to a 20x20 slot cell in a region (side regions are scaled down). */
    public static float getSlotScale(int region) {
        return (region == 1 || region == 3) ? getSideCellSize() / 20.0f : 1.0f;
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
}