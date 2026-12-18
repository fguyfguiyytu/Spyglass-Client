# Spyglass Client 架构说明

## 1. Monorepo 边界

```text
Spyglass Client/
├── launcher/      Rust + Tauri 2 + React + TypeScript + Vite（独立构建）
├── client-mod/    Java 8 + Forge 1.8.9 + ForgeGradle 2.1.6（独立构建）
├── docs/          架构、设计、安全、路线图与运行截图
└── .github/       Copilot App 配置与 CI
```

两个子项目不共享依赖、构建脚本或锁文件：

- `launcher/` 使用 `package-lock.json` 与 `src-tauri/Cargo.lock`。
- `client-mod/` 使用 Gradle Wrapper 4.10.3、ForgeGradle 2.1.6 与 JDK 8。

## 2. Launcher 前后端通信

```mermaid
flowchart LR
    UI["React UI<br/>Home / Accounts / Versions / Downloads / Logs / Settings / About"] --> Service["services/*.ts<br/>invoke() 封装"]
    Service -->|"get_app_info / ping_backend"| IPC["Tauri 2 IPC 通道"]
    Service -->|"auth_* / accounts_*"| AuthCmd["commands/auth.rs"]
    IPC --> Cmd["src-tauri/src/commands/system.rs"]
    Cmd --> Svc["services/system_service.rs"]
    AuthCmd --> Auth["services/auth/<br/>PKCE · OAuth/Xbox/XSTS/MC · Windows Credential Manager"]
    Auth --> Meta["storage/accounts.rs<br/>accounts.json 无 Token 摘要（原子写）"]
    Auth --> Cred["Windows Credential Manager<br/>Refresh / Minecraft Access Token"]
    Svc --> Model["models/app_info.rs<br/>camelCase serde 契约"]
    Svc --> Core["core/constants.rs + utils/time.rs"]
```

- React 通过 `src/services/backend.ts`、`auth.ts`、`settings.ts`、`versions.ts`、`downloads.ts`、`launcher.ts`、`logs.ts` 调用受控命令：认证、设置/Java、版本/实例、安装/下载状态、游戏启动/状态与日志读取/定位。下载引擎只接受后端构造的受控任务并推送 `download-progress`，不对 React 暴露任意 URL/路径下载命令；日志只使用后端签发的透明 `id`，不接收前端路径；游戏 Token 不返回前端。
- Rust 端采用 `commands → services → models/core/utils` 的单向依赖；`storage/accounts.rs` 只保存无令牌账号元数据。认证令牌仅在 Rust 内存和 Windows Credential Manager 中。
- `AppInfo` 与 `PingResponse` 使用 `#[serde(rename_all = "camelCase")]`，与 `src/types/backend.ts` 一一对应；Rust 单元测试验证序列化字段名。
- 前端不包含任何 mock 后端。IPC 不可用时 `useBackendStatus` 捕获真实错误并在界面展示，不会显示虚假在线状态。

### 已注册 IPC 命令

| 命令 | 方向 | 返回 | 说明 |
| --- | --- | --- | --- |
| `get_app_info` | React → Rust | `AppInfo` | 启动器版本、Tauri 版本、目标 MC/Forge/Java、平台、架构、构建配置、当前阶段。 |
| `ping_backend` | React → Rust | `PingResponse` | 每次调用实时生成 `pong`、协议版本 `1`、服务器时间与运行环境；用于证明 IPC 通道存活。 |
| `open_project_link` | React → Rust | 空 | About 页固定项目链接：仅接受 `repository` / `issues` / `appid_review` / `releases` 资源键，后端映射为允许的 HTTPS GitHub URL 后调用系统默认浏览器；拒绝任意 URL/命令。 |
| `updates_check` / `updates_download` / `updates_run_installer` | React → Rust | 更新检查/下载结果/启动结果 | 匿名只读 GitHub Releases 检查、SHA-256 校验流式下载到受管 `updates/` 并推送 `update-progress`、二次确认后重新校验并交互式启动受管安装器；不接受前端 URL/路径。 |
| `auth_status` / `auth_begin` / `auth_poll` / `auth_cancel` | React → Rust | 非敏感状态、官方授权 URL、轮询结果 | Microsoft OAuth 2.0 + PKCE 授权码流程；本地随机端口回调，不返回令牌。 |
| `accounts_validate` / `accounts_switch` / `accounts_remove` | React → Rust | 账号摘要/状态 | 校验/刷新会话、切换当前账号、删除系统凭据与本地账号摘要。 |
| `settings_get` / `settings_save` | React → Rust | 设置视图 | 读取/校验并原子保存 `settings.json`（窗口、内存、JVM 参数、目录、Java 路径）。 |
| `java_detect` / `java_inspect` | React → Rust | 运行时/兼容性 | 真实执行候选或指定 `java.exe -version`，仅 Java 8 兼容 MC 1.8.9。 |
| `versions_catalog` | React → Rust | 版本目录 | 实时读取 Mojang 版本清单与 Forge Maven 1.8.9 构建，附真实警告。 |
| `instances_list` / `instances_create` / `instances_copy` / `instances_delete` | React → Rust | 实例列表/实例 | 管理受管实例目录与原子元数据；未安装游戏文件时明确返回 `not_installed`。 |
| `instances_install` / `installs_list` / `downloads_list` | React → Rust | 任务快照 | 后台真实安装 Minecraft 1.8.9 + Forge，查询安装/下载任务；进度经 `install-progress` / `download-progress` 事件推送。 |
| `launch_game` / `game_status` | React → Rust | 游戏状态 | 结构化 JVM 启动与进程监控；仅返回实例/PID/退出码/日志路径等安全状态。 |
| `logs_list` / `logs_read` / `logs_reveal` / `logs_export` | React → Rust | 日志列表/尾部内容/空/ZIP 结果 | 只读发现受管数据目录中的启动器、安装、游戏与崩溃日志；`logs_read` 最多返回尾部 128 KiB 与 `truncated`；`logs_reveal` 仅接受已发现日志的 `id` 或空值；`logs_export` 仅把已发现日志按受控条目名打包到 `logs/exports`（有大小上限、`.part` 原子落盘），不接收任意路径或上传 URL。 |

### 前端模块

| 路径 | 职责 |
| --- | --- |
| `src/app/App.tsx` | 应用外壳、页面组装、后端状态订阅。 |
| `src/app/router.ts` | 基于 Hash 的轻量路由（`#/home` 等），无额外运行时依赖。 |
| `src/components/` | 品牌标志、侧边栏、顶栏等公共组件。 |
| `src/features/system/` | Home Launchpad 与后端状态 Hook。 |
| `src/features/accounts/` | Accounts 真实页面与 `useAccounts` 状态管理（授权、轮询、验证、切换、移除）。 |
| `src/features/settings/` | Settings 五个真实设置区域与校验/保存/Java 检测交互。 |
| `src/features/versions/` | Versions 官方目录、实例创建/复制/删除、真实安装与启动交互。 |
| `src/features/downloads/` | Downloads 真实安装任务/下载进度/校验状态，订阅 Tauri 进度事件并轮询同步。 |
| `src/features/logs/` | Logs 日志与崩溃报告：分类/文件名/实例搜索、内容关键词与级别过滤、实时跟随、大日志截断提示、ZIP 导出、安全定位与空/错误状态；异常退出时后端自动生成本地崩溃归档。 |
| `src/features/about/` 同类 | About 使用 `BrandMark` 几何 S 新品牌资源；`src/assets/brand/` 保存透明 PNG 与描摹 SVG。 |
| `src/features/about/` | About 真实后端元数据、品牌/作者、项目链接、许可证与商标声明、离线诚实提示，以及 `UpdatePanel` 真实更新检查/校验下载/确认启动安装器。 |
| `src/services/backend.ts` / `auth.ts` / `settings.ts` / `versions.ts` / `downloads.ts` / `launcher.ts` / `logs.ts` / `updater.ts` | 唯一 Tauri invoke 访问点（系统状态、认证、设置、版本/下载/启动、日志与更新分组）。 |
| `src/styles/global.css` | 设计 token、布局、动效与响应式规则。 |
| `src/assets/fonts/` | 复用自 Client Mod 的 OFL Inter / Rajdhani 字体及许可证。 |

### Rust 模块

| 路径 | 职责 |
| --- | --- |
| `src/main.rs` / `src/lib.rs` | 可执行入口、Tauri Builder 与命令注册。 |
| `src/commands/` | Tauri 命令适配层，只转发到服务层。 |
| `src/services/` | 系统元数据/握手、`auth/`（PKCE、OAuth/Xbox/XSTS/Minecraft Services、Windows 凭据存储、AuthService）、`java.rs` 真实 Java 探测、`settings_service.rs` 设置校验与自动选择、`versions_service.rs` 官方版本目录与实例生命周期、`download/` 下载队列/SHA 校验/重试/原子提交、`installer.rs` 真实 Minecraft 1.8.9 + Forge 安装器、`launcher_service.rs` 结构化 JVM 启动与进程监控（通过 `download-progress`、`install-progress`、`game-status` 事件推送状态）、`logs.rs` 启动器运行日志写入/轮转与受管日志/崩溃报告发现、读取、安全定位、`updater.rs` GitHub Release 检查/白名单下载/SHA-256 校验/交互式安装器启动。 |
| `src/models/` | 可序列化 IPC 数据结构。 |
| `src/core/` | 目标版本与共享常量。 |
| `src/utils/` | 时间等无副作用工具。 |
| `src/storage/` | `accounts.rs` 非敏感账号元数据、`settings.rs` 启动器设置、`instances.rs` 受管游戏实例元数据（均原子写入，损坏文件不自动覆盖）。 |

## 3. Client Mod（client-mod/）

独立 Forge 1.8.9 工程，完整文档见 [`client-mod/README.md`](../client-mod/README.md)。主要包：

- `com.spyglass.client.module`：模块注册、状态、快捷键与设置；
- `com.spyglass.client.hud`：Modern Minimalist HUD（含 Target HUD/TargetTracker）与带右侧属性面板的编辑模式；
- `com.spyglass.client.notification`：有界通知队列与现代简约通知叠加层；
- `com.spyglass.client.render`：1.8.9 旧版 OpenGL 渲染保护、字体图集、动画系统；
- `com.spyglass.client.clickgui`：现代三栏 ClickGUI；
- `com.spyglass.client.config`：异步 JSON 多预设配置。

Launcher 当前不直接依赖 Mod 的类或构建产物。后续安装与启动阶段通过真实文件校验和独立进程参数衔接。

## 4. 后续阶段扩展原则

- 新系统能力必须在 Rust 服务层实现并经过路径/输入/完整性校验，再由窄接口的 Tauri 命令暴露，React 只调用受控命令。
- 凭证、OAuth Token、下载与进程操作不得通过任意 Shell 或宽松文件权限实现。
- 每个阶段保持可独立构建；CI 分别校验 `client-mod` 与 `launcher`。
