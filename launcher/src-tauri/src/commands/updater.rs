//! Tauri commands for the real launcher updater. No frontend URL or path is
//! accepted; the service always resolves the public release itself.

use crate::models::updater::{UpdateCheckResult, UpdateDownloadResult, UpdateProgress, UpdateRunResult};
use crate::services::updater::UpdaterService;
use std::sync::Arc;
use tauri::{AppHandle, Emitter, State};

#[tauri::command]
pub async fn updates_check(service: State<'_, Arc<UpdaterService>>) -> Result<UpdateCheckResult, String> {
    let updater = Arc::clone(&service);
    tauri::async_runtime::spawn_blocking(move || updater.check_latest())
        .await
        .map_err(|_| "更新检查任务异常终止".to_string())?
}

#[tauri::command]
pub async fn updates_download(
    app: AppHandle,
    service: State<'_, Arc<UpdaterService>>,
) -> Result<UpdateDownloadResult, String> {
    let updater = Arc::clone(&service);
    tauri::async_runtime::spawn_blocking(move || {
        updater.download_latest(|progress: UpdateProgress| {
            let _ = app.emit("update-progress", progress);
        })
    })
    .await
    .map_err(|_| "更新下载任务异常终止".to_string())?
}

#[tauri::command]
pub fn updates_run_installer(service: State<'_, Arc<UpdaterService>>) -> Result<UpdateRunResult, String> {
    service.run_downloaded_installer()
}
