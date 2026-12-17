package com.sidezbros.double_hotbar.hud;

import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Collects the on-screen bounding box of drawing calls made by a foreign HUD render
 * callback. Only active while a wrapped callback is rendering on the current thread.
 */
public final class HudBounds {
    private static final ThreadLocal<HudBounds> CURRENT = new ThreadLocal<>();

    private final Vector3f scratch = new Vector3f();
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

    public static void abort() {
        CURRENT.remove();
    }

    public static void record(MatrixStack matrices, float x1, float y1, float x2, float y2) {
        if (CURRENT.get() == null || matrices == null || matrices.isEmpty()) {
            return;
        }
        CURRENT.get().recordMatrix(matrices.peek().getPositionMatrix(), x1, y1, x2, y2);
    }

    public static void recordMatrix(Matrix4f matrix, float x1, float y1, float x2, float y2) {
        HudBounds bounds = CURRENT.get();
        if (bounds == null || matrix == null) {
            return;
        }
        bounds.recordCorners(matrix, x1, y1, x2, y2);
    }

    private void recordCorners(Matrix4f matrix, float x1, float y1, float x2, float y2) {
        includeTransformed(matrix, x1, y1);
        includeTransformed(matrix, x2, y1);
        includeTransformed(matrix, x2, y2);
        includeTransformed(matrix, x1, y2);
    }

    private void includeTransformed(Matrix4f matrix, float x, float y) {
        matrix.transformPosition(x, y, 0.0f, scratch);
        include(scratch.x, scratch.y);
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
