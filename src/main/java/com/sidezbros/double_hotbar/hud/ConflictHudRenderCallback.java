package com.sidezbros.double_hotbar.hud;

import com.sidezbros.double_hotbar.QuadHotbarLayout;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.util.math.MatrixStack;

/**
 * Wraps {@link HudRenderCallback} listeners registered by other mods. Each listener is
 * measured while rendering and, if its rectangle collides with the expanded hotbar, the
 * whole callback is translated upwards on the following frames.
 */
public final class ConflictHudRenderCallback implements HudRenderCallback {
    private final HudRenderCallback delegate;
    private float shift;

    private ConflictHudRenderCallback(HudRenderCallback delegate) {
        this.delegate = delegate;
    }

    public static HudRenderCallback wrap(HudRenderCallback listener) {
        if (listener == null || listener instanceof ConflictHudRenderCallback) {
            return listener;
        }
        return new ConflictHudRenderCallback(listener);
    }

    @Override
    public void onHudRender(MatrixStack matrices, float tickDelta) {
        if (QuadHotbarLayout.getHudVerticalOffset() <= 0) {
            shift = 0.0f;
            delegate.onHudRender(matrices, tickDelta);
            return;
        }

        float appliedShift = shift;
        matrices.push();
        if (appliedShift > 0.0f) {
            matrices.translate(0.0, -appliedShift, 0.0);
        }
        HudBounds.beginOwner(this);
        HudBounds bounds;
        try {
            delegate.onHudRender(matrices, tickDelta);
        } finally {
            bounds = HudBounds.endOwner();
            matrices.pop();
        }
        if (bounds != null && bounds.hasBounds()) {
            // Recorded coordinates already include appliedShift; undo it to measure
            // where the callback would draw without any avoidance shift.
            float x1 = bounds.getMinX();
            float x2 = bounds.getMaxX();
            float y1 = bounds.getMinY() + appliedShift;
            float y2 = bounds.getMaxY() + appliedShift;
            shift = HudBounds.getAvoidShift(this, x1, y1, x2, y2);
        } else {
            shift = 0.0f;
        }
    }
}
