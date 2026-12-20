## 中文

# 四重快捷栏 (Quad Hotbar)

> 魔改了双重快捷栏模组使其支持4重快捷栏的显示与快捷交互.  
> 目前支持我的世界 1.19.4,1.21.9–26.1.2 版本

**四重快捷栏 (Quad Hotbar)** 是双重快捷栏 (Double Hotbar) 模组的一个分支版本，灵感来源于 多重快捷栏、忄夬扌疌木兰 及 HyskLongHotbar 模组。  
本模组**完整保留**了原双重快捷栏的全部功能，并新增了新的**四重快捷栏环形布局**——屏幕底部最多同时显示 36 个物品格子：中间上下两行（0–8、18–26），左右各一个 3×3 区域（27–35、9–17）。

> **注意**  
> 本模组**并不会**实际扩展玩家的快捷栏容量或背包容量，它只改变了 HUD 显示和物品切换逻辑。  
> 本模组纯客户端运行，服务器无需安装。

### 主要特性
1. **四重快捷栏布局** – 0–8 固定在下方作为真实快捷栏，18–26 固定在上方；27–35 与 9–17 分列左右，各自排成 3×3 并缩放到与中间两行同高。
2. **智能滚动** – 滚轮在下方 0–8 内移动；越过边界时四个区域的物品顺次旋转（向右出界：右→下、上→右、左→上、下→左；向左出界时相反），使下一组物品进入下方真实快捷栏。
3. **快捷键**  
   - `1`–`9` 选择下方快捷栏格子；`Ctrl`(默认，可配置) + `1`–`9` 先切换到下一组并选择该格。  
   - 双击数字键（或 `Ctrl`(默认，可配置) + 双击）可交换该格与上方对应格的物品。  
   - 短按交换键（默认 `R`）同时交换上下两区与左右两区；四行模式下长按 `R` 及 `Ctrl`+`R` 暂时禁用。
4. **物品组颜色** – 每个区域外圈有一层半透明颜色边框标记物品组，颜色随物品组一起旋转/互换，并保存在配置文件中。
5. **切换动画** – 滚动越界、短按 `R` 或双击数字键时，物品以匀速飞向目标格子并同步缩放；彩色边框的四个角匀速飞向新区域，飞行过程中边框透明化（默认 70%），时长默认 0.2 秒。
6. **保留原双重快捷栏全部功能** – 双行模式下的长按交换、双击窗口、音效等完全可用。
7. **HUD 避让** – 状态栏、坐骑生命/跳跃条、经验条与等级、手持物品名称提示、动作栏文字会自动上移；聊天栏与字幕在会与快捷栏区域重叠时也会上移。通过 Fabric HUD API 注册的其他模组 HUD（例如 mc-100days 的日期文字）仅在与快捷栏区域、手持物品名称提示或已被避让上移的其他 HUD 冲突时才会整体上移；未发生冲突的 HUD 保持原位。

### 布局说明
> 　　　　上方：18–26（绿）
> 左：27–35（蓝）　下方：0–8（红）　右：9–17（黄）

下方 0–8 始终是真实快捷栏，选中框始终显示在下方。滚轮越过下方边界时四区旋转，原本位于右/左/上/下的物品组会依次进入下方。

### 默认操作
| 操作                     | 按键                            |
|--------------------------|--------------------------------|
| 对位互换（下↔上、右↔左） | 短按 `R`（可配置）               |
| 选择下方格子 1–9         | `1` – `9`                       |
| 切换到下一组并选择       | `Ctrl`（可配置） + `1` – `9`     |
| 双击交换下方选中格与上方 | 双击 `1` – `9`                   |
| 滚轮在下方移动/越界旋转  | 鼠标滚轮                          |
| 修饰键（可自定义）       | 默认 `Ctrl`（可配置）              |

你可以在 **选项 → 按键控制** 中自由修改所有键位。用于组合操作的修饰键也是一个独立的按键项（“四重快捷栏辅助热键”）。

### 安装方法
1. 安装对应版本的 **Fabric Loader**。
2. 下载 **Fabric API** 和**Cloth Config API**并放入 `mods` 文件夹。
3. 将 Quad Hotbar 模组文件放入 `mods` 文件夹。
4. 启动游戏。若安装了 **Mod Menu**，可在模组列表中直接打开配置界面。

### 配置说明
模组使用 **Cloth Config** 提供游戏内配置界面且基础设置与原双重快捷栏保持一致（推荐搭配 Mod Menu），你也可以手动编辑 `config/double_hotbar.json`(本模组与原双重快捷栏共享配置文件)。  
主要选项：
- `quadHotbar` – 开启/关闭四重快捷栏模式。
- `inventoryRow` – 双行模式下显示背包的哪一行。
- `shift` – 快捷栏区域的垂直偏移。
- `renderCrop` – 第二行快捷栏背景的裁剪高度。
- `holdToSwap` / `holdToSwapBar` – 控制 `R` 键的行为（四行模式下只保留短按对位互换）。
- `allowDoubleTap` / `doubleTapWindow` – 启用并设置双击交换。
- `wooshVolume` – 交换音效音量。
- `reverseBars` – 双行模式下交换主快捷栏与额外行的上下位置。
- `useSwapForHotbar` – 使用 `SWAP` 操作代替 `PICKUP` 进行某些交换。
- `quadAnimationDurationMs` – 四重快捷栏切换动画时长（毫秒），默认 `200`；设为 `0` 关闭动画。
- `quadAnimationBorderTransparency` – 动画过程中彩色边框的透明度（%），默认 `70`，即 70% 透明。
- `quadBottomColor` / `quadRightColor` / `quadTopColor` / `quadLeftColor` – 四个物品组的颜色（`0xRRGGBB` 十进制存储）。默认依次为红、黄、绿、蓝；字段丢失或非法时只恢复对应默认色，其他有效颜色长期保留。

---

## English

# Quad Hotbar

> Modified double hotbar mod that expands the HUD for more than 2 rows of hotbar.  
> Currently supports Minecraft 1.19.4,1.21.9–26.1.2

**Quad Hotbar** is a fork of the Double Hotbar mod, inspired by Multi Hotbar, Hot Baaaar, and Hysk LongHotbar.  
It retains **all** original Double Hotbar features while adding a new ring-shaped four-region layout – up to 36 visible inventory slots at the bottom of the screen: two centred hotbar rows (0–8, 18–26) and one 3×3 grid on each side (27–35, 9–17).

> **Important**  
> This mod does **not** actually expand your hotbar or inventory capacity. It only makes extra inventory rows visible and easier to manage.  
> It is a **client‑side only** mod; no server installation is required.

### Features
1. **Quad Hotbar Layout** – Slots 0–8 are fixed at the bottom as the real hotbar and 18–26 at the top; 27–35 and 9–17 are 3×3 grids on the left and right, scaled to the combined height of the two centred rows.
2. **Smart Scrolling** – The wheel moves within the bottom 0–8. Crossing an edge rotates all four groups (right overflow: right→bottom, top→right, left→top, bottom→left; opposite when scrolling left), bringing the next group into the real hotbar.
3. **Keybinds**  
   - Number keys `1–9` select the bottom row; `Ctrl` + `1–9` rotates to the next group and selects that slot.  
   - Double‑tap a number (or `Ctrl` + double‑tap) swaps that slot with the corresponding slot above.  
   - Short press of the swap key (default `R`) swaps bottom↔top and right↔left at the same time; long `R` and `Ctrl`+`R` are disabled in quad mode for now.
4. **Group colours** – A translucent coloured frame around each region marks its item group. Colours rotate/swap with their groups and persist in the config file.
5. **Switch animation** – When scrolling across an edge, short-pressing `R` or double-tapping a number key, items fly to their target slots at constant speed while their scale changes in sync. The four corners of each coloured frame fly to the new region and the frame becomes transparent while moving (70% by default). The default duration is 0.2 s.
6. **All original Double Hotbar features** – double‑bar mode, hold‑to‑swap, double‑tap window, sound effects, etc. remain functional.
7. **HUD avoidance** – Status bars, mount health/jump bars, experience bar and level, held item name tooltip, and action bar text are shifted upwards; chat and subtitles also move up when they would overlap the hotbar regions. HUD elements registered by other mods through Fabric's HUD API (such as the mc-100days date text) are shifted upwards as a whole only when they conflict with the hotbar regions, the held item tooltip, or another HUD element that has already been moved out of the way; unrelated HUD elements stay in place.

### Layout

> 　　　　top: 18–26 (green)
> left: 27–35 (blue)　bottom: 0–8 (red)　right: 9–17 (yellow)

Slots 0–8 are always the real hotbar, so the selection highlight always stays on the bottom row. Crossing a bottom edge rotates the four groups, so the group that was on the right/left/top/bottom moves into the real hotbar in turn.

### Default Controls
| Action                                   | Key                                            |
|------------------------------------------|------------------------------------------------|
| Swap opposite pairs (bottom↔top, right↔left) | Short press `R`(configurable)              |
| Select bottom slot 1–9                   | `1` – `9`                                      |
| Rotate to next group and select          | `Ctrl`(configurable) + `1` – `9`               |
| Double‑tap swap bottom slot with above   | Double‑tap `1` – `9`                           |
| Move within bottom / rotate across edge  | Mouse wheel                                    |
| Modifier key (configurable)              | Default `Ctrl`                                 |

You can change all keybindings in the **Options → Controls** menu. The modifier key used together with `1`–`9` is its own separate binding (`Quad Hotbar Modifier Key`).

### Installation
1. Install **Fabric Loader** for Minecraft 1.21.9–1.21.11.
2. Install **Fabric API** and **Cloth Config API**.
3. Place the Quad Hotbar `.jar` file into your `mods` folder.
4. Launch the game. If you have **Mod Menu**, you can access the configuration screen directly in-game.

### Configuration
The mod uses **Cloth Config** to provide an in‑game config screen (Mod Menu recommended) which has all configurables settings from original Double Hotbar mod. You can also manually edit `config/double_hotbar.json`(It shares the same config file with the original double hotbar mode).  
Key options:
- `quadHotbar` – Enable/disable the four-region quad layout.
- `inventoryRow` – Which inventory row to show in double‑bar mode.
- `shift` – Vertical position of the hotbar area.
- `renderCrop` – Crop height of the secondary hotbar background.
- `holdToSwap` / `holdToSwapBar` – Control the `R` key behaviour (quad mode only keeps the short opposite-pair swap).
- `allowDoubleTap` / `doubleTapWindow` – Enable and configure double‑tap swapping.
- `wooshVolume` – Volume of the swap sound.
- `reverseBars` – Swap main hotbar and extra row positions in double‑bar mode.
- `useSwapForHotbar` – Use `SWAP` instead of `PICKUP` for certain exchange.
- `quadAnimationDurationMs` – Duration of the quad hotbar switch animation in milliseconds, default `200`; set to `0` to disable it.
- `quadAnimationBorderTransparency` – Transparency of the coloured frames while moving (%), default `70`, meaning 70% transparent.
- `quadBottomColor` / `quadRightColor` / `quadTopColor` / `quadLeftColor` – Colours of the four item groups (stored as decimal `0xRRGGBB`). Defaults are red, yellow, green and blue; only a missing/invalid field is reset to its own default, valid colours persist.
