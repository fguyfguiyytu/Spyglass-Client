# AGENTS.md — Spyglass Client Monorepo

本文件面向在此仓库工作的 AI 代理与开发者。Spyglass Client 是一个独立品牌、可持续维护的 Minecraft Java Edition 1.8.9 PvP 客户端。**一次只推进文档 `docs/ROADMAP.md` 中的一个开发阶段。当前 Phase 1 已完成；Phase 2 第一批（Target HUD、Notifications、HUD 属性面板、Microsoft OAuth/凭据存储/Accounts）已实现，OAuth Client ID 与固定回调 `http://localhost:53682` 已配置到启动器配置目录 `oauth.json`，Entra 已注册回调并启用公共客户端流；真实浏览器登录回调成功，OAuth/Xbox/XSTS 通过，但 `Minecraft Services 登录` 返回 403 `Invalid app registration`：Mojang 仅向白名单内的 AppID 发放 Minecraft 令牌（应用级限制，与账号正版无关），需应用所有者通过 `https://aka.ms/mce-reviewappid` 申请获批后换用获批 clientId 再验收；Launcher 已实现真实下载/校验、Minecraft 1.8.9 + Forge 11.15.1.2318 安装器、Downloads 页面、JVM 启动与进程监控，并完成真实桌面安装验证（实例 `Spyglass 1.8.9` 已安装并校验 758 个基础文件）；Logs 日志/崩溃报告页面与 About 页面已接入真实后端（只读受管日志、尾部截断提示、安全资源管理器定位、真实元数据与许可证声明）；实际进入游戏主菜单/世界待完成 Microsoft 登录后验收。Client Mod Theme System 与 10 个新增视觉模块（Hit Indicator、Direction HUD、Armor Status、Zoom、Item Physics、First Person Animations、Motion Blur、Scoreboard HUD、Block Overlay、Freelook，共 15 个内置模块）已实现；Client Mod 已完成 **Hybrid Linear** 视觉重设计（`HybridPalette`/线框绘制 API、HUD 10 组件含 `active_modules`、ClickGUI 625×390 三栏线框、HUD Editor 选中角标/对齐辅助线/4px 吸附、Notifications 线框化、Theme 增加 Line Width/Spacing），41 套件 **220 项 JUnit** 通过、构建 JAR 约 984 KB，真实 Forge 1.8.9 客户端已加载世界但新 UI 的真机目视/鼠标交互回归仍待进行；品牌已切换几何 S Logo 并生成全套应用图标；Launcher Logs 已支持搜索/级别过滤/实时跟随/ZIP 导出/自动本地崩溃归档，MSI 与 NSIS 安装包已生成并发布 `v0.1.0` 预发布（未签名）；启动器已实现真实更新检查、下载后 SHA-256 校验与交互式安装器启动（About 页面），后续代码签名、静默后台自动更新与真实正版登录/游戏内验收须从 `docs/ROADMAP.md` 继续。**

## 仓库结构

- `launcher/` — 独立桌面启动器：Rust + Tauri 2 + React + TypeScript + Vite。
  - `launcher/src/` — React 前端（`app/`、`components/`、`features/`、`services/`、`styles/`、`types/`、`test/`）。
  - `launcher/src-tauri/` — Rust 后端（`commands/`、`core/`、`models/`、`services/`、`storage/`、`utils/`）。
- `client-mod/` — 独立 Minecraft Forge 1.8.9 客户端 Mod：Java 8 + ForgeGradle 2.1.6 + Gradle 4.10.3。保留原有完整 README 与测试。
- `docs/` — `ARCHITECTURE.md`、`DESIGN-SYSTEM.md`、`SECURITY.md`、`ROADMAP.md` 与既有截图。
- `.github/` — Copilot App 仓库脚本配置；`workflows/ci.yml` 为 CI 定义。

Launcher 与 Client Mod 的依赖、构建和锁文件必须保持独立，不得把 npm/Cargo 依赖混入 Gradle 项目，反之亦然。

## 环境约束

- **Client Mod 必须使用 JDK 8**（例如 Temurin/OpenJDK `1.8.0_xxx`）执行 Gradle。不要升级 Minecraft、Forge、Gradle、ForgeGradle 或 Java 目标版本。
- **Launcher** 需要 Node.js 22 LTS、npm（使用 `npm ci` 与 `package-lock.json`）、Rust stable（Windows 上为 `x86_64-pc-windows-msvc`）、Visual Studio 2022 Build Tools（C++ 工作负载 + Windows SDK）和 Microsoft Edge WebView2 Runtime。
- 不要随意升级依赖；升级前确认兼容性并更新 `package-lock.json` / `Cargo.lock`，两者必须保留在版本库中。

## 常用命令

```powershell
# Client Mod（在 client-mod/，使用 JDK 8）
cd client-mod
.\gradlew.bat clean test
.\gradlew.bat clean build
.\gradlew.bat runClient

# Launcher Web（在 launcher/）
cd launcher
npm ci
npm run typecheck
npm run test
npm run build

# Launcher Rust / Tauri（在 launcher/src-tauri/ 或通过 npm）
cargo test
cargo check
npm run tauri:dev
npm run tauri:build -- --no-bundle
```

Copilot App 仓库脚本位于 `.github/github-app.yml`：**Run Launcher** / **Build Launcher** / **Test Launcher** 调用 `.github/scripts/spyglass-launcher.ps1`（`-Action dev/build/test`）操作桌面启动器；**Run Client Mod** / **Build Client Mod** / **Test Client Mod** 调用 `.github/scripts/spyglass-gradle.ps1` 操作 Forge Mod。不要用 Gradle 的 `runClient` 启动桌面启动器。

如果当前命令行环境未配置全局工具链，可显式设置 `JAVA_HOME`、将 Node/npm 与 Cargo 的 `bin` 目录加入进程 `PATH`，并在 Windows 上通过 `vcvars64.bat` 为 Cargo 提供 MSVC 链接环境。不要永久修改项目以外的配置来绕过错误。

## 开发规则

1. 修改前先检查项目结构与现有实现，优先复用已有代码，不重复造轮子，不删除已有功能。
2. 每个阶段完成后必须编译、测试并报告修改文件。
3. 所有功能必须是真实实现或真实错误状态：**禁止虚假的登录、下载完成、校验通过或启动成功状态**；未实现的功能必须明确显示为未接入/后续阶段。
4. 不在日志、前端状态、配置文件或版本库中保存或输出 Microsoft 密码、OAuth Token、Access Token 或其他凭证。账号相关功能必须使用正式 Microsoft OAuth + Xbox/XSTS + Minecraft Services 流程。
5. 前端不得执行任意 Shell 命令；Tauri 使用 `capabilities/default.json` 最小权限，当前只允许 `core:default`。新增能力必须有明确理由。
6. 所有文件操作必须验证路径（规范化、根目录约束、拒绝路径穿越/符号链接），下载必须做 SHA-1/SHA-256 校验，不捆绑未经授权的 Minecraft 游戏文件。
7. 不实现自动攻击、自动瞄准、Reach/Velocity 修改或反作弊绕过；Mod 只包含服务器允许的 HUD、视觉、统计与便利功能。
8. Launcher UI 遵循 `docs/DESIGN-SYSTEM.md` 的简约赛博科技规范：窄图标侧栏、简洁顶栏、大幅启动 Hero 与轻量右侧状态栏，深色背景、克制的青/紫点缀、现代无衬线字体、少量自然动画；不要堆叠仪表盘指标卡或装饰，不使用像素/8-bit 风格。

## 文档

架构与边界见 `docs/ARCHITECTURE.md`，设计 token 见 `docs/DESIGN-SYSTEM.md`，安全基线见 `docs/SECURITY.md`，阶段状态见 `docs/ROADMAP.md`。
