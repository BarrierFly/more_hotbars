package com.sidezbros.double_hotbar.hud;

import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.GuiElementRenderState;

/**
 * Collects the on-screen bounding box of draw states emitted by a foreign HUD element.
 * Only active while a wrapped element is rendering on the current thread.
 */
public final class HudBounds {
    private static final ThreadLocal<HudBounds> CURRENT = new ThreadLocal<>();

    private boolean any;
    private float minX;
    private float minY;
    private float maxX;
    private float maxY;

    private HudBounds() {
    }

    public static void begin() {
        CURRENT.set(new HudBounds());
    }

    public static HudBounds end() {
        HudBounds bounds = CURRENT.get();
        CURRENT.remove();
        return bounds;
    }

    public static void record(GuiElementRenderState state) {
        if (state != null) {
            record(state.bounds());
        }
    }

    public static void record(ScreenRect rect) {
        HudBounds bounds = CURRENT.get();
        if (bounds == null || rect == null) {
            return;
        }
        bounds.include(rect.getLeft(), rect.getTop());
        bounds.include(rect.getRight(), rect.getBottom());
    }

    private void include(float x, float y) {
        if (!any) {
            any = true;
            minX = maxX = x;
            minY = maxY = y;
            return;
        }
        if (x < minX) minX = x;
        if (x > maxX) maxX = x;
        if (y < minY) minY = y;
        if (y > maxY) maxY = y;
    }

    public boolean hasBounds() {
        return any && maxX > minX && maxY > minY;
    }

    public float getMinX() {
        return minX;
    }

    public float getMinY() {
        return minY;
    }

    public float getMaxX() {
        return maxX;
    }

    public float getMaxY() {
        return maxY;
    }
}
