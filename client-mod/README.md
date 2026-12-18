# Spyglass Client

Spyglass Client 是面向 Minecraft 1.8.9 和 Minecraft Forge 的游戏客户端工程。目前提供 mod 入口、初始化日志、可扩展的模块系统、四个基础模块（Auto Sprint、Fullbright、HUD Theme 默认关闭；Notifications 由入口自动启用）、一套基于 1.8.9 旧版 OpenGL 的可复用 2D 渲染基础设施、统一的时间差驱动动画系统（`AnimationManager`、`Animation` 基类与数值/透明度/颜色/位置/尺寸属性动画）、九个采用 **Modern Minimalist（现代简约）** 视觉语言的 HUD 组件（FPS、CPS、Ping、Coordinates、Keystrokes、Armor HUD、Potion HUD、Crosshair、Target HUD）、带右侧单组件属性面板的 HUD 编辑模式、全局 Notification System、异步 JSON 多预设配置系统（启动自动加载上次预设、创建/读取/保存/删除/切换、容错与旧格式兼容），以及支持搜索、分类、快捷键和全部基础设置控件的赛博科技风格 **ClickGUI**。项目**不包含 Mixins 或额外玩法模块**。

> **Theme System 更新（2026-12-18）**：新增 `com.spyglass.client.theme`（`ThemePreset`、`ThemePalette`、`ThemeSettings`、`ThemeManager`）与 `ThemeModule`（ClickGUI 可配置），支持 Minimal/Violet/Rose/Custom 全局颜色、HUD/ClickGUI/Notifications/Editors 样式开关、Opacity、Corner Radius、Animation Speed；只更新渲染期 token，不修改模块状态或 HUD 布局字段。基础模块现为 5 个、JUnit 测试 201 个通过（真实游戏内目视回归待做），最新说明见 [docs/COMPLETED-FEATURES.md](../docs/COMPLETED-FEATURES.md)。
>
> **Phase 2 第一批新增（2026-12-18）**：Target HUD（`hud/TargetTracker`、`TargetSelector`、`TargetSnapshot`、`components/TargetHud`）、通知系统（`notification/` 与 `NotificationModule`）、HUD 编辑器右侧属性面板（显隐、背景、锁定、层级、缩放、透明度、强调色/色相、单组件/全局重置）与对应配置字段（`locked`、`layer`、Target HUD 显示选项）。最新数量：4 个基础模块、9 个 HUD 组件、196 个 JUnit 测试通过；本次新增功能的真实游戏内交互尚未回归验证。完整说明与验证边界以 [docs/COMPLETED-FEATURES.md](../docs/COMPLETED-FEATURES.md) 为准；下文部分早期段落仍保留旧数量描述。

## 技术栈

| 组件 | 版本 |
| --- | --- |
| Minecraft | 1.8.9 |
| Minecraft Forge | 11.15.1.2318（Maven 坐标 `net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9`） |
| Java | 8（JDK，需设置 `JAVA_HOME`） |
| Gradle Wrapper | 4.10.3 |
| ForgeGradle | 2.1.6 |
| MCP 映射 | `stable_22`（1.8.9） |
| 单元测试 | JUnit 4.13.2（只存在于测试类路径，不打包进 mod） |
| UI 现代字体 | Inter Regular/SemiBold、Rajdhani Medium/SemiBold（SIL OFL 1.1，随模组打包） |
| Mod ID | `spyglassclient` |
| 版本 | `0.1.0` |

ForgeGradle 2.x 是旧版工具链，不能在 Java 9 及以上版本上运行。请始终用 JDK 8 执行下面的命令；Gradle 本身由仓库中的 Wrapper 自动下载，无需单独安装。

## 环境要求

- Windows、Linux 或 macOS。
- 已安装 64 位 JDK 8，并将 `JAVA_HOME` 指向其安装目录。可先确认：

  ```powershell
  & "$env:JAVA_HOME\bin\java.exe" -version
  ```

  输出应为 `1.8.0_xxx`。
- 首次构建和首次运行需要网络连接，以获取 Gradle、ForgeGradle、Forge、MCP 映射、Minecraft 依赖、JUnit 及资源文件。后续会使用 Gradle 缓存。

## 构建与测试

在项目根目录执行（Windows）：

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk8'
.\gradlew.bat clean test
.\gradlew.bat clean build
```

Linux / macOS / Git Bash：

```bash
export JAVA_HOME=/path/to/jdk8
./gradlew clean test
./gradlew clean build
```

- `test` 只运行 JUnit 测试，测试 HTML 报告位于 `build/reports/tests/test/index.html`。
- `build` 会编译、运行测试并打包。测试失败会使构建失败。
- 成功构建后会生成 `build/libs/SpyglassClient-0.1.0.jar`（供 Forge 加载的运行时 mod JAR，已执行 reobf）以及 `build/libs/SpyglassClient-0.1.0-sources.jar`。
- 测试均为纯 Java 单元测试，不需要启动 Minecraft。它们覆盖模块注册、重名保护、查询、启用/禁用及回滚、快捷键切换、客户端 tick 分发、设置校验、内置模块装配，颜色/透明度/插值、赛博配色、缓动与动画时钟、圆角几何和渲染参数校验，HUD 注册、数据格式化、点击窗口、样式/缩放/归一化定位和多 GUI Scale/分辨率布局，现代简约 HUD 设计 token、背景开关、淡入淡出、拖拽坐标换算、默认布局恢复、准星参数校验、方位/坐标格式化、可无 GL 测量的内嵌无衬线字体指标，ClickGUI 的分类/全局搜索/选择状态、RGB-HSV 转换、平滑动画值与 `ColorSetting`，配置系统的 JSON 编解码/往返、字段缺失与非法值回退、内置模块与 HUD 完整映射、路径与未知文件保护、原子写入、多预设生命周期、启动自动加载、恢复默认和异步 I/O 线程验证，以及动画系统的基类生命周期/完成回调/反向播放、数值/透明度/颜色/位置/尺寸属性动画、`AnimationManager` 键复用与有界回收、前缀清理和不同帧率下时间差一致性；依赖 LWJGL 原生键盘/OpenGL/真实物品渲染的部分只在真实客户端中运行。

> 提示：ForgeGradle 的 `runClient` 会用开发态 JAR 刷新 `build/libs`。如果刚运行过客户端并需要最终打包产物，请再执行一次 `.\gradlew.bat clean build`（或 `./gradlew clean build`）。

## 启动开发客户端

Windows：

```powershell
.\gradlew.bat runClient
```

其他平台使用 `./gradlew runClient`。该任务会先构建 mod，再启动 Minecraft 1.8.9 的 Forge 开发客户端，工作目录为 `run/`。客户端保持打开，直到在游戏中退出或手动停止任务。

正常进入游戏后，可在 `run/logs/latest.log` 看到模块系统与客户端初始化日志：

```text
[Client thread/INFO]: Initializing Spyglass Client v0.1.0 for Minecraft 1.8.9 (Forge 11.15.1.2318)
[Client thread/INFO]: Module system ready with 3 built-in modules.
[Client thread/INFO]: HUD system ready with 8 built-in components.
[Client thread/INFO]: Spyglass Client v0.1.0 initialized successfully.
```

开发环境下 Forge 还会输出一些非致命的开发提示（例如缺少签名或二进制补丁集的提示），它们不表示 mod 初始化失败。判断加载成功可查看 `Forge Mod Loader has successfully loaded` 日志行，以及游戏窗口标题是否为 `Minecraft 1.8.9`。

## 模块系统

模块系统把纯 Java 的规则与 Forge/LWJGL 的接入代码分开，便于单测和后续扩展。

| 类型 | 职责 |
| --- | --- |
| `Module` | 抽象基类。保存名称、描述、类别、快捷键和设置；提供 `setEnabled`、`toggle`、`isEnabled`，以及 `onEnable`、`onDisable`、`onClientTick` 扩展点。 |
| `ModuleManager` | 注册表与协调器。保存模块注册顺序，负责注册、移除、按名称/类别/启用状态查询、快捷键切换和 tick 分发，不依赖 Minecraft 类。 |
| `ModuleCategory` | 模块分类：`COMBAT`、`MOVEMENT`、`RENDER`、`PLAYER`、`MISC`。 |
| `Keybind` | 可变快捷键值对象，使用 LWJGL 键盘码；`Keyboard.KEY_NONE`（`0`）表示未绑定，支持重新绑定、`matches` 和 `isPressed`。 |
| `ModuleRegistry` | 内置模块的装配入口，只负责创建并注册具体模块，不实现模块功能。 |
| `ClientEventHandler` | 很薄的 Forge 适配器：把 `KeyInputEvent` 和 `ClientTickEvent` 转发给 `ModuleManager`。 |

### 核心行为

- **模块注册**：`manager.register(module)` 或 `manager.registerAll(...)`。名称忽略大小写和首尾空白后必须唯一，重名会抛出 `IllegalArgumentException`，不会覆盖已有模块。注册保持顺序。
- **启用/禁用**：`module.setEnabled(true/false)` 或 `module.toggle()`。只有状态真正变化时才调用 `onEnable`/`onDisable`，重复设置相同状态无副作用。`onEnable` 中模块看到的 `isEnabled()` 已为 `true`，`onDisable` 中已为 `false`。若回调抛出异常，模块状态会回滚后再抛出。
- **移除模块**：`manager.unregister(module)` 会先禁用仍处于启用状态的模块，使其恢复客户端状态，再从注册表删除。
- **按名称查询**：`manager.getModuleByName("auto sprint")` 忽略大小写和首尾空白；找不到或名称为空时返回 `null`。
- **集合查询**：`getModules()`、`getModules(category)`、`getEnabledModules()` 都返回按注册顺序排列的只读快照，外部不能通过返回列表修改注册表。
- **快捷键切换**：`manager.onKeyPressed(keyCode)` 切换所有绑定到该键的模块；未绑定快捷键永远不会被触发。按下事件触发一次切换，松开按键被忽略；绑定可在运行时通过 `module.getKeybind().setKeyCode(...)` 或 `module.setKeybind(...)` 修改。若多个模块故意共用同一快捷键，它们会一起切换。
- **实际游戏输入**：Forge 适配器只处理按键按下事件，忽略松开事件；当任意 Minecraft 界面打开时不会触发模块快捷键。客户端 tick 仅在 `END` 阶段分发给已启用模块。
- **客户端入口**：`SpyglassClient.getModuleManager()` 返回运行中客户端的注册表。`SpyglassClient` 只负责装配与接入 Forge，不包含任何具体模块逻辑。

### 内置起始模块

三个模块都在各自独立的类中实现，默认禁用；Auto Sprint 与 Fullbright 可通过快捷键切换，HUD Theme 通过 ClickGUI 配置。

| 模块 | 类别 | 默认快捷键 | 行为 |
| --- | --- | --- | --- |
| `Auto Sprint` | `MOVEMENT` | `R` | 在移动客户端中向前移动时自动冲刺；潜行、打开界面、正在使用物品或饥饿值不满足条件时不强制冲刺。`Require Hunger`（默认 `true`）控制是否启用饥饿判断，`Minimum Hunger`（默认 `6.0`，范围 `0–20`，步进 `1.0`）是必须超过的饥饿值。 |
| `Fullbright` | `RENDER` | `G` | 启用时把游戏 `gammaSetting` 提高为 `Brightness`（默认 `10.0`，范围 `1.0–16.0`，步进 `0.5`），并在每个客户端 tick 保持该值；禁用时恢复启用前的 gamma。 |
| `HUD Theme` | `RENDER` | 未绑定 | 面向全部 HUD 组件的实时外观主题，适配现代简约设计。`Palette`（`Minimal`/`Violet`/`Rose`/`Custom`）为 Mode 控件，默认 `Minimal` 使用低饱和雾青色 `HudStyle.ACCENT`，`Violet`/`Rose` 使用柔和低饱和替代色；`Custom Accent` 为 Color 控件；`HUD Opacity`（默认 `1.0`，范围 `0.25–1.0`，步进 `0.05`）为 Number 控件；`Show Backgrounds`（默认 `true`）为 Boolean 控件，统一开关所有 HUD 组件的半透明深色底卡。启用时记录各组件原颜色/透明度/背景设置并实时应用，禁用时恢复。 |

### 基础设置类型

所有设置都继承 `Setting<T>`，具有名称、可选的描述、默认值、当前值，并提供 `setValue`、`reset`、`isDefaultValue`。非法值抛出 `IllegalArgumentException`，且不会污染当前值。设置通过模块的 `addSetting(...)` 注册，同一模块内名称忽略大小写后必须唯一。

| 类型 | 值类型 | 规则 |
| --- | --- | --- |
| `BooleanSetting` | `Boolean` | 默认值/当前值可为 `true`/`false`，`toggle()` 翻转，`setValue(null)` 被拒绝。 |
| `NumberSetting` | `Double` | 要求最小值、最大值、默认值和步进均为有限数，`min <= max`、`step > 0`，当前值必须在闭区间 `[min, max]` 内且有限。`getMin`、`getMax`、`getStep` 供 ClickGUI 使用；数字滑块按步进吸附，设置类型本身仍接受区间内任意有效值。 |
| `ModeSetting` | `String` | 从固定有序的非空且不重复的模式列表中选择，默认值必须在列表中；`next()`/`previous()` 循环切换，`getModes()` 只读。 |
| `ColorSetting` | `RenderColor` | 保存不可变 RGBA 颜色，拒绝 `null`；支持默认值恢复，ClickGUI 的 Color 控件可实时编辑 RGB、HSV、Alpha 与预设色。 |

### 添加新模块

每个具体功能放在 `com.spyglass.client.module.modules.<领域>` 下的独立类中，不要往 `ModuleManager`、`SpyglassClient` 或 `ModuleRegistry` 里堆功能代码：

```java
package com.spyglass.client.module.modules.misc;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import org.lwjgl.input.Keyboard;

public final class ExampleModule extends Module {
    private final BooleanSetting verbose = addSetting(
            new BooleanSetting("Verbose", "Whether this module should log extra detail.", false));

    public ExampleModule() {
        super("Example", "A short description shown to users.", ModuleCategory.MISC,
                new Keybind(Keyboard.KEY_NONE));
    }

    @Override
    protected void onEnable() {
        // Acquire state or resources when enabled.
    }

    @Override
    protected void onDisable() {
        // Release anything acquired in onEnable.
    }

    @Override
    protected void onClientTick() {
        // Called at END of each client tick while enabled.
    }
}
```

然后在 `ModuleRegistry.registerBuiltinModules(...)` 的 `registerAll(...)` 中追加一个 `new ExampleModule()`（或由独立的组合入口调用 `manager.register(...)`）。模块无需修改 `ModuleManager` 即可获得查询、状态切换、快捷键和 tick 分发能力。

## 渲染系统

渲染基础设施位于 `com.spyglass.client.render`，只使用 Minecraft 1.8.9 / LWJGL 2 的旧版固定管线 API：`GlStateManager`、`Tessellator`、`WorldRenderer`、`DefaultVertexFormats.POSITION_COLOR`、`FontRenderer` 与 `ScaledResolution`。不使用 `RenderSystem`、`MatrixStack`、`BufferBuilder`、`Tesselator`（现代版本拼写）或其他现代 Minecraft 渲染类型。

| 类型 | 职责 |
| --- | --- |
| `RenderManager` | 高层门面。提供矩形、纵向/横向渐变、圆角矩形/描边、赛博面板、字体、屏幕尺寸和动画工厂；`SpyglassClient.getRenderManager()` 返回共享实例。 |
| `RenderUtils` | 低层静态原语。每个公开绘制调用独立保存/恢复 GL 状态，拥有自己的 `Tessellator` 缓冲，不占用原版单例的缓冲。 |
| `RenderStateGuard` | 包内状态保护器。显式快照并通过 `GlStateManager` 恢复固定管线状态。 |
| `RenderColor` | 不可变 RGBA 颜色。分量范围 0–255，支持 `withAlpha`、`multiplyAlpha`、`lerp`、`fromArgb`/`toArgb`（`0xAARRGGBB`）。 |
| `CyberPalette` | 统一赛博科技配色，供面板、文字、状态和自定义渐变引用。 |
| `Easing` / `Animation` | 纯 Java 缓动曲线与基于帧间隔的动画时钟，用于淡入淡出、滑动量和颜色插值。 |
| `RenderGeometry` | 包内 CPU 几何生成器，为圆角三角形扇与环形描边生成顶点，便于无 GL 上下文测试。 |
| `UiFont` | 内嵌 OFL 现代无衬线字体图集；无 GL 指标加载供布局/测试，客户端渲染线程惰性上传纹理并批量绘制。 |

### 绘制 API

`RenderUtils` 与 `RenderManager` 的主要方法（坐标单位均为当前 GUI/模型视图投影下的像素，通常是缩放后的 GUI 像素）：

| 效果 | `RenderUtils` | `RenderManager` |
| --- | --- | --- |
| 实心矩形 | `fillRect(x, y, w, h, colour)` | `drawRect(...)` |
| 纵向/横向渐变 | `drawVerticalGradient(...)`、`drawHorizontalGradient(...)` | `drawGradient(...)`（纵向/自上而下）、`drawHorizontalGradient(...)` |
| 实心圆角矩形 | `fillRoundedRect(x, y, w, h, radius, colour[, segments])` | `drawRoundedRect(...)` |
| 圆角描边 | `drawRoundedOutline(x, y, w, h, radius, thickness, colour[, segments])` | `drawRoundedOutline(...)` |
| 赛博面板 | 内部实现 | `drawPanel(x, y, w, h[, radius[, fill, border, glow]])` |
| 文字 | `drawString(...)`、`drawStringWithShadow(...)`、`drawCenteredString(...)`、`getStringWidth(...)`、`getFontHeight()` | `drawText(...)`、`drawTextWithShadow(...)`、`drawCenteredText(...)`、`getTextWidth(...)`、`getTextHeight()` |

`RenderManager` 还提供 `getScreenWidth()`、`getScreenHeight()`、`getGuiScaleFactor()`（每次通过 1.8.9 的 `ScaledResolution` 计算）。所有颜色/透明度最终以 RGBA 顶点颜色或 ARGB 字体颜色传给原版管线，因此半透明填充、渐变与文字透明度都参与标准 alpha 混合。

### 默认赛博面板

`drawPanel(x, y, w, h)` 使用 `CyberPalette` 的统一配置：深海军蓝半透明填充 `PANEL`、青色细描边 `PANEL_BORDER`、低透明度青色光晕 `PANEL_GLOW` 和默认 8 像素圆角。光晕会向边界外延伸 2 个 GUI 像素；自定义 `fill` 可透明以只留描边/光晕，`border` 或 `glow` 设为全透明可关闭对应层。填充/描边使用圆角三角扇与环形三角带，不依赖现代着色器或新版本 API。

`CyberPalette` 的语义色：`CANVAS`/`PANEL`/`PANEL_ELEVATED`（深色表面）、`CYAN`/`ELECTRIC_BLUE`/`VIOLET`/`MAGENTA`（霓虹强调色）、`SUCCESS`/`WARNING`/`DANGER`（状态色）、`TEXT_PRIMARY`/`TEXT_SECONDARY`/`TEXT_DIM`（文字层级），以及 `PANEL_BORDER`/`PANEL_GLOW`/`GLOW_CYAN`/`GLOW_MAGENTA`。新绘制代码应从这些 token 派生颜色。

### OpenGL 状态保护

每次公开的 `RenderUtils` 绘制（面板的发光/填充/描边作为一个批次）都通过 `RenderStateGuard` 执行：

1. 绘制前用 LWJGL 记录实际 GL 状态，并通过 `GlStateManager` 推入矩阵栈。
2. 通过 `GlStateManager` 设置 2D 绘制状态：开启混合、关闭 alpha test/深度测试/光照/雾/剔除/颜色逻辑，关闭面剔除并设置深度掩码，颜色顶点使用平滑着色。文字路径重新开启 `GL_TEXTURE_2D`，由原版 `FontRenderer` 绑定字体图集。
3. 几何体通过独立的 `Tessellator`（`GL_QUADS`、`GL_TRIANGLE_FAN`、`GL_TRIANGLE_STRIP` + `POSITION_COLOR`）提交；绘制阶段额外用 `glPushClientAttrib(GL_CLIENT_VERTEX_ARRAY_BIT)`/`glPopClientAttrib` 保护客户端数组状态。
4. 无论成功或异常，`close()` 都恢复混合开关与 RGB/A 混合因子、alpha test 开关/函数/参考值、纹理开关/活动纹理单元/原绑定纹理、光照、雾、剔除、深度测试与深度掩码、逻辑运算开关/操作码、着色模型、当前颜色以及模型视图矩阵栈，并使用 `GlStateManager` 保持原版缓存同步。

绘制方法必须在客户端渲染线程、渲染回调期间且存在有效 OpenGL 上下文时调用；`Animation`、`RenderColor`、`Easing` 和 `CyberPalette` 可随时使用。

需要连续绘制大量图元时，可使用 `try (RenderUtils.RenderBatch batch = RenderUtils.beginBatch()) { ... }` 在同一线程上开启作用域批次：批次内各公开绘制调用复用同一份状态快照，退出时一次性恢复原始 GL 状态；批次不可重入，异常时由 try-with-resources 恢复。`HUDManager` 每帧使用这一机制。

### 基础动画示例

```java
RenderManager renderer = RenderManager.getInstance();
Animation fade = renderer.createAnimation(0.25F, Easing.EASE_OUT_CUBIC).start();

// 在渲染回调中传入帧间隔（秒），得到缓动后的 0..1 进度：
float progress = fade.update(deltaSeconds);
RenderColor accent = renderer.lerpColor(CyberPalette.CYAN, CyberPalette.MAGENTA, progress);
renderer.drawGradient(x, y, width, height,
        CyberPalette.PANEL, CyberPalette.PANEL.withAlpha(0.45F));
renderer.drawPanel(x, y, width, height);
renderer.drawText("SPYGLASS", x + 12.0F, y + 10.0F, CyberPalette.TEXT_PRIMARY, true);
renderer.drawRect(x, y + height - 2.0F, width * progress, 2.0F, accent);
```

`Animation` 提供 `start()`、`pause()`、`reset()`、`reverse()`、`update(deltaSeconds)`、`getProgress()`（缓动）、`getLinearProgress()`、`getValue(from, to)` 和完成/运行状态；非法时长或负帧间隔会抛出 `IllegalArgumentException`。缓动包含线性、二次/三次 ease-in、ease-out 和 ease-in-out。

## HUD 系统

HUD 已从旧的赛博霓虹玻璃风格整体重设计为 **Modern Minimalist（现代简约）**：信息优先、装饰克制，用统一的无衬线字体、白色/浅灰文字、低饱和青色强调、轻微半透明深色底卡与小圆角构成一套安静而精致的现代 PvP 客户端界面。保留 `HUDManager` / `HUDComponent` 架构、全部既有组件数据来源与底层行为，在原有代码上增量演进。

![Modern Minimalist HUD 实际运行截图](../docs/hud-modern.png)

*真实 Minecraft 1.8.9 / Forge 客户端 854×480、GUI Scale 2 截图：玩家装备四件钻石护甲并带有五个药水效果；原版快捷栏、手持模型和天空保持可见。*

### 设计语言：`HudStyle`

[HudStyle.java](src/main/java/com/spyglass/client/hud/HudStyle.java) 是 HUD 的唯一设计 token 来源，不再使用旧 `CyberPalette` 的霓虹色或 `drawPanel` 光晕：

| 维度 | 现代简约规范 |
| --- | --- |
| 字体 | 全部 HUD 文字改用随 JAR 打包的现代无衬线 **Inter**（`UiFont.BODY` / `BODY_STRONG`），不再使用 Minecraft 像素 `FontRenderer`；数值/标题约 9–9.5 逻辑像素，辅助标签约 7–8.3，行高与垂直居中统一计算。 |
| 文字颜色 | 主值 `TEXT_PRIMARY #F5F7FA` 近白、标签 `TEXT_SECONDARY #B0B8C4` 浅灰、弱信息 `TEXT_MUTED #7A828F`；均为中性或仅带极轻冷调。 |
| 强调色 | 默认 `ACCENT #5CB8C4`：低饱和雾青（HSV 饱和度约 0.53），只用于药水圆点/等级、坐标标签与方向、激活键帽、正常耐久度等少量位置，不再大面积发光或使用品红/亮紫。 |
| 背景 | `SURFACE rgba(12,15,20,108)` 轻微半透明炭黑底卡 + `BORDER_SUBTLE` 极淡 0.75px 描边；不发光、无渐变光晕、无厚重阴影。组件背景可独立关闭，关闭后文字自动使用轻微投影保持可读。 |
| 圆角与间距 | 主卡片圆角 3px（按键 3.5px、图标格 2.5px），绝不使用胶囊/大圆角玻璃；单行指标统一高 18px，水平内边距 7px，标签/值间距 6px，药水行高 14px。 |
| 动效 | 仅保留自然的短暂过渡：启用/隐藏约 0.2 秒指数淡入淡出；位置变化（重排/分辨率改变）用同一 `SmoothValue` 做短距离平滑；拖动与解析新视口时即时到位。无脉冲、无旋转、无闪烁、无夸张弹跳。 |

### 八个内置组件

| 组件 id / 显示名 | 现代简约布局与行为 |
| --- | --- |
| `fps` / FPS | 单行极简读数：白色帧率数值 + 浅灰 `FPS` 标签，例如 `120 FPS`；数据仍来自 `Minecraft.getDebugFPS()`，负值按 0。 |
| `cps` / CPS | `8 | 4 CPS`：白色左右键次数以淡竖线分隔，灰色标签；仍使用最近 1 秒物理左右键点击滑动窗口，不把滚轮/其他键计入，停止点击自动衰减。 |
| `ping` / Ping | `0 ms PING` 或 `-- PING`：白色延迟数值 + 灰色标签；仍读取 Tab 列表 `NetworkPlayerInfo.getResponseTime()`，不发送额外探测包、不伪造延迟。 |
| `coordinates` / Coordinates | 新增。单行 `XYZ  12  4  -9 | NE`：雾青 `XYZ` 标签、右对齐且等列的白色 X/Y/Z 整数坐标（向下取整，负坐标位于正确方块）、中间淡竖线与雾青八向方位；数据来自本地玩家 `posX/posY/posZ` 与 `rotationYaw`（0°=S、90°=W、180°=N、-90°=E）。 |
| `keystrokes` / Keystrokes | 更紧凑的 92×103 键帽组：W / A S D、LMB RMB、SPACE、SHIFT、SPRINT。所有键统一 3.5px 小圆角、轻微半透明深色；按下时仅变为克制的低饱和强调色填充与白色字，松开恢复灰色字，无粗亮边框。仍读取 `GameSettings` 实际按键绑定与物理鼠标键。 |
| `armor` / Armor HUD | 重做为横向装备条：四件装备的 **原版 1.8.9 物品图标**（头盔→胸甲→护腿→靴子，经 `RenderUtils.drawItemIcon` 安全渲染）居中排列，图标下是 16px 宽 1.5px 高耐久条与小号百分比。正常（>50%）用雾青条 + 浅灰百分比，≤50% 用低饱和琥珀，≤25% 用低饱和珊瑚红；无装备时正常隐藏，编辑模式显示 H 字样的四个安静占位格。百分比与耐久算法保持不变。 |
| `potion` / Potion HUD | 去掉 `EFFECTS` 标题，改为对齐的安静列表：每行 = 2.5px 雾青圆点 + 白色本地化名称 + 雾青罗马等级（始终显示 I/II/…，含极端等级数值回退）+ 右对齐浅灰剩余时间。剩余 `M:SS` 或 `H:MM:SS`（不足一秒向上取整），最大时长 `**:**`，按名称排序；无效果时隐藏，编辑模式显示 `No active effects` 占位。长名称以 `..` 礼貌截断，避免撑破右侧布局。 |
| `crosshair` / Crosshair | 新增，完全程序化矢量的极简准星：细圆角十字、圆点或十字+圆点三种样式；默认白色 1.25px 细线 + 2px 中心点，带极轻的深色对比描边，不使用贴图/像素图标。默认淡色背景关闭、居中且不允许拖动（始终锁定屏幕中心）。 |

### HUD 编辑模式

在游戏内按 **右 Ctrl** 打开全屏 `HudEditorScreen`（不暂停游戏；`Escape`、右 Ctrl 或工具栏 `Done` 退出）。编辑模式只改变交互与辅助显示，不破坏正常 HUD 渲染路径：

- **所有组件可见**：启用组件正常预览；已隐藏组件以约 42% 不透明度淡化预览，方便重新找到并显示。无护甲/无药水时使用占位内容。
- **安静边界**：每个组件外侧显示极细、低对比的圆角边界，不遮挡内容；替换旧版无编辑能力的状态。
- **选择与拖动**：左键点击选择并把光标下的组件置顶响应；选中项只增加很淡的雾青填充/1.15px 细描边，拖动时填充略增强作为自然反馈。鼠标移动实时把像素位置换算为归一化坐标，位置始终被约束在视口内；`Crosshair` 居中锁定，只可选中查看名称。
- **小号名称**：只为**选中或悬停**的组件显示 8.3–8.55px Inter SemiBold 名称（隐藏项附带 `hidden`），普通白色/雾青 + 轻投影；名称位置会避开其他组件边界与底部工具栏，优先上方，其次下方/右侧/左侧，不再多个标签挤在一起遮挡数值。
- **显示/隐藏**：右键点击任意组件立即 `toggle()`；或选中后点击工具栏 `Hide` / `Show`。隐藏项在编辑模式保持淡化预览，退出后完全隐藏（含短暂淡出）。
- **恢复默认布局**：工具栏 `Reset` 调用 `HUDManager.resetDefaultLayout()`，恢复全部组件的默认位置、缩放、透明度、强调色、背景开关，并重新启用全部组件。`CrosshairHud.resetLayout()` 额外恢复样式、间隙、长度、线宽、点大小、描边和默认白色。
- **极简工具栏**：底部居中的小圆角深色条，紧凑视口只显示 `HUD` 标题与 `Reset` / `Hide|Show` / `Done` 小按钮；宽视口额外显示简短操作提示。`Done` 为唯一使用雾青填充的主按钮，其余为低对比次级按钮，悬停仅轻微增亮。

![HUD 编辑模式：拖动 Coordinates 后的选中状态](../docs/hud-editor.png)

上图为真实客户端中左键选中并拖动 `Coordinates` 后的编辑模式：仅选中项显示雾青细边界与小号名称；鼠标悬停的 `Crosshair` 同时显示小号提示名。完整交互日志见 [hud-smoke.log](run/logs/hud-smoke.log)，另有隐藏/淡化预览截图 [hud-editor-hidden.png](../docs/hud-editor-hidden.png)。

### 布局、属性与自定义

每个组件继续提供 `setEnabled(boolean)` / `enable()` / `disable()` / `toggle()`，并新增/完善：

- **位置**：`setPosition(normalisedX, normalisedY)` 与编辑模式使用的 `setPositionFromPixels(...)`；归一化 free-space 模型（0 左/上、1 右/下、0.5 居中）在分辨率、宽高比、GUI Scale 改变时保持相对槽位。`resetPosition()` 只复位位置，`resetLayout()` 复位全部外观属性，`HUDManager.resetDefaultLayout()` 复位并重新启用全部组件。
- **显示/隐藏**：`isEnabled()` / `setEnabled()`；正常渲染只在启用且淡入未结束时绘制，禁用后短暂自然淡出再停绘，不再有旧版高速闪烁或突然消失。编辑模式独立预览所有项。
- **背景开关**：`isBackgroundEnabled()` / `setBackgroundEnabled(boolean)` / `toggleBackground()`；只控制底卡填充与 0.75px 淡描边，不隐藏信息内容。`Crosshair` 默认关闭，其余默认开启。用户可在 ClickGUI 的 `HUD Theme` 模块中用 `Show Backgrounds` 统一控制全部组件。
- **颜色自定义**：`setColor(RenderColor)` 设置强调色；用户可在 `HUD Theme` 的 `Custom Accent` 调色板或选择 `Minimal` / `Violet` / `Rose` 统一更改；`HUD Theme` 的 `HUD Opacity` 调整全局透明度。语义警告/危险色在低耐久时仍保留低饱和状态语义。
- **大小调整**：`setScale(0.5..16)` 保留；`HudThemeModule` 的 `HUD Opacity` 与每组件 `setOpacity` 也保留。`HUDManager` 的适配缩放保证极小视口下不裁切。
- **准星自定义**：`setStyle(CROSS|DOT|CROSS_DOT)`、`setGap(0..12)`、`setLength(1..16)`、`setThickness(0.5..4)`、`setDotSize(1..6)`、`setOutline(boolean)`，以及继承的颜色、透明度、缩放、显示/隐藏；非法值抛 `IllegalArgumentException` 且不污染当前值。
- 默认八个组件均为 `enabled = true`、`scale = 1.0`、`opacity = 1.0`。默认位置：FPS `(0.015, 0.018)`、CPS `(0.50, 0.018)`、Ping `(0.985, 0.018)`、Coordinates `(0.015, 0.125)`、Keystrokes `(0.985, 0.982)`、Armor `(0.015, 0.984)`、Potion `(0.985, 0.18)`、Crosshair `(0.5, 0.5)`。颜色除 Crosshair 为 `TEXT_PRIMARY` 外均为 `HudStyle.ACCENT`；背景除 Crosshair 关闭外均开启。默认槽位在 320×240 至 1280×720 逻辑视口内均不越界，常见 427×240 下八组件互不重叠。

### 架构、渲染与性能

| 类型 | 职责 |
| --- | --- |
| `HudStyle` | 现代简约设计 token：文字/强调/表面/状态色、小圆角与间距字级。 |
| `HUDComponent` | 保留 id/名称/描述、位置/缩放/颜色/透明度、适配与像素解析；新增背景开关、约 0.2s 可见性淡入淡出、位置平滑、`resetLayout`、`setPositionFromPixels`、`drawText` 无衬线辅助与默认 `HudStyle.ACCENT`。正常 HUD 不再调用 `drawPanel` 光晕。 |
| `HUDManager` | 保留注册/禁用/快照/`ClickTracker` 入口；每帧复用快照与 `Placement` 对象池避免堆分配；正常 `render(...)` 只画启用项并统一在一次 `RenderUtils.beginBatch()` 内恢复 GL；新增 `renderForEditor(...)` 输出可复用 `LayoutBox` 边界、`resetDefaultLayout()`、编辑模式标志与帧间隔计算。 |
| `HUDContext` | 保留逻辑宽高、GUI Scale、`FontRenderer`、`ClickTracker`；新增 `editMode` 与 `deltaSeconds`。现代组件使用 `UiFont` 指标，原版 `FontRenderer` 仅作为自定义旧组件的兼容引用。 |
| `HudRegistry` | 装配八个内置组件。 |
| `HudRenderHandler` | 保留 `Post(ALL)` 适配与点击转发；编辑模式激活时停止绘制普通 HUD，改由编辑器统一绘制预览，避免重复。F1 `hideGUI` 逻辑保留。 |
| `HudEditorHandler` / `HudEditorScreen` | 右 Ctrl 入口与全屏编辑界面、边界/标签/工具栏、鼠标拖动、右键显隐、重置、Esc/Done 退出与 GL 批次。 |
| `RenderUtils.drawItemIcon` + `RenderStateGuard` | 使用 1.8.9 原生 `RenderItem.renderItemAndEffectIntoGUI` 渲染真实装备图标；进入前保存完整 GL 状态并开启 GUI 物品光照/深度/alpha，在 finally 中关闭光照、恢复 2D 几何状态并弹出矩阵；批次内外均可安全嵌套。 |
| `UiFont` | 新增仅指标加载路径（无需 GL 即可测量字宽/行高，供无头测试与布局）；每线程复用顶点缓冲避免每帧分配。 |

`HudRenderHandler` 仍以 `RenderGameOverlayEvent.Post` 携带的 `ScaledResolution` 为唯一视口：物理分辨率与 GUI Scale 改变时逻辑坐标自动重算，`HUDManager` 在该帧使用即时位置解析而非平滑过渡，因此不会从旧分辨率滑移。编辑模式也使用同一 `ScaledResolution` 与 GUI 像素坐标，拖动换算与命中边界一致。F1 隐藏 HUD；HUD 绘制只发生在客户端渲染线程。

### 访问与自定义示例

```java
HUDManager hud = SpyglassClient.getHudManager();
HUDComponent cps = hud.getComponentById("cps");
cps.setColor(HudStyle.ACCENT_VIOLET);
cps.setOpacity(0.85F);
cps.setScale(1.15F);
cps.setBackgroundEnabled(false);
cps.setPosition(0.98F, 0.12F);
cps.disable(); // 短暂淡出后隐藏，HUD 编辑模式中可右键恢复

CrosshairHud crosshair = (CrosshairHud) hud.getComponentById("crosshair");
crosshair.setStyle(CrosshairHud.CrosshairStyle.CROSS);
crosshair.setGap(4.0F);
crosshair.setLength(5.0F);
crosshair.setThickness(1.25F);
crosshair.setOutline(true);
```

自定义组件继续继承 `HUDComponent`，实现 `getWidth`、`getHeight`、`render`，使用 `UiFont` 无衬线字体与 `drawSurface` / `drawText` / `fade` / `getAccentColor`，本地坐标从 `(0,0)` 开始；`isDraggable()` 可返回 `false`（如固定准星），`isEditMode()` 可提供占位预览。随后通过 `HudRegistry.registerBuiltinComponents(...)` 或独立 `HUDManager.register(...)` 注册。编辑模式会自动测量、显示边界并支持拖动新组件。

### 真实客户端验证

在真实 Forge 1.8.9 客户端中由临时验证适配器创建本地平顶世界，装备四件实际钻石护甲（不同程度损耗）并施加五个真实 `PotionEffect`，渲染后保存帧缓冲截图。随后实际调用 `HudEditorScreen` 的鼠标/键盘处理器，**5 项行为检查全部通过**：

1. 左键选中 `Coordinates`；
2. 拖动后归一化位置从默认 `(0.0150, 0.1250)` 更新为 `(0.1621, 0.3547)`，选中名称与雾青细边界跟随；
3. 右键隐藏 FPS 预览：`enabled=false`、按钮切换为 `Show`、FPS 淡化显示 `FPS hidden`；
4. 点击 `Reset`：`Coordinates` 回到 `(0.0150, 0.1250)`，全部组件重新启用，背景/颜色/缩放恢复默认；
5. `Escape` 退出：`currentScreen=null`、`editModeActive=false`，编辑边界/标签/工具栏全部消失，普通 HUD 恢复绘制。

同时目视确认：Inter 现代无衬线文字抗锯齿、真实原版护甲图标与耐久条、五个药水效果及 Roman 等级/右对齐时间、坐标与八向方位、低饱和雾青强调、无霓虹光晕溢出、无 OpenGL 泄漏异常。验证用临时适配器、测试世界与临时截图已清除，最终 JAR 不包含任何测试代码；最终产物只保留真实客户端代码与打包字体。

## ClickGUI

![Spyglass Client ClickGUI](../docs/clickgui.png)

ClickGUI 是真正可交互的 Minecraft 1.8.9 `GuiScreen`，默认在游戏内按 **右 Shift** 打开，按 **Escape** 或再次按 **右 Shift** 平滑关闭；`doesGuiPauseGame()` 为 `false`，不会暂停单人游戏。入口见 [ClickGuiHandler.java](src/main/java/com/spyglass/client/clickgui/ClickGuiHandler.java) 与 [ClickGuiScreen.java](src/main/java/com/spyglass/client/clickgui/ClickGuiScreen.java)。界面不依赖图片控件、资源包图标或像素字体，所有背景、圆角、滑轨、开关、色带与字体都由代码实时绘制。

### 视觉与字体

- 深色半透明海军蓝窗口叠在变暗的游戏画面上，背景有缓慢呼吸的青色/紫色/品红低透明度霓虹光晕；主窗口使用多层柔和阴影、圆角边框、顶部青→紫渐变轨道和半透明玻璃面板。
- 左侧分类栏、中间模块列表、右侧设置面板均为细圆角面板；按钮、开关、滑轨、滚动条和颜色预览全部为平滑圆角几何，无像素图标、8-bit 字体、马赛克或方块边框。
- `UiFont` 使用随 JAR 打包的 **Inter Regular / Inter SemiBold** 作为现代正文与控件字体，**Rajdhani Medium / SemiBold** 作为标题与品牌显示字体（SIL Open Font License 1.1，许可文本位于 `src/main/resources/assets/spyglassclient/fonts/`）。Java2D 首次在客户端渲染线程以 48px 超采样栅格化 ASCII 字形到带 padding 的 alpha 图集，上传为线性过滤纹理，再通过 `RenderUtils.drawTextureBatch()` 的 1.8.9 `Tessellator` (`POSITION_TEX_COLOR`) 一次提交整段文字。字体与控件不依赖任何新版 Minecraft API。
- 正文/标签约 9–14 逻辑像素，品牌 Rajdhani 最高 30 逻辑像素；在 GUI Scale 2 的 854×480 窗口下即得到清晰的抗锯齿现代文字，GUI Scale 越高字体纹理利用率越高。

### 三栏布局与响应式

| 区域 | 内容与交互 |
| --- | --- |
| 左侧分类栏 | SPYGLASS 品牌与渐变轨道；`COMBAT`/`MOVEMENT`/`RENDER`/`PLAYER`/`MISC` 分类胶囊，选中项有青色/紫色强调、左侧指示条与计数徽章；悬停/切换使用 `SmoothValue` 平滑过渡。点击分类切换并清空搜索。 |
| 中间模块列表 | 当前分类标题或搜索标题、模块/启用数量、圆角搜索框、可滚动模块卡片。卡片显示模块名、描述（宽敞布局）、启用动画开关与选中态青色强调。点击卡片选择并真实调用 `module.toggle()`；重复切换即时改变模块状态。空分类或搜索无结果时显示现代字体空状态。 |
| 右侧设置面板 | 选中模块的类别 overline、名称、描述、启用开关、可重绑定快捷键，以及全部参数控件。内容超出时可滚动并带可拖动滚动条；切换模块自动回到顶部。 |

布局根据 `GuiScreen.width/height`（Forge `ScaledResolution` 的逻辑宽高）实时计算：最大窗口 880×548，小窗口自动进入紧凑模式（更小的边距、圆角、字级、模块卡片高度与更紧凑的列宽），三列始终按比例落在视口内。当前截图来自 854×480 物理窗口、GUI Scale 2（427×240 逻辑像素）的紧凑布局。窗口较大或 GUI Scale 较小时使用宽敞布局与大号标题。

### 真实交互

- **搜索**：点击搜索框后用键盘输入 ASCII 文本（最多 32 字符），支持 Backspace、Delete/清空按钮、Enter 结束输入、Ctrl+V 粘贴过滤后的文本；未聚焦时直接键入也会进入搜索。查询非空时在所有已注册模块中忽略大小写匹配名称、描述与分类名；清空或点击分类恢复该分类列表。光标为呼吸闪烁的青色细条。
- **分类与选择**：鼠标左键点击分类；上下方向键在可见模块间移动选择并把右侧设置滚回顶部；Enter 切换选中模块。选中/悬停均有平滑颜色与位置动画。
- **模块开关**：模块行点击选择并切换模块启用状态；右侧标题旁的大开关也可切换。开关轨道与圆形滑块由 `SmoothValue` 连续动画，青色表示开启、深色表示关闭，调用的是真实 `Module.isEnabled()/toggle()`。
- **快捷键设置**：点击右侧 Keybind 控件进入捕获状态（显示脉冲 `PRESS A KEY`）；按任意键盘键立即写入真实 `Keybind`。Escape 取消捕获；Backspace/Delete 或右侧红色圆角 `x` 清除按钮将快捷键设为未绑定。测试中成功将模块绑定到 `G` 并清除回 `NONE`。
- **Boolean 控件**：整行可点击，真实调用 `BooleanSetting.toggle()`；右侧为平滑动画胶囊开关。
- **Number 控件**：显示名称和当前数值；点击或按住拖动滑轨实时更新 `NumberSetting`，按 `getStep()` 吸附并限制在 `[min, max]`。填充轨道为青→紫渐变，旋钮高亮，数值文本即时更新。运行时验证从 `68` 点击到 `25` 并拖动到 `80`。
- **Mode 控件**：当前值与流式换行的模式胶囊；点击任一未选项真实调用 `ModeSetting.setValue(...)`，选中/悬停胶囊有平滑着色。运行时点击 `Crisp` 成功切换到该模式。
- **Color 控件**：实时 RGBA 颜色编辑。预览圆角矩形与十六进制 `#RRGGBBAA`；六个现代圆点预设（青/紫/品红/绿/琥珀/红）；Hue 连续彩虹渐变、Sat 饱和度渐变、Val 明度渐变、Alpha 透明度渐变；点击或拖动任一滑轨实时写入 `ColorSetting` 的 `RenderColor` 并同步 HSV/Alpha 状态。运行时点击品红预设得到 `#FF2BD6FF`，拖动 Hue 到约 62% 得到 `#2B60FFFF`。
- **滚动与拖动**：`GuiScreen.handleMouseInput()` 读取 `Mouse.getEventDWheel()`，在模块列表/设置区域调用平滑滚动目标；滚动条和所有滑杆都支持按下拖动、移动更新、松开结束（`mouseClicked`/`mouseClickMove`/`mouseReleased`）。拖动滚动条使用抓取偏移量并映射到内容最大滚动范围；运行时验证了设置面板部分滚动、滚到底部、拖回顶部。
- **关闭与动画**：打开时 0.36 秒 ease-out-cubic 淡入并从下方 12 逻辑像素滑入；关闭时 0.17 秒 ease-in-quad 淡出后在真实 tick 中调用 `displayGuiScreen(null)` 恢复游戏。悬停、开关、滑动旋钮、分类颜色使用指数平滑，帧间隔限制在 0.1 秒以内避免卡顿后跳变。

### 性能与 OpenGL 状态

- 整个 ClickGUI 帧在 **一个** `RenderUtils.beginBatch()` 中绘制：只快照一次 GL 状态，所有圆角、光照晕、文字纹理批次与色带复用同一状态守卫，退出时恢复。每个子批次仍正确 `push/pop` 客户端顶点数组状态。
- `UiFont` 每种字型只栅格化/上传一次（惰性单例图集）；每段文字合并为一个纹理四边形批次，而不是逐字符一次 draw call。`SmoothValue` 与动画不创建逐帧对象；每帧仅重建轻量 `HitRegion` 列表（小规模模块/设置控件）用于真实命中测试。
- `RenderStateGuard` 在之前版本基础上新增对 **scissor 开关/区域** 和 **纹理环境模式** 的快照恢复：列表/设置裁剪使用 `GL_SCISSOR_TEST`，批次结束恢复原状，不会污染原版 HUD、GUI 或世界渲染。矩阵栈在绘制后始终弹出。
- 只使用 LWJGL 2 / OpenGL 旧版固定管线（`GlStateManager`、`GL11`、旧 `Tessellator`/`WorldRenderer`），无 `RenderSystem`、`MatrixStack`、`BufferBuilder` 等现代 API。

### 运行时验证

在真实 Forge 客户端中由临时验证适配器创建本地平顶测试世界并打开 ClickGUI，通过真实渲染后产生的命中区域调用 `mouseClicked`/`mouseClickMove`/`mouseReleased`/`keyTyped`，同时保存客户端帧缓冲截图用于目视检查。共 **22 项交互检查全部通过**：初始分类、分类鼠标切换、实时全局搜索与清除、模块行/设置开关启停、Boolean 开/关、Number 滑块点击与拖动、设置滚动条部分/底部/顶部拖动、Mode 切换、Color 预设与色相拖动、Keybind 捕获与清除按钮、Escape 动画关闭恢复游戏。日志证据见 [clickgui-smoke.log](run/logs/clickgui-smoke.log)。

验证期间发现并修复了一个底层几何缺陷：圆角矩形三角扇缺少闭合顶点，会导致半透明/亮色填充在左侧出现一条缺片；`roundedRectFan` 现在追加首顶点闭合，新增/更新的几何测试覆盖该行为。临时验证模块、测试世界和截图输出已从最终交付中移除，最终 JAR 只包含真实客户端代码与打包字体。

## 配置系统（JSON 预设）

配置位于 `com.spyglass.client.config`。持久化目录固定为 Forge 模组配置目录下的 `spyglassclient/`（通常为 `<gameDir>/config/spyglassclient/`），文件结构：

```text
config/spyglassclient/
├── state.json                 # 上次使用的预设 id
└── presets/
    ├── default.json           # 预设：模块、设置、HUD 等
    └── pvp.json               # 其他用户创建的预设
```

### 保存内容与格式

每个预设是带格式头与版本号的 UTF-8 JSON，`formatVersion` 当前为 `1`：

```json
{
  "format": "spyglass-config",
  "formatVersion": 1,
  "client": "spyglassclient",
  "kind": "preset",
  "id": "default",
  "name": "Default",
  "modules": {
    "Auto Sprint": {
      "enabled": false,
      "keybind": 19,
      "settings": { "Require Hunger": true, "Minimum Hunger": 6.0 }
    },
    "HUD Theme": {
      "enabled": false,
      "keybind": 0,
      "settings": {
        "Palette": "Minimal",
        "Custom Accent": "#5CB8C4FF",
        "HUD Opacity": 1.0,
        "Show Backgrounds": true
      }
    }
  },
  "hud": {
    "components": {
      "fps": {
        "enabled": true, "x": 0.015, "y": 0.018,
        "scale": 1.0, "opacity": 1.0,
        "background": true, "color": "#5CB8C4FF"
      },
      "crosshair": {
        "enabled": true, "x": 0.5, "y": 0.5,
        "scale": 1.0, "opacity": 1.0, "background": false,
        "color": "#F5F7FAFF", "style": "CROSS_DOT",
        "gap": 3.0, "length": 4.0, "thickness": 1.25, "dotSize": 2.0, "outline": true
      }
    }
  }
}
```

- `modules`：按模块显示名保存 `enabled`、LWJGL `keybind` 键码，以及所有已支持的 `Setting` 当前值——`BooleanSetting` 为布尔、`NumberSetting` 为数字、`ModeSetting` 为字符串、`ColorSetting` 为 `#RRGGBBAA`。当前内置模块与设置全部覆盖。
- `hud.components`：按组件 id 保存显示/隐藏、归一化位置 `(x,y)`、缩放、透明度、背景开关、颜色；`Crosshair` 额外保存 `style`（`CROSS` / `DOT` / `CROSS_DOT`）、`gap`、`length`、`thickness`、`dotSize`、`outline`。所有 HUD 组件属性（含 HUD Theme 的全局设置）均被保存。
- `state.json` 单独保存 `activePreset`（安全 ASCII 文件 id）、`activeName`、`updatedAt`。启动时自动读取该文件并异步加载上次使用的预设。

### 异步、不阻塞渲染线程

- 所有磁盘 I/O、目录扫描、JSON 解析/序列化和文件写入都在名为 `spyglass-config-io` 的单一守护工作线程执行，不占用 Minecraft 渲染线程或客户端 tick 线程。
- 读取预设后在内存中形成不可变 `ConfigSnapshot`（不引用任何 live `Module`/`Setting`/`HUDComponent`），跨线程传递安全。
- `startAsync()` / `switchPresetAsync()` 把加载结果排入无锁客户端任务队列；Forge `ConfigClientHandler` 在 `ClientTickEvent` 的 `END` 阶段以 `HIGHEST` 优先级调用 `ConfigManager.tick()`，在客户端线程应用模块/HUD 状态（且早于同 tick 的模块 `onClientTick`）。`tick()` 只排空内存队列，不执行任何磁盘操作。
- 命令回调和保存结果通过 Minecraft 的 `addScheduledTask` 回到客户端线程发送聊天反馈。错误与警告只走日志/结果，不抛出到渲染循环。
- `ClickGuiScreen` 与 `HudEditorScreen` 关闭时，如配置已就绪会异步保存当前活动预设；也可随时通过命令或 API 显式保存。

### API 与客户端命令

`SpyglassClient.getConfigManager()` 在 Forge 预初始化后返回全局 `ConfigManager`；`getConfigRoot()` 给出安全规范化后的配置根目录。

| 方法 | 说明 |
| --- | --- |
| `startAsync()` | 启动后台加载上次使用的预设；无可用配置时从当前默认状态创建 `default` 预设。返回 `CompletableFuture<ConfigResult<ConfigPresetInfo>>`。 |
| `saveActiveAsync()` | 捕获当前模块/设置/HUD 快照并异步写入活动预设。 |
| `createPresetAsync(displayName)` | 以当前活动状态创建新预设（不自动切换），名称忽略大小写唯一，自动生成安全 ASCII id（重名或路径字符会清理，并自动追加 `-2` 等后缀）。 |
| `readPresetAsync(idOrName)` | 只读取并返回不可变 `ConfigSnapshot`，不修改当前 live 状态。 |
| `switchPresetAsync(idOrName)` | 先把当前活动预设尽量自动保存，再读取目标预设并在客户端线程应用；成功后更新 `state.json`。目标可按 id 或显示名（忽略大小写）指定。 |
| `deletePresetAsync(idOrName)` | 删除非活动的有效 Spyglass 预设文件并刷新缓存；禁止删除当前活动预设。 |
| `refreshPresetsAsync()` | 重新扫描目录并更新 `getPresets()` 缓存（缓存读取本身不进行 I/O）。 |
| `getPresets()` / `getActivePreset()` / `getActivePresetId()` / `isReady()` / `getLastError()` | 仅访问内存缓存，可在任意客户端线程安全读取。 |
| `shutdown()` | 测试/退出时停止工作线程并等待队列完成。 |

客户端聊天命令（`ClientCommandHandler` 注册，不需要服务端）：

```text
/spyglassconfig                     # 或 /sgconfig / /sgc；显示帮助
/spyglassconfig list                # 列出预设，* 标记当前预设
/spyglassconfig current             # 当前活动预设
/spyglassconfig save                # 异步保存当前活动预设
/spyglassconfig create <名称>       # 从当前状态创建新预设（不切换）
/spyglassconfig read <id或名称>     # 只读取并汇报统计，不应用
/spyglassconfig switch <id或名称>   # 切换（别名 load）
/spyglassconfig delete <id或名称>   # 删除非活动预设（别名 remove）
/spyglassconfig refresh             # 重新扫描目录
```

命令只触发异步操作；`create` 支持含空格名称，`switch`/`read`/`delete` 支持 id 或显示名，Tab 补全提供子命令与预设 id。

### 容错、路径安全、向后兼容与未知文件保护

- **损坏/格式错误**：JSON 语法错误、非对象根、错误/缺失 `format`/`client`/`kind` 标记、未知或非整数版本、缺少/非法 `activePreset` 都会被识别。启动时若状态文件损坏或指向损坏/丢失的预设，会记录警告并回退到 `default` 或按名称排序的第一个有效预设；单个预设损坏会被扫描忽略且**不删除/不改写**，其余预设仍可正常加载。
- **字段缺失/非法**：每个字段独立验证；缺失字段、类型错误、超范围值（位置 `[0,1]`、缩放 `(0,16]`、透明度 `[0,1]`、准星各参数范围等）、未知枚举模式、非法颜色/键码都会被忽略并回退到构造器默认值（`Module.resetToDefaults()` / `HUDComponent.resetLayout()` 初始状态）；未知模块、未知设置名、未知 HUD id 被忽略并记录警告，不影响其他字段。启用钩子抛异常时模块保持禁用并记录警告。所有解析警告汇总进 `ConfigResult.getWarnings()` 并写入日志。
- **向后兼容**：缺少 `formatVersion` 视为旧版 v1 并警告；支持 `schemaVersion` 别名；`hud.components` 之外也接受旧式/直接的 `hud: { "<id>": {...} }` 映射；键位支持数字字符串、LWJGL 键名（如 `"R"`、`NONE`）；颜色支持 `#RRGGBBAA`、`#RRGGBB`（alpha=FF）及旧式 ARGB 整数；未知字段一律忽略。更新版本号（`formatVersion > 1`）会明确拒绝加载，也不会被当作可覆盖的旧文件。
- **原子写入**：写文件使用同目录随机临时文件（UUID 名，不覆盖未知 `.tmp`），写入后 `flush` + `fsync`，再 `ATOMIC_MOVE`（文件系统不支持时回退普通 `REPLACE_EXISTING` 移动）；失败时清理自己创建的临时文件，不破坏旧内容。
- **不覆盖用户未知文件**：覆盖或删除已有文件之前必须通过严格格式头校验（匹配 `format`、`client`、`kind`、受支持 `formatVersion`）。未知格式、损坏到无法确认标记、更新版本、符号链接或普通目录均拒绝覆盖/删除，原字节保持不变。新预设 id 若与现有任何文件冲突（包括未知文件）会自动分配 `-2` 等新 id。用户放在目录中的其他文件（非 `.json`、不匹配文件名规则、无我们标记的 JSON）会被忽略且原样保留。`state.json` 若不是可确认的 Spyglass 状态文件同样不会被改写（仅在内存继续运行并警告）。
- **路径安全**：预设 id 限制为 `[a-z][a-z0-9_-]{0,39}`；显示名经过去控制字符、长度限制与 ASCII slug 化；路径经过 `toAbsolutePath().normalize()` 并强制 `startsWith(configRoot)`；拒绝 `..`、绝对路径、目录分隔符、符号链接和超出 2 MiB 的配置；`presets/` 和 `state.json` 若为符号链接/目录/异常路径会安全失败。原子写入仅发生在已确认的配置根目录内。
- **无内置覆盖**：没有为未知预设做自动删除或清空；配置目录是模组专属子目录，比整个 `config/` 根更安全。测试覆盖未知 `default.json`、未知 `state.json`、损坏 JSON、路径穿越、符号链接、超大文件及目录伪装的保护行为。

### 配置测试与实际客户端验证

- 新增 31 个配置单元测试（`ConfigCodecTest` 10、`ConfigBindingsTest` 5、`ConfigStorageTest` 7、`ConfigManagerTest` 8、`ConfigBuiltinIntegrationTest` 1），与既有测试合计 **166 个测试**。覆盖全部设置类型与内置模块/HUD 的编码往返、预设创建/读取/保存/切换/自动保存/删除、启动自动加载、缺失/非法字段回退、默认恢复、异步完成线程验证、路径安全、原子写入、未知文件/符号链接/超大文件保护和新旧格式兼容。
- 在真实 Forge 1.8.9 客户端启动中验证：
  1. 首次启动在 `spyglass-config-io` 线程自动创建 `run/config/spyglassclient/presets/default.json` 与 `state.json` 并完成加载；
  2. 修改该预设 JSON（启用 Auto Sprint、快捷键、HUD 坐标/颜色/准星样式等）后重启客户端，自动读取 `state.json` 并加载修改后的 `Default` 预设，无警告/异常；日志证据见 [config-smoke.log](run/logs/config-smoke.log)。
- 验证生成的测试配置目录随后已清理；下次实际运行会按相同路径自动生成默认配置。

## 动画系统

动画系统位于 `com.spyglass.client.render` 及 `render.animation`，完全复用并扩展现有的 `Animation`、`Easing`、`SmoothValue` 与渲染状态保护。所有时间轴动画都由真实帧间隔秒数 `deltaSeconds` 驱动，不依赖固定 FPS。

### 核心类型

| 类型 | 说明 |
| --- | --- |
| `Animation` | 基类时间轴。支持时长（可在复用后修改）、`start` / `pause` / `resume` / `reset`、`reverse`（镜像剩余时间，兼容原有 API）与 `playBackward` / `reversePlayback` / `playForward` 真正的反向播放；提供 `getProgress` / `getLinearProgress` / `getValue`、`isRunning` / `isPaused` / `isFinished`、方向、剩余时间以及只触发一次的完成回调 `onComplete(Runnable)`。内部使用 `double` 累积时间，避免小帧间隔浮点漂移。 |
| `Easing` | 原有 `LINEAR`、`EASE_IN/OUT/IN_OUT_QUAD`、`EASE_IN/OUT/IN_OUT_CUBIC`，新增 `EASE_IN/OUT/IN_OUT_SINE`。 |
| `PropertyAnimation` | 有缓动的数值属性插值，`getValue()`、`getFromValue()`、`getToValue()`，支持 `configure` 复用。 |
| `OpacityAnimation` | 约束在 `[0,1]` 的透明度属性动画，提供 `applyAlpha(RenderColor)`。 |
| `ColorAnimation` | 对 RGBA 四通道进行插值，返回 `RenderColor`。 |
| `PositionAnimation` / `SizeAnimation` | 二维位置 / 宽高尺寸属性动画（继承 `Vector2Animation`）；尺寸拒绝负数。 |
| `AnimationManager` | 统一注册表与调度器。按稳定 key 复用/改造现有动画，默认硬上限 256 条并支持 LRU 淘汰、`releasePrefix(prefix)` 与 `clear()` 清理回调和对象；`tick(deltaSeconds)` 仅更新运行中的动画，使用复用的 tick 缓冲避免每帧堆分配。 |
| 工厂方法 | `animateFloat`、`animateOpacity`、`animateColor`、`animatePosition`、`animateSize`；声明式 `transitionFloat` / `transitionOpacity` / `transitionColor` / `transitionPosition` / `transitionSize`（目标不变时保持时间线，目标改变时从当前插值位置重新平滑过渡）；`playOnce` 创建或复用时间轴时钟。 |

`SpyglassClient.getAnimationManager()` 与 `AnimationManager.getInstance()` 返回全局共享实例；`AnimationManager` 也可直接构造用于测试或独立子系统。动画对象不访问 OpenGL；实际绘制仍通过既有 `RenderManager` / `RenderUtils` 与 `RenderStateGuard`，矩阵缩放使用 `GlStateManager.pushMatrix` / `popMatrix` 并在 `finally` 中恢复，批次状态保护确保不影响原版渲染。

### ClickGUI 实际接入

- **打开**：`initGui` 通过 `AnimationManager` 启动透明度 `0→1`（0.36s `EASE_OUT_CUBIC`）、整体缩放 `0.94→1.0` 与上滑 `12→0` 逻辑像素；`drawScreen` 按帧间隔更新并在 `try/finally` 内围绕屏幕中心应用矩阵缩放。
- **关闭**：`beginClose` 从当前打开状态的透明度/缩放/滑动值开始 0.17s `EASE_IN_QUAD` 淡出、缩放至 `0.97` 并下移 8px；完成回调置位后通过 `GuiScreen.displayGuiScreen(null)` 关闭；`onGuiClosed` 释放 `clickgui:` 前缀及回调。
- **分类切换**：分类选中高亮使用 `transitionFloat`；分类或搜索变化触发 `moduleList:transition`（0.20s）让模块卡片整体淡入并从下方 7px 滑入。
- **模块开关 / 设置项**：模块启用开关、设置面板开关、Boolean 开关、Mode 选中态使用 `transitionFloat` 缓动（约 0.17–0.20s）；既有 `SmoothValue` 继续负责鼠标悬停、滚动与连续控件，避免重复实现。
- **设置面板切换**：选择模块变化时，右侧内容以 0.22s 淡入并从下方 6px 上滑，滚动位置复位。
- **下拉菜单**：右侧设置面板新增现代圆角模块选择下拉菜单（`DROPDOWN_TOGGLE` / `DROPDOWN_ITEM`），使用 `transitionFloat` 对展开/收起进行 0.16s 平滑过渡、透明度淡入与轻微滑入，列表裁剪通过既有 `RenderUtils.setScissorRect` 保护；支持 Escape 先收起下拉，再按 Escape 关闭界面。

### HUD 编辑器实际接入

- 进入编辑器时，遮罩、边界、名称、工具栏和按钮通过 `editor:open:opacity`（0.22s）淡入，工具栏通过 `editor:open:slide` 从下方 5px 上移到位。
- 退出/Done 时从当前透明度/位置开始 0.15s `EASE_IN_QUAD` 淡出并下移 4px，完成回调后关闭界面并释放 `editor:` 前缀与回调；不会留下动画或引用。
- 组件选中高亮、悬停描边、拖动反馈分别由 `editor:select:<id>`、`editor:hover:<id>`、`editor:drag:<id>` 的 `transitionFloat` 驱动：选中时边界渐扩/淡青填充，拖动时边界再外扩约 1.1px、填充/描边增强，松开后平滑回落。工具栏按钮悬停也由 `editor:button:<key>` 缓动。
- HUD 组件自身的显示/隐藏淡入淡出仍使用既有 `HUDComponent` 基于帧间隔的 `SmoothValue`，与新动画系统统一采用 delta-time。

### 生命周期、性能与安全

- `AnimationManager` 只对每个 key 创建一次同类型动画；反复请求使用 `reuseCount` 计数而非新对象。默认最多保留 256 个 key，超过时优先淘汰已完成/非运行的 LRU 条目，即使全部运行也保持硬上限；`releasePrefix` 在屏幕关闭时移除对应命名空间并清理回调与状态，避免内存或回调泄漏。
- `AnimationManager.tick(deltaSeconds)` 复用内部 tick 缓冲，只在有动画时遍历；不进行任何 GL 或 Minecraft API 调用，因此可无头单测。回调抛异常会被捕获并记录日志，不会中止渲染循环或破坏其它动画。
- 动画时间基于实际帧间隔（ClickGUI `System.nanoTime` 差值，限幅 0.0001–0.1s；HUD 管理器已有同范围限制），30 FPS、60 FPS、120 FPS 下相同总时长的插值一致；单元测试 `deltaTimeDrivesPlaybackIndependentOfFrameRate` 覆盖该行为。
- 视觉上沿用现代赛博科技配色与既有 UI 语言，仅对已有面板/开关/列表增加克制的淡入、位移与缩放过渡，不加入像素风、8-bit 或马赛克效果。

### 测试与真实客户端验证

- JUnit 从 166 个测试增加到 **188 个测试**：`AnimationTest` 扩展完成回调只触发一次、暂停/恢复、反向/双向播放、时长/缓动复用、回调异常恢复；新增 `PropertyAnimationTest`（7 项：数值、透明度、RGBA 颜色、位置、尺寸、端点回调）与 `AnimationManagerTest`（10 项：共享实例、key 复用无新分配、类型化工厂、声明式 retarget、尺寸/透明度/颜色/位置过渡、不同帧率一致性、完成回调与跳过、容量上限淘汰、前缀释放清理、取消与错误类型替换）；`EasingTest` 增加正弦曲线验证。
- 临时真实 Forge 1.8.9 客户端验证器打开 ClickGUI 与 HUD Editor，**20 项检查全部通过**：ClickGUI 打开淡入/缩放/滑动最终值、分类列表过渡、可见模块 Fullbright 开关过渡、设置面板切换过渡、下拉菜单真实命中区打开过渡、下拉收起、ClickGUI 关闭动画正常触发 `displayGuiScreen(null)`、关闭后 `clickgui:` 前缀及回调清理；HUD 编辑器打开淡入/滑动、真实鼠标选中 Coordinates、选中高亮过渡、拖动反馈、拖动确实改变归一化位置、松开后拖动反馈回落、关闭动画与 `editor:` 前缀清理；最后 `AnimationManager` 大小为 0。日志见 [animation-smoke.log](run/logs/animation-smoke.log)。验证器已移除，不进入最终 JAR。

## 项目结构

```text
.
├── build.gradle                              # Forge 1.8.9 / Java 8 / 测试依赖与打包配置
├── gradle.properties                         # Gradle JVM 参数
├── gradlew / gradlew.bat                     # Gradle Wrapper 启动脚本
├── gradle/wrapper/                           # Wrapper JAR 与 Gradle 4.10.3 配置
├── settings.gradle                           # 根工程名 SpyglassClient
├── docs
│   ├── clickgui.png                          # 真实客户端 ClickGUI 运行截图
│   ├── hud-modern.png                        # Modern Minimalist HUD 正常游戏截图
│   ├── hud-editor.png                        # HUD 编辑模式：选中/拖动 Coordinates
│   └── hud-editor-hidden.png                 # HUD 编辑模式：右键隐藏 FPS 的淡化预览
├── src/main/java/com/spyglass/client
│   ├── SpyglassClient.java                   # @Mod 入口、初始化日志、模块/HUD/ClickGUI/配置/动画面板接入
│   ├── input/ClientEventHandler.java         # KeyInputEvent / ClientTickEvent 适配器
│   ├── config
│   │   ├── ConfigManager.java                # 异步预设管理、快照应用、客户端任务队列
│   │   ├── ConfigStorage.java                # 原子写入、路径/未知文件保护
│   │   ├── ConfigStorageException.java       # 存储错误
│   │   ├── ConfigCodec.java                  # Gson 2.2.4 编解码、版本与字段校验
│   │   ├── ConfigBindings.java               # 模块/设置/HUD 捕获与默认恢复
│   │   ├── ConfigSnapshot.java               # 不可变配置快照模型
│   │   ├── ConfigPresetInfo.java             # 预设元数据
│   │   ├── ConfigResult.java                 # 异步操作结果与警告
│   │   ├── ConfigClientHandler.java          # Forge ClientTickEvent 客户端应用适配
│   │   └── ConfigCommand.java                # /spyglassconfig 客户端命令
│   ├── clickgui
│   │   ├── ClickGuiScreen.java               # 现代字体三栏交互界面、动画与输入
│   │   ├── ClickGuiState.java                # 分类、全局搜索、选择状态模型
│   │   ├── ClickGuiHandler.java              # 游戏内右 Shift 打开入口
│   │   ├── SmoothValue.java                  # 帧率无关的悬停/开关/滑杆平滑
│   │   └── ColorMath.java                    # RGB / HSV 转换
│   ├── hud
│   │   ├── HUDManager.java                   # 注册表、布局引擎、每帧批次渲染
│   │   ├── HUDComponent.java                 # HUD 抽象基类与样式/定位
│   │   ├── HUDContext.java                   # 每帧逻辑视口与字体/点击数据
│   │   ├── HudStyle.java                     # Modern Minimalist 设计 token
│   │   ├── HudEditorScreen.java              # HUD 编辑模式界面、拖动/隐藏/重置
│   │   ├── HudEditorHandler.java             # 游戏内右 Ctrl 打开编辑器入口
│   │   ├── ClickTracker.java                 # 左右键 CPS 滑动窗口
│   │   ├── HudRegistry.java                  # 内置组件装配
│   │   ├── HudRenderHandler.java             # 1.8.9 HUD/鼠标事件适配器
│   │   └── components
│   │       ├── FpsHud.java
│   │       ├── CpsHud.java
│   │       ├── PingHud.java
│   │       ├── CoordinatesHud.java
│   │       ├── KeystrokesHud.java
│   │       ├── ArmorHud.java
│   │       ├── PotionHud.java
│   │       └── CrosshairHud.java
│   ├── render
│   │   ├── RenderManager.java                # 高层渲染门面与动画工厂
│   │   ├── RenderUtils.java                  # 1.8.9 Tessellator/物品图标渲染原语
│   │   ├── RenderStateGuard.java             # 旧版 OpenGL 状态快照与恢复
│   │   ├── RenderGeometry.java               # 圆角扇形/环形描边几何
│   │   ├── RenderColor.java                  # RGBA 颜色、透明度与插值
│   │   ├── CyberPalette.java                 # 统一赛博科技配色
│   │   ├── Animation.java                    # Animation 基类：时间轴、方向、暂停/恢复、回调
│   │   ├── AnimationManager.java             # 统一动画注册/调度、键复用、容量限制、前缀清理
│   │   ├── Easing.java                       # 线性/二次/三次/正弦缓动曲线
│   │   ├── animation
│   │   │   ├── PropertyAnimation.java        # 数值属性动画
│   │   │   ├── OpacityAnimation.java         # 透明度 [0,1] 属性动画
│   │   │   ├── ColorAnimation.java           # RGBA 颜色属性动画
│   │   │   ├── Vector2Animation.java         # 二维属性动画基类
│   │   │   ├── PositionAnimation.java        # 位置属性动画
│   │   │   └── SizeAnimation.java            # 尺寸属性动画
│   │   └── font/UiFont.java                  # 内嵌 TTF 的现代抗锯齿字体图集
│   └── module
│       ├── Module.java
│       ├── ModuleManager.java
│       ├── ModuleCategory.java
│       ├── Keybind.java
│       ├── ModuleRegistry.java               # 内置模块装配
│       ├── setting
│       │   ├── Setting.java
│       │   ├── BooleanSetting.java
│       │   ├── NumberSetting.java
│       │   ├── ModeSetting.java
│       │   └── ColorSetting.java
│       └── modules
│           ├── movement/AutoSprintModule.java
│           └── render
│               ├── FullbrightModule.java
│               └── HudThemeModule.java
├── src/main/resources
│   ├── mcmod.info                            # Forge 1.8.9 mod 元数据
│   └── assets/spyglassclient/fonts           # Inter / Rajdhani TTF 与 OFL 许可
└── src/test/java/com/spyglass/client          # JUnit 4 单元测试与测试替身
```

`SpyglassClient` 使用 `@Mod` 注册为客户端专用 mod（`clientSideOnly = true`），只接受 Minecraft 1.8.9。`mcmod.info` 中的 `version` 与 `mcversion` 在 `processResources` 阶段由 Gradle 展开。

运行与构建产生的 `.gradle/`、`build/`、`run/` 均已加入 `.gitignore`。
