# Spyglass Client

<p align="center">
  <img src="docs/brand/logo.png" width="136" height="136" alt="Spyglass Client geometric S logo" />
</p>

> **Mojang AppID Review / 应用信息**：关于 Spyglass Launcher 的用途、官方 Microsoft/Xbox/Minecraft Services 登录流程、令牌仅存于 Windows Credential Manager 的安全说明、官方文件下载校验与公平游戏边界，请查看 **[docs/APPID-REVIEW.md](docs/APPID-REVIEW.md)**。

面向 Minecraft Java Edition **1.8.9** 的 PvP 客户端生态，采用 Monorepo 组织，包含两个完全独立构建的部分：

- **Spyglass Launcher**（`launcher/`）：Rust + Tauri 2 + React 19 + TypeScript + Vite 桌面启动器。
- **Spyglass Client Mod**（`client-mod/`）：Java 8 + Minecraft Forge 1.8.9（11.15.1.2318）+ ForgeGradle 2.1.6。

> **当前状态：Phase 1 已完成；Phase 2 第一批（Core Experience & Launcher Integration）已落地。**
> Mod 侧已完成 **Hybrid Linear UI 重设计**（单色深色 + 单一冷灰蓝 `#8CA8C8`、技术线框/细分隔线、HUD 10 组件含 Active Modules、ClickGUI 625×390 三栏线框界面、HUD Editor 对齐辅助线与 4px 吸附、Notifications 线框化）；保留 **Target HUD、Notification System、HUD 单组件属性面板、Theme System（Minimal/Violet/Rose/Custom，14 个设置含 Line Width/Spacing）**；Client Mod 现有 **15 个内置模块、10 个 HUD 组件、41 个套件 220 项 JUnit 通过**；启动器已实现 **真实更新检查与校验下载**（About 页面自动检查公开 GitHub Releases，SHA-256 校验后交互式启动安装器；当前 v0.1.0 为最新预发布）；启动器新增 **Microsoft OAuth 2.0 + PKCE、Xbox/XSTS/Minecraft Services 验证、Windows Credential Manager 令牌存储、Accounts 真实数据接入**，并已完成 Phase 3 首段：**Java 8 真实检测与 Settings 五区域持久化、Versions 官方目录与受管实例创建/复制/删除**（实例未安装游戏文件时明确标记，不伪造安装）。`SPYGLASS_MICROSOFT_CLIENT_ID` 与固定本地回调 `http://localhost:53682` 已配置到启动器配置目录 `oauth.json`；真实浏览器登录回调成功，OAuth 授权码兑换、Xbox Live、XSTS 均已通过，但 `Minecraft Services 登录` 返回 403 `Invalid app registration`：Mojang 要求应用 ID 获得白名单批准后才能兑换 Minecraft 令牌，这是应用级限制，与账号正版无关。需通过官方表单 `https://aka.ms/mce-reviewappid` 为该应用 ID 申请批准（说明 `https://aka.ms/AppRegInfo`），获批后换用获批的 `clientId` 再登录；Launcher 已实现真实 **Minecraft 1.8.9 + Forge 11.15.1.2318 安装器/Downloads 页面/JVM 启动与进程监控**，并在真实桌面窗口完成 `Spyglass 1.8.9` 实例安装验证（758 个基础文件 SHA-1 校验通过、Forge 安装成功）；启动器已接入 **几何 S 新品牌 Logo**（PNG/SVG 资产、全部 Tauri/Windows/Android/iOS 图标与 README 品牌图）以及 **Logs 日志与崩溃报告**（分类筛选、文件/内容搜索、级别过滤、实时跟随、ZIP 导出、异常退出自动本地崩溃归档与安全定位）与 **About 关于页面**；Settings 自定义游戏/缓存目录已实际用于启动和新安装，Forge 安装库增加 SHA-1 二次校验。**Windows MSI 与 NSIS 安装包已成功构建并随 `v0.1.0` 预发布上传 GitHub Releases**（未签名）；Client Mod 新增 **Hit Indicator、Direction HUD、Armor Status、Zoom、Item Physics、First Person Animations、Motion Blur、Scoreboard HUD、Block Overlay、Freelook** 共 10 个视觉模块与 HUD 编辑器 Crosshair/Target 专用控件（内置模块总数 15，JUnit 220 项通过）。实际进入 Minecraft 世界与新增模块真机目视交互仍待完成 Microsoft 登录/游戏内回归；启动器已实现 **真实更新检查与校验下载**（读取公开 GitHub Releases、按语义版本比较、选择 Windows x64 安装包、下载流式写入 `.part` 并对发布摘要做 SHA-256 校验、前端显示进度并在再次校验后交互式启动安装器；无新版本时如实显示“已是最新版本”）；尚待完成代码签名、静默后台自动更新与外部崩溃上传服务，界面不会伪造成功状态。完整清单与发布校验和见 [docs/COMPLETED-FEATURES.md](docs/COMPLETED-FEATURES.md)，发布页见 [v0.1.0 Prerelease](https://github.com/fguyfguiyytu/Spyglass-Client/releases/tag/v0.1.0)。

## 目标版本

| 组件 | 版本 |
| --- | --- |
| Minecraft Java Edition | 1.8.9 |
| Minecraft Forge | 11.15.1.2318 |
| Mod 运行时 | Java 8（JDK） |
| Gradle / ForgeGradle | 4.10.3 / 2.1.6 |
| Launcher | 0.1.0 |
| 桌面框架 | Tauri 2.13.1 / tauri-build 2.8.1 |
| UI | React 19.3.1 / TypeScript 5.9.3 / Vite 8.4.4 / Vitest 5.1.2 |
| 目标平台 | Windows 10 / Windows 11 x64 |

## 快速开始

### Launcher

前置条件：Node.js 22 LTS、npm、Rust stable（MSVC 工具链）、Visual Studio 2022 Build Tools（C++ 工具 + Windows SDK）、WebView2 Runtime（Windows 10/11 通常已内置）。

```powershell
cd launcher
npm ci
npm run typecheck
npm run test
npm run build
npm run tauri:dev
```

依赖版本全部锁定在 `package-lock.json` 与 `src-tauri/Cargo.lock` 中。

在仓库根目录也可以直接使用 Copilot App 脚本或等价命令：

```powershell
# 启动桌面启动器（Tauri dev）
powershell -NoProfile -ExecutionPolicy Bypass -File .github/scripts/spyglass-launcher.ps1 -Action dev

# 启动器前端类型检查与测试
powershell -NoProfile -ExecutionPolicy Bypass -File .github/scripts/spyglass-launcher.ps1 -Action test
```

`.github/github-app.yml` 中 **Run Launcher** 对应桌面启动器，**Run Client Mod** 才会通过 Gradle 启动带 Mod 的 Minecraft 开发客户端，两者不要混淆。

### Client Mod

需要 JDK 8，并设置 `JAVA_HOME`：

```powershell
cd client-mod
.\gradlew.bat clean test
.\gradlew.bat clean build
.\gradlew.bat runClient
```

## 目录

```text
Spyglass Client/
├── AGENTS.md
├── README.md
├── LICENSE
├── .gitignore
├── .github/
│   ├── github-app.yml
│   ├── scripts/spyglass-gradle.ps1
│   ├── scripts/spyglass-launcher.ps1
│   └── workflows/ci.yml
├── docs/
│   ├── COMPLETED-FEATURES.md
│   ├── ARCHITECTURE.md
│   ├── DESIGN-SYSTEM.md
│   ├── SECURITY.md
│   ├── ROADMAP.md
│   └── *.png（客户端运行截图）
├── launcher/
│   ├── package.json / package-lock.json
│   ├── index.html / vite.config.ts / vitest.config.ts / tsconfig.json
│   ├── src/
│   │   ├── app/        # App 外壳、Hash 路由
│   │   ├── components/ # BrandMark、Sidebar、TopBar
│   │   ├── features/   # system、accounts、settings、versions、downloads、logs、about
│   │   ├── services/   # Tauri invoke 封装（含 logs.ts）
│   │   ├── styles/     # 全局设计系统与响应式样式
│   │   ├── types/      # 前后端契约类型
│   │   ├── test/       # Vitest 初始化
│   │   └── assets/fonts
│   └── src-tauri/
│       ├── Cargo.toml / Cargo.lock / build.rs / tauri.conf.json
│       ├── capabilities/default.json
│       ├── icons/
│       └── src/
│           ├── main.rs / lib.rs
│           ├── commands/   # Tauri 命令
│           ├── core/       # 版本常量
│           ├── models/     # IPC 数据结构
│           ├── services/   # 系统、认证、设置、版本、下载、安装、启动与日志服务
│           ├── storage/    # accounts/settings/instances 原子元数据存储
│           └── utils/      # 时间工具
└── client-mod/             # 独立 Forge 1.8.9 Mod 工程（见其 README）
```

## 当前已验证能力（摘要）

- 桌面应用启动时加载打包后的 React 前端，以轻量 Launchpad 布局显示窄图标侧栏、简洁顶栏、大幅启动 Hero 与右侧运行状态栏；Hash 路由连接 Home、Accounts、Versions、Downloads、Logs、Settings、About 七个页面，已无可展示假功能的占位页面。
- React 通过受控 `invoke` 调用真实 Rust 命令：`get_app_info` / `ping_backend` 握手、Microsoft OAuth 与凭据管理、Java 8 检测与设置、官方版本目录与实例管理、真实 Minecraft 1.8.9 + Forge 安装/校验、JVM 启动状态、日志读取与安全定位；错误均展示真实后端文本。
- Launcher 的日志与崩溃报告页面读取真实的 `launcher.log`、实例安装日志、游戏输出与崩溃报告；About 页面展示真实后端元数据、项目链接、许可证与商标声明。
- 发布产物：`v0.1.0` 预发布提供未签名 Windows MSI（`Spyglass Launcher_0.1.0_x64_en-US.msi`，5,107,712 B）、NSIS 安装程序（`Spyglass Launcher_0.1.0_x64-setup.exe`，3,787,833 B）、Client Mod JAR（`SpyglassClient-0.1.0.jar`，973,320 B）与 `SHA256SUMS.txt`；新增 `.github/workflows/release.yml` 支持 tag 触发构建与发布。
- 当前外部边界：Microsoft OAuth 登录在 Minecraft Services 阶段仍受 Mojang AppID 白名单审批阻塞，真实正版登录/进入游戏待验收；启动器已实现真实更新检查、经 SHA-256 校验的下载与交互式安装器启动（未静默覆盖运行中的程序），仍待完成代码签名、后台静默自动安装、远程崩溃上传接收服务与游戏内真机目视回归。界面不会伪造登录、下载、校验或启动成功。
- 锁文件保持独立：Launcher 使用 `package-lock.json` 与 `Cargo.lock`，Client Mod 使用 JDK 8 + Gradle Wrapper 4.10.3；最新测试与真实桌面验证记录见 [docs/COMPLETED-FEATURES.md](docs/COMPLETED-FEATURES.md)。

详细架构与设计文档见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)；路线图见 [docs/ROADMAP.md](docs/ROADMAP.md)。
