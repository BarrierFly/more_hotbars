package com.sidezbros.double_hotbar;

import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.autoconfig.serializer.JanksonConfigSerializer;

@Config(name = "double_hotbar")
public class DHModConfig implements ConfigData {

    @ConfigEntry.Gui.Excluded
    public static DHModConfig INSTANCE;

    public static void init() {
        AutoConfig.register(DHModConfig.class, JanksonConfigSerializer::new);
        INSTANCE = AutoConfig.getConfigHolder(DHModConfig.class).getConfig();
        if (INSTANCE.sanitizeQuadColors()) {
            save();
        }
    }

    public static void save() {
        AutoConfig.getConfigHolder(DHModConfig.class).save();
    }

    // ========== 全局开关 ==========
    public boolean disableMod = false;

    // ========== 四区环形快捷栏模式 ==========
    @ConfigEntry.Gui.Tooltip
    public boolean quadHotbar = true;               // 启用四重快捷栏；关闭后恢复原版双行模式

    @ConfigEntry.Gui.Tooltip
    public boolean quadFullColumnMode = true;       // true=全列两排模式（默认），false=两主两辅环形模式

    // ========== 原版双行模式设置（quadHotbar=false 时有效） ==========
    @ConfigEntry.BoundedDiscrete(min = 1, max = 3)
    public int inventoryRow = 3;                    // 额外显示的行（1=背包第一行，3=背包最后一行）

    @ConfigEntry.BoundedDiscrete(min = 0, max = 22)
    public int renderCrop = 0;                      // 裁剪底部像素（双行模式用）

    public boolean reverseBars = false;             // 交换底部两行与状态栏的位置

    // ========== 按键与交互 ==========
    public boolean holdToSwap = true;               // 启用按住 R 键交换
    public boolean holdToSwapBar = false;           // 长按 R 时交换整行
    public boolean allowDoubleTap = true;           // 允许双击数字键交换单格
    public boolean useSwapForHotbar = true;         // 对涉及快捷栏的交换使用 SWAP（修复服务器空位失败），关闭则用原版 PICKUP

    @ConfigEntry.BoundedDiscrete(min = 50, max = 1000)
    public int holdTime = 200;                      // 长按判定时间（毫秒）

    @ConfigEntry.BoundedDiscrete(min = 150, max = 600)
    public int doubleTapWindow = 300;               // 双击判定窗口（毫秒）

    // ========== 视觉 ==========
    public boolean displayDoubleHotbar = true;     // 是否显示额外的快捷栏（双行或四行都受此控制）

    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int shift = 0;                          // 整个快捷栏区域向上移动的像素数

    // 手持物品名称最大上移量（相对状态栏底部的像素数），防止与状态栏重叠
    @ConfigEntry.BoundedDiscrete(min = 0, max = 200)
    public int tooltipOffset = 40;

    // ========== 四重快捷栏切换动画 ==========
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 2000)
    public int quadAnimationDurationMs = 200;       // 切换动画时长（毫秒），0 关闭动画

    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int quadAnimationBorderTransparency = 70; // 动画中彩色边框的透明度（%），70 表示 70% 透明

    @ConfigEntry.Gui.Tooltip
    public boolean quadDiscoSelection = true;       // 选中槽位边框叠加流光蹦迪灯效

    // ========== 四重快捷栏颜色 ==========
    // 0xRRGGBB。 -1 (或任何非法值) 表示字段丢失/损坏，会恢复为对应默认色。
    // 颜色属于物品组，会随快捷栏一起旋转/交换，并长期保存在配置文件中。
    // 默认色统一采用低饱和的柔和色调，并保持四色亮度接近，避免某一组边框过于抢眼。
    @ConfigEntry.Gui.Excluded
    public static final int DEFAULT_QUAD_BOTTOM_COLOR = 0xE0847D; // 柔和红
    @ConfigEntry.Gui.Excluded
    public static final int DEFAULT_QUAD_RIGHT_COLOR = 0xC29B44;  // 柔和黄
    @ConfigEntry.Gui.Excluded
    public static final int DEFAULT_QUAD_TOP_COLOR = 0x69B67B;    // 柔和绿
    @ConfigEntry.Gui.Excluded
    public static final int DEFAULT_QUAD_LEFT_COLOR = 0x67A6E6;   // 柔和蓝

    @ConfigEntry.Gui.Excluded
    public int quadBottomColor = -1;
    @ConfigEntry.Gui.Excluded
    public int quadRightColor = -1;
    @ConfigEntry.Gui.Excluded
    public int quadTopColor = -1;
    @ConfigEntry.Gui.Excluded
    public int quadLeftColor = -1;

    private boolean sanitizeQuadColors() {
        boolean changed = false;
        if (!isValidQuadColor(quadBottomColor)) {
            quadBottomColor = DEFAULT_QUAD_BOTTOM_COLOR;
            changed = true;
        }
        if (!isValidQuadColor(quadRightColor)) {
            quadRightColor = DEFAULT_QUAD_RIGHT_COLOR;
            changed = true;
        }
        if (!isValidQuadColor(quadTopColor)) {
            quadTopColor = DEFAULT_QUAD_TOP_COLOR;
            changed = true;
        }
        if (!isValidQuadColor(quadLeftColor)) {
            quadLeftColor = DEFAULT_QUAD_LEFT_COLOR;
            changed = true;
        }
        return changed;
    }

    public static boolean isValidQuadColor(int color) {
        return color >= 0 && color <= 0xFFFFFF;
    }

    // ========== 音效 ==========
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int wooshVolume = 100;                   // 交换音效音量
    // ========== Debug 功能 ==========
    public boolean debugMode = false;       // 开启物品栏槽位编号显示与槽位交换工具
}