package com.sidezbros.double_hotbar.hud;

import com.sidezbros.double_hotbar.QuadHotbarLayout;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Wraps HUD elements registered by other mods through Fabric's {@code HudElementRegistry}.
 * The element is measured while rendering; if its bounds collide with the expanded hotbar,
 * the whole element is translated upwards on subsequent frames so that all of its parts
 * stay aligned.
 */
public final class ConflictHudElement implements HudElement {
    private final HudElement delegate;
    private float shift;

    private ConflictHudElement(HudElement delegate) {
        this.delegate = delegate;
    }

    public static HudElement wrap(HudElement element) {
        if (element == null || element instanceof ConflictHudElement) {
            return element;
        }
        return new ConflictHudElement(element);
    }

    @Override
    public void render(DrawContext context, RenderTickCounter tickCounter) {
        if (QuadHotbarLayout.getHudVerticalOffset() <= 0) {
            shift = 0.0f;
            delegate.render(context, tickCounter);
            return;
        }

        float appliedShift = shift;
        if (appliedShift > 0.0f) {
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0.0f, -appliedShift);
        }
        HudBounds.beginOwner(this);
        HudBounds bounds;
        try {
            delegate.render(context, tickCounter);
        } finally {
            bounds = HudBounds.endOwner();
            if (appliedShift > 0.0f) {
                context.getMatrices().popMatrix();
            }
        }

        if (bounds != null && bounds.hasBounds()) {
            // Recorded bounds already include appliedShift; undo it to measure where the
            // element would draw without any avoidance shift.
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
