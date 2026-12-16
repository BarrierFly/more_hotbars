package com.sidezbros.double_hotbar;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * Client-side animation state for quad hotbar switches.
 *
 * <p>Group switches (scrolling across an edge, the swap key and the modifier
 * key shortcut) move the nine items of every affected group from their old
 * region to their new region. Single-slot swaps only move the two exchanged
 * items. The coloured group frames are animated separately in
 * {@link #getBorderFlights()}.</p>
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
     * Starts a switch in which every region receives the old contents of
     * another region and every coloured frame travels to its new region.
     *
     * @param sourceByTarget for each target region, the region it receives from
     * @param oldGroups      the snapshot taken before the switch
     * @param targetColors   the group colour now displayed in each target region
     * @param durationMs     animation duration; values <= 0 disable the animation
     * @param borderTransparencyPercent how transparent the moving frames are
     */
    public static void startGroupSwitch(int[] sourceByTarget, ItemStack[][] oldGroups,
                                        int[] targetColors, int durationMs,
                                        int borderTransparencyPercent) {
        reset();
        if (durationMs <= 0) {
            return;
        }

        for (int target = 0; target < REGION_COUNT; target++) {
            int source = sourceByTarget[target];
            for (int slot = 0; slot < SLOTS_PER_REGION; slot++) {
                HIDDEN_TARGETS[target][slot] = true;
                ItemStack stack = oldGroups[source][slot];
                if (!stack.isEmpty()) {
                    ITEM_FLIGHTS.add(new ItemFlight(source, slot, target, slot, stack));
                }
            }
            BORDER_FLIGHTS.add(new BorderFlight(source, target, targetColors[target]));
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
                                           int durationMs, int borderTransparencyPercent) {
        reset();
        if (durationMs <= 0) {
            return;
        }

        HIDDEN_TARGETS[fromRegion][fromSlot] = true;
        HIDDEN_TARGETS[toRegion][toSlot] = true;
        if (!fromStack.isEmpty()) {
            ITEM_FLIGHTS.add(new ItemFlight(fromRegion, fromSlot, toRegion, toSlot, fromStack));
        }
        if (!toStack.isEmpty()) {
            ITEM_FLIGHTS.add(new ItemFlight(toRegion, toSlot, fromRegion, fromSlot, toStack));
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

        private ItemFlight(int fromRegion, int fromSlot, int toRegion, int toSlot,
                           ItemStack stack) {
            this.fromRegion = fromRegion;
            this.fromSlot = fromSlot;
            this.toRegion = toRegion;
            this.toSlot = toSlot;
            this.stack = stack;
        }
    }

    public static final class BorderFlight {
        public final int fromRegion;
        public final int toRegion;
        public final int rgb;

        private BorderFlight(int fromRegion, int toRegion, int rgb) {
            this.fromRegion = fromRegion;
            this.toRegion = toRegion;
            this.rgb = rgb;
        }
    }
}