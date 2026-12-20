package com.sidezbros.double_hotbar.hud;

import com.sidezbros.double_hotbar.QuadHotbarLayout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Collects the on-screen bounds of HUD elements (vanilla/modded held item tooltip and
 * foreign HUD callbacks) and computes how far a conflicting HUD needs to move so it clears
 * the expanded hotbar, the held item tooltip, or other HUD elements that were moved out of
 * the way. HUD elements without such a conflict are left untouched.
 */
public final class HudBounds {
    public static final Object TOOLTIP_OWNER = new Object();

    private static final ThreadLocal<HudBounds> CURRENT = new ThreadLocal<>();
    private static final IdentityHashMap<Object, Long> OWNER_IDS = new IdentityHashMap<>();
    private static long nextOwnerId = 1;

    private static Map<Object, Accumulator> currentFrame = new IdentityHashMap<>();
    private static Map<Object, Accumulator> previousFrame = new IdentityHashMap<>();
    private static Object currentOwner;
    private static boolean frameActive;

    private final Object previousOwner;
    private final Vector3f scratch = new Vector3f();
    private boolean any;
    private float minX;
    private float minY;
    private float maxX;
    private float maxY;

    private HudBounds(Object previousOwner) {
        this.previousOwner = previousOwner;
    }

    public static void beginFrame() {
        previousFrame = currentFrame;
        currentFrame = new IdentityHashMap<>();
        currentOwner = null;
        CURRENT.remove();
        frameActive = true;
    }

    public static void endFrame() {
        frameActive = false;
        currentOwner = null;
        CURRENT.remove();
    }

    public static void beginOwner(Object owner) {
        Object previous = currentOwner;
        currentOwner = owner;
        CURRENT.set(new HudBounds(previous));
    }

    public static HudBounds endOwner() {
        HudBounds bounds = CURRENT.get();
        CURRENT.remove();
        currentOwner = bounds == null ? null : bounds.previousOwner;
        return bounds;
    }

    public static void record(MatrixStack matrices, float x1, float y1, float x2, float y2) {
        if (currentOwner == null || matrices == null || matrices.isEmpty()) {
            return;
        }
        HudBounds capture = CURRENT.get();
        if (capture == null) {
            return;
        }
        capture.recordCorners(matrices.peek().getPositionMatrix(), x1, y1, x2, y2);
    }

    public static void recordMatrix(Matrix4f matrix, float x1, float y1, float x2, float y2) {
        if (currentOwner == null || matrix == null) {
            return;
        }
        HudBounds capture = CURRENT.get();
        if (capture == null) {
            return;
        }
        capture.recordCorners(matrix, x1, y1, x2, y2);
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
        Object owner = currentOwner;
        if (owner == null || (!frameActive && CURRENT.get() == null)) {
            return;
        }
        Accumulator obstacle = currentFrame.get(owner);
        if (obstacle == null) {
            obstacle = new Accumulator();
            currentFrame.put(owner, obstacle);
        }
        obstacle.include(scratch.x, scratch.y);
    }

    /**
     * Returns the vertical shift needed so a HUD rectangle clears the hotbar, the held
     * item tooltip, and any HUD element that was itself shifted out of the way on the
     * previous frame. Coordinates are the element's unshifted screen bounds.
     */
    public static float getAvoidShift(Object self, float x1, float y1, float x2, float y2) {
        int offset = QuadHotbarLayout.getHudVerticalOffset();
        if (offset <= 0 || x1 >= x2 || y1 >= y2) {
            return 0.0f;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return 0.0f;
        }
        int scaledWidth = client.getWindow().getScaledWidth();
        int scaledHeight = client.getWindow().getScaledHeight();
        if ((x2 - x1) >= scaledWidth * 0.85f && (y2 - y1) >= scaledHeight * 0.85f) {
            return 0.0f;
        }

        float shift = QuadHotbarLayout.getForeignHudConflictShift(x1, y1, x2, y2);
        float selfHeight = y2 - y1;
        long selfId = ownerId(self);

        for (int iteration = 0; iteration < 24; iteration++) {
            boolean changed = false;
            float finalTop = y1 - shift;
            float finalBottom = y2 - shift;
            for (Map.Entry<Object, Accumulator> entry : previousFrame.entrySet()) {
                Object owner = entry.getKey();
                if (owner == self) {
                    continue;
                }
                Accumulator obstacle = entry.getValue();
                if (obstacle == null || !obstacle.hasBounds()) {
                    continue;
                }
                // Only the held item tooltip and HUD elements that were themselves moved
                // out of the way act as obstacles. Unrelated HUD elements that never had
                // a conflict stay where they are and must not push other HUDs around.
                if (owner != TOOLTIP_OWNER && !obstacle.avoided) {
                    continue;
                }
                float obstacleWidth = obstacle.maxX - obstacle.minX;
                float obstacleHeight = obstacle.maxY - obstacle.minY;
                // Ignore full-screen overlays/vignettes.
                if (obstacleWidth >= scaledWidth * 0.85f && obstacleHeight >= scaledHeight * 0.85f) {
                    continue;
                }
                // A shorter HUD element does not push a taller one; for equal heights,
                // the element registered later yields to the earlier one.
                if (obstacleHeight < selfHeight - 0.01f) {
                    continue;
                }
                if (Math.abs(obstacleHeight - selfHeight) <= 0.01f && ownerId(owner) > selfId) {
                    continue;
                }
                if (x2 <= obstacle.minX || x1 >= obstacle.maxX) {
                    continue;
                }
                if (finalTop < obstacle.maxY && finalBottom > obstacle.minY) {
                    float needed = y2 - obstacle.minY + 2.0f;
                    if (needed > shift + 0.01f) {
                        shift = needed;
                        changed = true;
                    }
                }
            }
            if (!changed) {
                break;
            }
        }
        Accumulator selfState = currentFrame.get(self);
        if (selfState != null) {
            selfState.avoided = shift > 0.0f;
        }
        return shift;
    }

    private static long ownerId(Object owner) {
        Long id = OWNER_IDS.get(owner);
        if (id == null) {
            id = nextOwnerId++;
            OWNER_IDS.put(owner, id);
        }
        return id;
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

    private static final class Accumulator {
        private boolean any;
        private boolean avoided;
        private float minX;
        private float minY;
        private float maxX;
        private float maxY;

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

        private boolean hasBounds() {
            return any && maxX > minX && maxY > minY;
        }
    }
}
