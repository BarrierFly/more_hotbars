package com.sidezbros.double_hotbar;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

import static com.sidezbros.double_hotbar.QuadHotbarLayout.BOTTOM_START;
import static com.sidezbros.double_hotbar.QuadHotbarLayout.LEFT_START;
import static com.sidezbros.double_hotbar.QuadHotbarLayout.RIGHT_START;
import static com.sidezbros.double_hotbar.QuadHotbarLayout.TOP_START;

public class DoubleHotbar implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("double_hotbar");

    // --- 四行模式核心状态 ---
    /**
     * 全列两排模式：虚拟底部槽位 0~17（0~8 左下、9~17 右下）。
     * 两主两辅模式：下方快捷栏格子 0~8。
     */
    public static int extendedHotbarSlot = 0;
    /** 全列两排模式：true 表示左列是真实快捷栏，false 表示右列是真实快捷栏。 */
    public static boolean leftIsRealHotbar = true;

    // 防快速滚动跨边界交换的计时
    private static long lastBorderSwapTime = 0;
    private static final long BORDER_SWAP_COOLDOWN = 250; // 毫秒

    // 目标区域 -> 来源区域，供切换动画使用（顺序：下、右、上、左）。
    private static final int[] ROTATE_RIGHT_SOURCES = {
            QuadHotbarAnimation.REGION_RIGHT,
            QuadHotbarAnimation.REGION_TOP,
            QuadHotbarAnimation.REGION_LEFT,
            QuadHotbarAnimation.REGION_BOTTOM
    };
    private static final int[] ROTATE_LEFT_SOURCES = {
            QuadHotbarAnimation.REGION_LEFT,
            QuadHotbarAnimation.REGION_BOTTOM,
            QuadHotbarAnimation.REGION_RIGHT,
            QuadHotbarAnimation.REGION_TOP
    };
    private static final int[] SWAP_PAIR_SOURCES = {
            QuadHotbarAnimation.REGION_TOP,
            QuadHotbarAnimation.REGION_LEFT,
            QuadHotbarAnimation.REGION_BOTTOM,
            QuadHotbarAnimation.REGION_RIGHT
    };
    private static final boolean[] ANIMATE_ALL_REGIONS = { true, true, true, true };

    // --- 原模组保留字段 ---
    private static KeyBinding keyBinding;
    private static KeyBinding modifierKeyBinding;
    private static KeyBinding rotateCwKey;
    private static KeyBinding rotateCcwKey;
    private static KeyBinding swapLeftRightKey;
    private static KeyBinding mirrorLeftRightKey;
    private boolean[] hotbarKeys = new boolean[10];
    private boolean[] quadCtrlState = new boolean[9];
    private long[] timer = new long[10];
    private boolean alreadySwapped = false;
    private boolean ctrlWhenRPressed = false;

    public static final Identifier WOOSH_SOUND_ID = new Identifier("double_hotbar", "woosh");
    private static final String KEYBIND_CATEGORY = "key.categories.double_hotbar";
    public static SoundEvent WOOSH_SOUND_EVENT = SoundEvent.of(WOOSH_SOUND_ID);

    @Override
    public void onInitializeClient() {
        DHModConfig.init();
        Registry.register(Registries.SOUND_EVENT, WOOSH_SOUND_ID, WOOSH_SOUND_EVENT);

        modifierKeyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.double_hotbar.modifier", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_CONTROL, KEYBIND_CATEGORY));

        keyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.swap", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_R, KEYBIND_CATEGORY));

        rotateCwKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.rotate_cw", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));

        rotateCcwKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.rotate_ccw", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));

        swapLeftRightKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.swap_left_right", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));

        mirrorLeftRightKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.mirror_left_right", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));

        // 每一 tick 处理按键和滚轮（滚轮逻辑在 MouseMixin 中）
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (DHModConfig.INSTANCE.disableMod) {
                drainModeKeys();
                return;
            }
            if (DHModConfig.INSTANCE.quadHotbar) {
                // ========== 四行模式 ==========
                if (!QuadHotbarLayout.isActive()) {
                    drainModeKeys();
                    return;
                }
                if (DHModConfig.INSTANCE.quadFullColumnMode) {
                    // 从两主两辅切入全列两排时同步左右真实快捷栏状态。
                    leftIsRealHotbar = extendedHotbarSlot < 9;
                    handleFullColumnTick(client);
                    handleModeKeys(true);
                } else {
                    normalizeRingState();
                    handleRingTick(client);
                    handleModeKeys(false);
                }
            } else {
                drainModeKeys();
                // ========== 双行模式（原版逻辑，完全复原） ==========
                if (DHModConfig.INSTANCE.holdToSwap) {
                    if (keyBinding.isPressed() != this.hotbarKeys[9]) {
                        this.hotbarKeys[9] = keyBinding.isPressed();
                        if (keyBinding.isPressed()) {
                            timer[9] = Instant.now().toEpochMilli();
                        } else {
                            if (Instant.now().toEpochMilli() - timer[9] < DHModConfig.INSTANCE.holdTime) {
                                this.swapStack(client.player, !DHModConfig.INSTANCE.holdToSwapBar, client.player.getInventory().selectedSlot);
                            } else {
                                this.alreadySwapped = false;
                            }
                        }
                    }
                    if (!this.alreadySwapped && keyBinding.isPressed()
                            && Instant.now().toEpochMilli() - timer[9] > DHModConfig.INSTANCE.holdTime) {
                        this.swapStack(client.player, DHModConfig.INSTANCE.holdToSwapBar, client.player.getInventory().selectedSlot);
                        this.alreadySwapped = true;
                    }
                } else {
                    while (keyBinding.wasPressed()) {
                        this.swapStack(client.player, true, 0);
                    }
                }
                if (DHModConfig.INSTANCE.allowDoubleTap) {
                    for (int i = 0; i < 9; i++) {
                        if (client.options.hotbarKeys[i].isPressed() != this.hotbarKeys[i]) {
                            this.hotbarKeys[i] = client.options.hotbarKeys[i].isPressed();
                            if (client.options.hotbarKeys[i].isPressed()) {
                                if (Instant.now().toEpochMilli() - timer[i] < DHModConfig.INSTANCE.doubleTapWindow) {
                                    this.swapStack(client.player, false, i);
                                    timer[i] = 0;
                                } else {
                                    timer[i] = Instant.now().toEpochMilli();
                                }
                            }
                        }
                    }
                }
            }
        });
    }

    // ==================== 双行模式交换（原版逻辑） ====================
    public void swapStack(PlayerEntity player, boolean fullRow, int slot) {
        ClientPlayerInteractionManager interactionManager = MinecraftClient.getInstance().interactionManager;
        int inventoryRow = DHModConfig.INSTANCE.inventoryRow * 9;
        boolean playSound = false;

        if (interactionManager == null || DHModConfig.INSTANCE.disableMod) {
            return;
        }

        if (fullRow) {
            for (int i = 0; i < 9; i++) {
                if (!player.getInventory().getStack(i).equals(player.getInventory().getStack(inventoryRow + i))) {
                    interactionManager.clickSlot(player.playerScreenHandler.syncId, inventoryRow + i, i, SlotActionType.SWAP, player);
                    playSound = true;
                }
            }
        } else if (!player.getInventory().getStack(slot).equals(player.getInventory().getStack(inventoryRow + slot))) {
            interactionManager.clickSlot(player.playerScreenHandler.syncId, inventoryRow + slot, slot, SlotActionType.SWAP, player);
            playSound = true;
        }

        if (playSound) {
            player.playSound(WOOSH_SOUND_EVENT, 0.01f * DHModConfig.INSTANCE.wooshVolume, 1f);
        }
    }

    // ==================== 模式按键分发 ====================

    /** 清空所有模式专用按键的按下队列，避免切换模式后残留触发。 */
    private static void drainModeKeys() {
        while (rotateCwKey.wasPressed()) {
        }
        while (rotateCcwKey.wasPressed()) {
        }
        while (swapLeftRightKey.wasPressed()) {
        }
        while (mirrorLeftRightKey.wasPressed()) {
        }
    }

    /**
     * 消费所有模式专用按键；只在当前显示模式对应的模式下生效。
     * 非对应模式的按键同样会被消费掉。
     */
    private static void handleModeKeys(boolean fullColumn) {
        while (swapLeftRightKey.wasPressed()) {
            if (fullColumn) {
                swapLeftRightFullColumn();
            }
        }
        while (mirrorLeftRightKey.wasPressed()) {
            if (fullColumn) {
                mirrorLeftRightFullColumn();
            }
        }
        while (rotateCwKey.wasPressed()) {
            if (!fullColumn) {
                rotateGroupsByKey(true);
            }
        }
        while (rotateCcwKey.wasPressed()) {
            if (!fullColumn) {
                rotateGroupsByKey(false);
            }
        }
    }

    /** 两主两辅模式按键触发的 90° 旋转（带音效反馈）。 */
    private static void rotateGroupsByKey(boolean clockwise) {
        if (!canModifyInventory()) {
            return;
        }
        if (clockwise) {
            rotateGroupsRight();
        } else {
            rotateGroupsLeft();
        }
        playWoosh();
    }

    /** 切入两主两辅模式时把虚拟槽位归到 0~8。 */
    private static void normalizeRingState() {
        if (extendedHotbarSlot < 0 || extendedHotbarSlot > 8) {
            extendedHotbarSlot = Math.floorMod(extendedHotbarSlot, 9);
        }
    }

    private static void playWoosh() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.playSound(WOOSH_SOUND_EVENT, 0.01f * DHModConfig.INSTANCE.wooshVolume, 1f);
        }
    }

    private static QuadHotbarLayout.Snapshot captureLayout() {
        MinecraftClient client = MinecraftClient.getInstance();
        return QuadHotbarLayout.snapshot(
                client.getWindow().getScaledWidth(),
                client.getWindow().getScaledHeight());
    }

    // ==================== 两主两辅（环形）模式 tick ====================

    private void handleRingTick(MinecraftClient client) {
        // 只保留短按 R：上下两区互换，同时左右两区互换。
        if (DHModConfig.INSTANCE.holdToSwap) {
            boolean ctrlDown = modifierKeyBinding.isPressed();
            if (keyBinding.isPressed() != this.hotbarKeys[9]) {
                this.hotbarKeys[9] = keyBinding.isPressed();
                if (keyBinding.isPressed()) {
                    timer[9] = Instant.now().toEpochMilli();
                    ctrlWhenRPressed = ctrlDown;
                } else {
                    boolean shortPress = Instant.now().toEpochMilli() - timer[9]
                            < DHModConfig.INSTANCE.holdTime;
                    // 长按以及 Ctrl+R 组合在两主两辅布局中暂时禁用。
                    if (shortPress && !ctrlWhenRPressed) {
                        onSwapKeyPressed();
                    }
                    this.alreadySwapped = false;
                }
            }
        } else {
            while (keyBinding.wasPressed()) {
                if (!modifierKeyBinding.isPressed()) {
                    onSwapKeyPressed();
                }
            }
        }

        handleQuadHotbarKeybinds(client);

        // 同步外部 selectedSlot 变化（服务器/其他模组）
        if (client.player != null) {
            int realSlot = client.player.getInventory().selectedSlot;
            int expectedSlot = extendedHotbarSlot % 9;
            if (realSlot != expectedSlot) {
                extendedHotbarSlot = realSlot;
            }
        }
    }

    // ==================== 全列两排模式 tick ====================

    private void handleFullColumnTick(MinecraftClient client) {
        // R 键：恢复历史全列两排逻辑（短按/长按 + Ctrl 组合）。
        if (DHModConfig.INSTANCE.holdToSwap) {
            boolean ctrlDown = modifierKeyBinding.isPressed();
            if (keyBinding.isPressed() != this.hotbarKeys[9]) {
                this.hotbarKeys[9] = keyBinding.isPressed();
                if (keyBinding.isPressed()) {
                    timer[9] = Instant.now().toEpochMilli();
                    ctrlWhenRPressed = ctrlDown;
                } else {
                    boolean shortPress = Instant.now().toEpochMilli() - timer[9]
                            < DHModConfig.INSTANCE.holdTime;
                    if (shortPress) {
                        if (ctrlWhenRPressed) {
                            performCtrlShortSwap();
                        } else if (DHModConfig.INSTANCE.holdToSwapBar) {
                            swapSelectedSlotWithAboveFull();
                        } else {
                            onSwapKeyPressedFull();
                        }
                    } else {
                        this.alreadySwapped = false;
                    }
                }
            }
            if (!this.alreadySwapped && keyBinding.isPressed()
                    && Instant.now().toEpochMilli() - timer[9] > DHModConfig.INSTANCE.holdTime) {
                if (ctrlWhenRPressed) {
                    performCtrlLongSwap();
                } else if (DHModConfig.INSTANCE.holdToSwapBar) {
                    onSwapKeyPressedFull();
                } else {
                    swapSelectedSlotWithAboveFull();
                }
                this.alreadySwapped = true;
            }
        } else {
            while (keyBinding.wasPressed()) {
                boolean ctrlDown = modifierKeyBinding.isPressed();
                if (ctrlDown) {
                    performCtrlShortSwap();
                } else {
                    onSwapKeyPressedFull();
                }
            }
        }

        handleFullColumnKeybinds(client);

        // 同步外部 selectedSlot 变化（服务器/其他模组）
        if (client.player != null) {
            int realSlot = client.player.getInventory().selectedSlot;
            int expectedSlot = extendedHotbarSlot % 9;
            if (realSlot != expectedSlot) {
                extendedHotbarSlot = (leftIsRealHotbar ? 0 : 9) + realSlot;
            }
        }
    }

    // ==================== 核心交换逻辑 ====================

    /**
     * 由滚轮事件调用（在 MouseMixin 中）。
     * 两主两辅：上滚向左，下滚向右；越过 0~8 边界时四区按规则旋转。
     * 全列两排：在 0~17 虚拟底部槽位间循环移动，左右半区切换时交换 0~8 与 27~35 两行。
     *
     * @param amount 滚动量：正数向上滚，负数向下滚
     */
    public static void onMouseScroll(double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || DHModConfig.INSTANCE.disableMod || !DHModConfig.INSTANCE.quadHotbar) return;

        if (DHModConfig.INSTANCE.quadFullColumnMode) {
            scrollFullColumn(amount);
            return;
        }

        int step = -(int) Math.signum(amount);
        if (step == 0) return;
        moveSelection(step);
    }

    /**
     * 全列两排滚轮：newSlot = oldSlot - signum(amount)，0..17 循环。
     * 跨越左右半区时交换真实快捷栏行与另一底部行（0~8 ↔ 27~35），视觉不变，无动画、无音效。
     */
    private static void scrollFullColumn(double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        int oldSlot = extendedHotbarSlot;
        int newSlot = oldSlot - (int) Math.signum(amount);
        if (newSlot < 0) newSlot = 17;
        if (newSlot > 17) newSlot = 0;

        boolean oldLeft = oldSlot < 9;
        boolean newLeft = newSlot < 9;

        if (oldLeft != newLeft) {
            long now = System.currentTimeMillis();
            if (now - lastBorderSwapTime < BORDER_SWAP_COOLDOWN) {
                return;
            }
            if (!canModifyInventory()) {
                return;
            }
            swapTwoEntireRows(BOTTOM_START, LEFT_START);
            leftIsRealHotbar = newLeft;
            swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_LEFT);
            DHModConfig.save();
            lastBorderSwapTime = now;
        }

        leftIsRealHotbar = newLeft;
        extendedHotbarSlot = newSlot;
        client.player.getInventory().selectedSlot = newSlot % 9;
    }

    /**
     * 两主两辅：在当前下方快捷栏内移动选中格；越过边界时旋转四个区域。
     * @param step 正数向右，负数向左
     */
    private static void moveSelection(int step) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        int newSlot = extendedHotbarSlot + step;
        if (newSlot < 0 || newSlot > 8) {
            long now = System.currentTimeMillis();
            if (now - lastBorderSwapTime < BORDER_SWAP_COOLDOWN) {
                return;
            }
            if (!canModifyInventory()) {
                return;
            }
            if (step > 0) {
                rotateGroupsRight();
                newSlot = 0;
            } else {
                rotateGroupsLeft();
                newSlot = 8;
            }
            lastBorderSwapTime = now;
        }

        extendedHotbarSlot = newSlot;
        client.player.getInventory().selectedSlot = newSlot;
    }

    /**
     * 两主两辅短按 R：上下两区互换，同时左右两区互换。
     */
    private static void onSwapKeyPressed() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;

        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();
        swapTwoEntireRows(BOTTOM_START, TOP_START);
        swapTwoEntireRows(RIGHT_START, LEFT_START);

        swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_TOP);
        swapRegionColors(QuadHotbarAnimation.REGION_RIGHT, QuadHotbarAnimation.REGION_LEFT);
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        startGroupAnimation(SWAP_PAIR_SOURCES, null, ANIMATE_ALL_REGIONS, before, fromLayout, toLayout);

        playWoosh();
    }

    /**
     * 两主两辅向右越过边界：右 -> 下，上 -> 右，左 -> 上，下 -> 左。
     */
    private static void rotateGroupsRight() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();

        swapTwoEntireRows(BOTTOM_START, RIGHT_START);
        swapTwoEntireRows(LEFT_START, RIGHT_START);
        swapTwoEntireRows(TOP_START, RIGHT_START);

        // 交换后：bottom=right, right=top, top=left, left=bottom
        DHModConfig config = DHModConfig.INSTANCE;
        int bottom = config.quadBottomColor;
        int right = config.quadRightColor;
        int top = config.quadTopColor;
        int left = config.quadLeftColor;
        config.quadBottomColor = right;
        config.quadRightColor = top;
        config.quadTopColor = left;
        config.quadLeftColor = bottom;
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        startGroupAnimation(ROTATE_RIGHT_SOURCES, null, ANIMATE_ALL_REGIONS, before, fromLayout, toLayout);
    }

    /**
     * 两主两辅向左越过边界：上 -> 下，右 -> 上，下 -> 右，左 -> 下。
     */
    private static void rotateGroupsLeft() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();

        swapTwoEntireRows(TOP_START, RIGHT_START);
        swapTwoEntireRows(LEFT_START, RIGHT_START);
        swapTwoEntireRows(BOTTOM_START, RIGHT_START);

        DHModConfig config = DHModConfig.INSTANCE;
        int bottom = config.quadBottomColor;
        int right = config.quadRightColor;
        int top = config.quadTopColor;
        int left = config.quadLeftColor;
        config.quadBottomColor = left;
        config.quadLeftColor = top;
        config.quadTopColor = right;
        config.quadRightColor = bottom;
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        startGroupAnimation(ROTATE_LEFT_SOURCES, null, ANIMATE_ALL_REGIONS, before, fromLayout, toLayout);
    }

    /** Starts the item/frame animation after a group switch has been applied. */
    private static void startGroupAnimation(int[] sourceByTarget, int[][] sourceSlotByTarget,
                                            boolean[] animatedTargets, ItemStack[][] before,
                                            QuadHotbarLayout.Snapshot fromLayout,
                                            QuadHotbarLayout.Snapshot toLayout) {
        DHModConfig config = DHModConfig.INSTANCE;
        QuadHotbarAnimation.startGroupSwitch(
                sourceByTarget,
                sourceSlotByTarget,
                animatedTargets,
                before,
                new int[] {
                        config.quadBottomColor,
                        config.quadRightColor,
                        config.quadTopColor,
                        config.quadLeftColor
                },
                fromLayout,
                toLayout,
                config.quadAnimationDurationMs,
                config.quadAnimationBorderTransparency);
    }

    // ==================== 全列两排操作逻辑 ====================

    /**
     * 全列两排 R 短按（无 Ctrl）：两列各自底↔顶整行交换。
     * 左真实：0↔18 且 27↔9；右真实：0↔9 且 27↔18。
     */
    private static void onSwapKeyPressedFull() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;

        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();
        int[] sources = identitySources();

        if (leftIsRealHotbar) {
            swapTwoEntireRows(BOTTOM_START, TOP_START);
            swapTwoEntireRows(LEFT_START, RIGHT_START);
            swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_TOP);
            swapRegionColors(QuadHotbarAnimation.REGION_LEFT, QuadHotbarAnimation.REGION_RIGHT);
            sources[QuadHotbarAnimation.REGION_BOTTOM] = QuadHotbarAnimation.REGION_TOP;
            sources[QuadHotbarAnimation.REGION_RIGHT] = QuadHotbarAnimation.REGION_LEFT;
            sources[QuadHotbarAnimation.REGION_TOP] = QuadHotbarAnimation.REGION_BOTTOM;
            sources[QuadHotbarAnimation.REGION_LEFT] = QuadHotbarAnimation.REGION_RIGHT;
        } else {
            swapTwoEntireRows(BOTTOM_START, RIGHT_START);
            swapTwoEntireRows(LEFT_START, TOP_START);
            swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_RIGHT);
            swapRegionColors(QuadHotbarAnimation.REGION_LEFT, QuadHotbarAnimation.REGION_TOP);
            sources[QuadHotbarAnimation.REGION_BOTTOM] = QuadHotbarAnimation.REGION_RIGHT;
            sources[QuadHotbarAnimation.REGION_RIGHT] = QuadHotbarAnimation.REGION_BOTTOM;
            sources[QuadHotbarAnimation.REGION_TOP] = QuadHotbarAnimation.REGION_LEFT;
            sources[QuadHotbarAnimation.REGION_LEFT] = QuadHotbarAnimation.REGION_TOP;
        }
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        startGroupAnimation(sources, null, ANIMATE_ALL_REGIONS, before, fromLayout, toLayout);
        playWoosh();
    }

    /**
     * 全列两排 Ctrl + 短按 R：只交换真实快捷栏行与其上方行。
     * 左真实：0↔18；右真实：0↔9。另外两组保持静态可见。
     */
    private static void performCtrlShortSwap() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;

        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();
        int[] sources = identitySources();
        boolean[] animated = new boolean[QuadHotbarAnimation.REGION_COUNT];

        if (leftIsRealHotbar) {
            swapTwoEntireRows(BOTTOM_START, TOP_START);
            swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_TOP);
            sources[QuadHotbarAnimation.REGION_BOTTOM] = QuadHotbarAnimation.REGION_TOP;
            sources[QuadHotbarAnimation.REGION_TOP] = QuadHotbarAnimation.REGION_BOTTOM;
            animated[QuadHotbarAnimation.REGION_BOTTOM] = true;
            animated[QuadHotbarAnimation.REGION_TOP] = true;
        } else {
            swapTwoEntireRows(BOTTOM_START, RIGHT_START);
            swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_RIGHT);
            sources[QuadHotbarAnimation.REGION_BOTTOM] = QuadHotbarAnimation.REGION_RIGHT;
            sources[QuadHotbarAnimation.REGION_RIGHT] = QuadHotbarAnimation.REGION_BOTTOM;
            animated[QuadHotbarAnimation.REGION_BOTTOM] = true;
            animated[QuadHotbarAnimation.REGION_RIGHT] = true;
        }
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        startGroupAnimation(sources, null, animated, before, fromLayout, toLayout);
        playWoosh();
    }

    /**
     * 全列两排 Ctrl + 长按 R：只交换另一底部行与其上方行。
     * 左真实：27↔9；右真实：27↔18。另外两组保持静态可见。
     */
    private static void performCtrlLongSwap() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;

        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();
        int[] sources = identitySources();
        boolean[] animated = new boolean[QuadHotbarAnimation.REGION_COUNT];

        if (leftIsRealHotbar) {
            swapTwoEntireRows(LEFT_START, RIGHT_START);
            swapRegionColors(QuadHotbarAnimation.REGION_LEFT, QuadHotbarAnimation.REGION_RIGHT);
            sources[QuadHotbarAnimation.REGION_LEFT] = QuadHotbarAnimation.REGION_RIGHT;
            sources[QuadHotbarAnimation.REGION_RIGHT] = QuadHotbarAnimation.REGION_LEFT;
            animated[QuadHotbarAnimation.REGION_LEFT] = true;
            animated[QuadHotbarAnimation.REGION_RIGHT] = true;
        } else {
            swapTwoEntireRows(LEFT_START, TOP_START);
            swapRegionColors(QuadHotbarAnimation.REGION_LEFT, QuadHotbarAnimation.REGION_TOP);
            sources[QuadHotbarAnimation.REGION_LEFT] = QuadHotbarAnimation.REGION_TOP;
            sources[QuadHotbarAnimation.REGION_TOP] = QuadHotbarAnimation.REGION_LEFT;
            animated[QuadHotbarAnimation.REGION_LEFT] = true;
            animated[QuadHotbarAnimation.REGION_TOP] = true;
        }
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        startGroupAnimation(sources, null, animated, before, fromLayout, toLayout);
        playWoosh();
    }

    /**
     * 全列两排左右按区调换：整列左右区域作为整体交换，组内 9 格顺序不变。
     * 交换 inventory 18~26 ↔ 9~17 与 0~8 ↔ 27~35，颜色 bottom↔left、top↔right。
     * 不翻转 leftIsRealHotbar，也不移动 extendedHotbarSlot，所以选中格停留在原屏幕位置，
     * 只有物品在它下方交换。
     */
    private static void swapLeftRightFullColumn() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;

        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();

        swapTwoEntireRows(TOP_START, RIGHT_START);
        swapTwoEntireRows(BOTTOM_START, LEFT_START);
        swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_LEFT);
        swapRegionColors(QuadHotbarAnimation.REGION_TOP, QuadHotbarAnimation.REGION_RIGHT);
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();

        // 四组都参与动画：bottom<-left、right<-top、top<-right、left<-bottom。
        int[] sources = identitySources();
        sources[QuadHotbarAnimation.REGION_BOTTOM] = QuadHotbarAnimation.REGION_LEFT;
        sources[QuadHotbarAnimation.REGION_RIGHT] = QuadHotbarAnimation.REGION_TOP;
        sources[QuadHotbarAnimation.REGION_TOP] = QuadHotbarAnimation.REGION_RIGHT;
        sources[QuadHotbarAnimation.REGION_LEFT] = QuadHotbarAnimation.REGION_BOTTOM;
        startGroupAnimation(sources, null, ANIMATE_ALL_REGIONS, before, fromLayout, toLayout);
        playWoosh();
    }

    /**
     * 全列两排左右完全镜像：整幅 2×2 左右镜像，左右区域互换且每个区域 9 格顺序反转。
     * 不翻转 leftIsRealHotbar，也不移动 extendedHotbarSlot，所以选中格停留在原屏幕位置，
     * 只有物品在它下方镜像交换。
     */
    private static void mirrorLeftRightFullColumn() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;

        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();

        // 18~26 ↔ 9~17 反向交换：(18+i) ↔ (17-i)
        for (int i = 0; i < 9; i++) {
            swapSlots(TOP_START + i, RIGHT_START + (8 - i));
        }
        // 0~8 ↔ 27~35 反向交换：(0+i) ↔ (35-i)
        for (int i = 0; i < 9; i++) {
            swapSlots(BOTTOM_START + i, LEFT_START + (8 - i));
        }

        swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_LEFT);
        swapRegionColors(QuadHotbarAnimation.REGION_TOP, QuadHotbarAnimation.REGION_RIGHT);
        DHModConfig.save();
        QuadHotbarLayout.Snapshot toLayout = captureLayout();

        // 四组都镜像交换：bottom<-left、right<-top、top<-right、left<-bottom，且组内顺序反转。
        int[] sources = identitySources();
        sources[QuadHotbarAnimation.REGION_BOTTOM] = QuadHotbarAnimation.REGION_LEFT;
        sources[QuadHotbarAnimation.REGION_RIGHT] = QuadHotbarAnimation.REGION_TOP;
        sources[QuadHotbarAnimation.REGION_TOP] = QuadHotbarAnimation.REGION_RIGHT;
        sources[QuadHotbarAnimation.REGION_LEFT] = QuadHotbarAnimation.REGION_BOTTOM;
        int[][] slotMap = new int[QuadHotbarAnimation.REGION_COUNT][QuadHotbarAnimation.SLOTS_PER_REGION];
        for (int region = 0; region < QuadHotbarAnimation.REGION_COUNT; region++) {
            for (int slot = 0; slot < QuadHotbarAnimation.SLOTS_PER_REGION; slot++) {
                slotMap[region][slot] = 8 - slot;
            }
        }
        startGroupAnimation(sources, slotMap, ANIMATE_ALL_REGIONS, before, fromLayout, toLayout);
        playWoosh();
    }

    private static int[] identitySources() {
        int[] sources = new int[QuadHotbarAnimation.REGION_COUNT];
        for (int i = 0; i < sources.length; i++) {
            sources[i] = i;
        }
        return sources;
    }

    private void handleQuadHotbarKeybinds(MinecraftClient client) {
        if (client.player == null || client.currentScreen != null || client.options.hudHidden) return;
        boolean ctrlDown = modifierKeyBinding.isPressed();

        for (int i = 0; i < 9; i++) {
            boolean isPressed = client.options.hotbarKeys[i].isPressed();
            if (isPressed != hotbarKeys[i]) {
                hotbarKeys[i] = isPressed;
                if (isPressed) {
                    long now = Instant.now().toEpochMilli();
                    boolean doubleClick = DHModConfig.INSTANCE.allowDoubleTap
                            && now - timer[i] < DHModConfig.INSTANCE.doubleTapWindow
                            && ctrlDown == quadCtrlState[i];
                    selectSlot(i, ctrlDown, doubleClick);
                    timer[i] = now;
                    quadCtrlState[i] = ctrlDown;
                }
            }
        }
    }

    /**
     * 两主两辅数字键。
     * @param ctrl true 表示 Ctrl+数字：先把右侧区域旋转到下方，再选择该格。
     * @param doubleClick 双击时把选中的下方格子与上方对应格交换。
     */
    private void selectSlot(int keyIndex, boolean ctrl, boolean doubleClick) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        if (ctrl && !doubleClick) {
            long now = System.currentTimeMillis();
            if (now - lastBorderSwapTime < BORDER_SWAP_COOLDOWN) {
                return;
            }
            if (!canModifyInventory()) {
                return;
            }
            rotateGroupsRight();
            lastBorderSwapTime = now;
        }

        extendedHotbarSlot = keyIndex;
        client.player.getInventory().selectedSlot = keyIndex;

        if (doubleClick) {
            swapSelectedSlotWithAbove();
        }
    }

    /** 两主两辅双击数字键：当前下方选中格与上方对应格交换。 */
    private void swapSelectedSlotWithAbove() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        int slot = extendedHotbarSlot % 9;
        if (slot < 0) slot = 0;
        ItemStack bottomStack = client.player.getInventory().getStack(slot).copy();
        ItemStack topStack = client.player.getInventory().getStack(TOP_START + slot).copy();
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();
        swapSlots(slot, TOP_START + slot);
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        QuadHotbarAnimation.startSingleSlotSwap(
                QuadHotbarAnimation.REGION_BOTTOM, slot,
                QuadHotbarAnimation.REGION_TOP, slot,
                bottomStack, topStack,
                fromLayout, toLayout,
                DHModConfig.INSTANCE.quadAnimationDurationMs,
                DHModConfig.INSTANCE.quadAnimationBorderTransparency);
        playWoosh();
    }

    private void handleFullColumnKeybinds(MinecraftClient client) {
        if (client.player == null || client.currentScreen != null || client.options.hudHidden) return;
        boolean ctrlDown = modifierKeyBinding.isPressed();

        for (int i = 0; i < 9; i++) {
            boolean isPressed = client.options.hotbarKeys[i].isPressed();
            if (isPressed != hotbarKeys[i]) {
                hotbarKeys[i] = isPressed;
                if (isPressed) {
                    long now = Instant.now().toEpochMilli();
                    boolean doubleClick = DHModConfig.INSTANCE.allowDoubleTap
                            && now - timer[i] < DHModConfig.INSTANCE.doubleTapWindow
                            && ctrlDown == quadCtrlState[i];
                    selectFullColumnSlot(i, ctrlDown, doubleClick);
                    timer[i] = now;
                    quadCtrlState[i] = ctrlDown;
                }
            }
        }
    }

    /**
     * 全列两排数字键：targetSlot = ctrl ? keyIndex + 9 : keyIndex。
     * 跨越左右半区时交换 0~8 与 27~35 两行并同步颜色，不播放动画/音效。
     */
    private void selectFullColumnSlot(int keyIndex, boolean ctrl, boolean doubleClick) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        int targetSlot = ctrl ? keyIndex + 9 : keyIndex;
        boolean oldLeft = extendedHotbarSlot < 9;
        boolean newLeft = targetSlot < 9;

        if (oldLeft != newLeft) {
            long now = System.currentTimeMillis();
            if (now - lastBorderSwapTime < BORDER_SWAP_COOLDOWN) {
                return;
            }
            if (!canModifyInventory()) {
                return;
            }
            swapTwoEntireRows(BOTTOM_START, LEFT_START);
            leftIsRealHotbar = newLeft;
            swapRegionColors(QuadHotbarAnimation.REGION_BOTTOM, QuadHotbarAnimation.REGION_LEFT);
            DHModConfig.save();
            lastBorderSwapTime = now;
        }

        extendedHotbarSlot = targetSlot;
        client.player.getInventory().selectedSlot = targetSlot % 9;

        if (doubleClick) {
            swapSelectedSlotWithAboveFull();
        }
    }

    /**
     * 全列两排双击/长按单格交换：
     * 左真实：selected(0~8) ↔ selected+18(18~26)；右真实：selected(0~8) ↔ selected+9(9~17)。
     */
    private void swapSelectedSlotWithAboveFull() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        int selected = extendedHotbarSlot % 9;
        if (selected < 0) selected = 0;

        int targetSlot = leftIsRealHotbar ? TOP_START + selected : RIGHT_START + selected;
        int targetRegion = leftIsRealHotbar
                ? QuadHotbarAnimation.REGION_TOP
                : QuadHotbarAnimation.REGION_RIGHT;

        ItemStack bottomStack = client.player.getInventory().getStack(selected).copy();
        ItemStack topStack = client.player.getInventory().getStack(targetSlot).copy();
        QuadHotbarLayout.Snapshot fromLayout = captureLayout();
        swapSlots(selected, targetSlot);
        QuadHotbarLayout.Snapshot toLayout = captureLayout();
        QuadHotbarAnimation.startSingleSlotSwap(
                QuadHotbarAnimation.REGION_BOTTOM, selected,
                targetRegion, selected,
                bottomStack, topStack,
                fromLayout, toLayout,
                DHModConfig.INSTANCE.quadAnimationDurationMs,
                DHModConfig.INSTANCE.quadAnimationBorderTransparency);
        playWoosh();
    }

    // ==================== 底层槽位操作 ====================

    private static boolean canModifyInventory() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && client.interactionManager != null && client.currentScreen == null;
    }

    private static int getRegionColor(DHModConfig config, int region) {
        switch (region) {
            case QuadHotbarAnimation.REGION_BOTTOM:
                return config.quadBottomColor;
            case QuadHotbarAnimation.REGION_RIGHT:
                return config.quadRightColor;
            case QuadHotbarAnimation.REGION_TOP:
                return config.quadTopColor;
            case QuadHotbarAnimation.REGION_LEFT:
            default:
                return config.quadLeftColor;
        }
    }

    private static void setRegionColor(DHModConfig config, int region, int color) {
        switch (region) {
            case QuadHotbarAnimation.REGION_BOTTOM:
                config.quadBottomColor = color;
                break;
            case QuadHotbarAnimation.REGION_RIGHT:
                config.quadRightColor = color;
                break;
            case QuadHotbarAnimation.REGION_TOP:
                config.quadTopColor = color;
                break;
            case QuadHotbarAnimation.REGION_LEFT:
            default:
                config.quadLeftColor = color;
                break;
        }
    }

    private static void swapRegionColors(int regionA, int regionB) {
        DHModConfig config = DHModConfig.INSTANCE;
        int colorA = getRegionColor(config, regionA);
        int colorB = getRegionColor(config, regionB);
        setRegionColor(config, regionA, colorB);
        setRegionColor(config, regionB, colorA);
    }

    /**
     * 无条件交换整行物品（包括空位）。
     * @param rowAStart 物品栏索引起始（0, 9, 18, 27）
     * @param rowBStart 物品栏索引起始
     */
    private static void swapTwoEntireRows(int rowAStart, int rowBStart) {
        for (int i = 0; i < 9; i++) {
            swapSlots(rowAStart + i, rowBStart + i);
        }
    }

    /**
     * 交换两个物品栏槽位（通过三次 PICKUP 操作，安全且不依赖快捷栏关系）。
     * @param slotA 物品栏索引（0~35）
     * @param slotB 物品栏索引（0~35）
     */
    private static void swapSlots(int slotA, int slotB) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen != null || client.interactionManager == null || client.player == null) return;
        ScreenHandler handler = client.player.playerScreenHandler;
        int syncId = handler.syncId;

        int screenSlotA = inventoryIndexToScreenSlot(slotA);
        int screenSlotB = inventoryIndexToScreenSlot(slotB);

        // 如果启用了 SWAP，且一方是快捷栏（0~8），另一方是背包（9~35），则使用 SWAP
        if (DHModConfig.INSTANCE.useSwapForHotbar) {
            boolean aIsHotbar = (slotA >= 0 && slotA <= 8);
            boolean bIsHotbar = (slotB >= 0 && slotB <= 8);
            if (aIsHotbar != bIsHotbar) {
                int hotbarSlot = aIsHotbar ? slotA : slotB;
                int screenInventorySlot = aIsHotbar ? screenSlotB : screenSlotA;
                client.interactionManager.clickSlot(syncId, screenInventorySlot, hotbarSlot, SlotActionType.SWAP, client.player);
                return;
            }
        }

        // 标准的三次点击交换
        client.interactionManager.clickSlot(syncId, screenSlotA, 0, SlotActionType.PICKUP, client.player);
        client.interactionManager.clickSlot(syncId, screenSlotB, 0, SlotActionType.PICKUP, client.player);
        client.interactionManager.clickSlot(syncId, screenSlotA, 0, SlotActionType.PICKUP, client.player);
    }

    /**
     * 将玩家物品栏索引（0~35）转换为 playerScreenHandler 中的槽位 ID。
     */
    private static int inventoryIndexToScreenSlot(int invIndex) {
        // 0~8  -> 36~44 (快捷栏)
        // 9~35 -> 9~35 (主背包)
        if (invIndex < 9) {
            return 36 + invIndex;
        } else {
            return invIndex;
        }
    }
}
