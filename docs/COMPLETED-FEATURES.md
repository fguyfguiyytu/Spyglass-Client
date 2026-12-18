# Spyglass Client 已完成功能文档

> 更新日期：2026-12-18（Client Mod Hybrid Linear UI 重设计 + 15 个内置模块/10 个 HUD 组件 + Launcher 品牌/日志/目录生效/Windows 安装包与 v0.1.0 预发布更新）
> 范围：只记录当前仓库中已经实现并经过构建/测试的功能。尚未接入或尚未真实验收的内容列在文末，不把占位页面、规划项或缺少真实账号验收的授权流程算作最终完成。

## 1. 当前状态总览

| 部分 | 位置 | 技术栈 | 当前状态 |
| --- | --- | --- | --- |
| Spyglass Client Mod | `client-mod/` | Java 8、Minecraft Forge 1.8.9-11.15.1.2318、Gradle 4.10.3、ForgeGradle 2.1.6 | 模块、渲染、动画、HUD、HUD 编辑器、ClickGUI、异步配置系统均已完成，并采用 **Hybrid Linear** 视觉语言；**15 个内置模块、10 个 HUD 组件、41 个测试套件 220 项 JUnit 通过**；可构建约 984 KB JAR 与运行 Forge 1.8.9 客户端 |
| Spyglass Launcher | `launcher/` | Rust、Tauri 2、React、TypeScript、Vite | **Phase 1 Foundation 已完成**；Home Launchpad 为轻量参考布局；**Accounts 已接入真实 Microsoft OAuth/Xbox/XSTS/Minecraft Services 与 Windows 凭据存储**（Client ID 已配置到用户环境变量及启动器配置目录 `oauth.json`，通过 Entra 授权端点跳转验证，真实账号交互登录待验收）；**Settings 已接入真实 Java 8 检测、分区域设置与持久化**；**Versions 已接入 Mojang/Forge 官方版本目录、受管实例创建/复制/删除、真实 Minecraft 1.8.9 + Forge 11.15.1.2318 安装**；**Downloads 页面已接入真实下载队列/安装进度/SHA 校验状态**；**Home 与 Versions 已接入真实 JVM 启动与进程监控**（真实游戏启动需先完成 Microsoft 账号登录；启动参数/安装文件已验证，完整进入游戏待真实账号验收）；**Logs 日志与崩溃报告页面已接入真实只读日志列表/查看/安全定位，About 页面已接入真实后端元数据、项目链接、MIT/字体许可与声明，并新增 **真实更新检查/下载面板**（公开 GitHub Releases、语义版本比较、Windows x64 资产选择、SHA-256 校验、进度事件、交互式启动已校验安装器）**；全部功能页均为真实实现，无可展示假功能的占位页 |

核心约束保持一致：Minecraft、Forge、Java 目标与 Gradle 工具链未升级；Launcher 与 Client Mod 的依赖、构建和锁文件相互独立；不包含自动攻击、自动瞄准、Reach/Velocity 修改或反作弊绕过功能。

## 2. 快速入口

### 2.1 游戏内入口与按键

| 功能 | 入口 | 说明 |
| --- | --- | --- |
| ClickGUI | **右 Shift** | 再次按右 Shift 或按 `Escape` 关闭；不暂停游戏 |
| HUD 编辑器 | **右 Ctrl** | 右 Ctrl、`Escape` 或 `Done` 退出，不暂停游戏 |
| Auto Sprint | 默认快捷键 `R` | 模块默认禁用；快捷键可用 ClickGUI 重新绑定 |
| Fullbright | 默认快捷键 `G` | 模块默认禁用；快捷键可用 ClickGUI 重新绑定 |
| HUD Theme | ClickGUI → `HUD Theme` | 统一调整 HUD 调色板、透明度与背景开关 |
| Notifications | 默认启用（入口自动开启） | 通知位置、持续时间、进出动画、最大堆叠、背景、透明度与声音；设置可在 ClickGUI 的 `Notifications` 模块中调整 |
| Target HUD | 随 HUD 默认启用 | 准星或最近攻击目标为有效玩家时显示；可在右 Ctrl 编辑器的属性面板中调整，或通过预设 JSON 自定义显示项 |
| HUD 单组件属性 | HUD 编辑器右侧属性面板 | 选中组件后调整显隐、背景、锁定、层级、缩放、透明度、强调色/色相并重置组件 |
| 配置命令 | 游戏内聊天 `/spyglassconfig` | 本地客户端命令，别名 `/sgconfig`、`/sgc`，无需服务器支持 |

### 2.2 常用构建与启动命令

```powershell
# Client Mod：必须使用 JDK 8
cd client-mod
.\gradlew.bat clean test
.\gradlew.bat clean build
.\gradlew.bat runClient

# Launcher：前端检查/构建
cd launcher
npm ci
npm run typecheck
npm run test
npm run build
npm run tauri:dev

# Launcher：已生成的可执行文件（Windows x64）
D:\Spyglass Client\launcher\src-tauri\target\release\spyglass-launcher.exe
```

在 Copilot App 的仓库脚本中，`Run Launcher` / `Build Launcher` / `Test Launcher` 操作桌面启动器；`Run Client Mod` / `Build Client Mod` / `Test Client Mod` 操作 Forge Mod。

## 3. Spyglass Client Mod（`client-mod/`）

### 3.1 基础工程与入口

- Forge 1.8.9 客户端 Mod，Mod ID `spyglassclient`，版本 `0.1.0`，元数据位于 `mcmod.info` 与 `@Mod` 注解。
- 提供 Gradle Wrapper 4.10.3、ForgeGradle 2.1.6、MCP `stable_22` 与 JDK 8 兼容构建。
- 主入口 `SpyglassClient.java` 只负责装配管理器与注册 Forge 事件，不堆放具体模块逻辑。
- 客户端预初始化与初始化阶段输出日志：初始化版本与目标环境、内置模块数量、HUD 组件数量、配置系统异步加载状态、初始化成功。
- 资源随 JAR 打包现代字体 Inter / Rajdhani 及其 OFL 许可证；不包含 Mixins，也不包含测试代码。

### 3.2 模块系统

- `Module` 抽象基类：名称、描述、分类、快捷键、设置列表、启用状态，以及 `onEnable` / `onDisable` / `onClientTick` 生命周期。
- `ModuleManager`：保持注册顺序，支持注册、移除、按名称查询（忽略大小写与首尾空白）、按分类/启用状态查询、快捷键切换、客户端 tick 分发。重名注册会抛出异常，不会覆盖已有模块。
- 启用/禁用与移除具有状态回滚保护；只有状态真正变化时才调用生命周期回调。
- `Keybind` 保存 LWJGL 键码，支持未绑定、重新绑定、匹配与物理按键状态检查；模块快捷键在任意 Minecraft 界面打开时不会触发。
- `ModuleCategory`：`COMBAT`、`MOVEMENT`、`RENDER`、`PLAYER`、`MISC`。
- `ModuleRegistry` 是独立装配入口，每个内置模块位于自己的类中，便于继续扩展。

**内置模块**

| 模块 | 类别 | 默认快捷键 | 已完成行为 |
| --- | --- | --- | --- |
| Auto Sprint | MOVEMENT | `R` | 向前移动时自动冲刺，并遵守潜行、界面打开、正在使用物品等条件；`Require Hunger` 默认开启，`Minimum Hunger` 默认 `6.0`（范围 `0–20`，步进 `1.0`） |
| Fullbright | RENDER | `G` | 启用时将 `gammaSetting` 提升为可配置亮度（默认 `10.0`，范围 `1.0–16.0`，步进 `0.5`）并保持；禁用时恢复启用前的 gamma |
| HUD Theme | RENDER | 未绑定 | 实时统一所有 HUD 的外观：`Palette`（`Minimal` / `Violet` / `Rose` / `Custom`）、`Custom Accent`（RGBA 颜色）、`HUD Opacity`（默认 `1.0`，范围 `0.25–1.0`，步进 `0.05`）、`Show Backgrounds`（布尔）；禁用时恢复各组件原设置 |
| Notifications | MISC | 未绑定 | 全局通知设置：`Position`（Top Right/Top Left/Bottom Right/Bottom Left）、`Duration (ms)`（默认 3000，1000–10000）、`Animation (ms)`（默认 180，0–600）、`Maximum Notifications`（默认 4，1–8）、`Background`、`Opacity`（默认 0.95，0.25–1.0）、`Sound`；入口在启动时自动开启；关闭模块即禁用通知 |
| Theme | RENDER | 未绑定 | 全局主题控制器（入口自动开启）：`Preset`（Minimal/Violet/Rose/Custom）、`Primary`/`Secondary`/`Background`/`Text` 自定义颜色、`Style ClickGUI`/`Style HUD`/`Style Notifications`/`Style Editors` 开关、`Opacity`（0.5–1.0）、`Corner Radius`（0–8）、`Animation Speed`（0.25–2.0）。设置通过既有配置模块持久化；应用主题只更新渲染 token，不切换模块或改动 HUD 位置/缩放/透明度/颜色字段与布局数据 |

**基础设置类型**

| 类型 | 值 | 已完成能力 |
| --- | --- | --- |
| `BooleanSetting` | 布尔 | 取值校验、翻转、默认恢复 |
| `NumberSetting` | 数值 | 最小/最大值、步进与有限数校验，默认恢复 |
| `ModeSetting` | 枚举字符串 | 固定有序模式列表、循环切换、默认恢复 |
| `ColorSetting` | 不可变 RGBA 颜色 | 拒绝空值、默认恢复，支持 ClickGUI 实时调色 |

所有设置都有名称、可选描述、默认值与当前值，非法值会被拒绝且不会污染当前状态。

### 3.3 渲染系统

位于 `com.spyglass.client.render`，只使用 Minecraft 1.8.9 / LWJGL 2 的旧版固定管线 API，不依赖高版本渲染 API。

- `RenderUtils`：颜色、透明度、实心矩形、纵向/横向渐变、圆角矩形、圆角描边、文字、纹理批、物品图标、裁剪（scissor）等底层绘制原语。
- `RenderManager`：高层门面，提供矩形/渐变/圆角面板/文字/屏幕尺寸与动画创建入口。
- `RenderStateGuard` 与 `RenderUtils.beginBatch()`：每次绘制或批次前快照并恢复混合、alpha test、纹理、光照、雾、剔除、深度、逻辑运算、颜色、矩阵栈、scissor 与纹理环境等 GL 状态，避免污染原版 HUD、GUI 与世界渲染。
- `RenderColor`、`CyberPalette` 与 `HudStyle`：分别服务于不可变颜色运算、ClickGUI 赛博配色和 HUD 现代简约配色。
- `UiFont`：随 JAR 打包的现代无衬线字体图集，通过 Java2D 栅格化并上传为 1.8.9 可绘制的纹理，批量提交文字四边形；支持无 GL 上下文的字宽/行高测量。
- 使用自有 `Tessellator` 缓冲，不占用原版单例缓冲；坐标与布局基于 `ScaledResolution` 逻辑像素并适配 GUI Scale。

### 3.4 动画系统

由 `AnimationManager`、`Animation` 基类与属性动画组成，所有时间线由真实帧间隔 `deltaSeconds` 驱动，不依赖固定 FPS。

- 缓动曲线：线性、二次/三次的 Ease In / Ease Out / Ease In Out，以及正弦 Ease In / Ease Out / Ease In Out。
- 属性动画：数值、透明度（限制 `[0,1]`）、RGBA 颜色、二维位置、宽高尺寸。
- 控制能力：设置时长、开始、暂停/恢复、重置、反向/双向播放、完成回调（只触发一次，异常被隔离）。
- `AnimationManager`：按稳定 key 复用动画、声明式过渡到新目标；默认容量上限 256 条并按 LRU 淘汰，支持按前缀释放与清空；`tick` 复用缓冲避免每帧分配。
- **实际接入 ClickGUI**：打开淡入 + 缩放 + 上滑，关闭淡出；分类切换与模块列表过渡、模块/设置开关、设置面板切换、设置下拉菜单展开/收起与滚动裁剪、悬停反馈。
- **实际接入 HUD 编辑器**：进入/退出淡入淡出与轻微滑动；选中高亮、悬停、拖动反馈、工具栏按钮反馈；退出时释放 `editor:` 前缀动画与回调。
- 动画本身不调用 OpenGL；矩阵缩放使用 `GlStateManager.pushMatrix/popMatrix` 并在 `finally` 中恢复。

### 3.4.1 Theme System（本次新增）

- 新增 `com.spyglass.client.theme`：`ThemePreset`（Minimal / Violet / Rose / Custom）、不可变 `ThemePalette`、带范围校验的 `ThemeSettings`、全局 `ThemeManager`，以及 ClickGUI 可配置的 `ThemeModule`。
- 预设与自定义全局颜色：Primary、Secondary、Background、Text；支持组件作用域开关（ClickGUI / HUD / Notifications / Editors）、全局不透明度、HUD 默认圆角与动画速度倍率。
- **真实渲染接入**：`ThemeManager` 仅更新 `HudStyle`/`CyberPalette` 渲染期 token（文本、表面、强调、面板、边框等）供 HUD、通知叠加、HUD 编辑器与 ClickGUI 使用；HUD 组件强调色在 `getAccentColor()` 按当前主题解析，全局不透明度乘入组件有效透明度；HUD 淡入/位置过渡与 ClickGUI、HUD 编辑器动画时间按 `Animation Speed` 缩放。
- **不破坏布局与模块状态**：切换主题不会调用模块开关，也不会修改 HUD 组件的位置、缩放、颜色字段、背景、锁定或图层；`ThemeModule` 被禁用时恢复默认 token。JUnit 专门验证切换主题前后模块状态与 HUD 布局字段保持不变。
- **持久化**：`ThemeModule` 的 14 个设置（新增 `Line Width` 与 `Spacing`）通过现有配置预设 JSON 自动保存/加载；旧预设缺少新字段或新增 HUD 组件时自动使用默认值。Minimal 默认调色板已切换为 Hybrid Linear。字体继续使用已打包的现代无衬线 Inter/Rajdhani，不提供未实现的像素或额外字库选项。
- **验证边界**：Theme System 的 JUnit 与构建验证已通过；真实 `runClient` 已加载世界且 HUD 渲染无异常，但主题/通知/编辑器控件仍待完成逐项目视与鼠标交互回归。

### 3.5 HUD 系统

当前 HUD 已升级为 **Hybrid Linear**：技术线框、几何结构、编辑排版线条；单一冷灰蓝强调色 `#8CA8C8`，深色平面背景替代实体圆角卡片。左下状态区与右下操作区保留原有组件与数据来源。

| 组件 ID | 显示内容 | 数据来源与行为 |
| --- | --- | --- |
| `fps` | 品牌 `SPYGLASS` 眉题 + FPS 数值 | `Minecraft.getDebugFPS()`，负值按 0；作为左上信息区品牌锚点 |
| `cps` | 左键/右键 CPS | 最近 1 秒真实物理鼠标左右键点击窗口，停止点击后自动衰减 |
| `ping` | 延迟毫秒 | Tab 玩家列表 `NetworkPlayerInfo.getResponseTime()`；默认位于左上 FPS 右侧，与 Coordinates 组成信息区 |
| `coordinates` | X/Y/Z 整数坐标与八向方位 | 本地玩家位置与水平朝向；负坐标按正确方块向下取整，位于左上品牌/FPS 下方 |
| `keystrokes` | W/A/S/D、LMB/RMB、SPACE、SHIFT、SPRINT 键帽 | `GameSettings` 实际按键绑定与物理鼠标键，按下时强调色高亮 |
| `armor` | 四件装备图标、耐久条与百分比 | 实际护甲栏与原版 1.8.9 物品图标；正常隐藏，编辑模式显示占位格 |
| `potion` | 药水名称、罗马等级、剩余时间 | 实际激活的药水效果，按名称排序，无效果时正常隐藏 |
| `crosshair` | 现代矢量准星 | 程序化十字 / 圆点 / 十字+圆点样式，不使用贴图或像素图标 |
| `target` | Target HUD：玩家名称、生命值/血条、距离、四件护甲图标、玩家头像、受伤反馈 | 由 `TargetTracker` 每个客户端 tick 缓存真实可见目标：优先准星命中的存活玩家，否则 5 秒内最近被本地玩家攻击且存活、同世界、距离 ≤ 8 格的玩家；离开/死亡/超出距离自动清除；不攻击、不改战斗判定。血条使用 `AnimationManager` 平滑过渡；编辑器中无目标时显示 `Target Preview` |
| `active_modules` | 右上 Active Modules 列表 | 读取 `ModuleManager.getEnabledModules()`，仅列出启用模块（排除自身），细竖线标识并带启用时的线条延伸过渡；默认位于右上角，空列表在游玩时隐藏、编辑模式显示占位 |

**统一属性与适配**

- 支持启用/禁用、归一化位置（分辨率、宽高比与 GUI Scale 改变时保持相对槽位）、缩放、透明度、强调色、背景开关、锁定与图层顺序及位置平滑过渡。
- `CrosshairHud` 支持样式、间隙、长度、线宽、圆点大小与描边；默认锁定屏幕中心，不可拖动。
- `TargetHud` 每组件显示选项：`Show Player Name`、`Show Health`、`Show Distance`、`Show Armor`、`Show Player Head`、`Health Animation`；与通用背景/透明度/缩放/强调色一起存入预设 JSON。
- 正常模式下禁用组件短暂淡出后隐藏；`HUDManager` 复用快照与布局对象，每帧统一通过一个 GL 渲染批次提交，降低分配与状态切换开销。
- 通过 Forge `RenderGameOverlayEvent.Post(ALL)` 与 `ScaledResolution` 渲染；F1 隐藏 HUD 的行为保留。
- **HUD 编辑器右侧属性面板（本次新增）**：选中组件即可调整显隐、背景开关、锁定（禁止拖动）、图层上移/下移、缩放 `0.5–3.0`、透明度 `10%–100%`、五个预设强调色、连续色相滑轨；支持 `Reset component` 单组件恢复默认和工具栏 `Reset` 全局恢复。面板为右侧固定区域时，编辑器内组件布局在剩余画布宽度中预览并保持归一化坐标适配，不会遮住可拖动组件。修改后关闭编辑器自动异步保存到预设。
- 单组件面板中的缩放/颜色/色相编辑在 HUD Theme 模块启用时会被该统一主题按 tick 应用的值覆盖；这是统一主题的既有行为。

**Notification System（本次新增）**

- 位于 `com.spyglass.client.notification`；统一 API：`NotificationManager.info/success/warning/error(title, message)` 以及实例 `post(...)`。
- 独立有界队列（硬上限 24，默认最多同时展示 4 条），支持多通知堆叠、自动消失、进入/退出动画；相同类型+标题+内容的活动通知去重，避免刷屏；空标题回退、控制字符清理与长度截断。
- 所有动画由渲染帧间隔 `deltaSeconds` 推进（限制最大步长 0.1 秒），不依赖固定 FPS；渲染在单个 `RenderUtils` 批次内完成并恢复 GL 状态；可选择低音量原版 UI 提示音。
- 实际事件接入：通过快捷键或 ClickGUI 切换模块时发送 Module 通知；配置保存/创建/切换/删除/失败通过 `ConfigEventListener` 异步发送 Configuration 通知；HUD 单组件/全局重置发送 HUD 通知；启动时自动启用 `Notifications` 模块。
- 所有调用不阻塞游戏主线程：配置工作线程只投递线程安全队列，客户端渲染前 tick 更新动画与绘制。

**HUD 编辑模式（右 Ctrl）**

- 显示全部组件的低对比边界；隐藏组件以淡化预览显示，便于重新启用。
- 鼠标左键选中并拖动组件，位置换算并约束在视口内；选中项使用细雾青边界与淡填充反馈；锁定组件仅可选中，不会拖动。
- 只对选中/悬停组件显示小号名称（含 `hidden` / `locked` 状态），不遮挡数值。
- 鼠标右键点击组件立即切换显示/隐藏；工具栏提供 `Hide/Show`、`Reset`、`Done`；右侧属性面板提供单组件显隐、背景、锁定、层级、缩放、透明度、颜色与重置。
- `Reset` 恢复全部组件默认位置、缩放、透明度、颜色、背景开关、锁定与图层并重新启用，准星与 Target HUD 同时恢复各自默认参数。
- `Escape`、右 Ctrl 或 `Done` 退出后隐藏编辑边界、名称与工具栏，恢复正常 HUD 渲染。

运行截图：[默认 HUD](../docs/hud-modern.png)、[HUD 编辑模式](../docs/hud-editor.png)、[隐藏组件预览](../docs/hud-editor-hidden.png)。

### 3.6 ClickGUI（右 Shift）

真实的 Minecraft 1.8.9 `GuiScreen`，全部背景、面板、开关、滑轨、色带与文字均由代码实时绘制，不使用图片伪装控件。

- 默认按 **右 Shift** 打开，`Escape` 或再次按右 Shift 平滑关闭；`doesGuiPauseGame()` 为 `false`。
- **三栏布局**：左侧分类栏、中间模块列表、右侧设置面板；根据逻辑宽高自适应，最大 880×548，小窗口自动进入紧凑布局。
- **分类切换**：`COMBAT` / `MOVEMENT` / `RENDER` / `PLAYER` / `MISC`，带模块计数与平滑切换；点击分类清空搜索。
- **全局搜索**：在全部模块中忽略大小写搜索名称、描述与分类；支持键盘输入、Backspace、Delete、清空、Enter 与 Ctrl+V。
- **模块选择与开关**：点击模块卡片选择并真实切换启用状态；右侧标题开关同步；支持上下方向键移动与 Enter 切换。
- **快捷键设置**：点击 Keybind 控件进入捕获，按任意键写入真实快捷键；`Escape` 取消捕获，Backspace/Delete 或清除按钮取消绑定。
- **全部基础设置控件**：
  - Boolean：开关行与动画胶囊开关；
  - Number：点击/拖动滑轨，按步进吸附并限制在区间内；
  - Mode：模式胶囊切换；
  - Color：RGBA 预览与十六进制值、六个预设色、Hue/Sat/Val/Alpha 渐变滑轨，支持点击和拖动实时更新。
- **滚动与拖动**：模块列表与设置面板支持滚轮平滑滚动，滚动条及滑杆支持按住拖动；设置内容超出时可滚动，切换模块自动复位顶部。
- **下拉菜单**：右侧设置面板提供平滑展开/收起的模块选择下拉菜单，并正确裁剪滚动区域；`Escape` 先收起菜单再关闭界面。
- 统一接入动画系统，支持打开/关闭淡入淡出、缩放、滑动、模块/分类/面板/下拉过渡；所有绘制处于单个 GL 批次并自动恢复 scissor 与纹理状态。
- 使用随 JAR 打包的 Inter / Rajdhani 现代字体，无像素图标、8-bit 字体、马赛克或方块边框。

运行截图：[ClickGUI](../docs/clickgui.png)。

### 3.7 配置系统（JSON 多预设）

配置根目录为 Forge 配置目录下的 `spyglassclient/`（开发客户端中为 `run/config/spyglassclient/`）：

```text
config/spyglassclient/
├── state.json                 # 上次使用的预设 id、名称、更新时间
└── presets/
    ├── default.json           # 默认自动创建
    └── <preset-id>.json       # 用户创建的其他预设
```

- 预设格式带 `format` / `formatVersion` / `client` / `kind` 头与版本号（当前仍为 `formatVersion: 1`，新增字段可选保持兼容）。
- 保存内容：模块启用状态、LWJGL 快捷键、全部 `Setting` 值（布尔/数字/模式/颜色）、HUD 组件启用状态、归一化位置、缩放、透明度、背景开关、强调色、`locked`、`layer`；Crosshair 额外保存样式、间隙、长度、线宽、圆点大小与描边；Target HUD 额外保存 `showName`、`showHealth`、`showDistance`、`showArmor`、`showPlayerHead`、`healthAnimation`。
- 新增 `Notifications` 模块的 7 个设置会随内置模块配置一起编码/解码；旧预设缺少新字段时自动使用默认值（Target HUD 显示项默认全开）。
- 支持创建、读取、保存、删除、切换多个预设；启动时异步自动加载上次使用的预设；无可用配置时从默认状态创建 `default`。
- ClickGUI 与 HUD 编辑器关闭时若配置已就绪会异步保存当前预设；也可通过命令或 API 显式保存。
- 所有磁盘 I/O、扫描、JSON 解析与写入都在独立守护线程 `spyglass-config-io` 中执行；加载结果在客户端 tick 线程应用，不阻塞渲染线程。
- 损坏 JSON、错误格式、字段缺失/类型错误/超范围值、未知模块/设置/HUD 均安全回退默认值并记录警告，不会导致游戏崩溃。
- 向后兼容旧格式：缺少版本按旧版 v1 处理、支持 `schemaVersion` 别名、旧式 HUD 映射、数字/键名字符串键码、`#RRGGBB`/`#RRGGBBAA`/旧 ARGB 颜色及忽略未知字段；更高版本会被拒绝加载。
- 路径安全：限制预设 id 字符集与长度、拒绝路径穿越/绝对路径/目录分隔符/符号链接、限制 2 MiB、路径规范化并约束在模组配置根内；采用同目录临时文件 + fsync + 原子移动写入。
- 未知文件保护：覆盖或删除前严格校验 Spyglass 格式头；用户未知文件、损坏文件、更新版本、目录与符号链接不会被覆盖或删除，其他文件原样保留；冲突 id 自动追加后缀。

**聊天命令**

```text
/spyglassconfig                     # 帮助
/spyglassconfig list                # 列出预设，* 标记当前预设
/spyglassconfig current             # 当前活动预设
/spyglassconfig save                # 异步保存当前预设
/spyglassconfig create <名称>       # 从当前状态创建新预设（不自动切换）
/spyglassconfig read <id或名称>     # 只读取并汇报统计，不应用
/spyglassconfig switch <id或名称>   # 切换预设（别名 load）
/spyglassconfig delete <id或名称>   # 删除非活跃预设（别名 remove）
/spyglassconfig refresh             # 重新扫描目录
/spyglassconfig help                # 帮助
```

### 3.7.1 Hybrid Linear UI 重设计（本次完成）

设计方向：Technical Linework + Geometric Structure + Editorial Typography + Dark Monochrome + Single Accent。

- **统一 Token（`render/HybridPalette` 与 `hud/HudStyle`）**：Background `#101114`、Panel `#1B1D21`、Divider `#353940`、Secondary `#A1A6AE`、Primary `#F1F2F4`、Accent `#8CA8C8`；HUD 默认圆角 1.5px、线宽 1.0px、间距 6.0px。`CyberPalette` 旧 token 名称保留并映射到单色 Hybrid Linear 默认值；`ThemePalette.MINIMAL` 同步新色板，Violet/Rose/Custom 仍向后兼容。
- **Theme 扩展**：`ThemeSettings` 与 `ThemeModule` 新增 `Line Width`（0.5–2.0px）与 `Spacing`（4–10px）；`HudStyle.applyTheme` 支持颜色/圆角/线宽/间距并在 `resetThemeTokens` 完整恢复；旧 JSON 预设缺失字段使用默认值。
- **公共绘制 API（`RenderUtils` / `RenderManager`）**：新增 `drawLine`（带厚度四边形）、`drawOutline`（可配置厚度直角描边）、`drawCornerFrame`（四角 L 型 Corner Brackets）、`drawDivider` / `drawVerticalDivider`；全部复用 `RenderStateGuard`/`RenderBatch` 进行 OpenGL 状态保存与恢复；原有 `fillRect`/渐变/圆角等 API 保持兼容。
- **HUD 升级**：
  - `HUDComponent.drawSurface` 改为平面半透明深色面板 + 1px 细线描边 + 左上短强调线；背景关闭时保留顶部结构细线；所有 HUD 仍遵守 opacity/theme/scale 与配置布局。
  - `FpsHud` 成为左上信息区锚点（`SPYGLASS` 眉题 + 细分隔线 + FPS）；`PingHud` 移至其右侧；`CoordinatesHud` 放在下一行；`CpsHud` 移至右下操作区上方；`PotionHud` 移至左下状态区，`ArmorHud` 保持左下。
  - `KeystrokesHud` 改为方形无填充按键框，按下只提升边框亮度与轻微强调色底；`ArmorHud` 改为方形耐久轨道；`PotionHud` 改为左侧短竖线 + 行分隔线；`TargetHud` 改为平面卡片、左侧识别线、方形血条与头像框；`CrosshairHud` 改为细线十字/方形中心点并保留原可配置参数。
  - 新增 `ModuleListHud`（ID `active_modules`）作为右上 Active Modules；HUD 组件总数由 9 增至 10，旧预设自动补全新组件默认值。
- **HUD Editor**：选中组件仅显示 1px 细实线边框与四角 L 型角标；未选中不再绘制边框；悬停仅显示轻描边；拖动时通过纯 Java `HudAlignment` 对其他组件与画布中心的左/中/右、上/中/下边线做 4px 阈值吸附，并仅在拖动期间绘制水平/垂直对齐辅助线，释放或退出编辑器后隐藏；面板/工具栏/按钮/滑杆/色板改为直角线框与细轨道，保留 Position/Scale/Opacity/Color/Lock/Visibility/Layer/Reset 以及 Crosshair/Target 专用控件。
- **ClickGUI**：以原有交互模型为基础重做呈现层：默认目标尺寸 625×390（紧凑视口自适应），顶栏含 `SPYGLASS`、版本 `1.8.9`、可实际最小化/还原与关闭的线框控件；三栏 145/230/250 基准（小尺寸自动压缩）；左侧分类仅用 2px 强调竖线、亮度与 3px 水平位移动画表示选中；中间模块行 36px，左侧名称、右侧 ON/OFF 状态与右缘短指示线、底部细分隔线；搜索框与滚动条改为直角描边；右侧设置栏改为小节标签 + 细分隔线 + 统一 Toggle（方形细线轨道/滑块）、Slider（细轨道/方形滑块）、Dropdown（方形边框列表）、Mode 方形选项、Keybind 线框按钮、Color Picker 方形预览与细滑轨；新增可点击 `RESET SETTINGS` 实际重置当前模块设置与快捷键；打开/关闭/分栏切换动画缩短为 100–160ms，保留 `AnimationManager`。
- **Notifications**：`NotificationOverlay` 改为平面深色底（无大块彩色卡片）、1px 分隔边框、左侧 2px 语义竖线、底部分隔线；标题/描述继续读取主题文本 token 与 `Animation Speed`/opacity。
- **架构与兼容性**：未改 Minecraft/Forge/Gradle/Java 版本；未新增任何运行时依赖；保留 `HUDManager`、`RenderManager`、`AnimationManager`、JSON 预设格式与所有模块交互；新 HUD 组件及新增 Theme 设置通过原有编解码自动读写；不增加任何战斗修改能力。

## 4. Spyglass Launcher（`launcher/`）

### 4.1 已完成界面

当前 Launcher 的七个路由页面均为真实功能页：Home 为轻量 Launchpad，Accounts、Versions、Downloads、Logs、Settings、About 均直接调用受控 Rust 命令并诚实展示加载/空/错误状态：

- **68px 窄图标侧栏**：品牌标志与 Home / Accounts / Versions / Downloads / Logs 主导航、Settings / About 底部导航共七个图标按钮；活动项带低对比底色与青色指示条，悬停/键盘聚焦显示名称提示。
- **56px 精简顶栏**：`SPYGLASS` 字标、当前页面标题、真实 IPC 状态（`ONLINE` / `OFFLINE` / `CONNECTING`）与版本号。
- **Home Launchpad**：
  - 问候标题与大幅启动 Hero 卡片；
  - 绿色主视觉“启动游戏”按钮已接入真实 `launch_game` 命令（后端离线时禁用并标注“启动器后端离线”；就绪时显示 `Minecraft 1.8.9 · Forge 11.15.1.2318`）；未登录账号、未安装实例或 Java 不可用时显示真实后端错误，不伪造启动成功；运行中显示实例名与 PID，并监测退出/异常退出状态；
  - 两张阶段入口卡片：“登录 Microsoft 账号”进入真实 Accounts 页面；“安装与管理游戏”进入真实 Versions 页面；
  - 右侧运行状态栏：真实 IPC 响应 `pong` 与往返毫秒、启动器版本、Tauri/平台/架构、原始内核响应、目标标签（MC、Forge、Java）；底部带极淡品牌水印。
- **Accounts（本次真实接入）**：
  - 启动时调用真实 `auth_status` 读取本机账号元数据；支持已保存账号列表、玩家名称、确定性颜色首字母头像、当前账号徽标与需要重新登录标记；
  - 每个账号支持真实 `验证会话`（`accounts_validate`，通过缓存的 Minecraft Token 或 Microsoft Refresh Token 重新走通链路）、`切换`（`accounts_switch`）、带二次确认的 `移除`（`accounts_remove`，删除 Windows 凭据与元数据）；
  - `添加 Microsoft 账号`调用 `auth_begin`，显示真实等待状态、官方登录链接（支持复制）与取消登录；前端轮询 `auth_poll`，成功后刷新真实账号列表；
  - OAuth 未配置时明确显示 `Microsoft OAuth 尚未配置` 与配置说明，添加按钮真实禁用；后端错误原样展示，不伪造账号、在线状态或成功登录。
- **Settings（本次真实接入）**：
  - 五个设置区域：`General`（游戏窗口宽高、当前语言）、`Java`（自动/手动检测与选择）、`Memory`（最小/最大内存）、`JVM Arguments`（自定义参数与结构化预览）、`Storage`（游戏目录、资源缓存目录）；
  - 打开页面通过 `settings_get` 读取 `settings.json`（缺失时使用默认值；损坏/未知版本不自动覆盖并展示警告）；修改后显示未保存状态，`保存设置` 经 Rust 后端校验后原子写入；`放弃更改` 恢复上次已保存值；
  - **Java 检测**：`java_detect` 扫描 `JAVA_HOME`、`PATH` 与 Windows 常见 JDK 厂商目录，并对每个候选真实执行 `java.exe -version`；解析版本、主版本、厂商与架构，只有主版本 8 标记为兼容 Minecraft 1.8.9；`java_inspect` 支持手动输入 `java.exe` 路径并真实探测，Java 17 等不兼容运行时会明确拒绝选用；保存时后端再次验证 Java 8 兼容性；
  - **JVM 参数安全校验**：每行一个结构化参数，后端拒绝 `-javaagent`、`-agentlib`、`-agentpath`、`-Xrun`、`-XX:OnError`、`-XX:OnOutOfMemoryError`、`-XX:CompileCommand`、`-Djava.security.manager`、`-jar`、`@argfile`、控制字符与过长内容；
  - **Storage 路径校验**：绝对路径、拒绝 `..`、控制字符、符号链接与非目录；缓存/游戏目录留空时使用启动器默认数据目录。窗口宽高、最小/最大内存、自定义 JVM 参数现已真实传入 Minecraft 启动命令；自定义游戏目录真实作为启动 `--gameDir` 与工作目录，自定义缓存目录真实用于新安装的资产索引/对象与 Forge 安装器缓存（旧实例在共享缓存无索引时回退到实例内资源）。
- **Versions（本次真实接入）**：
  - 打开时通过 `versions_catalog` 实时读取 Mojang 官方 `version_manifest_v2.json`（最新正式版、完整版本列表）与 Forge 官方 Maven `maven-metadata.xml`（筛选并规范化真实的 Minecraft 1.8.9 构建，包括 `1.8.9-11.15.1.2318-1.8.9` 这类 Maven 后缀格式）；任一网络失败时展示真实错误，不内置伪造版本列表；
  - `instances_list`、`instances_create`、`instances_copy`、`instances_delete` 管理 `instances.json` 与 `%APPDATA%\com.spyglass.launcher\instances\<id>\` 独立目录；创建时生成安全 ASCII 的唯一 ID（同名自动追加 `-2`）、`mods/config/resourcepacks/saves` 子目录和原子元数据；
  - 复制实例递归复制实例目录（跳过符号链接）并生成新的独立 ID/名称；删除需界面二次确认，后端只删除受管根目录内校验过的非符号链接目录；
  - 实例初始如实输出 `installState: "not_installed"` 并显示“游戏文件未安装”；点击“安装游戏”调用真实安装器，完成后写入 `.spyglass-installed` 标记并刷新为“游戏文件已安装”，显示“启动游戏”按钮（点击调用 `launch_game`，未登录账号时展示真实错误）；
  - 当前仅允许创建项目目标版本 Minecraft 1.8.9 + Forge；Forge 下拉来自真实官方 1.8.9 构建列表并默认选中项目目标 `11.15.1.2318`。
- **Downloads（本次真实接入）**：
  - 订阅 Tauri `download-progress` / `install-progress` 事件并辅以 1.8 秒轮询，展示真实游戏安装任务（阶段、百分比、已校验/总文件数、错误）、下载摘要（活动/已完成并校验/失败）与最近 12 个下载任务（进度条、已下载/总大小、速度、预计剩余时间、尝试次数、SHA 校验状态）；
  - 无任务时显示真实空状态并引导至 Versions；后端错误真实显示；没有模拟下载进度。
- **Logs 日志与崩溃报告（本次真实接入）**：
  - 打开页面调用 `logs_list`，真实发现 `%APPDATA%\com.spyglass.launcher\logs\launcher.log`（及轮转备份 `launcher.log.1`）、受管实例的 `logs/install.log`、`logs/game-*.log` 与 `crash-reports/crash-*.txt`，按修改时间倒序最多 60 个文件；列表展示分类图标、日志标题、实例名/文件名、大小与修改时间；
  - 支持“全部 / 启动器 / 安装 / 游戏 / 崩溃报告”分类筛选与数量；每 3 秒轮询列表并保留当前选择，也可手动刷新重新加载内容；文件大小或修改时间变化时重新读取当前日志；切换分类自动选择该分类首项；无日志或分类为空显示真实空状态；
  - 查看器调用 `logs_read` 只读展示真实文本内容（等宽、保留换行、独立滚动）；后端最多返回尾部 128 KiB，`truncated` 为真时明确提示仅展示最后 128 KiB；空文件、读取失败、列表失败均如实显示，不伪造内容；
  - “打开日志文件夹”和“在文件夹中显示”调用 `logs_reveal`：前端只传透明日志 `id` 或 `null`，Rust 仅对受控发现结果启动无窗口资源管理器；成功显示“已请求…”状态，失败展示真实错误；
  - Rust `LauncherLog` 在启动时写入真实版本/平台，下载完成/失败、安装阶段/失败、游戏启动/退出/失败及启动拒绝也会进入运行日志；单文件 2 MiB 自动轮转保留一份备份，所有日志写入清理控制字符并限制长度，不记录认证 Token。
- **About（真实接入 + 更新面板）**：
  - 顶部“启动器更新”面板自动调用真实 GitHub Releases 检查并展示当前/最新版本、发布说明与校验下载/二次确认启动安装器；详见 4.8；
  - 调用 `get_app_info` 获取真实元数据并展示启动器版本、Tauri 版本、目标 Minecraft 1.8.9 / Forge 11.15.1.2318 / Java 8 (JDK)、运行平台与架构、Release/Development 构建配置、基础阶段；后端未连接时显示“无法读取启动器元数据”与“重新检测后端”，不显示猜测版本；
  - 展示 Spyglass Launcher 品牌、简介与技术栈标签、作者/维护者 “Spyglass Client”，以及指向公开仓库 `https://github.com/fguyfguiyytu/Spyglass-Client`、Issues 与 `docs/APPID-REVIEW.md` 的 GitHub 链接；点击链接时调用 `open_project_link` 并传入固定资源键（`repository` / `issues` / `appid_review`），Rust 白名单映射为固定 HTTPS URL 后复用系统默认浏览器（`rundll32 url.dll,FileProtocolHandler`，无窗口），拒绝任意 URL 或命令；成功显示“已请求系统默认浏览器打开项目链接。”，失败展示真实错误；
  - 展示启动器 MIT License（根目录新增 `LICENSE`，与 `Cargo.toml` 一致）、Inter/Rajdhani 的 SIL Open Font License 1.1 说明、Minecraft 商标/无关联声明以及不捆绑官方游戏文件声明；
  - 已移除不再使用的 `features/system/PlaceholderPage.tsx`，不再存在显示 `SCHEDULED` 的占位路由。
- 深色背景、现代无衬线字体（Inter / Rajdhani）、克制的青色/紫色点缀、少量自然过渡动画；响应式断点覆盖窗口缩放（Tauri 窗口默认 1180×760，最小 920×640）。
- 设计规范详见 [docs/DESIGN-SYSTEM.md](DESIGN-SYSTEM.md)。

### 4.2 真实前后端通信

前端只通过 `src/services/` 下按领域拆分的 `invoke` 封装（`backend.ts`、`auth.ts`、`settings.ts`、`versions.ts`、`downloads.ts`、`launcher.ts`、`logs.ts`）调用真实 Rust 命令，不包含 mock 后端：

| 命令 | 返回内容 |
| --- | --- |
| `get_app_info` | 启动器名称/版本、Tauri 版本、目标 Minecraft/Forge/Java、平台、架构、构建配置（development/release）、基础阶段 |
| `ping_backend` | 每次实时生成 `pong`、协议版本 `1`、服务器 Unix 毫秒时间戳、Rust/Tauri 运行时字符串 |
| `open_project_link` | About 页点击项目链接时传入固定资源键 `repository` / `issues` / `appid_review` / `releases`；Rust 仅映射到白名单 HTTPS GitHub 地址并用系统默认浏览器打开，拒绝任意 URL/命令，返回成功请求或真实错误 |
| `updates_check` | 异步查询项目公开 GitHub Releases（匿名只读 API），选择最高稳定版本（仓库暂无稳定版时取最高合法语义版本预发布），返回当前/最新版本、是否预发布、更新说明、发布页与 Windows x64 资产；缺少有效 SHA-256 摘要时拒绝提供不可验证资产 |
| `updates_download` | 仅当有新版本时解析后端固定的 GitHub 资产地址，流式下载到受管 `updates/` 的 `.part` 文件，限制 512 MiB、校验大小与发布 SHA-256、原子重命名；通过 `update-progress` 推送进度；不接受前端 URL/路径 |
| `updates_run_installer` | 对刚下载并记录的安装包立即重新校验 SHA-256，仅允许受管 `updates/` 内普通 `.exe`/`.msi`；NSIS 直接结构化启动，MSI 使用 `msiexec.exe /i`，由交互式安装向导完成更新；不静默覆盖正在运行的程序 |
| `auth_status` | OAuth 是否已配置、是否有登录进行中、账号摘要列表、当前账号 ID 与配置提示；不含 Token |
| `auth_begin` | 启动本地回调监听与后台授权流程，返回官方授权 URL、是否尝试打开系统浏览器、有效秒数 |
| `auth_poll` | 真实流程状态：`idle` / `pending` / `success` / `error` / `cancelled`、阶段、摘要与安全错误文本 |
| `auth_cancel` | 取消当前等待中的登录 |
| `accounts_validate` | 在阻塞线程池中校验/刷新指定账号会话并返回最新摘要；失败返回真实错误 |
| `accounts_switch` | 切换当前账号并更新元数据，返回最新状态 |
| `accounts_remove` | 删除 Windows Credential Manager 凭据并移除账号元数据 |
| `settings_get` | 返回真实持久化的设置、默认游戏/缓存目录与可读警告；不返回任何凭证 |
| `settings_save` | 校验窗口/内存/JVM 参数/目录/Java 8 兼容性并原子保存 `settings.json`，返回规范化后的设置 |
| `java_detect` | 扫描并真实执行候选 `java.exe -version`，返回运行时列表、自动选择路径与警告；无 Java 8 时不伪造选择 |
| `java_inspect` | 校验指定路径文件名必须是 `java/java.exe` 并真实运行 `-version`，返回版本/主版本/厂商/架构/兼容性 |
| `versions_catalog` | 通过 HTTPS 获取官方 Mojang 版本清单与 Forge Maven 1.8.9 版本列表，返回真实最新版本、列表与警告 |
| `instances_list` | 读取 `instances.json` 并返回受管实例摘要、真实目录与 `installState` |
| `instances_create` / `instances_copy` / `instances_delete` | 校验参数与路径后创建唯一实例目录、递归复制或二次确认后删除受管实例，并原子保存元数据 |
| `downloads_list` / `installs_list` | 返回内存下载任务与安装任务快照；前端不接受任意 URL/路径 |
| `instances_install` | 对指定受管实例启动后台真实安装任务，返回任务快照；进度通过 `download-progress` 与 `install-progress` 事件推送 |
| `launch_game` / `game_status` | 仅在已安装实例、Java 8 与有效 Microsoft 会话齐全时启动结构化 JVM 命令；返回安全的游戏状态（实例/PID/退出码/日志路径），不返回 Token |
| `logs_list` | 从受管数据根目录只读发现启动器运行日志、实例安装日志、游戏输出与崩溃报告，返回透明 `id`、分类、标题、实例名、相对路径、大小与修改时间；拒绝符号链接与越界文件，最多 60 项 |
| `logs_read` | 只接受上述已发现日志的 `id`，只读返回最多尾部 128 KiB 文本与 `truncated` 标志；不接受任意路径 |
| `logs_reveal` | 空 `entry_id` 打开启动器自己的 `logs` 目录；非空必须是已发现日志 `id`，Windows 上以无窗口 `explorer.exe` 定位文件；不执行前端提供的命令或路径 |

- 前端还会测量真实 IPC 往返毫秒并在状态栏显示；后端错误或 Tauri 环境不可用时展示真实错误文本与重试入口，状态变为离线。
- Rust 后端模块化：`commands/` 适配、`services/auth/` 认证子系统、`services/system_service.rs`、`services/java.rs`、`services/settings_service.rs`、`services/versions_service.rs`、`services/download/`（下载引擎基础）、`services/installer.rs`、`services/launcher_service.rs`、`services/logs.rs`、`models/` 序列化契约、`core/` 常量、`utils/` 时间工具、`storage/` 非敏感元数据原子存储。
- **Microsoft 认证链（Rust）**：
  1. 官方 `https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize` + 授权码流程，PKCE S256、随机 state；回调默认绑定随机本地端口，当 `oauth.json` 配置 `redirectUri` 时精确使用该固定回环 URI（当前 `http://localhost:53682`）。使用系统浏览器（Windows `rundll32 url.dll,FileProtocolHandler`），不收集密码。
  2. 授权码兑换：`token` 端点带 `code_verifier` 与 `XboxLive.signin offline_access` scope。
  3. Xbox Live `user.auth.xboxlive.com/user/authenticate` → XSTS `xsts.auth.xboxlive.com/xsts/authorize`（RETAIL，`rp://api.minecraftservices.com/`）；XErr 映射为真实错误（无 Xbox 账号、地区限制、成人验证、家庭组）。
  4. Minecraft Services `authentication/login_with_xbox` → `entitlements/mcstore` 要求 `game_minecraft`/`product_minecraft` 所有权 → `/minecraft/profile` 获取有效 ID 与玩家名。
  5. Refresh Token 刷新与过期处理；`invalid_grant` 等标记 `needsReauth` 并要求重新登录。
- **安全存储（Rust）**：`services/auth/token_store.rs` 在 Windows 上通过 FFI 直接调用 `CredWriteW/CredReadW/CredDeleteW`（通用凭据、每用户本机持久化），目标名 `SpyglassLauncher/minecraft/<档案ID>`；存储的是含 Refresh Token 与 Minecraft Access Token 的 JSON blob，仅由 Rust 读写。`storage/accounts.rs` 原子写入 `accounts.json`（仅 ID、玩家名、账号类型、`needsReauth`、当前账号 ID），损坏文件不自动覆盖，ID 有字符集与长度约束。
- **配置要求与当前真实阻塞**：认证入口读取系统环境变量 `SPYGLASS_MICROSOFT_CLIENT_ID` 和 `%APPDATA%\com.spyglass.launcher\oauth.json` 的 `clientId`/`redirectUri`（环境变量优先；均不写入仓库源码/文档，`oauth.json` 不含 Token）。当前配置为 `clientId = e02c8c22-da11-4800-9b6a-448e1ee5e58d`、`redirectUri = http://localhost:53682`。桌面端 Accounts 页面现在会直接显示该回调地址，并在发起登录前提示 Entra 配置要求。
- **真实授权进度与根因（已确认）**：用户已在 Entra 应用中注册 `http://localhost:53682` 并启用公共客户端流；实际浏览器完成 Microsoft 登录后，本地回调页面显示“登录成功”，OAuth 授权码兑换、Xbox Live 身份验证、XSTS 授权均已通过。随后 `Minecraft Services 登录` (`authentication/login_with_xbox`) 返回 HTTP 403，服务端安全错误详情为 `Invalid app registration, see https://aka.ms/AppRegInfo for more information.`。**根因**：Mojang 对 Minecraft Java Edition Game Service API（`login_with_xbox`）实行应用 ID 白名单，只有经 Mojang 批准并入白名单的应用 ID 才能为目标账号换取 Minecraft 令牌；该限制是应用级而非账号级，与账号是否正版无关。**下一步需要**：在 Azure 应用中完成回调配置后，通过官方表单 `https://aka.ms/mce-reviewappid` 提交 New AppID for Approval（说明页 `https://aka.ms/AppRegInfo`）；获批生效后使用获批的 `clientId` 重启启动器再登录。启动器已修复为准确显示该原因与申请入口（不再误报为账号无正版），并对非应用注册类 403 保留账号所有权/档案提示；同时已确保仅向 `*.xboxlive.com` 发送 `x-xbl-contract-version`。**Java Edition 所有权/档案验证、凭据保存与真实游戏启动仍待应用获批后验收**；启动器不会伪造成功或已拥有游戏。

### 4.3 下载引擎基础（Rust，本次新增）

- 新增 Rust 模块 `services/download/`：
  - `verifier.rs`：流式 SHA-1 / SHA-256 哈希计算与常量时间比较，已知测试向量覆盖；校验失败返回明确错误。
  - `task.rs`：下载请求/状态/快照模型；校验目标相对路径（拒绝绝对路径、盘符、`..`、保留设备名、非法字符、既有符号链接组件）；校验期望哈希格式（每个任务必须提供 SHA-1 或 SHA-256）；URL 只允许官方 HTTPS 主机列表（Mojang/Forge 官方域名），拒绝嵌入凭据、非标准端口与 HTTP（测试专用回环地址除外）。
  - `manager.rs`：有界并发（默认 2，可配置 1–4）后台工作线程队列、最多 64 个任务上限、失败重试（默认 2 次，指数退避）、磁盘缓存命中复用（已有目标文件哈希匹配直接完成）、本地临时 `.part` 文件 + `fsync` + 原子重命名提交、临时文件清理；支持通过 `Range` 请求进行受验证的续传（仅接受 `206` 且 `Content-Range` 起始偏移匹配本地文件，否则重置临时文件并重试；`416` 同样安全重置）；禁用自动 HTTP 重定向，3xx 直接失败以避免被重定向到非白名单主机。
  - 进度回调：任务状态变化和节流进度更新携带 `downloadedBytes`、`totalBytes`、`speedBps`、`etaSeconds`、`attempts`、`verified` 等字段；Tauri 启动时将监听器注册为 `download-progress` 事件，供后续 Downloads 页面订阅。
- **集成情况**：下载引擎已被真实 Minecraft/Forge 安装器调用，并由 Downloads 页面实时展示下载与校验进度；未向 React 暴露任意 URL/路径下载命令。活跃任务上限 64，已完成/失败历史在超过 256 条时淘汰最旧记录；安装器的分批下载已修复历史任务占用队列的问题。

### 4.4 Minecraft 1.8.9 + Forge 真实安装器（本次新增）

- 新增 `services/installer.rs`、`models/install.rs` 与 `commands/installer.rs`；通过 `instances_install` 在后台线程安装到受管实例目录。
- **流程**：fetch Mojang 官方 `version_manifest_v2.json` → 1.8.9 `version.json` → 验证并保存官方资产索引（SHA-1）→ 解析 Windows x64 规则与 `natives-windows-${arch}` 分类 → 构建并下载 758 个基础文件（客户端 JAR、库、原生库 JAR、734 条资产索引去重后的 722 个对象），全部经 `DownloadManager` 做 SHA-1 校验并原子提交 → 解压安全原生库（仅普通文件名、遵循 `extract.exclude`）到 `versions/1.8.9/natives` → 运行官方 Forge 安装器 → 校验安装结果 → 写入 `.spyglass-installed`。
- **官方 Forge 安装器集成**：通过 SHA-1 校验从 Forge 官方 Maven 下载 `1.8.9-11.15.1.2318-1.8.9` installer JAR；使用随项目编译的 Java 8 桥接类 `resources/ForgeHeadless.{java,class}`（973 字节、class major 52）在官方安装器 JAR 的类路径下以 `-Djava.awt.headless=true` 执行 `InstallerAction.CLIENT.run(..., alwaysTrue())`，由官方安装器生成 `1.8.9-forge1.8.9-11.15.1.2318-1.8.9` 版本 JSON 并下载/校验 Forge 库。运行在无窗口 Java 进程并记录安装日志。
- **补充校验**：官方 Forge 1.8.9 安装器将 `net.minecraft:launchwrapper:1.12` 与 `org.ow2.asm:asm-all:5.0.3` 视为服务器侧不下载；安装器从其官方 `libraries.minecraft.net` `.sha1` 获取校验值，使用我们的 `DownloadManager` 下载并 SHA-1 验证到实例库目录，再检查客户端所需 Forge 库存在。
- **安全与诚实状态**：只接受受管实例 ID 与规范目录；安装失败不写完成标记，实例保持“游戏文件未安装”；错误与官方输出写入实例 `logs/install.log`；Forge 安装器库由官方安装器自身校验机制处理，基础文件由我们的 SHA-1 下载器验证。
- **实际验证**：2026-12-18 在最新 release 桌面窗口中创建 `Spyglass 1.8.9` 实例（`%APPDATA%\com.spyglass.launcher\instances\spyglass-1-8-9`），点击“安装游戏”，界面实时显示 758 个文件进度并完成；最终磁盘上有 `versions/1.8.9` 与 Forge 版本目录、14 个 natives 文件、51 个库文件、722 个资产对象及 `.spyglass-installed` 标记；Downloads 页面显示 100% “安装并校验完成”，Versions 页面显示“游戏文件已安装”。另通过临时 Rust 集成测试进行真实网络安装（临时测试文件已移除），验证同一下载/校验/Forge 安装流程。

### 4.5 JVM 启动与进程监控（本次新增，真实进入游戏待账号验收）

- 新增 `services/launcher_service.rs`、`models/launch.rs` 与 `commands/launcher.rs`。
- **结构化启动**：`launch_game` 要求实例已安装、Java 8 可用（`SettingsService.detect_java` 选择）且 `AuthService::launch_session` 能取得/刷新有效 Minecraft 会话；Token 仅留在 Rust 内部，`Debug` 输出脱敏，不返回前端或写入日志。
- **命令构建**：读取官方 1.8.9 基础版本 JSON 与 Forge 生成的版本 JSON；按 Windows 规则构建 classpath（Forge 客户端必需库 + 基础库 + `1.8.9.jar`），主类 `net.minecraft.launchwrapper.Launch`，游戏参数包含 `--tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker`；传入 `-Xms/-Xmx`、校验后的自定义 JVM 参数、`-Djava.library.path=<natives>`、品牌/版本属性、官方模板占位符替换（用户名、UUID、会话 Token、gameDir、assetsDir、assetIndex、userType 等）以及来自 Settings 的 `--width/--height`。
- **进程监控**：子进程以 `java.exe` 参数数组直接启动（无 Shell、无窗口、stdin 关闭），stdout/stderr 追加到实例 `logs/game-<时间戳>.log`；监控线程每 300ms `try_wait()`，通过 `game-status` 事件与 `game_status` 返回 `running` / `exited` / `failed`、PID、退出码、起止时间与日志路径；Home 与 Versions 会显示真实错误或运行状态。
- **验证边界**：单元测试验证结构化命令（主类、classpath 含 Forge/launchwrapper/asm、tweakClass、内存、自定义 JVM 参数、宽高、占位符替换、Token 脱敏）与未安装实例拒绝。真实 release 界面已验证已安装实例点击“启动游戏”时，无账号会如实返回“还没有已保存的 Microsoft 账号，请先在 Accounts 中登录”。**由于尚无真实 Microsoft 登录，尚未实际进入 Minecraft 游戏主菜单/世界，JVM 启动与进程监控的真实游戏运行待登录后验收。**
- 早期未配置 OAuth 的 release 窗口曾验证：Home 显示真实环境元数据、`pong` 与毫秒往返；点击 Accounts 显示后端返回的 `Microsoft OAuth 尚未配置`、配置说明与禁用按钮。当前本机 `oauth.json` 已配置，最新 release 的 Logs 与 About 真实桌面验证见第 5 节；Rust 测试实际写入/读取/删除一次 Windows Credential Manager 测试凭据并确认清理。
- 已配置 Tauri 2.13.1、Tauri Build 2.8.1，以及锁定的 `package-lock.json` 与 `Cargo.lock`；CSP 和窗口最小权限保持收紧，当前 capabilities 只授予 `core:default`，不开放任意 Shell/文件系统/HTTP 权限。

### 4.6 工程与脚本

- React 19.3.1、TypeScript 5.9.3、Vite 8.4.4、Vitest 5.1.2、lucide-react 1.94.0。
- 提供纯前端 `npm run check`（类型检查 + 56 项测试）和 `npm run tauri:dev` / `npm run tauri:build -- --no-bundle`；完整 `npm run tauri:build` / `--bundles msi` / `--bundles nsis` 均可生成安装包。
- Rust 新增依赖锁定：`ureq = 2.12.1`、`sha2 = 0.10.9`、`sha1 = 0.10.6`、`rand = 0.8.5`、`zip = 0.6.6`（仅启用 deflate，用于解压原生库），均保留在 `Cargo.lock`；Java 检测/设置/安装器/启动服务与日志服务其余使用标准库与原生进程调用。
- 新增 Rust 模块：`models/{settings,versions,install,launch,logs}.rs`、`storage/{settings,instances}.rs`、`services/java.rs`、`services/settings_service.rs`、`services/versions_service.rs`、`services/installer.rs`、`services/launcher_service.rs`、`services/logs.rs`、`services/download/{mod,manager,task,verifier}.rs`、`commands/{settings,versions,installer,launcher,logs}.rs`、`resources/ForgeHeadless.{java,class}`；前端新增 `types/{settings,versions,downloads,launcher,logs}.ts`、`services/{settings,versions,downloads,launcher,logs}.ts`、`features/settings/SettingsPage.tsx`、`features/versions/VersionsPage.tsx`、`features/downloads/DownloadsPage.tsx`、`features/logs/LogsPage.tsx`、`features/about/AboutPage.tsx` 及对应测试；根目录新增 `LICENSE`（MIT）。
- 仓库根 `.github/scripts/spyglass-launcher.ps1` 提供 `-Action dev/build/test`，`.github/github-app.yml` 中已配置对应的 Launcher 与 Client Mod 菜单脚本。
- 已构建 release 可执行文件位于 `launcher/src-tauri/target/release/spyglass-launcher.exe`。

### 4.7 2026-12-18 追加完成（品牌、日志进阶、目录生效、安装包发布与 Client Mod 视觉模块）

- **品牌接入**：将附件几何 S 位图清理为透明圆角 PNG（768×768，`launcher/src/assets/brand/spyglass-logo.png`），自动描摹生成 `spyglass-logo.svg`（约 266 KB，1213 路径），同步复制到 `docs/brand/`；`BrandMark` 改为真实 `img` 资产（保留 `Spyglass Client 标志` 可访问名称），`index.html` 添加图标；使用 `tauri icon` 重新生成 Windows/Android/iOS 全套图标并更新 `app-icon.png`，README 顶部嵌入品牌 Logo。
- **Logs 进阶**：新增 `logs_export` 命令，前端可选择当前日志或全部日志导出为 `logs/exports/spyglass-logs-<ms>.zip`（受控条目名、64 MiB/文件与 256 MiB 总量上限、`.part` + `fsync` + 原子重命名）；Logs 页面新增文件/实例/路径搜索、当前日志内容关键词搜索、全部/ERROR/WARN/INFO 级别过滤、1 秒实时跟随（自动滚动到底部）、导出全部/当前日志及成功提示；游戏进程异常退出或非零退出码时自动打包该实例最多 8 个 crash/game 日志为 `spyglass-crash-<instance>-<ms>.zip` 并记录运行日志。
- **目录生效与 Forge 校验**：`SettingsService` 的已校验 `gameDirectory`/`cacheDirectory` 实际传入启动命令（游戏目录作为 `--gameDir`/工作目录，新安装资产与 Forge 缓存写入缓存目录；旧实例无共享索引时回退 `instance/assets`）。安装器将资产对象与资产索引写入缓存目录、Forge 安装器和桥接类写入缓存目录，缓存目录在数据根外时使用独立受控 DownloadManager；安装后对 `clientreq=true` 库、Forge 主库、launchwrapper、asm-all 使用生成 JSON 的 40 位 checksum 或官方 `.sha1` 做 SHA-1 二次校验，失败即安装失败。
- **Windows 安装包与 GitHub Releases**：手动补齐 WiX 工具缓存后 `npm run tauri:build -- --bundles msi` 成功生成 `Spyglass Launcher_0.1.0_x64_en-US.msi`（5,107,712 B）；`--bundles nsis` 成功生成 `Spyglass Launcher_0.1.0_x64-setup.exe`（3,787,833 B）。新增 `.github/workflows/release.yml`（tag 触发构建 Launcher MSI/NSIS、Client Mod JAR、生成 SHA-256SUMS 并发布），已创建 GitHub 预发布 [`v0.1.0`](https://github.com/fguyfguiyytu/Spyglass-Client/releases/tag/v0.1.0)（链接见 README），上传 MSI、NSIS、JAR 与校验和；安装包**未做代码签名**。
- **Client Mod 新模块（10 个独立类）**：`HitIndicatorModule`（攻击命中 X 标记淡出）、`DirectionHudModule`（顶部罗盘/朝向角度/可选俯仰）、`ArmorStatusModule`（固定侧栏护甲图标/耐久百分比/低耐久警告）、`ZoomModule`（FOV 缩放 + 指示器，默认 Z）、`ItemPhysicsModule`（替换 EntityItem 渲染映射：平放/旋转/悬浮，禁用恢复原渲染器）、`FirstPersonAnimationsModule`（行走相机 yaw/pitch/roll 晃动与落地俯仰下沉）、`MotionBlurModule`（转向平滑 roll + 移动 FOV 拉伸响应）、`ScoreboardHudModule`（隐藏原版侧边栏并通过 `GuiIngameForge.renderObjective` 重绘服务器计分板）、`BlockOverlayModule`（替换方块选中框为可配置颜色/填充透明度/线宽/透视）、`FreelookModule`（自由相机捕获鼠标偏移并保持身体朝向，默认 V）。
- **HUD 编辑器**：Crosshair 选中时显示 Style 轮换（Cross/Dot/CrossDot）、Outline 开关与 Gap/Length/Thickness/Dot Size 四条可拖动滑杆并回写 `CrosshairHud`；Target HUD 选中时显示 Name/Health/Distance/Armor/Head/Anim 六个独立开关并回写 `TargetHud`；所有值继续通过现有配置编解码持久化。
- **新依赖/资源**：无新增运行时依赖。临时图像处理库仅用于生成资产，未加入仓库清单；WiX/NSIS 由 Tauri CLI 下载或本地缓存安装，不在仓库内。
### 4.8 Launcher 真实更新检查与校验下载（本次完成）

- **后端模块**：新增 `models/updater.rs`、`services/updater.rs`、`commands/updater.rs`，在 `lib.rs` 初始化 `UpdaterService` 并注册 `updates_check` / `updates_download` / `updates_run_installer`；`open_project_link` 新增固定资源键 `releases`。
- **更新检查**：匿名 GET `https://api.github.com/repos/fguyfguiyytu/Spyglass-Client/releases?per_page=30`（带 `Accept: application/vnd.github+json`、`X-GitHub-Api-Version: 2022-11-28`、`User-Agent: SpyglassLauncher/0.1.0`），32 位 timeouts；解析 `tag_name` 语义版本（忽略 draft 与带预发布后缀的标签）、优先最高稳定版，仓库暂无稳定版时使用最高合法预发布并标记 `isPrerelease=true`；`updateAvailable = latest > env!("CARGO_PKG_VERSION")`，不会把预发布标签静默当作正式稳定版。
- **资产选择与摘要**：按 Windows x64 规则优先 NSIS（`*-setup.exe` 含 x64/amd64）、其次 MSI、最后便携 `spyglass-launcher.exe`；下载 URL 必须为 HTTPS 且主机在白名单（`api.github.com` / `github.com` / `objects.githubusercontent.com` / `release-assets.githubusercontent.com`），拒绝凭据、非标准端口、`..` 与非白名单主机。优先读取 GitHub release asset 的 `digest: sha256:<64hex>`；若缺失则读取同发布的 `SHA256SUMS.txt` / `*-SHA256SUMS.txt`（先按该文件 digest 校验后再解析目标资产校验和）；无法取得有效 SHA-256 摘要时拒绝下载。
- **校验下载**：`download_latest` 仅在后端重新检查确有新版本时执行，目标为 `<data_root>/updates/<safe-name>`（拒绝符号链接目录/文件、路径穿越、保留设备名与非 `.exe/.msi` 扩展名，大小上限 512 MiB）；用 ureq 手动处理最多 5 次重定向且逐跳验证白名单；64 KiB 流式写 `.part`，限制实际字节数不超过发布声明，完成后 `flush + sync_all`、比对字节数、使用现有 `verify_file(SHA-256)` 常量时间比较校验和，校验失败或任何异常均删除临时文件，全部通过后原子重命名（旧同名受管安装包可被替换）。每约 120ms 通过 `update-progress` 事件上报 `{downloadedBytes,totalBytes,percent}`，`download_latest` 返回版本、文件名、相对路径、大小、SHA-256、资产类型与发布页。
- **交互式安装**：`run_downloaded_installer` 仅使用本次运行期间成功下载的受管记录，拒绝任意路径；启动前立即重新核验文件规范路径位于 `<data_root>/updates`、非符号链接普通文件且 SHA-256 仍匹配；Windows 上 NSIS 直接以结构化 `Command` 启动安装器、MSI 通过 `msiexec.exe /i <path>`，不经过 Shell，不静默覆盖运行中的启动器，也不伪造“已安装完成”。便携版不自动运行，提示从发布页手动更新。
- **前端 UpdatePanel（About 页面）**：`types/updater.ts`、`services/updater.ts`、`features/about/UpdatePanel.tsx`；进入 About 时自动调用 `updates_check`，也可点击“检查更新”重试；展示当前/最新版本、预发布徽章、发布时间、更新说明、所选安装包类型/名称/大小/SHA-256 前缀、发布页入口（经 `open_project_link('releases')` 固定白名单）；下载时订阅 `update-progress` 显示进度条与已下载/总大小/百分比；下载后展示“已下载并通过 SHA-256 校验”与保存相对路径，运行安装器前需二次确认（确认运行/取消），运行结果按后端实际返回显示“已启动安装程序…”而不是“已更新完成”；检查失败、下载/校验失败、启动失败均显示真实错误并可重试。
- **真实验证**：
  - Rust 单元测试 `updater` 10 项通过（版本解析/比较、稳定版优先与预发布回退、无更新判断、资产优先级与非法 URL、缺失 digest 的 SHA256SUMS 解析、校验和格式、URL/重定向白名单、安全文件名/保留设备名、无下载记录拒绝启动、发布说明清理）。
  - 忽略式真实网络测试（本机实际运行通过）：`live_check_reaches_published_release` 访问 GitHub API，返回 `latest=0.1.0 prerelease=true available=false`，资产 `Spyglass.Launcher_0.1.0_x64-setup.exe`（3,836,978 B，SHA-256 `d51e635983889d3b28344954d583b6746aab15fe0aee25c53bc36cca94da9b9e`）；`live_download_verifies_published_installer_and_rejects_tampered_digest` 经 GitHub 302 重定向实际下载完整安装包到临时受管 `updates/`，通过 SHA-256 校验且字节数等于元数据，再以错误摘要下载确认失败且清理 `.part` 临时文件。
  - 最终 release 桌面窗口（CUA 可访问性树）验证：About 自动检查后真实显示“已是最新版本 v0.1.0”“预发布渠道”“当前 v0.1.0”，并提供“打开发布页”“检查更新”按钮，无报错。
  - 前端 Vitest 新增 `UpdatePanel.test.tsx` 7 项（自动检查最新预发布、发现新版/进度事件/二次确认/启动安装器、下载校验失败重试、启动失败、检查失败重试、无可下载资产禁用、发布页白名单失败与格式化辅助函数）。
- **边界**：当前仓库最新真实发布即 `v0.1.0` 与编译版本相等，因此真实桌面上不会实际弹出新版下载；下载/安装器启动的端到端后端路径由上述真实网络忽略测试与前端 Mock 交互测试验证，未对真实新版本发布执行全链路安装。未实现后台静默安装、自动重启替换或增量更新；更新包未做独立代码签名验证（依赖 TLS 与 GitHub Release 摘要）。

## 5. 已完成验证

| 范围 | 验证结果 |
| --- | --- |
| Client Mod JUnit（最新） | **220 个测试全部通过**（41 个测试套件，0 失败/错误/跳过）：Hybrid Linear 色板/对齐/线框 API 新增与既有主题/HUD 布局/组件断言更新均已通过（详见 3.7.1） |
| Client Mod 真实客户端冒烟（最新） | `runClient --offline` 启动 Forge 1.8.9 开发客户端，初始化 15 个模块、配置加载成功并实际进入本地 `New World`，HUD 渲染路径无异常、退出正常；ClickGUI/HUD Editor/Notifications/新模块的目视与鼠标交互回归仍待完成 |
| Client Mod 构建（最新） | `gradlew build --offline` 成功生成 `SpyglassClient-0.1.0.jar`（984,314 B） |
| Launcher 前端（最新） | 类型检查通过；**56 项 Vitest 测试全部通过**（10 个测试文件：App 8、router 2、backend 4、Accounts 6、Settings 6、Versions 6、Downloads 4、Logs 9、About 4、UpdatePanel 7）；Vite 生产构建通过 |
| Launcher Rust（最新） | **75 passed、0 failed、2 ignored**（`cargo test --locked`）：在 65 项基础上新增 `services/updater.rs` 10 项；包含 Windows Credential Manager 真实往返与清理；`updates` 相关两个忽略测试已单独 `--ignored` 实跑通过（真实 GitHub API 检查与真实安装包下载/SHA-256/篡改拒绝）；release 构建成功 |
| Launcher Logs / About 真实桌面验证（本次首轮 release） | 启动 `target/release/spyglass-launcher.exe`：Home ONLINE 且显示真实 `pong`、往返 `2.3 ms`；点击 Logs 后真实列出 2 个文件——启动器 `launcher.log` 88 B 与实例 `Spyglass 1.8.9` 的 `install.log` 4.2 KB，并分别读取到真实运行日志 `[INFO] [launcher] Spyglass Launcher v0.1.0 starting on windows (x86_64)` 与完整 Forge 安装日志；点击“打开日志文件夹”后资源管理器实际打开 `C:\Users\ys\AppData\Roaming\com.spyglass.launcher\logs` 并选中 `launcher.log`（界面显示“已请求打开启动器日志文件夹。”）；About 页面显示真实 `v0.1.0`、`v2.13.1`、Minecraft `1.8.9`、Forge `11.15.1.2318`、`Java 8 (JDK)`、`Windows · x64`、`Release（发布构建）`、`Phase 1 — Foundation` 与三个真实 GitHub 链接，截图目视确认 Logs/About 暗色布局与滚动正常；磁盘核验 `logs/launcher.log` 为 88 B 含启动 INFO 行。最终 release（含 `open_project_link`）重新启动验证 Home ONLINE、About 元数据正常，并实际点击“GitHub 仓库”：界面显示“已请求系统默认浏览器打开项目链接。”，Firefox 新标签页打开公开仓库 `fguyfguiyytu/Spyglass-Client` |
| Launcher Windows 打包（历史记录已更新） | 首次默认捆绑尝试因 WiX 下载超时失败；随后补齐 WiX 工具缓存并分别执行 `--bundles msi` 与 `--bundles nsis`，最终成功生成未签名 MSI 与 NSIS 安装程序并发布到 GitHub 预发布 `v0.1.0`。最终 release 可执行文件由 Tauri 打包流程生成；代码签名、自动更新仍为待办 |
| Launcher 真实安装桌面验证 | 最新 release 中创建 `Spyglass 1.8.9` 实例、点击“安装游戏”：Downloads 页面实时显示 758 个文件下载/校验进度与 SHA 校验通过、最终 100% “安装并校验完成”；Versions 显示“游戏文件已安装”并出现“启动游戏”；磁盘核验：Forge 版本 JSON `1.8.9-forge1.8.9-11.15.1.2318-1.8.9`、14 个 natives 文件、51 个库文件、722 个资产对象、`versions/1.8.9/1.8.9.jar`、`.spyglass-installed` 标记；无账号点击启动显示真实错误 |
| Launcher 最终验证（更新功能追加） | 前端 `npm run check` 通过：**56 项 Vitest 全部通过**（10 个文件）；Rust `cargo test --locked` **75 passed（2 ignored 真实网络测试另行实跑通过）**；最终 release（约 12 MB 级）构建成功。真实桌面 release 启动进入 Home ONLINE，Logs 读取真实 `launcher.log`/`install.log` 并打开资源管理器定位成功；About 真实元数据与链接显示正常，点击 GitHub 仓库在 Firefox 新标签打开公开仓库；About 更新面板自动调用真实 GitHub Releases 检查，界面显示“已是最新版本 v0.1.0 / 预发布渠道 / 当前 v0.1.0”。 |
| Launcher 安装包构建（2026-12-18） | `npm run tauri:build -- --bundles msi` 成功生成 `bundle/msi/Spyglass Launcher_0.1.0_x64_en-US.msi`（5,107,712 B）；`--bundles nsis` 成功生成 `bundle/nsis/Spyglass Launcher_0.1.0_x64-setup.exe`（3,787,833 B）；均未代码签名，Release exe 由 Tauri 打包流程生成并启动验证。SHA-256 校验和已随 GitHub 预发布 `v0.1.0` 上传。 |
| Launcher Versions 真实桌面验证 |最新 release 实际加载官方目录：Mojang `version_manifest_v2.json` 返回最新正式版 `26.4.1`、936 个版本条目；Forge Maven 解析出 114 个 1.8.9 构建并默认选中 `1.8.9-11.15.1.2318-1.8.9（项目目标）`；桌面输入创建 `Verify Instance` 后真实生成 `%APPDATA%\com.spyglass.launcher\instances\verify-instance` 与 `instances.json`（显示“游戏文件未安装”）；复制生成 `verify-instance-copy`；通过界面二次确认依次删除副本与原实例，最终实例列表为空、目录无残留 |
| Launcher Settings 真实桌面验证 | 实际启动最新 release：General 显示真实默认值；Java 页在全局未发现 Java 时如实提示未检测到；手动输入本机 `D:\javamczb\untitled\toolchain\jdk8u504-b01\bin\java.exe` 后调用 `java_inspect` 真实返回 `Eclipse Temurin 1.8.0_504 · x64 · 兼容 MC 1.8.9`；保存后生成 `%APPDATA%\com.spyglass.launcher\settings.json`（含真实 `javaPath`，无 Token）；关闭并重启启动器后 Java 页仍显示已检测并选中该 Java 8，确认持久化与恢复 |
| Microsoft 真实授权 | **受阻于 Mojang 应用白名单**：Entra 注册/回调与公共客户端流正常；真实浏览器登录、OAuth 授权码兑换、Xbox Live、XSTS 均成功；`authentication/login_with_xbox` 返回 403 `Invalid app registration`，已确认是 Mojang 的 AppID 白名单门槛（应用级限制，与账号正版与否无关）。尚无 Token 被缓存/保存到凭据管理器。启动器已准确显示原因与官方申请入口 `https://aka.ms/mce-reviewappid`；获批后换用获批 clientId 再验收所有权、档案与真实游戏启动 |
| Launcher 下载引擎 | **已验证并集成**：10 项 Rust 单元测试通过（本地回环 HTTP 测试服务器，不访问外部网络）；验证了 SHA-1/SHA-256 正确与错误校验、失败不落盘、500 自动重试、路径/URL/哈希拒绝、缓存复用与临时文件清理；已集成到真实安装器和 Downloads 页面并在真实桌面安装中处理 758 个文件 |
| Launcher 真实 JVM 启动 | **部分验证**：启动命令构造与安全单元测试通过；真实已安装实例在无账号时如实返回“还没有已保存的 Microsoft 账号，请先在 Accounts 中登录”；**尚未实际以正版账号进入 Minecraft 游戏主菜单/世界**，实际进程退出监控与真实游戏加载待用户完成 Microsoft 登录后验收 |

> 说明：历史客户端冒烟通过临时适配器/测试世界完成且验证代码已移除；本次新增 Client Mod 功能目前只有 JUnit 与编译验证，真实游戏内渲染/鼠标交互仍待回归。Launcher 真实 OAuth 成功路径依赖外部 Microsoft 应用注册和真实账号交互，未验证前不视为最终验收完成。

## 6. 尚未实现（明确边界）

以下功能尚未接入，当前界面和代码不会显示为已完成：

- **Microsoft 真实授权验收**：OAuth/Xbox/XSTS/Minecraft Services 官方流程代码与 Client ID 已就绪，但真实的 Microsoft 账号登录交互尚未完成，因此授权码兑换成功路径、真实多账号切换、过期刷新及重启恢复尚未实测；不会伪造已登录账号。
- **Launcher 真实游戏启动验收**：Minecraft 1.8.9 + Forge 真实安装、Downloads 页面、JVM 参数构建与进程监控代码已实现；但尚无真实 Microsoft 账号登录，因此尚未实际启动并进入游戏主菜单/世界。完成 Accounts 登录后需验收真实启动、Forge 加载、游戏退出码与进程监控。
- **Launcher 其余链路**：代码签名、后台静默自动安装/自动重启替换与远程崩溃上传服务尚未完成（更新检查、SHA-256 校验下载、进度事件与交互式启动已校验安装器已实现；日志导出、搜索、级别过滤、实时跟随、本地 ZIP 导出与异常退出自动本地崩溃归档已实现；没有配置远程崩溃接收服务）；Settings 自定义游戏/缓存目录已真实应用，但自定义游戏目录用于启动而非改变现有受管实例存储位置；旧实例若共享缓存没有资产索引会回退实例内资源；新安装的 Forge 内部库由官方安装器下载后再由我们的 SHA-1 二次校验，独立自定义缓存下载队列不进入主下载事件列表；仅支持目标 Forge 1.8.9 构建安装。
- **Launcher 其他页面**：Logs 与 About 已为真实实现（见 4.1）；Home 的启动按钮在未登录/未安装时会显示真实错误而非伪造成功。
- **Client Mod 后续功能**：Hit Indicator、Direction HUD、Armor Status、Zoom、Item Physics、First Person Animations、Motion Blur、Scoreboard HUD、Block Overlay、Freelook 已实现并通过 JUnit；Hybrid Linear 设计基础、HUD、ClickGUI、HUD Editor 与 Notifications 已改造并通过 JUnit/构建/真实客户端世界加载冒烟；Motion Blur 当前为无着色器的相机转向 roll + 移动 FOV 拉伸响应而非帧缓冲后期模糊；仍需在游戏内对 ClickGUI、HUD Editor 拖动吸附、Notifications 与各 HUD 做逐项目视和鼠标交互回归。
- **Client Mod 真机回归**：Target HUD、Notifications、Theme System、HUD Editor 的 Crosshair/Target 专用控件以及本次 Hybrid Linear 改造目前通过 JUnit、Gradle 构建与真实客户端世界加载冒烟验证，尚未在真实 Minecraft 窗口中逐项进行目视/鼠标拖动/截图回归。
- **玩法边界**：不开发自动攻击、自动瞄准、Reach/Velocity 修改、反作弊绕过；当前也没有任何 Mixin 或远程代码执行能力。

## 7. 相关文档

- [根 README](../README.md)：Monorepo 入口、快速开始与命令
- [Client Mod README](../client-mod/README.md)：Mod 架构、模块示例、HUD/ClickGUI/配置/动画完整技术说明
- [架构说明](ARCHITECTURE.md)：Monorepo 边界与 Launcher IPC 结构
- [视觉设计系统](DESIGN-SYSTEM.md)：Launcher 极简赛博视觉规范
- [安全基线](SECURITY.md)：凭证、文件、下载、权限与客户端功能边界
- [开发路线图](ROADMAP.md)：Balanced 双线阶段规划与当前进度
