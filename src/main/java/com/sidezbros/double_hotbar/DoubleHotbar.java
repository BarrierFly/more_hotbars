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
    /** 当前选中的下方快捷栏格子（0~8）。0~8 永远是真实快捷栏。 */
    public static int extendedHotbarSlot = 0;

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

    // --- 原模组保留字段 ---
    private static KeyBinding keyBinding;
    private static KeyBinding modifierKeyBinding;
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

        // 每一 tick 处理按键和滚轮（滚轮逻辑在 MouseMixin 中）
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (DHModConfig.INSTANCE.disableMod) return;
            if (DHModConfig.INSTANCE.quadHotbar) {
                // ========== 四行模式 ==========
                if (!QuadHotbarLayout.isActive()) return;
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
                            // 长按以及 Ctrl+R 组合在新布局中暂时禁用。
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
                    int realSlot = client.player.getInventory().getSelectedSlot();
                    int expectedSlot = extendedHotbarSlot % 9;
                    if (realSlot != expectedSlot) {
                        extendedHotbarSlot = realSlot;
                    }
                }
            } else {
                // ========== 双行模式（原版逻辑，完全复原） ==========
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

    // ==================== 核心交换逻辑 ====================

    /**
     * 由滚轮事件调用（在 MouseMixin 中）。
     * 上滚向左，下滚向右；越过 0~8 边界时四区按规则旋转。
     *
     * @param amount 滚动量：正数向上滚，负数向下滚
     */
    public static void onMouseScroll(double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || DHModConfig.INSTANCE.disableMod || !DHModConfig.INSTANCE.quadHotbar) return;

        int step = -(int) Math.signum(amount);
        if (step == 0) return;
        moveSelection(step);
    }

    /**
     * 在当前下方快捷栏内移动选中格；越过边界时旋转四个区域。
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
     * 短按 R：上下两区互换，同时左右两区互换。
     */
    private static void onSwapKeyPressed() {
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

        client.player.playSound(WOOSH_SOUND_EVENT, 0.01f * DHModConfig.INSTANCE.wooshVolume, 1f);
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

    /** Starts the item/frame animation after a group switch has been applied. */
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
        client.player.getInventory().setSelectedSlot(keyIndex);

        if (doubleClick) {
            swapSelectedSlotWithAbove();
        }
    }

    /** 双击数字键：当前下方选中格与上方对应格交换。 */
    private void swapSelectedSlotWithAbove() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !canModifyInventory()) return;
        int slot = extendedHotbarSlot % 9;
        if (slot < 0) slot = 0;
        ItemStack bottomStack = client.player.getInventory().getStack(slot).copy();
        ItemStack topStack = client.player.getInventory().getStack(TOP_START + slot).copy();
        swapSlots(slot, TOP_START + slot);
        QuadHotbarAnimation.startSingleSlotSwap(
                QuadHotbarAnimation.REGION_BOTTOM, slot,
                QuadHotbarAnimation.REGION_TOP, slot,
                bottomStack, topStack,
                DHModConfig.INSTANCE.quadAnimationDurationMs,
                DHModConfig.INSTANCE.quadAnimationBorderTransparency);
        client.player.playSound(WOOSH_SOUND_EVENT, 0.01f * DHModConfig.INSTANCE.wooshVolume, 1f);
    }

    // ==================== 底层槽位操作 ====================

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