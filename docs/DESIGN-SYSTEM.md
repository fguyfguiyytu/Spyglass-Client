# Spyglass 视觉设计系统

品牌标志采用用户提供的 **几何 S 单字母图标**：深空黑圆角方形底，字母由青/蓝/紫多面体、三角形、网格线、同心弧与斜线条纹密集构成；透明圆角 PNG/SVG 位于 `launcher/src/assets/brand/` 与 `docs/brand/`，并用于侧栏、Hero、About 与全套应用图标。

> **Client Mod（`client-mod/`）视觉语言：Hybrid Linear**。自本次 UI 重设计起采用 Background `#101114`、Panel `#1B1D21`、Divider `#353940`、Secondary `#A1A6AE`、Primary `#F1F2F4`、唯一 Accent `#8CA8C8`；直角线框、细分隔线、四角 L 型角标、统一 Toggle/Slider/Dropdown/Keybind，HUD 圆角 0–2px、线宽/间距由 Theme 控制。完成项与验证边界见 `docs/COMPLETED-FEATURES.md` 3.7.1；Launcher 仍沿用以下视觉规范。

Launcher 采用 **简约赛博科技（Minimal Cyber）** 视觉语言：以现代游戏启动台的轻量布局为骨架，保留深色背景、克制的青色/紫色点缀与流畅动画，不堆叠仪表盘式指标卡和装饰。禁止像素风、8-bit 风格、马赛克图标和像素字体。设计变量定义在 [launcher/src/styles/global.css](../launcher/src/styles/global.css) 顶部的 `:root`。

## 1. 色彩规范

| Token | 色值 | 用途 |
| --- | --- | --- |
| Void Black | `#080B14` | 深色基底 |
| App Background | `#0A0C12` | 主背景；`#090B11` 用于图标侧栏 |
| Dark Panel | `#111827` | 面板与后续卡片的深色基础色（配合半透明叠层） |
| Neon Cyan | `#27D9F2` | 活动导航指示条、焦点环、少量高亮 |
| Cyber Purple | `#895BFF` | 次要卡片与 Hero 右侧抽象装饰的暗部点缀 |
| Text Primary | `#F3F7FF` | 标题、关键数值、主要文本 |
| Text Secondary | `#8290A8` | 说明文字与字段标签 |
| Text Dim | `#5F6B80` | 次要提示、页脚声明 |
| Success | `#24D18B` | 在线状态、IPC 成功、启动 Hero 主按钮渐变 |
| Error | `#FF5370` | 离线状态、错误提示、不可用信息 |

背景保持接近纯色的深色渐变，不使用网格、噪点或大面积霓虹光晕。Hero 只使用低透明度径向渐变、柔和绿色环境光和两个倾斜的抽象圆角玻璃卡片作为视觉重心；卡片边框统一为约 5.5% 白色低对比描边。

## 2. 布局

- **图标侧栏（68px）**：顶部为 `BrandMark`，下方为 42px 图标按钮。主导航为 Home / Accounts / Versions / Downloads / Logs，底部为 Settings / About；悬停或键盘聚焦时显示轻量文字提示，活动项使用浅色背景与 2px 青色左指示条。
- **顶栏（56px）**：左侧为 `SPYGLASS` 字标、分隔箭头和当前页面标题；右侧为真实 IPC 状态胶囊（`ONLINE` / `OFFLINE` / `CONNECTING`）和启动器版本号。
- **Launchpad 内容区**：最大宽度不设死，左右 28px 留白。两栏栅格为 `minmax(0, 1fr) 286px`，主列宽度自适应：
  1. 问候标题（`欢迎回来`）；
  2. 游戏启动 Hero（高度 320px，居中绿色启动按钮与真实未接入说明）；
  3. `开始使用` 两张入口卡片（Microsoft 账号 / 安装与管理游戏），点击后进入真实 Accounts / Versions 页面。
- **右侧状态栏**：无厚重卡片背景，保持与主区一致的深色平面。包含标题与刷新按钮、真实 IPC 响应卡（`pong` + 往返毫秒）、三项元数据（启动器 / 运行环境 / 内核响应）、游戏目标标签和底部诚实声明，右下角使用 5% 透明度品牌水印。
- **Logs 日志与崩溃报告页面**：左列圆角面板显示分类胶囊筛选（全部/启动器/安装/游戏/崩溃报告）与日志文件列表（分类图标、实例名、文件大小与修改时间）；右列深色等宽查看器展示真实日志内容、截断提示及“在文件夹中显示”操作，独立滚动，空状态与错误重试均诚实呈现。
- **About 页面**：顶部品牌 Hero（低对比青/紫径向环境光、78px `BrandMark`、技术栈胶囊）；下方两列轻量面板展示真实后端元数据规格、项目与作者 GitHub 链接、MIT/字体许可与 Minecraft 商标声明；后端不可用时显示诚实错误与重试，不展示猜测版本。
- **响应式**：≤1120px 收紧留白与侧栏列宽；≤900px 状态栏移至主列下方；≤660px 阶段卡片改单列、侧栏缩至 60px；≤460px 隐藏 Hero 装饰卡；高度 ≤700px 时压缩 Hero 高度与纵向间距。Tauri 窗口最小尺寸 920×640。

## 3. 字体与排版

- 正文与控件：`Inter`（Regular 400 / SemiBold 600），本地打包于 `src/assets/fonts/`，不依赖联网字体服务。
- 品牌字标：`Rajdhani` SemiBold 600，配合适度字距，仅用于顶栏 `SPYGLASS`。
- 等宽字段：系统等宽栈 `Cascadia Code, Consolas, SFMono-Regular, monospace`，用于内核原始响应。
- 字号层级：问候标题 20px SemiBold；Hero 按钮主文案 19px Bold、副文案 11.5px；分区标题 14px SemiBold；状态/正文 11–13px；标签与徽标 9–10.5px，字距 0.01–0.11em。

## 4. 组件与形状

- 圆角：Hero 16px、About/Logs/阶段面板 14px、列表项与状态卡 9–12px、按钮 8–12px、导航图标按钮 12px、标签 6–7px、胶囊 999px。
- 图标统一使用 `lucide-react` 1.94.0 线性图标，线宽 1.7–1.8，尺寸 12–20px；Hero 装饰图标尺寸 38–46px，仅作低对比抽象视觉。
- Hero 主按钮：绿色渐变与轻微内高光，保持参考图的视觉重心；现已接入真实 `launch_game`，后端离线时禁用，不可启动时如实展示后端错误，不伪造可启动状态。
- 阶段入口卡片：深青/深紫渐变底、轻量图标容器与右上角箭头，悬停仅上移 2px 并提亮边框；点击执行真实 Hash 路由跳转。
- 错误提示条：真实展示后端错误文本与重试按钮；离线时顶栏、状态栏与启动器元数据分别显示真实离线状态。
- 无障碍：原生 `<button>`、`<nav>`、`<aside>`、`role="alert"`、`aria-current`、可访问的图标名称与 `:focus-visible` 焦点环。

## 5. 动效

- 页面切换：`page-enter` 240ms（透明度 + 4px 上移，`cubic-bezier(0.16, 1, 0.3, 1)`）。
- 交互反馈：导航、按钮、卡片悬停 140–180ms；仅过渡 `color`、`background-color`、`border-color`、`transform`、`opacity` 等低开销属性。
- 状态呼吸：连接中或等待握手指示 1.4s 柔和脉冲；刷新图标使用 1s 旋转。
- 无逐帧 JS 动画、Canvas 粒子、常驻定时器或大幅位移；`@media (prefers-reduced-motion: reduce)` 将动效降至接近零。
