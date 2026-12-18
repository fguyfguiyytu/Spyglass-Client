# Spyglass Client 安全基线

本文档区分 **已经落地的安全措施** 与 **后续阶段必须遵守的安全要求**。尚未真实验收的能力不得以 Mock 或简化流程宣称完成。

## 1. 已实施的安全措施

### 1.1 Launcher 最小权限与命令面

- **最小 Tauri 权限**：`launcher/src-tauri/capabilities/default.json` 只对 `main` 窗口授予 `core:default`。未安装或启用 `shell`、任意文件系统、HTTP 插件或自定义宽松权限。
- **受控命令面**：仅注册：
  - `get_app_info`：返回编译期版本/目标元数据；
  - `ping_backend`：返回 `pong`、协议版本、当前时间与运行环境；
  - `open_project_link`：About 项目链接，只接受固定资源键并映射到白名单 HTTPS 地址后调用系统默认浏览器，拒绝任意 URL/命令；
  - `auth_status`、`auth_begin`、`auth_poll`、`auth_cancel`：查询状态、启动/轮询/取消官方 OAuth；
  - `accounts_validate`、`accounts_switch`、`accounts_remove`：验证、切换、移除已保存账号；
  - `settings_get`、`settings_save`、`java_detect`、`java_inspect`：校验并保存设置、真实检测 Java 8；
  - `versions_catalog`、`instances_list/create/copy/delete`：读取官方目录并管理受管实例；
  - `instances_install`、`installs_list`、`downloads_list`、`launch_game`、`game_status`：受控后台安装、下载/安装状态查询与结构化 JVM 启动；
  - `logs_list`、`logs_read`、`logs_reveal`：只读发现与读取受管日志、请求资源管理器显示已发现日志/日志目录（详见 1.5.1）。
  前端不能执行 Shell 或任意文件读写；没有接受任意路径或任意 URL 的下载/启动/日志命令。React 仅通过 `core:default` 下的 Tauri IPC 调用 Rust 命令。
- **前端无模拟后端**：前端只调用真实 Tauri `invoke`；错误时显示真实错误状态，不伪造成功。
- **内容安全策略（CSP）**：`tauri.conf.json` 与 `index.html` 保持收紧，不允许远程脚本或宽泛网络连接。

### 1.2 账号与认证（Phase 2 第一批已实现，客户端 ID 已配置，待真实交互登录验收）

- **官方 OAuth 2.0 授权码 + PKCE（S256）**：使用 `login.microsoftonline.com/consumers` 端点、随机 `state`、本地回环 `127.0.0.1` 回调（默认动态端口；`oauth.json` 配置 `redirectUri` 时使用该固定回环端口，当前 `http://localhost:53682`）；不使用自制密码表单，不收集 Microsoft 密码。
- **真实授权链**：OAuth 成功后依次执行 Xbox Live、XSTS、Minecraft Services 登录、`entitlements/mcstore` Java Edition 所有权验证与玩家档案获取；任一步失败均如实返回错误，不将仅 OAuth 成功显示为已拥有游戏。
- **Windows 凭据管理器**：Refresh Token 与 Minecraft Access Token 只通过原生 `CredWriteW/CredReadW/CredDeleteW` 存入 Windows Credential Manager（目标名 `SpyglassLauncher/minecraft/<档案ID>`）；普通 JSON `accounts.json` 仅保存档案 ID、玩家名、账号类型、当前账号 ID 与 `needsReauth`，**不包含任何 Token**。
- **不泄露令牌**：Access Token / Refresh Token 只存在于 Rust 内存与系统凭据库；不返回前端、不写日志、不放入错误消息；错误只包含阶段、HTTP 状态、受控的 OAuth `error` 码或 XErr 映射。
- **过期/撤销处理**：Minecraft Access Token 到期前通过 Refresh Token 刷新；`invalid_grant` 等撤销/过期错误标记 `needsReauth` 并要求重新登录，不伪造在线。
- **配置要求**：OAuth Client ID 与回调地址通过系统环境变量 `SPYGLASS_MICROSOFT_CLIENT_ID` 或启动器配置目录非敏感 `oauth.json` 的 `clientId`/`redirectUri` 字段提供（当前 `%APPDATA%\com.spyglass.launcher\oauth.json` 含 `clientId` 与 `redirectUri: http://localhost:53682`，不提交到代码仓库；Client ID 是公共标识而非密码，`oauth.json` 不保存任何 Token）。回调地址仅允许 `http://localhost[:端口]` 或 `http://127.0.0.1[:端口]`，不接受路径、查询参数或外部主机。缺失配置时 Accounts 页面明确显示“尚未配置”并禁用添加账号按钮。Entra 应用必须注册完全一致的重定向 URI 并启用公共客户端流，否则 Microsoft 会返回 `invalid_request`/`AADSTS70002`。此外，Minecraft Services 的 `login_with_xbox` 仅接受已获 Mojang 白名单批准的应用 ID，未获批时返回 403 `Invalid app registration`（应用级限制，与账号正版无关）；必须由应用所有者以官方表单 `https://aka.ms/mce-reviewappid` 申请，不得借用/冒用其他启动器的已获批 AppID。启动器不会绕过该限制或伪造登录成功。
- **元数据安全**：账号 ID 限制为小写十六进制/连字符且最长 64 字符；原子写入临时文件再替换；损坏的元数据文件不会被自动覆盖；移除账号先删除系统凭据再更新元数据。

### 1.3 Launcher Settings 与 Java 检测（Phase 3 切片已实现）

- **Java 检测只执行受控可执行文件**：`java_inspect` 校验指定路径文件名必须为 `java.exe`/`java`，`java_detect` 只扫描 `JAVA_HOME`、`PATH` 与常见 JDK 目录；使用结构化 `Command::new(path).arg("-version")`（无 Shell 字符串拼接、Windows `CREATE_NO_WINDOW`、stdin 关闭），读取并解析真实输出，不伪造版本或兼容状态。
- **Minecraft 1.8.9 兼容性约束**：仅主版本 8 标记为兼容；手动选择或保存 Java 17 等不兼容版本会被后端拒绝。
- **设置持久化安全**：`settings.json` 位于启动器自身配置目录；原子临时文件 + `fsync` + 重命名；损坏或未知版本读取时使用默认值、返回真实警告且不自动覆盖原文件，用户显式保存时先将无法识别文件重命名为 `settings.json.unrecognized-*` 备份。
- **JVM 参数安全校验**：后端拒绝 `-javaagent`、`-agentlib`、`-agentpath`、`-Xrun`、`-XX:OnError`、`-XX:OnOutOfMemoryError`、`-XX:CompileCommand`、`-Djava.security.manager`、`-jar`、`@argfile`、控制字符与过长参数；参数作为结构化列表保存，不拼接为 Shell。
- **目录校验与实际使用**：游戏/缓存目录必须是绝对路径，拒绝 `..`、控制字符、符号链接与非目录路径；留空使用默认目录。启动游戏前重新检查并规范化 `gameDirectory`（不存在则创建）作为 `--gameDir`/工作目录；新安装将资产索引、722 个资产对象与 Forge 安装器缓存写入 `cacheDirectory`（自定义目录位于数据根目录外时使用独立受控 DownloadManager），安装后逐文件校验；已存在的旧实例若共享缓存无索引则继续使用实例内资产。启动时会检查缓存目录不是符号链接。

### 1.4 Launcher Versions 与实例目录（已实现）

- **官方目录 HTTPS**：Mojang `piston-meta.mojang.com/mc/game/version_manifest_v2.json` 与 Forge `maven.minecraftforge.net/.../maven-metadata.xml`，仅做有超时的 GET 读取；网络失败如实显示错误，不内置假版本。
- **受管实例**：实例 ID 由名称生成的安全 ASCII slug 去重得到，只允许 `[a-z0-9-]` 且最长 64；目录固定在 `%APPDATA%\com.spyglass.launcher\instances\<id>`；删除/复制前校验 ID、符号链接与规范路径必须位于受管根目录内，复制跳过符号链接；`instances.json` 原子写入，损坏文件不自动覆盖。
- **诚实安装状态**：创建仅生成 `mods/config/resourcepacks/saves` 子目录与元数据，不改动未知用户文件，不下载或伪装 Minecraft/Forge 游戏文件；未检测到真实安装标记时始终返回 `not_installed`。

### 1.5 下载引擎、真实安装器与 JVM 启动（已实现）

- **受控下载源**：生产环境仅允许 HTTPS 官方主机（Mojang/Forge 官方域名列表）、禁止嵌入凭据 URL、禁止非标准端口；禁用自动 HTTP 重定向，3xx 响应直接失败，避免重定向绕过白名单。测试专用回环 HTTP 仅通过显式测试构造开启，不用于生产。
- **强制完整性校验**：每个下载任务必须提供 SHA-1 或 SHA-256 期望哈希；先写入同目录随机任务隔离的 `.part` 临时文件，`fsync` 后重新计算哈希，全部匹配才原子重命名到目标；校验失败立即删除临时文件且目标位置不写入未经验证内容。
- **路径约束**：目标必须是受管下载根目录内的相对路径，拒绝绝对路径、盘符、`..`、保留 Windows 设备名、非法字符、组件尾随点/空格与既有符号链接；执行前复检。
- **断点续传安全**：仅当服务器返回 `206` 且 `Content-Range` 起始偏移严格匹配本地临时文件长度时才追加；不匹配或 `416` 时重置临时文件后重试，服务器忽略 Range 返回 `200` 时从头覆写临时文件。
- **重试与资源控制**：默认最多 2 次重试，针对网络错误、408/429/5xx 退避重试；4xx 与哈希失败不重试；并发上限 2（可配置 1–4），队列上限 64；仅允许官方主机；失败与完成清理临时文件。
- **当前边界与集成**：未向 React 暴露任意 URL/路径下载命令；安装器与 Downloads 页面只调用后端构造的受控任务。已完成真实 Minecraft 1.8.9 + Forge 11.15.1.2318 安装；新安装资产与 Forge 缓存写入设置的有效缓存目录（默认 `%APPDATA%\com.spyglass.launcher\cache`，自定义目录在数据根外时通过独立 DownloadManager 仍执行相同官方主机/SHA-1/原子落盘规则，但该独立队列不进入主下载列表事件）。Forge 安装完成后，对所有 `clientreq=true` 库、Forge 主库、launchwrapper 与 asm-all 二次验证 SHA-1：优先使用生成 JSON 中的 40 位 checksum，缺失时仅从 `libraries.minecraft.net` / `maven.minecraftforge.net` 官方地址获取 `.sha1`，不匹配即安装失败且不写完成标记。
- **JVM 启动安全**：`launch_game` 只接受受管实例 ID/默认最新已安装实例；结构化参数数组直接启动 `java.exe`，不经过 Shell；仅使用 Settings 中通过危险参数校验的 JVM 参数；游戏 Token 仅在 Rust 内存中，不返回前端/不记录日志；游戏 stdout/stderr 仅落入实例日志文件；进程 PID/退出码等状态不含敏感信息。当前尚无真实 Microsoft 登录，因此实际进入游戏待验收。

### 1.5.1 日志写入、读取与定位（已实现）

- **受管写入范围**：`LauncherLog` 仅向启动器数据根目录下的 `logs/launcher.log` 追加写入；创建时检查日志目录非符号链接且必须为目录，解析规范路径后定位文件。单文件达到 2 MiB 时在下一次写入前轮转为同目录 `launcher.log.1`（仅保留一份备份），写入失败不会使启动器崩溃。
- **日志内容约束与凭证边界**：`target` 仅保留 ASCII 字母数字、`-`、`_` 并截断 32 字符；消息移除控制字符、把换行/制表符替换为空格并限制 2048 字符，每条日志带时间戳、级别与目标前缀。日志只记录启动器版本/平台、下载校验完成或失败、安装阶段/百分比/失败原因、游戏进程启动/退出/失败、启动拒绝等非敏感状态；认证 Token、OAuth 授权码/Refresh Token 不传入日志器，不写入日志文件。
- **只读发现白名单**：`LogsService` 只扫描 `launcher.log` / `launcher.log.1`，以及每个受管实例（实例目录必须规范位于启动器数据根目录内）下 `logs/install.log`、`logs/game-*.log` 与 `crash-reports/crash-*.txt`；逐文件检查 `symlink_metadata` 拒绝符号链接和非普通文件，规范化后再次要求位于数据根目录内，最多返回最近修改的 60 个文件。前端只接收透明 `id`，不能提交任意路径。
- **有界读取**：`logs_read` 重新从受控发现结果中按 `id` 定位文件，只读取文件尾部最多 128 KiB 并以 `truncated` 明确告知前端较早内容未返回；内容以 UTF-8 有损解码为只读文本展示，不支持写入、删除或执行。前端搜索、级别过滤与实时跟随仅作用于已读取的只读文本，不额外扩大文件访问范围。
- **受限定位**：`logs_reveal` 空 `entry_id` 只打开启动器自己的 `logs` 目录；有 `entry_id` 时必须匹配当前受控发现结果。Windows 上以无窗口标志启动 `explorer.exe`（文件使用 `/select,<canonical path>`，目录直接打开），不经过 Shell；非 Windows 返回不支持错误。最新 release 已实测“打开日志文件夹”打开 `%APPDATA%\com.spyglass.launcher\logs` 并选中 `launcher.log`，前端单元测试覆盖日志 `id` 传参。
- **有界 ZIP 导出与自动崩溃归档**：`logs_export` 仅导出受控发现结果（`entryId` 为空导出全部，非空必须匹配已发现 ID），单文件上限 64 MiB、总计上限 256 MiB；归档内条目名由 Rust 从分类、安全实例 ID 与文件名白名单重建并去重，不采用前端路径；先写入 `logs/exports/*.part`、`fsync` 后原子重命名，导出目录拒绝符号链接并要求规范路径位于数据根内。游戏异常退出（failed 或非零退出码）时自动将最近最多 8 个该实例游戏输出/崩溃报告打包为 `spyglass-crash-<instance>-<ms>.zip`，仅落盘归档并记录日志；**远程上传未实现**（没有配置接收服务，不伪造上传成功）。
- **About 页面数据边界**：版本、Tauri 版本、目标 MC/Forge/Java、平台、架构、构建配置全部来自 `get_app_info` 的编译期真实元数据；项目链接为固定的公开 GitHub 仓库/Issues/审批说明 URL。由于 Tauri 默认拒绝外部新窗口，点击链接统一由 `open_project_link` 处理：Rust 仅匹配 `repository`、`issues`、`appid_review` 三个资源键到硬编码 HTTPS 地址，再以无窗口 `rundll32 url.dll,FileProtocolHandler` 调用系统默认浏览器；未知键、任意 URL、`file://` 等一律拒绝（Rust 单元测试覆盖）。MIT 许可文本位于仓库根 `LICENSE`，字体 OFL 文本随 `src/assets/fonts/` 提供。

### 1.5.2 Launcher 更新检查与校验下载（已实现）

- **固定来源**：`services/updater.rs` 只访问公开只读 GitHub Releases API（`api.github.com/repos/fguyfguiyytu/Spyglass-Client/releases?per_page=30`）与 release 资产地址（`github.com`、`objects.githubusercontent.com`、`release-assets.githubusercontent.com`）；前端 `updates_check`/`updates_download`/`updates_run_installer` 不接收任何 URL、路径、版本号或资产名参数。API 请求禁止重定向（`redirects(0)`）、连接超时 12s、读取超时 45s、响应最多读 2 MiB。
- **手动重定向校验**：下载最多跟踪 5 次重定向，仅接受绝对 `https://`  Location 且逐跳通过 `validate_download_url`：主机必须在固定白名单中、禁止 URL 内嵌凭据（`@`）或自定义端口（`:`）、禁止控制字符/空格与 `..` 路径段；相对重定向与非 HTTPS 全部拒绝。GitHub API 的 403 匿名限流与其他 HTTP/传输错误转为不含响应正文/凭证的安全提示。
- **摘要与资产约束**：版本标签仅接受 `v?数字.数字.数字`，忽略 draft 与带预发布后缀的标签；稳定版优先，仓库暂无稳定版时回退到最高合法预发布并明确 `isPrerelease=true`。资产选择按 NSIS（`*-setup.exe` 含 x64/amd64）→ MSI（`.msi` 含 x64）→ 便携 `spyglass-launcher.exe`；下载 URL 仍需通过主机白名单。SHA-256 优先取 release asset `digest: sha256:<64hex>`；缺失时读取同发布 `SHA256SUMS.txt`/`*-SHA256SUMS.txt`（如该文件自身带 digest 先验证它）并匹配资产 basename；无法取得有效 64 位十六进制摘要时拒绝下载。
- **安全落盘与完整性**：仅在后端重新检查确实有新版本后下载；目标目录 `<data_root>/updates` 需非符号链接并在规范数据根内；本地文件名由 Rust 清洗（仅 ASCII 字母数字 `. _ -`，空格转下划线，拒绝空名、前导点、`..`、超长、非 `.exe/.msi` 及 Windows 保留设备名 CON/PRN/AUX/NUL/COM1-9/LPT1-9）。实际下载大小必须与发布声明的 `size` 完全一致且不超过 512 MiB，超限或截断立即中止；流式写入随机 `.part` 临时文件，`flush + sync_all` 后使用既有 `verify_file(SHA-256)` 常量时间比较，任何失败均清理临时文件；全部通过后原子重命名为受管安装包，不允许替换目标处的非普通文件/符号链接。
- **执行边界**：`updates_run_installer` 仅能运行本进程刚下载并记录的受管更新，拒绝前端指定路径；执行前立即重新检查路径规范位于 `<data_root>/updates`、非符号链接普通文件且 SHA-256 仍匹配，否则拒绝。Windows 上 NSIS 以结构化 `Command::new(<plain canonical path>)` 启动，MSI 以 `msiexec.exe /i <plain canonical path>` 启动，不经过 Shell、不静默覆盖正在运行的程序；便携版不自动执行；结果仅返回“已启动安装程序”，不伪称安装完成。`UpdatePanel` 运行前要求用户二次确认（确认运行/取消）。
- **日志与 UI 数据边界**：更新日志只记录版本号、文件名、字节数与 SHA-256 校验结果（不记录任何账号 Token）；更新说明去除控制字符（保留换行/制表）并限制长度；About 面板将 release notes 作为纯文本 `<pre>` 渲染，不启用 HTML 注入；发布页打开经 `open_project_link('releases')` 固定白名单映射到仓库 releases 页面。
- **当前边界**：未实现静默后台安装、自动重启替换或增量更新；更新包依赖 TLS 与 GitHub Release 摘要验证，未做独立代码签名验证（安装包仍未签名）。

### 1.6 游戏内 Mod

- 配置读写异步执行、路径安全、JSON 字段容错与未知文件保护（详见 `client-mod/README.md` 与 `docs/COMPLETED-FEATURES.md`）。
- Target HUD 只读取真实客户端可见实体信息（准星目标、已攻击目标缓存、生命/距离/护甲/皮肤/受伤状态），不生成攻击或修改战斗判定。
- 通知只在客户端队列处理，最多保留受限数量，文本经过控制字符清理与长度限制，不阻塞渲染线程。
- 只实现服务器允许的 HUD、视觉、统计与便利模块；不实现自动攻击、自动瞄准、Reach/Velocity 修改或反作弊绕过。
- 不通过远程渠道下发或执行任意代码。

### 1.7 依赖与品牌资源

- `package-lock.json`、`Cargo.lock` 锁定依赖；仓库根 `LICENSE` 为 MIT，字体为随项目分发的 OFL 许可资源，不捆绑 Minecraft 游戏文件。
- 新增 Rust 依赖限定为认证/下载完整性所需：`ureq = 2.12.1`（HTTPS 客户端）、`sha2 = 0.10.9`、`sha1 = 0.10.6`、`rand = 0.8.5`；不升级既有 Tauri 主版本。

## 2. 后续阶段强制要求

### 下载与安装（已实施，后续增强继续遵守）

- 不捆绑未经授权的 Minecraft 游戏文件；从 Mojang/Forge 官方来源获取元数据、Libraries、Assets 与 Forge 安装器。
- 所有路径经规范化、根目录约束、拒绝穿越/符号链接；写入使用临时文件 + 原子替换，不覆盖未知用户文件。
- 所有下载文件按官方元数据进行 SHA-1（Minecraft 元数据）校验，支持 SHA-256；下载完成后先验证再进入运行态，失败可安全重试。
- 下载器拒绝不安全重定向/非预期协议，限制并发与文件大小；错误日志不包含凭证。
- 日志与崩溃报告只读访问受管日志目录；不得为日志界面开放任意路径读取或 Shell 命令。

### 启动与更新（后续）

- JVM 参数由结构化列表构建，不通过 Shell 拼接执行；游戏目录、Java 路径与实例配置需校验。
- 仅启动合法获取的 Forge 1.8.9 客户端；进程监控只读取自身启动的子进程及游戏日志。
- 更新包必须验证发布签名/哈希，使用 HTTPS 与受控来源；禁止远程执行任意代码。

### CI 与发布

- 不向日志打印 GitHub/AI 凭证；Actions 使用默认最小权限 `permissions: contents: read`。
- 发布依赖锁文件并复核第三方许可证（Rust crates、npm 包、字体）。
