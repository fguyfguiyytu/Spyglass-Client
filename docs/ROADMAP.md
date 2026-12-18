# Spyglass Client 开发路线图

> 更新日期：2026-12-18。本路线图已按 **Balanced 双线并行** 统一：Client Mod 与 Launcher 交替推进，每个阶段独立验收。功能完成状态以 [COMPLETED-FEATURES.md](COMPLETED-FEATURES.md) 为准。

## 当前阶段：Phase 2 — Core Experience & Launcher Integration

**第一批六项核心任务**

| 项目 | 任务 | 状态 | 验证与限制 |
| --- | --- | --- | --- |
| Client Mod | Target HUD | 已实现 | 每 tick 缓存真实客户端目标；JUnit 覆盖目标切换、离开、死亡、超距、过期与编辑器预览；尚未进行新版本真实游戏内截图验证 |
| Client Mod | Notification System | 已实现 | 有界队列、去重、自动消失、delta-time 动画、四角位置、设置与多事件接入；JUnit 覆盖堆叠/过期/去重/声音请求；真实游戏渲染待回归验证 |
| Client Mod | HUD 单组件属性面板 | 已实现 | 编辑器右侧面板：显隐、背景、锁定、层级、缩放、透明度、强调色/色相滑轨、单组件与全局重置；JUnit 覆盖布局/配置/锁定/层级，真实游戏滑鼠交互待回归验证 |
| Launcher | Microsoft OAuth | 浏览器登录与 OAuth/Xbox/XSTS 已实测通过，Minecraft 令牌兑换受 Mojang AppID 白名单阻塞 | 官方账户端点 + 授权码 + PKCE S256 + state + 固定回环 `http://localhost:53682` + 系统浏览器；Entra 回调正常。`login_with_xbox` 返回 403 `Invalid app registration`：Mojang 仅对批准的应用 ID 放行 Minecraft Game Service API（账号级正版不受质疑）。启动器已准确提示原因并提供官方申请入口 `https://aka.ms/mce-reviewappid`；需应用所有者用官方表单申请获批后替换 `oauth.json` 的 `clientId` 再登录 |
| Launcher | Xbox / XSTS / Minecraft Services / Token 安全存储 | 已实现，待真实授权验收 | 官方 Xbox Live → XSTS → Minecraft Services 登录、所有权与档案验证；刷新/过期/撤销处理；Windows Credential Manager 原生存储（Rust 测试已做真实凭据管理器往返并清理）；无 token 时返回真实错误 |
| Launcher | Accounts 页面真实数据接入 | 已实现 | 账号列表/切换/移除/验证/添加/取消全部调用真实 Rust 命令；desktop release 实际验证未配置状态与真实提示；真实账号列表/切换需真实授权后验收 |

**验收闭环进展与外部阻塞**：用户在 Entra 完成回调 URI 与公共客户端流配置后，已在真实浏览器完成 Microsoft 登录，回调页显示“登录成功”，OAuth 授权码兑换、Xbox Live 与 XSTS 均通过。当前 `authentication/login_with_xbox` 返回 403 `Invalid app registration`：Mojang 要求第三方应用通过 **Java Edition Game Service API Review/Application Process**，只有白名单内的 AppID 才能兑换 Minecraft 令牌；这是应用级审批，任何拥有正版的账号配未获批应用 ID 都会得到该错误。官方入口：`https://aka.ms/AppRegInfo` / 申请表单 `https://aka.ms/mce-reviewappid`。尚无 Token 被保存到 Windows Credential Manager，也没有假账号。应用获批后需在 `%APPDATA%\com.spyglass.launcher\oauth.json`（及环境变量）换用获批的 `clientId` 再验收所有权、档案、重启恢复与真实游戏启动；在此之前启动器会明确显示该原因。

**Launcher 下载/安装/启动核心已完成**：
- 下载引擎（有界并发队列、SHA-1/SHA-256 校验、失败重试、受验证的 Range 续传、原子落盘、缓存复用、官方 HTTPS 主机白名单）已接入真实安装器与 Downloads 页面。
- 真实 Minecraft 1.8.9 + Forge 11.15.1.2318 安装器：在最新 release 桌面窗口中创建并安装 `Spyglass 1.8.9` 实例成功，758 个基础文件经 SHA-1 校验、官方 Forge 安装器经校验后执行、14 个 natives、51 个库、722 个资产对象与完成标记均已在磁盘核验；Downloads 页面实时显示安装完成 100%。
- JVM 启动与进程监控：结构化参数构建（Forge mainClass/tweakClass、classpath、内存/自定义 JVM 参数、宽度高度、占位符替换、Token 不泄露）、后台进程监控与 `game-status` 事件已实现；真实账号登录后实际启动进入游戏仍待验收（当前无账号时如实返回错误）。
- Logs 日志与崩溃报告 / About：`services/logs.rs` 写入并轮转启动器运行日志（`%APPDATA%\com.spyglass.launcher\logs\launcher.log`，2 MiB 轮转保留一份备份），并记录下载校验完成/失败、安装阶段/失败、游戏进程启动/退出/失败与启动拒绝；`logs_list / logs_read / logs_reveal` 只发现受管数据目录下的启动器、实例安装、游戏输出与崩溃报告，拒绝符号链接/越界路径，读取仅返回尾部最多 128 KiB 并标记截断，定位操作仅接受已发现日志 `id` 或打开启动器日志目录。Logs 页面支持分类筛选、自动/手动刷新、真实内容查看与截断提示；About 页面展示编译进二进制的真实后端元数据、项目 GitHub 链接（点击经 `open_project_link` 固定白名单由系统默认浏览器打开）、MIT 与字体许可证及商标声明。最新 release 真实桌面窗口已验证日志读取、资源管理器定位与 About 元数据，详见 [COMPLETED-FEATURES.md](COMPLETED-FEATURES.md)。Windows MSI 与 NSIS 安装包已成功构建（未签名），`v0.1.0` 预发布与 tag 发布工作流已就绪；代码签名、自动更新与远程崩溃上传待完成。

**2026-12-18 追加完成项**：
- 品牌：几何 S Logo 已清理透明圆角并接入 `BrandMark`、启动器 favicon、Tauri/MSI/NSIS 全套图标与 README/docs 品牌资源（`launcher/src/assets/brand/spyglass-logo.{png,svg}`、`docs/brand/`）。
- Launcher：Logs 增加文件名/实例/路径搜索、当前日志关键词与 ERROR/WARN/INFO 级别过滤、1 秒实时跟随、选中/全部日志 ZIP 导出、异常退出自动本地崩溃归档；Settings 的 `gameDirectory` 真实用于启动 `--gameDir`，`cacheDirectory` 真实用于新安装的资产索引/对象与 Forge 缓存；Forge 安装库全部 clientreq + Forge/launchwrapper/asm 二次 SHA-1 校验；已构建未签名 MSI 与 NSIS 安装包并发布 `v0.1.0` 预发布（含 SHA-256SUMS 与 tag 发布工作流）。
- Client Mod：新增 Hit Indicator、Direction HUD、Armor Status、Zoom、Item Physics、First Person Animations、Motion Blur、Scoreboard HUD、Block Overlay、Freelook 共 10 个独立模块，内置模块总数 15；HUD 编辑器新增 Crosshair 专用 style/outline/gap/length/thickness/dot 控件与 Target HUD 独立开关；JUnit 211 项通过，Forge 1.8.9 开发客户端真实启动并加载 15 个模块、配置加载成功、正常关闭。

- Client Mod Hybrid Linear UI（2026-12-18）：完成 `HybridPalette` 单色调色板、`RenderUtils` 线框/角标/分隔线 API、Theme Line Width/Spacing、HUD 全组件线框化与新增右上 `active_modules`（HUD 10 组件）、ClickGUI 625×390 三栏线框与新版控件/最小化关闭、HUD Editor 选中角标/对齐辅助线/4px 吸附、Notifications 线框化；JUnit 41 套件 **220 项通过**，构建 `SpyglassClient-0.1.0.jar`（984,314 B），真实 `runClient` 加载世界中 HUD 渲染无异常；ClickGUI/HUD Editor/通知等新 UI 的真机目视与鼠标交互回归待完成。

- Launcher 自动更新（2026-12-18）：新增 `UpdaterService` 与 `updates_check` / `updates_download` / `updates_run_installer`，匿名读取公开 GitHub Releases、语义版本比较与稳定/预发布回退、Windows x64 资产选择、受信 HTTPS 主机白名单与手动重定向、SHA-256 摘要（GitHub digest 或校验和文件）流式下载与原子落盘、进度事件、二次确认后重新校验并交互式启动安装器；About 页面 UpdatePanel 自动检查并显示进度/错误/最新状态；Rust 测试 75 passed（2 ignored 真实网络测试已单独实跑通过：真实 GitHub API 检查、真实下载 3.8 MB 安装包通过 SHA-256 与篡改拒绝），前端 56 项测试通过，最终 release 桌面验证显示真实最新预发布版本。**尚未实现**静默后台自动安装/替换与代码签名。

## 后续阶段（统一规划）

| 阶段 | 名称 | 状态 | 目标 |
| --- | --- | --- | --- |
| Phase 1 | Foundation | 已完成 | Monorepo、Forge 1.8.9 Mod 基础设施、Tauri 2 + React 启动器基础、真实 IPC、锁文件、CI 定义 |
| Phase 2 | Core Experience & Launcher Integration | 进行中 | Client Mod：Target HUD、Notifications、HUD 属性面板；Launcher：Microsoft OAuth、安全凭据存储、Accounts 真实接入。后续：Theme System、更多视觉模块 |
| Phase 3 | Customization & Environment | Launcher 切片已完成，Client Mod 部分待做 | Launcher：**Java 8 检测、Settings 持久化、Versions 目录/实例管理、Minecraft 1.8.9 + Forge 11.15.1.2318 真实安装已完成并做真实桌面验证**。Client Mod：Theme System 与 Hit Indicator、Direction HUD、Armor Status 等 10 个新视觉模块已实现，待真机目视回归 |
| Phase 4 | Integration | 接近完成（待真机/登录验收） | Client Mod：**10 个新增视觉模块已实现并通过 JUnit/启动冒烟**，更多真机目视回归与性能优化待做；Launcher：**下载/安装/JVM 启动/Logs 进阶/自定义目录/Forge 库校验已实现**；真实游戏启动待账号登录验收 |
| Phase 5 | Release & Polish | 进行中 | 已完成：Windows MSI/NSIS 安装包构建、`v0.1.0` GitHub 预发布与 tag 发布工作流、真实更新检查/SHA-256 校验下载/交互式启动已校验安装器；待做：代码签名、静默后台自动安装、配置迁移与更多兼容性回归 |

## 与原 Launcher 阶段编号的映射

旧的 Phase 2–8 规划已统一到上面的双线阶段中：

| 原规划 | 新规划位置 |
| --- | --- |
| Phase 2 Launcher UI | Home、Accounts、Settings、Versions、Downloads、Logs、About 均已升级为真实功能页，无可展示假功能的占位页 |
| Phase 3 System Management | 新 Phase 3：Java 检测、Settings、实例环境 |
| Phase 4 Microsoft Authentication | 新 Phase 2 第一批：代码已落地，待真实应用配置与登录验收 |
| Phase 5 Minecraft Installer | 新 Phase 3 Forge 安装器 + 新 Phase 4 下载/安装 |
| Phase 6 Minecraft Launcher Core | 新 Phase 4：JVM 启动、进程监控、运行日志与崩溃报告查看（均已实现） |
| Phase 7 Client Mod | 新 Phase 2–4 的 Client Mod 线 |
| Phase 8 Release | 新 Phase 5 Release & Polish |

## 不可妥协的规则

1. 不使用 Mock 数据冒充真实登录、所有权验证、下载、安装或启动成功。
2. 不破坏现有 Client Mod 兼容性与测试覆盖；任何既有行为变化必须通过回归测试。
3. 未完成功能不显示为可用状态。
4. 不实现自动攻击、自动瞄准、Reach/Velocity 修改或反作弊绕过。
5. 每次交付前实际执行相应构建与测试；没有验证过的部分必须明确标记待验证。
