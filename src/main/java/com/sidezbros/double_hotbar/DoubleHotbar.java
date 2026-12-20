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
     * 当前选中的虚拟槽位。全列两排模式为 0~17（0~8 左下、9~17 右下），
     * 两主两辅环形模式保持 0~8（真实快捷栏所在的下方行）。
     */
    public static int extendedHotbarSlot = 0;
    /**
     * 全列两排模式：true 表示左列为真实快捷栏，false 表示右列为真实快捷栏。
     * 不变量：leftIsRealHotbar == (extendedHotbarSlot < 9)。
     */
    public static boolean leftIsRealHotbar = true;

    // 防快速滚动/切换跨边界交换的计时
    private static long lastBorderSwapTime = 0;
    private static final long BORDER_SWAP_COOLDOWN = 250; // 毫秒

    // 目标区域 -> 来源区域，供环形模式切换动画使用（顺序：下、右、上、左）。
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

    // 全列两排左右完全镜像：所有组的槽位顺序反转。
    private static final int[] MIRROR_SLOT_MAP = {8, 7, 6, 5, 4, 3, 2, 1, 0};

    // --- 原模组保留字段 ---
    private static KeyBinding keyBinding;
    private static KeyBinding modifierKeyBinding;
    private static KeyBinding rotateCwKeyBinding;
    private static KeyBinding rotateCcwKeyBinding;
    private static KeyBinding swapLeftRightKeyBinding;
    private static KeyBinding mirrorLeftRightKeyBinding;
    private boolean[] hotbarKeys = new boolean[10];
    private boolean[] quadCtrlState = new boolean[9];
    private long[] timer = new long[10];
    private boolean alreadySwapped = false;
    private boolean ctrlWhenRPressed = false;

    public static final Identifier WOOSH_SOUND_ID = Identifier.of("double_hotbar", "woosh");
    private static final KeyBinding.Category KEYBIND_CATEGORY = KeyBinding.Category.create(Identifier.of("double_hotbar", "keybinds"));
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

        rotateCwKeyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.rotate_cw", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));
        rotateCcwKeyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.rotate_ccw", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));
        swapLeftRightKeyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.swap_left_right", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));
        mirrorLeftRightKeyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.double_hotbar.mirror_left_right", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KEYBIND_CATEGORY));

        // 每一 tick 处理按键和滚轮（滚轮逻辑在 MouseMixin 中）
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (DHModConfig.INSTANCE.disableMod) {
                drainKeys(rotateCwKeyBinding, rotateCcwKeyBinding,
                        swapLeftRightKeyBinding, mirrorLeftRightKeyBinding);
                return;
            }
            if (DHModConfig.INSTANCE.quadHotbar) {
                // ========== 四行模式 ==========
                if (!QuadHotbarLayout.isActive()) {
                    drainKeys(rotateCwKeyBinding, rotateCcwKeyBinding,
                            swapLeftRightKeyBinding, mirrorLeftRightKeyBinding);
                    return;
                }
                if (DHModConfig.INSTANCE.quadFullColumnMode) {
                    // 全列两排模式：清空只属于环形模式的旋转键队列
                    drainKeys(rotateCwKeyBinding, rotateCcwKeyBinding);
                    handleFullColumnTick(client);
                } else {
                    // 两主两辅环形模式：清空只属于全列两排模式的按键队列
                    drainKeys(swapLeftRightKeyBinding, mirrorLeftRightKeyBinding);
                    handleRingTick(client);
                }
            } else {
                // ========== 双行模式（原版逻辑，完全复原） ==========
                drainKeys(rotateCwKeyBinding, rotateCcwKeyBinding,
                        swapLeftRightKeyBinding, mirrorLeftRightKeyBinding);
                handleDoubleRowTick(client);
            }
        });
    }

    private static void drainKeys(KeyBinding... keys) {
        for (KeyBinding key : keys) {
            if (key == null) continue;
            while (key.wasPressed()) {
                // 仅消费队列，避免切换模式后残留触发
            }
        }
    }

    private void handleFullColumnTick(MinecraftClient client) {
        // 从环形模式切入全列两排模式时同步真实快捷栏所在侧（环形模式槽位 0~8 → 左侧）
        leftIsRealHotbar = extendedHotbarSlot < 9;

        // ----- R 交换键：历史全列两排逻辑（短按/长按/Ctrl 组合） -----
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
                            performCtrlShortSwapFull();
                        } else if (DHModConfig.INSTANCE.holdToSwapBar) {
                            swapSelectedSlotWithAboveFull();
                        } else {
                            onSwapKeyPressedFull();
                        }
                    }
                    this.alreadySwapped = false;
                }
            }
            if (!this.alreadySwapped && keyBinding.isPressed()
                    && Instant.now().toEpochMilli() - timer[9] > DHModConfig.INSTANCE.holdTime) {
                if (ctrlWhenRPressed) {
                    performCtrlLongSwapFull();
                } else if (DHModConfig.INSTANCE.holdToSwapBar) {
                    onSwapKeyPressedFull();
                } else {
                    swapSelectedSlotWithAboveFull();
                }
                this.alreadySwapped = true;
            }
        } else {
            while (keyBinding.wasPressed()) {
                if (modifierKeyBinding.isPressed()) {
                    performCtrlShortSwapFull();
                } else {
                    onSwapKeyPressedFull();
                }
            }
        }

        handleFullColumnNumberKeys(client);

        // ----- 新增：左右按区调换 / 左右完全镜像 -----
        while (swapLeftRightKeyBinding.wasPressed()) {
            performSwapLeftRight();
        }
        while (mirrorLeftRightKeyBinding.wasPressed()) {
            performMirrorLeftRight();
        }

        // 同步外部 selectedSlot 变化（服务器/其他模组）
        if (client.player != null) {
            int realSlot = client.player.getInventory().getSelectedSlot();
            int expectedSlot = extendedHotbarSlot % 9;
            if (realSlot != expectedSlot) {
                extendedHotbarSlot = (leftIsRealHotbar ? 0 : 9) + realSlot;
            }
        }
    }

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
                    // 长按以及 Ctrl+R 组合在环形布局中暂时禁用。
                    if (shortPress && !ctrlWhenRPressed) {
                        onSwapKeyPressedRing();
                    }
                    this.alreadySwapped = false;
                }
            }
        } else {
            while (keyBinding.wasPressed()) {
                if (!modifierKeyBinding.isPressed()) {
                    onSwapKeyPressedRing();
                }
            }
        }

        handleRingNumberKeys(client);

        // 新增：两主两辅模式顺时针 / 逆时针旋转 90°
        while (rotateCwKeyBinding.wasPressed()) {
            if (canModifyInventory()) {
                rotateGroupsRight();
                playWoosh(client.player);
            }
        }
        while (rotateCcwKeyBinding.wasPressed()) {
            if (canModifyInventory()) {
                rotateGroupsLeft();
                playWoosh(client.player);
            }
        }

        // 同步外部 selectedSlot 变化（服务器/其他模组），并保证槽位始终在 0~8
        if (client.player != null) {
            int realSlot = client.player.getInventory().getSelectedSlot();
            int expectedSlot = extendedHotbarSlot % 9;
            if (realSlot != expectedSlot || extendedHotbarSlot < 0 || extendedHotbarSlot > 8) {
                extendedHotbarSlot = realSlot;
            }
        }
    }

    private void handleDoubleRowTick(MinecraftClient client) {
        if (DHModConfig.INSTANCE.holdToSwap) {
            if (keyBinding.isPressed() != this.hotbarKeys[9]) {
                this.hotbarKeys[9] = keyBinding.isPressed();
                if (keyBinding.isPressed()) {
                    timer[9] = Instant.now().toEpochMilli();
                } else {
                    if (Instant.now().toEpochMilli() - timer[9] < DHModConfig.INSTANCE.holdTime) {
                        this.swapStack(client.player, !DHModConfig.INSTANCE.holdToSwapBar, client.player.getInventory().getSelectedSlot());
                    } else {
                        this.alreadySwapped = false;
                    }
                }
            }
            if (!this.alreadySwapped && keyBinding.isPressed()
                    && Instant.now().toEpochMilli() - timer[9] > DHModConfig.INSTANCE.holdTime) {
                this.swapStack(client.player, DHModConfig.INSTANCE.holdToSwapBar, client.player.getInventory().getSelectedSlot());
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

    // ==================== 核心交换逻辑 ====================

    /**
     * 由滚轮事件调用（在 MouseMixin 中）。按显示模式分派：
     * 全列两排模式在 18 个底部槽位间循环并跨区交换真实快捷栏行；
     * 环形模式在下方 0~8 移动，越界时旋转四区。
     *
     * @param amount 滚动量：正数向上滚，负数向下滚
     */
    public static void onMouseScroll(double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || DHModConfig.INSTANCE.disableMod || !DHModConfig.INSTANCE.quadHotbar) return;

        int step = -(int) Math.signum(amount);
        if (step == 0) return;
        if (DHModConfig.INSTANCE.quadFullColumnMode) {
            scrollFullColumn(client, step);
        } else {
            moveSelection(step);
        }
    }

    // -------------------- 全列两排模式 --------------------

    /**
     * 全列两排滚轮：在 0~17 虚拟槽位间循环。跨越左右半区时把真实快捷栏行
     * (0~8) 与背包最底行 (27~35) 整行交换，视觉不变、无动画、无音效。
     */
    private static void scrollFullColumn(MinecraftClient client, int step) {
        if (client.player == null) return;
        int oldSlot = extendedHotbarSlot;
        int newSlot = oldSlot + step;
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
            swapBottomAndLeftColors();
            lastBorderSwapTime = now;
        }

        extendedHotbarSlot = newSlot;
        client.player.getInventory().setSelectedSlot(newSlot % 9);
    }

    private static void swapBottomAndLeftColors() {
        DHModConfig config = DHModConfig.INSTANCE;
        int bottom = config.quadBottomColor;
        int left = config.quadLeftColor;
        config.quadBottomColor = left;
        config.quadLeftColor = bottom;
        DHModConfig.save();
    }

    private void handleFullColumnNumberKeys(MinecraftClient client) {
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
                    selectSlotFull(i, ctrlDown, doubleClick);
                    timer[i] = now;
                    quadCtrlState[i] = ctrlDown;
                }
            }
        }
    }

    /**
     * 全列两排数字键：1~9 选择左侧（下侧）半区，Ctrl+1~9 选择右侧（上侧）半区；
     * 跨越左右半区时先整行交换 0~8 与 27~35。双击时交换选中格与其上方对应格。
     */
    private void selectSlotFull(int keyIndex, boolean ctrl, boolean doubleClick) {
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
            swapBottomAndLeftColors();
            lastBorderSwapTime = now;
        }

        extendedHotbarSlot = targetSlot;
        client.player.getInventory().setSelectedSlot(targetSlot % 9);

        if (doubleClick) {
            swapSelectedSlotWithAboveFull();
        }
    }

    /**
     * 全列两排单格交换（双击数字 / 长按单格交换）：
     * 左真实：inventory selected(0~8) <-> selected+18(18~26)；
     * 右真实：inventory selected(0~8) <-> selected+9(9~17)。
     * 不改颜色，播放 woosh，使用单格飞行动画。
     */
    private void swapSelectedSlotWithAboveFull() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        int selected = extendedHotbarSlot % 9;
        if (selected < 0) selected = 0;

        int targetStart;
        int targetRegion;
        if (leftIsRealHotbar) {
            targetStart = TOP_START;
            targetRegion = QuadHotbarAnimation.REGION_TOP;
        } else {
            targetStart = RIGHT_START;
            targetRegion = QuadHotbarAnimation.REGION_RIGHT;
        }

        ItemStack bottomStack = client.player.getInventory().getStack(selected).copy();
        ItemStack aboveStack = client.player.getInventory().getStack(targetStart + selected).copy();
        QuadHotbarLayout.LayoutSnapshot layout = captureLayout();
        swapSlots(selected, targetStart + selected);
        QuadHotbarAnimation.startSingleSlotSwap(
                layout, layout,
                QuadHotbarAnimation.REGION_BOTTOM, selected,
                targetRegion, selected,
                bottomStack, aboveStack,
                DHModConfig.INSTANCE.quadAnimationDurationMs,
                DHModConfig.INSTANCE.quadAnimationBorderTransparency);
        playWoosh(client.player);
    }

    /**
     * 全列两排短按 R：上下调换（两列各自底<->顶整行交换）。
     * 左真实：0<->18 且 27<->9；右真实：0<->9 且 27<->18。
     */
    private static void onSwapKeyPressedFull() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        QuadHotbarLayout.LayoutSnapshot fromLayout = captureLayout();
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        DHModConfig config = DHModConfig.INSTANCE;
        int[] sourceByTarget;

        if (leftIsRealHotbar) {
            swapTwoEntireRows(BOTTOM_START, TOP_START);
            swapTwoEntireRows(LEFT_START, RIGHT_START);
            int bottom = config.quadBottomColor;
            int top = config.quadTopColor;
            config.quadBottomColor = top;
            config.quadTopColor = bottom;
            int left = config.quadLeftColor;
            int right = config.quadRightColor;
            config.quadLeftColor = right;
            config.quadRightColor = left;
            sourceByTarget = new int[] {2, 3, 0, 1};
        } else {
            swapTwoEntireRows(BOTTOM_START, RIGHT_START);
            swapTwoEntireRows(LEFT_START, TOP_START);
            int bottom = config.quadBottomColor;
            int right = config.quadRightColor;
            config.quadBottomColor = right;
            config.quadRightColor = bottom;
            int left = config.quadLeftColor;
            int top = config.quadTopColor;
            config.quadLeftColor = top;
            config.quadTopColor = left;
            sourceByTarget = new int[] {1, 0, 3, 2};
        }
        DHModConfig.save();

        QuadHotbarLayout.LayoutSnapshot toLayout = captureLayout();
        startFullGroupAnimation(fromLayout, toLayout, sourceByTarget, before);
        playWoosh(client.player);
    }

    /**
     * 全列两排 Ctrl+短按 R：只交换真实快捷栏行与其上方行。
     * 左真实：0<->18（区域 0<->2）；右真实：0<->9（区域 0<->1）。
     */
    private static void performCtrlShortSwapFull() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        QuadHotbarLayout.LayoutSnapshot fromLayout = captureLayout();
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        DHModConfig config = DHModConfig.INSTANCE;
        int[] sourceByTarget;

        if (leftIsRealHotbar) {
            swapTwoEntireRows(BOTTOM_START, TOP_START);
            int bottom = config.quadBottomColor;
            int top = config.quadTopColor;
            config.quadBottomColor = top;
            config.quadTopColor = bottom;
            sourceByTarget = new int[] {2, -1, 0, -1};
        } else {
            swapTwoEntireRows(BOTTOM_START, RIGHT_START);
            int bottom = config.quadBottomColor;
            int right = config.quadRightColor;
            config.quadBottomColor = right;
            config.quadRightColor = bottom;
            sourceByTarget = new int[] {1, 0, -1, -1};
        }
        DHModConfig.save();

        QuadHotbarLayout.LayoutSnapshot toLayout = captureLayout();
        startFullGroupAnimation(fromLayout, toLayout, sourceByTarget, before);
        playWoosh(client.player);
    }

    /**
     * 全列两排 Ctrl+长按 R：只交换另一底部行与其上方行。
     * 左真实：27<->9（区域 3<->1）；右真实：27<->18（区域 3<->2）。
     */
    private static void performCtrlLongSwapFull() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        QuadHotbarLayout.LayoutSnapshot fromLayout = captureLayout();
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        DHModConfig config = DHModConfig.INSTANCE;
        int[] sourceByTarget;

        if (leftIsRealHotbar) {
            swapTwoEntireRows(LEFT_START, RIGHT_START);
            int left = config.quadLeftColor;
            int right = config.quadRightColor;
            config.quadLeftColor = right;
            config.quadRightColor = left;
            sourceByTarget = new int[] {-1, 3, -1, 1};
        } else {
            swapTwoEntireRows(LEFT_START, TOP_START);
            int left = config.quadLeftColor;
            int top = config.quadTopColor;
            config.quadLeftColor = top;
            config.quadTopColor = left;
            sourceByTarget = new int[] {-1, -1, 3, 2};
        }
        DHModConfig.save();

        QuadHotbarLayout.LayoutSnapshot toLayout = captureLayout();
        startFullGroupAnimation(fromLayout, toLayout, sourceByTarget, before);
        playWoosh(client.player);
    }

    /**
     * 全列两排：左右按区调换。整列左右区域作为整体交换，组内 9 格顺序不变。
     * 交换 inventory 行 18~26 <-> 9~17（同索引），交换颜色 top<->right，
     * 翻转 leftIsRealHotbar 与 extendedHotbarSlot 的左右侧，selectedSlot 不变。
     * 四组都做左右飞行动画（旧布局坐标 -> 新布局坐标）。
     */
    private static void performSwapLeftRight() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        DHModConfig config = DHModConfig.INSTANCE;
        QuadHotbarLayout.LayoutSnapshot fromLayout = captureLayout();
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);

        swapTwoEntireRows(TOP_START, RIGHT_START);
        int top = config.quadTopColor;
        int right = config.quadRightColor;
        config.quadTopColor = right;
        config.quadRightColor = top;
        DHModConfig.save();

        leftIsRealHotbar = !leftIsRealHotbar;
        extendedHotbarSlot = extendedHotbarSlot < 9
                ? extendedHotbarSlot + 9 : extendedHotbarSlot - 9;

        QuadHotbarLayout.LayoutSnapshot toLayout = captureLayout();
        // 目标 0<-0（随左右翻转换边），1<-2，2<-1，3<-3（随左右翻转换边）
        int[] sourceByTarget = new int[] {0, 2, 1, 3};
        startFullGroupAnimation(fromLayout, toLayout, sourceByTarget, before);
        playWoosh(client.player);
    }

    /**
     * 全列两排：左右完全镜像。整幅 2×2 左右镜像，左右区域互换且每组 9 格反转。
     * 固定置换（与操作前 leftIsRealHotbar 无关）：
     *   18+i <-> 17-i (i=0..8)；反转 0~8；反转 27~35。
     * 交换颜色 top<->right，翻转 leftIsRealHotbar，选中格索引 8-oldIndex。
     */
    private static void performMirrorLeftRight() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        DHModConfig config = DHModConfig.INSTANCE;
        QuadHotbarLayout.LayoutSnapshot fromLayout = captureLayout();
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);

        for (int i = 0; i < 9; i++) {
            swapSlots(TOP_START + i, RIGHT_START + (8 - i)); // 18+i <-> 17-i
        }
        for (int i = 0; i < 4; i++) {
            swapSlots(BOTTOM_START + i, BOTTOM_START + (8 - i));
        }
        for (int i = 0; i < 4; i++) {
            swapSlots(LEFT_START + i, LEFT_START + (8 - i));
        }

        int top = config.quadTopColor;
        int right = config.quadRightColor;
        config.quadTopColor = right;
        config.quadRightColor = top;
        DHModConfig.save();

        leftIsRealHotbar = !leftIsRealHotbar;
        int oldIndex = extendedHotbarSlot % 9;
        if (oldIndex < 0) oldIndex = 0;
        int newIndex = 8 - oldIndex;
        extendedHotbarSlot = (leftIsRealHotbar ? 0 : 9) + newIndex;
        client.player.getInventory().setSelectedSlot(newIndex);

        QuadHotbarLayout.LayoutSnapshot toLayout = captureLayout();
        int[] sourceByTarget = new int[] {0, 2, 1, 3};
        startFullGroupAnimation(fromLayout, toLayout, sourceByTarget, MIRROR_SLOT_MAP, before);
        playWoosh(client.player);
    }

    private static QuadHotbarLayout.LayoutSnapshot captureLayout() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return null;
        return QuadHotbarLayout.captureSnapshot(
                client.getWindow().getScaledWidth(),
                client.getWindow().getScaledHeight());
    }

    private static void startFullGroupAnimation(QuadHotbarLayout.LayoutSnapshot fromLayout,
                                                QuadHotbarLayout.LayoutSnapshot toLayout,
                                                int[] sourceByTarget, ItemStack[][] before) {
        startFullGroupAnimation(fromLayout, toLayout, sourceByTarget, null, before);
    }

    private static void startFullGroupAnimation(QuadHotbarLayout.LayoutSnapshot fromLayout,
                                                QuadHotbarLayout.LayoutSnapshot toLayout,
                                                int[] sourceByTarget,
                                                int[] sourceSlotByTargetSlot,
                                                ItemStack[][] before) {
        DHModConfig config = DHModConfig.INSTANCE;
        int[] targetColors = new int[] {
                config.quadBottomColor,
                config.quadRightColor,
                config.quadTopColor,
                config.quadLeftColor
        };
        if (sourceSlotByTargetSlot == null) {
            QuadHotbarAnimation.startGroupSwitch(
                    fromLayout, toLayout, sourceByTarget, before, targetColors,
                    config.quadAnimationDurationMs, config.quadAnimationBorderTransparency);
        } else {
            QuadHotbarAnimation.startGroupSwitch(
                    fromLayout, toLayout, sourceByTarget, sourceSlotByTargetSlot, before,
                    targetColors, config.quadAnimationDurationMs,
                    config.quadAnimationBorderTransparency);
        }
    }

    // -------------------- 两主两辅环形模式 --------------------

    /**
     * 环形模式在当前下方快捷栏内移动选中格；越过边界时旋转四个区域。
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
        client.player.getInventory().setSelectedSlot(newSlot);
    }

    /**
     * 环形模式短按 R：上下两区互换，同时左右两区互换。
     */
    private static void onSwapKeyPressedRing() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;

        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);
        swapTwoEntireRows(BOTTOM_START, TOP_START);
        swapTwoEntireRows(RIGHT_START, LEFT_START);

        DHModConfig config = DHModConfig.INSTANCE;
        int bottom = config.quadBottomColor;
        int right = config.quadRightColor;
        int top = config.quadTopColor;
        int left = config.quadLeftColor;
        config.quadBottomColor = top;
        config.quadTopColor = bottom;
        config.quadRightColor = left;
        config.quadLeftColor = right;
        DHModConfig.save();
        startGroupAnimation(SWAP_PAIR_SOURCES, before);

        playWoosh(client.player);
    }

    /**
     * 向右越过边界：右 -> 下，上 -> 右，左 -> 上，下 -> 左。
     */
    private static void rotateGroupsRight() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);

        swapTwoEntireRows(BOTTOM_START, RIGHT_START);
        swapTwoEntireRows(LEFT_START, RIGHT_START);
        swapTwoEntireRows(TOP_START, RIGHT_START);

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
        startGroupAnimation(ROTATE_RIGHT_SOURCES, before);
    }

    /**
     * 向左越过边界：上 -> 下，右 -> 上，下 -> 右，左 -> 下。
     */
    private static void rotateGroupsLeft() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        ItemStack[][] before = QuadHotbarAnimation.snapshot(client.player);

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
        startGroupAnimation(ROTATE_LEFT_SOURCES, before);
    }

    /** Starts the item/frame animation after a ring group switch has been applied. */
    private static void startGroupAnimation(int[] sourceByTarget, ItemStack[][] before) {
        DHModConfig config = DHModConfig.INSTANCE;
        QuadHotbarAnimation.startGroupSwitch(
                sourceByTarget,
                before,
                new int[] {
                        config.quadBottomColor,
                        config.quadRightColor,
                        config.quadTopColor,
                        config.quadLeftColor
                },
                config.quadAnimationDurationMs,
                config.quadAnimationBorderTransparency);
    }

    private void handleRingNumberKeys(MinecraftClient client) {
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
                    selectSlotRing(i, ctrlDown, doubleClick);
                    timer[i] = now;
                    quadCtrlState[i] = ctrlDown;
                }
            }
        }
    }

    /**
     * @param ctrl true 表示 Ctrl+数字：先把右侧区域旋转到下方，再选择该格。
     * @param doubleClick 双击时把选中的下方格子与上方对应格交换。
     */
    private void selectSlotRing(int keyIndex, boolean ctrl, boolean doubleClick) {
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
        client.player.getInventory().setSelectedSlot(keyIndex);

        if (doubleClick) {
            swapSelectedSlotWithAboveRing();
        }
    }

    /** 环形模式双击数字键：当前下方选中格与上方对应格交换。 */
    private void swapSelectedSlotWithAboveRing() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        int slot = extendedHotbarSlot % 9;
        if (slot < 0) slot = 0;
        ItemStack bottomStack = client.player.getInventory().getStack(slot).copy();
        ItemStack topStack = client.player.getInventory().getStack(TOP_START + slot).copy();
        QuadHotbarLayout.LayoutSnapshot layout = captureLayout();
        swapSlots(slot, TOP_START + slot);
        QuadHotbarAnimation.startSingleSlotSwap(
                layout, layout,
                QuadHotbarAnimation.REGION_BOTTOM, slot,
                QuadHotbarAnimation.REGION_TOP, slot,
                bottomStack, topStack,
                DHModConfig.INSTANCE.quadAnimationDurationMs,
                DHModConfig.INSTANCE.quadAnimationBorderTransparency);
        playWoosh(client.player);
    }

    // ==================== 底层槽位操作 ====================

    private static void playWoosh(PlayerEntity player) {
        if (player == null) return;
        player.playSound(WOOSH_SOUND_EVENT, 0.01f * DHModConfig.INSTANCE.wooshVolume, 1f);
    }

    private static boolean canModifyInventory() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && client.interactionManager != null && client.currentScreen == null;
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
