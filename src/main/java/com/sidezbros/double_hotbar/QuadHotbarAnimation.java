package com.sidezbros.double_hotbar;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * Client-side animation state for quad hotbar switches.
 *
 * <p>Group switches move the items of the affected inventory groups from their
 * old layout position to their new layout position; untouched groups stay
 * visible as static slots/frames. Single-slot swaps only move the two exchanged
 * items and never animate a coloured frame. The coloured group frames are
 * animated separately in {@link #getBorderFlights()}.</p>
 *
 * <p>All screen coordinates, scales and region rectangles are snapshotted when
 * an animation starts, using the layout state before the switch for the source
 * and the state after the switch for the destination. This keeps flights stable
 * even when the switch flips {@link DoubleHotbar#leftIsRealHotbar} or when the
 * window is resized mid-flight. Item stacks are also snapshotted before the
 * inventory is modified, so the animation does not depend on when the server
 * confirms the slot changes.</p>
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
    private static final int[] IDENTITY_SLOTS = {0, 1, 2, 3, 4, 5, 6, 7, 8};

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
        QuadHotbarLayout.LayoutSnapshot layout = currentLayout();
        startGroupSwitch(layout, layout, sourceByTarget, IDENTITY_SLOTS, oldGroups,
                targetColors, durationMs, borderTransparencyPercent);
    }

    /**
     * Starts a group switch using explicit old/new layout snapshots.
     *
     * <p>Entries of {@code sourceByTarget} that are negative mark regions that
     * are not involved in the switch: their slots stay visible and no frame
     * flight is created for them.</p>
     */
    public static void startGroupSwitch(QuadHotbarLayout.LayoutSnapshot fromLayout,
                                        QuadHotbarLayout.LayoutSnapshot toLayout,
                                        int[] sourceByTarget, ItemStack[][] oldGroups,
                                        int[] targetColors, int durationMs,
                                        int borderTransparencyPercent) {
        startGroupSwitch(fromLayout, toLayout, sourceByTarget, IDENTITY_SLOTS, oldGroups,
                targetColors, durationMs, borderTransparencyPercent);
    }

    /**
     * Starts a group switch with an arbitrary slot mapping.
     *
     * @param sourceSlotByTargetSlot for each target slot, the source slot it receives
     */
    public static void startGroupSwitch(QuadHotbarLayout.LayoutSnapshot fromLayout,
                                        QuadHotbarLayout.LayoutSnapshot toLayout,
                                        int[] sourceByTarget,
                                        int[] sourceSlotByTargetSlot,
                                        ItemStack[][] oldGroups,
                                        int[] targetColors, int durationMs,
                                        int borderTransparencyPercent) {
        reset();
        if (durationMs <= 0) {
            return;
        }
        if (fromLayout == null || toLayout == null || oldGroups == null
                || sourceByTarget == null || sourceSlotByTargetSlot == null
                || targetColors == null) {
            return;
        }

        for (int target = 0; target < REGION_COUNT; target++) {
            int source = target < sourceByTarget.length ? sourceByTarget[target] : -1;
            if (source < 0 || source >= REGION_COUNT) {
                continue;
            }
            for (int targetSlot = 0; targetSlot < SLOTS_PER_REGION; targetSlot++) {
                int sourceSlot = targetSlot < sourceSlotByTargetSlot.length
                        ? sourceSlotByTargetSlot[targetSlot] : targetSlot;
                if (sourceSlot < 0 || sourceSlot >= SLOTS_PER_REGION) {
                    sourceSlot = targetSlot;
                }
                HIDDEN_TARGETS[target][targetSlot] = true;
                ItemStack stack = oldGroups[source][sourceSlot];
                if (!stack.isEmpty()) {
                    ITEM_FLIGHTS.add(new ItemFlight(
                            source, sourceSlot, target, targetSlot, stack,
                            fromLayout, toLayout));
                }
            }
            int color = target < targetColors.length ? targetColors[target] : 0xFFFFFF;
            BORDER_FLIGHTS.add(new BorderFlight(source, target, color,
                    fromLayout, toLayout));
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
        QuadHotbarLayout.LayoutSnapshot layout = currentLayout();
        startSingleSlotSwap(layout, layout, fromRegion, fromSlot, toRegion, toSlot,
                fromStack, toStack, durationMs, borderTransparencyPercent);
    }

    /**
     * Starts a single-slot animation using explicit layout snapshots for the
     * source and destination positions.
     */
    public static void startSingleSlotSwap(QuadHotbarLayout.LayoutSnapshot fromLayout,
                                           QuadHotbarLayout.LayoutSnapshot toLayout,
                                           int fromRegion, int fromSlot,
                                           int toRegion, int toSlot,
                                           ItemStack fromStack, ItemStack toStack,
                                           int durationMs, int borderTransparencyPercent) {
        reset();
        if (durationMs <= 0) {
            return;
        }
        if (fromLayout == null || toLayout == null) {
            return;
        }

        HIDDEN_TARGETS[fromRegion][fromSlot] = true;
        HIDDEN_TARGETS[toRegion][toSlot] = true;
        if (fromStack != null && !fromStack.isEmpty()) {
            ITEM_FLIGHTS.add(new ItemFlight(fromRegion, fromSlot, toRegion, toSlot,
                    fromStack, fromLayout, toLayout));
        }
        if (toStack != null && !toStack.isEmpty()) {
            ITEM_FLIGHTS.add(new ItemFlight(toRegion, toSlot, fromRegion, fromSlot,
                    toStack, fromLayout, toLayout));
        }

        begin(durationMs, borderTransparencyPercent);
    }

    private static QuadHotbarLayout.LayoutSnapshot currentLayout() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return null;
        }
        return QuadHotbarLayout.captureSnapshot(
                client.getWindow().getScaledWidth(),
                client.getWindow().getScaledHeight());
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

    /**
     * Whether the static frame of the given target region is replaced by a
     * flying frame during the current animation.
     */
    public static boolean isTargetRegionAnimated(int region) {
        if (!running) {
            return false;
        }
        for (BorderFlight flight : BORDER_FLIGHTS) {
            if (flight.toRegion == region) {
                return true;
            }
        }
        return false;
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
        public final float toX;
        public final float toY;
        public final float fromScale;
        public final float toScale;

        private ItemFlight(int fromRegion, int fromSlot, int toRegion, int toSlot,
                           ItemStack stack,
                           QuadHotbarLayout.LayoutSnapshot fromLayout,
                           QuadHotbarLayout.LayoutSnapshot toLayout) {
            this.fromRegion = fromRegion;
            this.fromSlot = fromSlot;
            this.toRegion = toRegion;
            this.toSlot = toSlot;
            this.stack = stack;
            this.fromX = fromLayout.getSlotCellX(fromRegion, fromSlot);
            this.fromY = fromLayout.getSlotCellY(fromRegion, fromSlot);
            this.toX = toLayout.getSlotCellX(toRegion, toSlot);
            this.toY = toLayout.getSlotCellY(toRegion, toSlot);
            this.fromScale = fromLayout.getSlotScale(fromRegion);
            this.toScale = toLayout.getSlotScale(toRegion);
        }
    }

    public static final class BorderFlight {
        public final int fromRegion;
        public final int toRegion;
        public final int rgb;
        public final QuadHotbarLayout.Rect fromRect;
        public final QuadHotbarLayout.Rect toRect;

        private BorderFlight(int fromRegion, int toRegion, int rgb,
                             QuadHotbarLayout.LayoutSnapshot fromLayout,
                             QuadHotbarLayout.LayoutSnapshot toLayout) {
            this.fromRegion = fromRegion;
            this.toRegion = toRegion;
            this.rgb = rgb;
            this.fromRect = fromLayout.getRegion(fromRegion);
            this.toRect = toLayout.getRegion(toRegion);
        }
    }
}
