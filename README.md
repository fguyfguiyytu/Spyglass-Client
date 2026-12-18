# Spyglass Client

> **Mojang AppID Review / 应用信息**：关于 Spyglass Launcher 的用途、官方 Microsoft/Xbox/Minecraft Services 登录流程、令牌仅存于 Windows Credential Manager 的安全说明、官方文件下载校验与公平游戏边界，请查看 **[docs/APPID-REVIEW.md](docs/APPID-REVIEW.md)**。

面向 Minecraft Java Edition **1.8.9** 的 PvP 客户端生态，采用 Monorepo 组织，包含两个完全独立构建的部分：

- **Spyglass Launcher**（`launcher/`）：Rust + Tauri 2 + React 19 + TypeScript + Vite 桌面启动器。
- **Spyglass Client Mod**（`client-mod/`）：Java 8 + Minecraft Forge 1.8.9（11.15.1.2318）+ ForgeGradle 2.1.6。

> **当前状态：Phase 1 已完成；Phase 2 第一批（Core Experience & Launcher Integration）已落地。**
> Mod 侧新增 **Target HUD、Notification System、HUD 单组件属性面板、Theme System（Minimal/Violet/Rose/Custom 全局主题、透明度/圆角/动画速度）**；启动器新增 **Microsoft OAuth 2.0 + PKCE、Xbox/XSTS/Minecraft Services 验证、Windows Credential Manager 令牌存储、Accounts 真实数据接入**，并已完成 Phase 3 首段：**Java 8 真实检测与 Settings 五区域持久化、Versions 官方目录与受管实例创建/复制/删除**（实例未安装游戏文件时明确标记，不伪造安装）。`SPYGLASS_MICROSOFT_CLIENT_ID` 与固定本地回调 `http://localhost:53682` 已配置到启动器配置目录 `oauth.json`；真实浏览器登录回调成功，OAuth 授权码兑换、Xbox Live、XSTS 均已通过，但 `Minecraft Services 登录` 返回 403 `Invalid app registration`：Mojang 要求应用 ID 获得白名单批准后才能兑换 Minecraft 令牌，这是应用级限制，与账号正版无关。需通过官方表单 `https://aka.ms/mce-reviewappid` 为该应用 ID 申请批准（说明 `https://aka.ms/AppRegInfo`），获批后换用获批的 `clientId` 再登录；Launcher 已实现真实 **Minecraft 1.8.9 + Forge 11.15.1.2318 安装器/Downloads 页面/JVM 启动与进程监控**，并在真实桌面窗口完成 `Spyglass 1.8.9` 实例安装验证（758 个基础文件 SHA-1 校验通过、Forge 安装成功）；实际进入 Minecraft 游戏主菜单/世界仍需完成 Microsoft 账号登录后验收，自动更新、崩溃报告与 NSIS 安装包尚未实现，界面不会伪造成功状态。完整清单见 [docs/COMPLETED-FEATURES.md](docs/COMPLETED-FEATURES.md)，Mod 细节见 [client-mod/README.md](client-mod/README.md)。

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
│   │   ├── features/   # system：Home、Phase 占位页、后端状态 Hook
│   │   ├── services/   # Tauri invoke 封装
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
│           ├── services/   # 系统元数据/握手服务
│           ├── storage/    # 持久化占位（Phase 3）
│           └── utils/      # 时间工具
└── client-mod/             # 独立 Forge 1.8.9 Mod 工程（见其 README）
```

## 当前已验证能力（Phase 1）

- 桌面应用启动时加载打包后的 React 前端，以轻量 Launchpad 布局显示：窄图标侧栏、简洁顶栏、大幅启动 Hero、两张阶段入口卡片与右侧运行状态栏，适配窗口尺寸。
- React 通过 `invoke('get_app_info')` 与 `invoke('ping_backend')` 调用真实 Rust 命令，显示实际版本、Tauri 版本、平台、目标版本、内核响应与往返毫秒；Rust 返回错误时显示真实错误状态。
- 图标侧栏与阶段卡片使用 Hash 路由在 Home 与未来页面间切换；启动按钮明确禁用并标注 `尚未接入 (Phase 6)`，未实现页面标记对应 Phase。
- 无账号登录、无下载、无游戏启动、无 Shell/文件系统控制命令；这些能力按路线图后续实现。

当前已完成功能清单与使用说明见 [docs/COMPLETED-FEATURES.md](docs/COMPLETED-FEATURES.md)；详细架构与设计文档见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。
