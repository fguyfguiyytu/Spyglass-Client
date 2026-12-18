# Spyglass Launcher

Spyglass Client 的独立桌面启动器（Windows x64）：Rust + Tauri 2 + React + TypeScript + Vite。

## 开发

```powershell
npm ci
npm run typecheck
npm run test
npm run build
npm run tauri:dev
```

- `npm run dev` 只启动 Vite 浏览器预览；此时没有 Tauri 后端，Home 页面会如实显示“Rust 后端尚未连接”，这是预期行为。
- `npm run tauri:dev` 启动真实桌面窗口并加载 Rust 命令。
- `npm run tauri:build -- --no-bundle` 生成调试/发布可执行文件但不打安装包。
- `npm run tauri:build` 进入完整 Tauri 打包流程。

Rust 端：

```powershell
cd src-tauri
cargo check
cargo test
```

Windows 上 Cargo 需要 Visual Studio 2022 Build Tools（MSVC C++ 工具 + Windows SDK），若当前终端未配置环境，可先运行 `vcvars64.bat` 或用开发者命令行。

## Phase 1 架构

- `src/app/`：`App.tsx` 应用外壳与 Hash 路由（`router.ts`）。
- `src/components/`：窄图标侧栏 `Sidebar`、精简顶栏 `TopBar`、`BrandMark` 等基础组件。
- `src/features/system/`：轻量 Launchpad 首页（启动 Hero、阶段入口、真实运行状态栏与后端状态 Hook `useBackendStatus`）、后续阶段占位页。所有后续功能仍按阶段显示真实未接入状态。
- `src/services/backend.ts`：唯一 IPC 封装，调用 `get_app_info` 与 `ping_backend`。
- `src-tauri/src/`：模块化 Rust 后端（commands / services / models / core / utils / storage 占位）。
- `src-tauri/capabilities/default.json`：仅授予主窗口 `core:default`，不启用 Shell、文件系统或任意 HTTP 权限。

接口契约见 `src/types/backend.ts`，Rust 模型通过 `#[serde(rename_all = "camelCase")]` 对齐。Phase 1 不包含认证、下载、安装或启动命令。
