package com.sidezbros.double_hotbar;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * Client-side animation state for quad hotbar switches.
 *
 * <p>Group switches move the items of every animated target region from their old
 * screen position to their new screen position; the coloured group frames are animated
 * separately in {@link #getBorderFlights()}. Single-slot swaps only move the two
 * exchanged items and do not animate any frame.</p>
 *
 * <p>All screen coordinates, scales and frame rectangles are snapshotted from
 * {@link QuadHotbarLayout.Snapshot}s taken before and after the operation, so flights
 * stay correct even when the layout changes during the switch (for example when
 * {@code leftIsRealHotbar} flips in the full-column layout).</p>
 *
 * <p>Item stacks are snapshotted before the inventory is modified, so the
 * animation does not depend on when the server confirms the slot changes.</p>
 */
public final class QuadHotbarAnimation {
    public static final int REGION_BOTTOM = 0;
    public static final int REGION_RIGHT = 1;
    public static final int REGION_TOP = 2;
    public static final int REGION_LEFT = 3;
    public static final int REGION_COUNT = 4;
    public static final int SLOTS_PER_REGION = 9;

    private static final int[] REGION_STARTS = {
            QuadHotbarLayout.BOTTOM_START,
            QuadHotbarLayout.RIGHT_START,
            QuadHotbarLayout.TOP_START,
            QuadHotbarLayout.LEFT_START
    };

    private static final List<ItemFlight> ITEM_FLIGHTS = new ArrayList<>();
    private static final List<BorderFlight> BORDER_FLIGHTS = new ArrayList<>();
    private static final boolean[][] HIDDEN_TARGETS =
            new boolean[REGION_COUNT][SLOTS_PER_REGION];
    private static final boolean[] BORDER_TARGET_REGIONS = new boolean[REGION_COUNT];

    private static long startNanos;
    private static long durationNanos;
    private static int borderAlpha = 255;
    private static boolean running;

    private QuadHotbarAnimation() {
    }

    /** Copies all four inventory groups before a group switch is applied. */
    public static ItemStack[][] snapshot(PlayerEntity player) {
        ItemStack[][] snapshot = new ItemStack[REGION_COUNT][SLOTS_PER_REGION];
        for (int region = 0; region < REGION_COUNT; region++) {
            int start = REGION_STARTS[region];
            for (int slot = 0; slot < SLOTS_PER_REGION; slot++) {
                snapshot[region][slot] = player.getInventory().getStack(start + slot).copy();
            }
        }
        return snapshot;
    }

    /**
     * Starts a switch in which the animated target regions receive the old contents of
     * their source region and every animated coloured frame travels to its new region.
     * Target regions that are not animated keep their static items and frame.
     *
     * @param sourceRegionByTarget for each target region, the inventory region it receives from
     * @param sourceSlotByTarget   for each target region and target slot, the source slot
     *                             within the source region; {@code null} means identity mapping
     * @param animatedTargets      which target regions take part in the switch
     * @param oldGroups            the inventory snapshot taken before the switch
     * @param targetColors         the group colour now displayed in each target region
     * @param fromLayout           layout snapshot taken before the switch (old positions)
     * @param toLayout             layout snapshot taken after the switch (new positions)
     * @param durationMs           animation duration; values <= 0 disable the animation
     * @param borderTransparencyPercent how transparent the moving frames are
     */
    public static void startGroupSwitch(int[] sourceRegionByTarget, int[][] sourceSlotByTarget,
                                        boolean[] animatedTargets, ItemStack[][] oldGroups,
                                        int[] targetColors,
                                        QuadHotbarLayout.Snapshot fromLayout,
                                        QuadHotbarLayout.Snapshot toLayout,
                                        int durationMs, int borderTransparencyPercent) {
        reset();
        if (durationMs <= 0) {
            return;
        }

        for (int target = 0; target < REGION_COUNT; target++) {
            if (animatedTargets != null && !animatedTargets[target]) {
                continue;
            }
            int source = sourceRegionByTarget[target];
            QuadHotbarLayout.Rect fromRect = fromLayout.getRegion(source);
            QuadHotbarLayout.Rect toRect = toLayout.getRegion(target);
            BORDER_FLIGHTS.add(new BorderFlight(source, target, targetColors[target],
                    fromRect, toRect));
            BORDER_TARGET_REGIONS[target] = true;

            for (int slot = 0; slot < SLOTS_PER_REGION; slot++) {
                HIDDEN_TARGETS[target][slot] = true;
                int sourceSlot = sourceSlotByTarget == null ? slot : sourceSlotByTarget[target][slot];
                ItemStack stack = oldGroups[source][sourceSlot];
                if (!stack.isEmpty()) {
                    ITEM_FLIGHTS.add(new ItemFlight(
                            source, sourceSlot, target, slot, stack,
                            fromLayout.getSlotX(source, sourceSlot),
                            fromLayout.getSlotY(source, sourceSlot),
                            fromLayout.getScale(source),
                            toLayout.getSlotX(target, slot),
                            toLayout.getSlotY(target, slot),
                            toLayout.getScale(target)));
                }
            }
        }

        begin(durationMs, borderTransparencyPercent);
    }

    /**
     * Starts an animation for two exchanged slots. No frame is animated in this
     * case; the static frames remain visible.
     */
    public static void startSingleSlotSwap(int fromRegion, int fromSlot,
                                           int toRegion, int toSlot,
                                           ItemStack fromStack, ItemStack toStack,
                                           QuadHotbarLayout.Snapshot fromLayout,
                                           QuadHotbarLayout.Snapshot toLayout,
                                           int durationMs, int borderTransparencyPercent) {
        reset();
        if (durationMs <= 0) {
            return;
        }

        HIDDEN_TARGETS[fromRegion][fromSlot] = true;
        HIDDEN_TARGETS[toRegion][toSlot] = true;
        if (!fromStack.isEmpty()) {
            ITEM_FLIGHTS.add(new ItemFlight(fromRegion, fromSlot, toRegion, toSlot, fromStack,
                    fromLayout.getSlotX(fromRegion, fromSlot),
                    fromLayout.getSlotY(fromRegion, fromSlot),
                    fromLayout.getScale(fromRegion),
                    toLayout.getSlotX(toRegion, toSlot),
                    toLayout.getSlotY(toRegion, toSlot),
                    toLayout.getScale(toRegion)));
        }
        if (!toStack.isEmpty()) {
            ITEM_FLIGHTS.add(new ItemFlight(toRegion, toSlot, fromRegion, fromSlot, toStack,
                    fromLayout.getSlotX(toRegion, toSlot),
                    fromLayout.getSlotY(toRegion, toSlot),
                    fromLayout.getScale(toRegion),
                    toLayout.getSlotX(fromRegion, fromSlot),
                    toLayout.getSlotY(fromRegion, fromSlot),
                    toLayout.getScale(fromRegion)));
        }

        begin(durationMs, borderTransparencyPercent);
    }

    private static void begin(int durationMs, int borderTransparencyPercent) {
        startNanos = System.nanoTime();
        durationNanos = durationMs * 1_000_000L;
        int transparency = Math.max(0, Math.min(100, borderTransparencyPercent));
        borderAlpha = Math.round((100 - transparency) * 255.0f / 100.0f);
        running = true;
    }

    private static void reset() {
        ITEM_FLIGHTS.clear();
        BORDER_FLIGHTS.clear();
        for (int region = 0; region < REGION_COUNT; region++) {
            BORDER_TARGET_REGIONS[region] = false;
            for (int slot = 0; slot < SLOTS_PER_REGION; slot++) {
                HIDDEN_TARGETS[region][slot] = false;
            }
        }
        running = false;
        startNanos = 0L;
        durationNanos = 0L;
        borderAlpha = 255;
    }

    public static boolean isActive() {
        if (!running) {
            return false;
        }
        if (System.nanoTime() - startNanos >= durationNanos) {
            running = false;
            return false;
        }
        return true;
    }

    /** Linear progress in [0, 1]. Only meaningful while {@link #isActive()}. */
    public static float getProgress() {
        if (!running || durationNanos <= 0L) {
            return 1.0f;
        }
        double progress = (double) (System.nanoTime() - startNanos) / (double) durationNanos;
        return (float) Math.max(0.0, Math.min(1.0, progress));
    }

    /** Whether the given target slot is represented by an item flight right now. */
    public static boolean isTargetHidden(int region, int slot) {
        if (!running || region < 0 || region >= REGION_COUNT
                || slot < 0 || slot >= SLOTS_PER_REGION) {
            return false;
        }
        return HIDDEN_TARGETS[region][slot];
    }

    public static boolean hasBorderFlights() {
        return !BORDER_FLIGHTS.isEmpty();
    }

    /** Whether the static frame of the given target region is replaced by a border flight. */
    public static boolean isBorderTargetRegion(int region) {
        if (!running || region < 0 || region >= REGION_COUNT) {
            return false;
        }
        return BORDER_TARGET_REGIONS[region];
    }

    public static List<ItemFlight> getItemFlights() {
        return ITEM_FLIGHTS;
    }

    public static List<BorderFlight> getBorderFlights() {
        return BORDER_FLIGHTS;
    }

    /** Alpha value (0-255) used while a frame is travelling. */
    public static int getBorderAlpha() {
        return borderAlpha;
    }

    public static final class ItemFlight {
        public final int fromRegion;
        public final int fromSlot;
        public final int toRegion;
        public final int toSlot;
        public final ItemStack stack;
        public final float fromX;
        public final float fromY;
        public final float fromScale;
        public final float toX;
        public final float toY;
        public final float toScale;

        private ItemFlight(int fromRegion, int fromSlot, int toRegion, int toSlot,
                           ItemStack stack,
                           float fromX, float fromY, float fromScale,
                           float toX, float toY, float toScale) {
            this.fromRegion = fromRegion;
            this.fromSlot = fromSlot;
            this.toRegion = toRegion;
            this.toSlot = toSlot;
            this.stack = stack;
            this.fromX = fromX;
            this.fromY = fromY;
            this.fromScale = fromScale;
            this.toX = toX;
            this.toY = toY;
            this.toScale = toScale;
        }
    }

    public static final class BorderFlight {
        public final int fromRegion;
        public final int toRegion;
        public final int rgb;
        public final float fromX1;
        public final float fromY1;
        public final float fromX2;
        public final float fromY2;
        public final float toX1;
        public final float toY1;
        public final float toX2;
        public final float toY2;

        private BorderFlight(int fromRegion, int toRegion, int rgb,
                             QuadHotbarLayout.Rect fromRect, QuadHotbarLayout.Rect toRect) {
            this.fromRegion = fromRegion;
            this.toRegion = toRegion;
            this.rgb = rgb;
            this.fromX1 = fromRect.x1;
            this.fromY1 = fromRect.y1;
            this.fromX2 = fromRect.x2;
            this.fromY2 = fromRect.y2;
            this.toX1 = toRect.x1;
            this.toY1 = toRect.y1;
            this.toX2 = toRect.x2;
            this.toY2 = toRect.y2;
        }
    }
}
