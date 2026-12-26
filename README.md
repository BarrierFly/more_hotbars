## 中文

# 四重快捷栏 (Quad Hotbar)

> 魔改了双重快捷栏模组使其支持4重快捷栏的显示与快捷交互.  
> 目前支持我的世界 1.21.9–26.1.2 版本

**四重快捷栏 (Quad Hotbar)** 是双重快捷栏 (Double Hotbar) 模组的一个分支版本，灵感来源于 多重快捷栏、忄夬扌疌木兰 及 HyskLongHotbar 模组。  
本模组**完整保留**了原双重快捷栏的全部功能，并在四重快捷栏模式（`quadHotbar=true`）中提供两种可切换的显示模式：

- **全列两排模式**（`quadFullColumnMode=true`，**默认**）：2×2 四个完整的 9 格行，共 36 个物品格。
- **两主两辅环形模式**（`quadFullColumnMode=false`）：下方 0–8 为真实快捷栏，上方 18–26 居中，左右各一个 3×3 区域（27–35、9–17）。

> **注意**  
> 本模组**并不会**实际扩展玩家的快捷栏容量或背包容量，它只改变了 HUD 显示和物品切换逻辑。  
> 本模组纯客户端运行，服务器无需安装。

### 主要特性
1. **两种四重快捷栏显示模式** – 全列两排模式（默认）与两主两辅环形模式，可在配置中随时切换；切换模式时状态会自动保持一致。
2. **物品组颜色** – 每个物品组（0–8 红、9–17 黄、18–26 绿、27–35 蓝）外圈有一层 2px 半透明颜色边框；颜色随物品组一起旋转/交换/镜像，并保存在配置文件中。
3. **切换动画** – 组切换、行交换、左右调换与镜像时，物品以匀速飞向目标格子并同步缩放，彩色边框随组飞向新位置；动画坐标在操作前后做快照，因此左右翻转时不会错位。时长默认 0.2 秒，飞行边框默认 70% 透明。单格交换只播放物品飞行动画，不播放边框动画；部分组交换时未参与的组保持静态可见。
4. **保留原双重快捷栏全部功能** – 双行模式（`quadHotbar=false`）下的长按交换、双击窗口、音效等完全可用。
5. **HUD 避让** – 状态栏、坐骑生命/跳跃条、经验条与等级、手持物品名称提示、动作栏文字会自动上移；聊天栏与字幕在会与快捷栏区域重叠时也会上移。通过 Fabric HUD API 注册的其他模组 HUD（例如 mc-100days 的日期文字）仅在与快捷栏区域、手持物品名称提示或已被避让上移的其他 HUD 冲突时才会整体上移；未发生冲突的 HUD 保持原位。
6. **选中槽位灯效** – 在真实快捷栏选中格的高亮贴图上叠加一圈虹彩霓虹色带，整条连续渐变色带缓慢变色、无明显旋转感，无分块；保留霓虹配色、节拍白闪与星点，无移动白点及拖尾。只影响这一个槽位的边框，原版/资源包贴图仍然保留。节奏在约 1.6–4.0 拍/秒之间变化，两个四重快捷栏模式均生效，可用 `quadDiscoSelection` 关闭。

### 全列两排模式（`quadFullColumnMode=true`，默认）
#### 布局说明
> 左上：18–26（绿） | 右上：9–17（黄）  
> 左下：0–8（红，真实快捷栏） | 右下：27–35（蓝）  
> 或  
> 左下：27–35（蓝） | 右下：0–8（红，真实快捷栏）

- 整体居中：`leftX = scaledWidth / 2 - 181`，`rightX = leftX + 181`；`bottomY = scaledHeight - 21 - shift`，`topY = bottomY - 21`。
- 固定行（上方，或 `reverseBars=true` 时的下方）：左上 = 18–26（绿），右上 = 9–17（黄）。
- 动态行（下方，或 `reverseBars=true` 时的上方）：左列 = `leftIsRealHotbar ? 0–8 : 27–35`；右列 = `leftIsRealHotbar ? 27–35 : 0–8`。
- 真实快捷栏所在行绘制选中高亮，`highlightSlot = extendedHotbarSlot % 9`；`extendedHotbarSlot` 为 0–17 虚拟底部槽位（0–8 左下、9–17 右下），`leftIsRealHotbar` 表示真实快捷栏在左列还是右列。
- 副手槽与攻击指示器位于左右两列外侧，并与真实快捷栏所在行对齐。
- `reverseBars` 在全列两排模式下交换上下两排位置（固定 18/9 行与动态 0/27 行对调）。

#### 操作逻辑
- **滚轮**：在底部 18 个虚拟槽位（0–17）内循环移动：`newSlot = oldSlot - signum(amount)`。跨越左右半区时交换真实快捷栏行与另一底部行（inventory 0–8 ↔ 27–35），同步交换红/蓝颜色，并翻转 `leftIsRealHotbar`；跨区时视觉不变，不播放动画和音效（250ms 冷却）。
- **数字键 1–9**：选择当前动态行左侧格子（`targetSlot = keyIndex`）；`Ctrl`（可配置）+ `1`–`9` 选择右侧格子（`targetSlot = keyIndex + 9`）。跨越左右半区时同样交换 0–8 ↔ 27–35、同步颜色与 `leftIsRealHotbar`（250ms 冷却，无动画/音效）。
- **双击数字**：在 `allowDoubleTap` 开启时，双击 `1`–`9`（或 `Ctrl` + 双击）交换当前选中格与其上方对应格：左列为真实快捷栏时交换 `selected`（0–8）↔ `selected + 18`（18–26），右列为真实快捷栏时交换 `selected`（0–8）↔ `selected + 9`（9–17）。不改颜色，播放 woosh，使用单格飞行动画。
- **R 交换键（历史全列两排行为）**：
  - `holdToSwap=true`（默认）：
    - 短按 `R`：上下整行调换（两列各自底↔顶整行交换）：左列为真实快捷栏时 `0↔18` 且 `27↔9`；右列为真实快捷栏时 `0↔9` 且 `27↔18`；对应颜色随行互换，四组都参与动画。
    - 长按 `R`：交换当前选中格与其上方对应格（单格交换，同上）。
    - `Ctrl`（可配置）+ 短按 `R`：只交换真实快捷栏行与其上方行（左真实 `0↔18`，右真实 `0↔9`）；动画只动这两组，另外两组保持静态可见。
    - `Ctrl` + 长按 `R`：只交换另一底部行与其上方行（左真实 `27↔9`，右真实 `27↔18`）；动画只动这两组，另外两组保持静态可见。
    - `holdToSwapBar=true` 时短按/长按行为对调：短按交换单格、长按交换整行；`Ctrl` 组合不受影响。
  - `holdToSwap=false`：每次按 `R` 执行整行上下调换；`Ctrl` + `R` 只交换真实快捷栏行与其上方行。
  - 所有行交换继续遵循 `useSwapForHotbar` 的 `SWAP` / `PICKUP` 行为，并播放 woosh 音效。
- **左右按区调换键**（`key.double_hotbar.swap_left_right`，默认未绑定）：整列左右区域作为整体交换，组内 9 格顺序不变：
  - inventory 18–26 ↔ 9–17 与 0–8 ↔ 27–35（同索引 `i ↔ i`）；颜色 `top ↔ right`、`bottom ↔ left`；
  - 不翻转 `leftIsRealHotbar`，也不移动 `extendedHotbarSlot`，因此选中高亮保留在原屏幕位置，只有物品在它下方交换；
  - 左上↔右上、左下↔右下，全部 36 格物品左右飞行动画；播放 woosh。
- **左右完全镜像键**（`key.double_hotbar.mirror_left_right`，默认未绑定）：整幅 2×2 左右镜像，左右区域互换且每个区域 9 格顺序反转：
  - 固定置换：`18+i ↔ 17-i`（i=0..8，即 18↔17、19↔16、…、26↔9）；`0+i ↔ 35-i`（i=0..8，即 0↔35、1↔34、…、8↔27）；
  - 颜色 `top ↔ right`、`bottom ↔ left`；
  - 不翻转 `leftIsRealHotbar`，也不移动 `extendedHotbarSlot`，因此选中高亮保留在原屏幕位置，只有物品在它下方镜像交换；
  - 全部 36 格物品按镜像目标位置飞行（槽位映射 `i → 8-i`、组左右互换），四条彩色边框随组飞向新位置并使用新颜色；播放 woosh。

### 两主两辅环形模式（`quadFullColumnMode=false`）
> 　　　　上方：18–26（绿）  
> 左：27–35（蓝）　下方：0–8（红）　右：9–17（黄）

- 下方 0–8 始终是真实快捷栏，选中框始终显示在下方；`extendedHotbarSlot` 保持 0–8。
- **滚轮**：在下方 0–8 内移动；越过边界时四个区域的物品顺次旋转（向右出界：右→下、上→右、左→上、下→左；向左出界时相反），使下一组物品进入下方真实快捷栏。
- **数字键 1–9**：选择下方格子；`Ctrl`（可配置）+ `1`–`9` 先切换到下一组（向右旋转）并选择该格。
- **双击数字**：在 `allowDoubleTap` 开启时，双击 `1`–`9`（或 `Ctrl` + 双击）交换下方选中格与上方对应格（`selected ↔ 18 + selected`）。
- **短按 `R`**：对位互换（下↔上、右↔左），四组都参与动画并播放 woosh；长按 `R` 与 `Ctrl`+`R` 在两主两辅模式下暂不启用。
- **旋转键**（默认均未绑定）：
  - `key.double_hotbar.rotate_cw`：顺时针旋转 90°（右→下、上→右、左→上、下→左）。
  - `key.double_hotbar.rotate_ccw`：逆时针旋转 90°（上→下、右→上、下→右、左→下）。
  - 组内 9 格顺序不变，颜色随组移动，使用现有动画与配置时长/透明度，播放 woosh 音效。

### 默认操作（全列两排模式）
| 操作                                   | 按键                                      |
|----------------------------------------|-------------------------------------------|
| 选择左侧底部格子 1–9                   | `1` – `9`                                 |
| 选择右侧底部格子 1–9                   | `Ctrl`（可配置）+ `1` – `9`               |
| 双击交换当前选中格与上方对应格         | 双击 `1` – `9` 或 `Ctrl` + 双击           |
| 滚轮在 18 个底部格子间移动（跨区交换） | 鼠标滚轮                                  |
| 整行上下调换                           | 短按 `R`（可配置）                        |
| 交换单格与上方对应格                   | 长按 `R`（可配置，或 `holdToSwapBar=true` 时短按） |
| 只交换真实快捷栏行与其上方行           | `Ctrl`（可配置）+ 短按 `R`（可配置）      |
| 只交换另一底部行与其上方行             | `Ctrl`（可配置）+ 长按 `R`（可配置）      |
| 左右按区调换                           | 默认未绑定（`左右按区调换`）              |
| 左右完全镜像                           | 默认未绑定（`左右完全镜像`）              |

### 默认操作（两主两辅模式）
| 操作                     | 按键                            |
|--------------------------|--------------------------------|
| 对位互换（下↔上、右↔左） | 短按 `R`（可配置）               |
| 选择下方格子 1–9         | `1` – `9`                       |
| 切换到下一组并选择       | `Ctrl`（可配置） + `1` – `9`     |
| 双击交换下方选中格与上方 | 双击 `1` – `9`                   |
| 滚轮在下方移动/越界旋转  | 鼠标滚轮                          |
| 顺时针旋转 90°           | 默认未绑定（`顺时针旋转`）       |
| 逆时针旋转 90°           | 默认未绑定（`逆时针旋转`）       |
| 修饰键（可自定义）       | 默认 `Ctrl`（可配置）              |

新增的四个按键（`rotate_cw`、`rotate_ccw`、`swap_left_right`、`mirror_left_right`）**默认均未绑定**，且只在对应显示模式下生效；在非对应模式下按键队列也会被清空，不会在切换模式后残留触发。

你可以在 **选项 → 按键控制** 中自由修改所有键位。用于组合操作的修饰键也是一个独立的按键项（“四重快捷栏辅助热键”）。

### 安装方法
1. 安装对应版本的 **Fabric Loader**。
2. 下载 **Fabric API** 和**Cloth Config API**并放入 `mods` 文件夹。
3. 将 Quad Hotbar 模组文件放入 `mods` 文件夹。
4. 启动游戏。若安装了 **Mod Menu**，可在模组列表中直接打开配置界面。

### 配置说明
模组使用 **Cloth Config** 提供游戏内配置界面且基础设置与原双重快捷栏保持一致（推荐搭配 Mod Menu），你也可以手动编辑 `config/double_hotbar.json`(本模组与原双重快捷栏共享配置文件)。  
主要选项：
- `quadHotbar` – 开启/关闭四重快捷栏模式；关闭后为原版双行模式。
- `quadFullColumnMode` – 四重快捷栏显示模式：`true`（默认）= 全列两排模式，`false` = 两主两辅环形模式。
- `inventoryRow` – 双行模式下显示背包的哪一行。
- `shift` – 快捷栏区域的垂直偏移。
- `renderCrop` – 第二行快捷栏背景的裁剪高度。
- `holdToSwap` / `holdToSwapBar` – 控制 `R` 键的行为（全列两排模式支持短按/长按与 Ctrl 组合；两主两辅模式只保留短按对位互换）。
- `allowDoubleTap` / `doubleTapWindow` – 启用并设置双击交换（两种四重快捷栏模式均生效）。
- `wooshVolume` – 交换音效音量。
- `reverseBars` – 双行模式下交换主快捷栏与额外行的上下位置；全列两排模式下交换上下两排位置；两主两辅模式保持当前布局。
- `useSwapForHotbar` – 使用 `SWAP` 操作代替 `PICKUP` 进行某些交换。
- `quadAnimationDurationMs` – 四重快捷栏切换动画时长（毫秒），默认 `200`；设为 `0` 关闭动画。
- `quadAnimationBorderTransparency` – 动画过程中彩色边框的透明度（%），默认 `70`，即 70% 透明。
- `quadDiscoSelection` – 选中槽位边框的连续渐变色带缓慢变色、无明显旋转感，保留霓虹配色、节拍白闪与星点，无移动白点及拖尾；默认开启，关闭后只显示原版/资源包提供的高亮贴图。
- `quadBottomColor` / `quadRightColor` / `quadTopColor` / `quadLeftColor` – 四个物品组的颜色（`0xRRGGBB` 十进制存储）。默认依次为红、黄、绿、蓝（`0xE0847D` / `0xC29B44` / `0x69B67B` / `0x67A6E6`，均为低饱和柔和色调且亮度接近）；字段丢失或非法时只恢复对应默认色，其他有效颜色长期保留。

---

## English

# Quad Hotbar

> Modified double hotbar mod that expands the HUD for more than 2 rows of hotbar.  
> Currently supports Minecraft 1.21.9–26.1.2

**Quad Hotbar** is a fork of the Double Hotbar mod, inspired by Multi Hotbar, Hot Baaaar, and Hysk LongHotbar.  
It retains **all** original Double Hotbar features and provides two switchable display modes in quad hotbar mode (`quadHotbar=true`):

- **Full-column two-row mode** (`quadFullColumnMode=true`, **default**): a 2×2 grid of four complete 9-slot rows, 36 visible slots in total.
- **Two-main two-side ring mode** (`quadFullColumnMode=false`): the bottom row 0–8 is the real hotbar, row 18–26 is centred above it, and the two remaining inventory rows form 3×3 grids on the left (27–35) and right (9–17).

> **Important**  
> This mod does **not** actually expand your hotbar or inventory capacity. It only makes extra inventory rows visible and easier to manage.  
> It is a **client‑side only** mod; no server installation is required.

### Features
1. **Two quad display modes** – Full-column two-row mode (default) and two-main two-side ring mode; switch freely in the config. State is kept consistent when switching modes.
2. **Group colours** – Each item group (0–8 red, 9–17 yellow, 18–26 green, 27–35 blue) is marked by a 2px translucent coloured frame. Colours follow their groups through rotations, swaps and mirrors and persist in the config file.
3. **Switch animation** – On group switches, row swaps, left/right swaps and mirrors, items fly to their target slots at constant speed while their scale changes in sync, and the coloured frames travel with their groups. Screen coordinates are snapshotted before and after the operation, so flights stay correct when the layout flips sides. The default duration is 0.2 s and moving frames are 70% transparent. Single-slot swaps only animate the two items (no frame flight); partial group swaps leave the uninvolved groups statically visible.
4. **All original Double Hotbar features** – double-bar mode (`quadHotbar=false`), hold-to-swap, double-tap window, sound effects, etc. remain functional.
5. **HUD avoidance** – Status bars, mount health/jump bars, experience bar and level, held item name tooltip, and action bar text are shifted upwards; chat and subtitles also move up when they would overlap the hotbar regions. HUD elements registered by other mods through Fabric's HUD API (such as the mc-100days date text) are shifted upwards as a whole only when they conflict with the hotbar regions, the held item tooltip, or another HUD element that has already been moved out of the way; unrelated HUD elements stay in place.
6. **Selected-slot disco frame** – Overlays an iridescent neon colour band on the real hotbar's selected-slot highlight. The continuous gradient slowly shifts colour without an obvious rotation and without segmented colour blocks, preserving the neon palette, beat flashes and sparkles, with no moving white dot or trail. Only that slot's border is affected and the vanilla/resource-pack texture underneath is preserved. The tempo varies between about 1.6 and 4.0 beats per second. Works in both quad modes and can be disabled with `quadDiscoSelection`.

### Full-Column Two-Row Mode (`quadFullColumnMode=true`, default)
#### Layout
> Top left: 18–26 (green) | Top right: 9–17 (yellow)  
> Bottom left: 0–8 (red, real hotbar) | Bottom right: 27–35 (blue)  
> or  
> Bottom left: 27–35 (blue) | Bottom right: 0–8 (red, real hotbar)

- Centred as a whole: `leftX = scaledWidth / 2 - 181`, `rightX = leftX + 181`; `bottomY = scaledHeight - 21 - shift`, `topY = bottomY - 21`.
- Fixed row (top, or bottom when `reverseBars=true`): top left = 18–26 (green), top right = 9–17 (yellow).
- Dynamic row (bottom, or top when `reverseBars=true`): left column = `leftIsRealHotbar ? 0–8 : 27–35`; right column = `leftIsRealHotbar ? 27–35 : 0–8`.
- The selection highlight is drawn on the row that holds the real hotbar, `highlightSlot = extendedHotbarSlot % 9`; `extendedHotbarSlot` is the virtual bottom slot 0–17 (0–8 bottom-left, 9–17 bottom-right), and `leftIsRealHotbar` tells whether the real hotbar is in the left or right column.
- The offhand slot and attack indicator sit outside the left/right columns and align with the real hotbar row.
- `reverseBars` swaps the top and bottom rows in full-column mode (fixed 18/9 rows and dynamic 0/27 rows exchange places).

#### Controls
- **Mouse wheel**: cycles through the 18 virtual bottom slots (0–17): `newSlot = oldSlot - signum(amount)`. Crossing between the left and right halves swaps the real hotbar row with the other bottom row (inventory 0–8 ↔ 27–35), swaps the red/blue colours, and flips `leftIsRealHotbar`. The view does not change; there is no animation or sound (250 ms cooldown).
- **Number keys 1–9**: select a slot in the left side of the dynamic row (`targetSlot = keyIndex`); `Ctrl` (configurable) + `1`–`9` selects the right side (`targetSlot = keyIndex + 9`). Crossing halves swaps 0–8 ↔ 27–35, swaps colours and `leftIsRealHotbar` in the same way (250 ms cooldown, no animation/sound).
- **Double-tap number**: with `allowDoubleTap` enabled, double-tapping `1`–`9` (or `Ctrl` + double-tap) swaps the selected slot with the slot above it: when the real hotbar is on the left, `selected` (0–8) ↔ `selected + 18` (18–26); when on the right, `selected` (0–8) ↔ `selected + 9` (9–17). Colours are unchanged, woosh plays, and a single-slot flight animation is used.
- **R swap key (historical full-column behaviour)**:
  - `holdToSwap=true` (default):
    - Short press `R`: swaps each column's bottom and top rows (left real: `0↔18` and `27↔9`; right real: `0↔9` and `27↔18`); matching colours swap with their rows; all four groups animate.
    - Long press `R`: swaps the selected slot with the slot above it (single-slot swap, as above).
    - `Ctrl` (configurable) + short press `R`: swaps only the real hotbar row with the row above it (left real `0↔18`, right real `0↔9`); only those two groups animate, the other two stay statically visible.
    - `Ctrl` + long press `R`: swaps only the other bottom row with the row above it (left real `27↔9`, right real `27↔18`); only those two groups animate, the other two stay statically visible.
    - With `holdToSwapBar=true`, the short/long press actions are exchanged (short press swaps a single slot, long press swaps whole rows); `Ctrl` combinations are unaffected.
  - `holdToSwap=false`: each `R` press swaps the whole rows vertically; `Ctrl` + `R` swaps only the real hotbar row with the row above it.
  - All row swaps continue to honour `useSwapForHotbar` (`SWAP` / `PICKUP`) and play the woosh sound.
- **Swap left/right areas key** (`key.double_hotbar.swap_left_right`, unbound by default): swaps the left and right columns as whole areas, keeping the 9-slot order within each group:
  - inventory 18–26 ↔ 9–17 and 0–8 ↔ 27–35 (same index `i ↔ i`); colours `top ↔ right` and `bottom ↔ left`;
  - `leftIsRealHotbar` and `extendedHotbarSlot` are left unchanged, so the selection highlight stays at its current on-screen position and only the items swap underneath it;
  - all 36 items fly left/right; woosh plays.
- **Mirror left/right key** (`key.double_hotbar.mirror_left_right`, unbound by default): mirrors the whole 2×2 grid left-to-right, swapping the left/right areas and reversing the 9-slot order in every area:
  - fixed permutation: `18+i ↔ 17-i` (i=0..8, i.e. 18↔17, 19↔16, …, 26↔9); `0+i ↔ 35-i` (i=0..8, i.e. 0↔35, 1↔34, …, 8↔27);
  - colours `top ↔ right` and `bottom ↔ left`;
  - `leftIsRealHotbar` and `extendedHotbarSlot` are left unchanged, so the selection highlight stays at its current on-screen position and only the items mirror underneath it;
  - all 36 items fly to their mirrored target positions (slot mapping `i → 8-i`, groups swapped left/right), and the four coloured frames fly with their groups using the new colours; woosh plays.

### Two-Main Two-Side Ring Mode (`quadFullColumnMode=false`)
> 　　　　top: 18–26 (green)  
> left: 27–35 (blue)　bottom: 0–8 (red)　right: 9–17 (yellow)

- Slots 0–8 are always the real hotbar, so the selection highlight always stays on the bottom row; `extendedHotbarSlot` stays within 0–8.
- **Mouse wheel**: moves within the bottom 0–8; crossing an edge rotates all four groups (right overflow: right→bottom, top→right, left→top, bottom→left; opposite when scrolling left), bringing the next group into the real hotbar.
- **Number keys 1–9**: select the bottom row; `Ctrl` (configurable) + `1`–`9` rotates to the next group (clockwise) and selects that slot.
- **Double-tap number**: with `allowDoubleTap` enabled, double-tapping `1`–`9` (or `Ctrl` + double-tap) swaps the selected bottom slot with the corresponding slot above (`selected ↔ 18 + selected`).
- **Short press `R`**: swaps opposite pairs (bottom↔top, right↔left), animates all four groups and plays woosh; long `R` and `Ctrl`+`R` are disabled in ring mode for now.
- **Rotate keys** (both unbound by default):
  - `key.double_hotbar.rotate_cw`: rotate 90° clockwise (right→bottom, top→right, left→top, bottom→left).
  - `key.double_hotbar.rotate_ccw`: rotate 90° counterclockwise (top→bottom, right→top, bottom→right, left→bottom).
  - Slot order within each group is unchanged, colours move with their groups, the existing animation and configured duration/transparency are used, and woosh plays.

### Default Controls (Full-Column Mode)
| Action                                   | Key                                            |
|------------------------------------------|------------------------------------------------|
| Select left bottom slot 1–9              | `1` – `9`                                      |
| Select right bottom slot 1–9             | `Ctrl`(configurable) + `1` – `9`               |
| Double-tap swap selected slot with above | Double-tap `1` – `9` or `Ctrl` + double-tap     |
| Scroll through 18 bottom slots (cross-half swap) | Mouse wheel                             |
| Swap rows vertically                     | Short press `R`(configurable)                  |
| Swap single selected slot with above     | Long press `R` (configurable; short press if `holdToSwapBar=true`) |
| Swap only real hotbar row with above     | `Ctrl`(configurable) + short `R`(configurable) |
| Swap only the other bottom row with above| `Ctrl`(configurable) + long `R`(configurable)  |
| Swap left/right areas                    | Unbound by default (`Swap Left/Right Areas`)   |
| Mirror left/right                        | Unbound by default (`Mirror Left/Right`)       |

### Default Controls (Ring Mode)
| Action                                   | Key                                            |
|------------------------------------------|------------------------------------------------|
| Swap opposite pairs (bottom↔top, right↔left) | Short press `R`(configurable)              |
| Select bottom slot 1–9                   | `1` – `9`                                      |
| Rotate to next group and select          | `Ctrl`(configurable) + `1` – `9`               |
| Double-tap swap bottom slot with above   | Double-tap `1` – `9`                           |
| Move within bottom / rotate across edge  | Mouse wheel                                    |
| Rotate 90° clockwise                     | Unbound by default (`Rotate Clockwise`)        |
| Rotate 90° counterclockwise              | Unbound by default (`Rotate Counterclockwise`) |
| Modifier key (configurable)              | Default `Ctrl`                                 |

The four new keybindings (`rotate_cw`, `rotate_ccw`, `swap_left_right`, `mirror_left_right`) are **unbound by default** and only act in their matching display mode; in the other mode their press queues are still drained so nothing fires after switching modes.

You can change all keybindings in the **Options → Controls** menu. The modifier key used together with `1`–`9` and `R` is its own separate binding (`Quad Hotbar Modifier Key`).

### Installation
1. Install **Fabric Loader** for Minecraft 1.21.9–1.21.11.
2. Install **Fabric API** and **Cloth Config API**.
3. Place the Quad Hotbar `.jar` file into your `mods` folder.
4. Launch the game. If you have **Mod Menu**, you can access the configuration screen directly in-game.

### Configuration
The mod uses **Cloth Config** to provide an in‑game config screen (Mod Menu recommended) which has all configurables settings from original Double Hotbar mod. You can also manually edit `config/double_hotbar.json`(It shares the same config file with the original double hotbar mode).  
Key options:
- `quadHotbar` – Enable/disable quad hotbar mode; off restores double-bar mode.
- `quadFullColumnMode` – Quad display mode: `true` (default) = full-column two-row mode, `false` = two-main two-side ring mode.
- `inventoryRow` – Which inventory row to show in double‑bar mode.
- `shift` – Vertical position of the hotbar area.
- `renderCrop` – Crop height of the secondary hotbar background.
- `holdToSwap` / `holdToSwapBar` – Control the `R` key behaviour (full-column mode supports short/long press and `Ctrl` combinations; ring mode only keeps the short opposite-pair swap).
- `allowDoubleTap` / `doubleTapWindow` – Enable and configure double‑tap swapping (works in both quad modes).
- `wooshVolume` – Volume of the swap sound.
- `reverseBars` – Swap main hotbar and extra row positions in double‑bar mode; swap the top/bottom rows in full-column mode; ring mode keeps its current layout.
- `useSwapForHotbar` – Use `SWAP` instead of `PICKUP` for certain exchange.
- `quadAnimationDurationMs` – Duration of the quad hotbar switch animation in milliseconds, default `200`; set to `0` to disable it.
- `quadAnimationBorderTransparency` – Transparency of the coloured frames while moving (%), default `70`, meaning 70% transparent.
- `quadDiscoSelection` – A continuous gradient slowly shifts colour around the selected slot without an obvious rotation, preserving the neon palette, beat flashes and sparkles, with no moving white dot or trail. Enabled by default; disable it to show only the vanilla/resource-pack highlight texture.
- `quadBottomColor` / `quadRightColor` / `quadTopColor` / `quadLeftColor` – Colours of the four item groups (stored as decimal `0xRRGGBB`). Defaults are red, yellow, green and blue (`0xE0847D` / `0xC29B44` / `0x69B67B` / `0x67A6E6`), using muted, low-saturation tones of similar brightness; only a missing/invalid field is reset to its own default, valid colours persist.
