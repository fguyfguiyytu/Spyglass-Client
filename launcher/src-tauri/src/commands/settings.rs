//! Validated launcher settings and Java runtime detection commands.

use crate::models::settings::{JavaDetectionResult, JavaRuntime, LauncherSettings, SettingsView};
use crate::services::java;
use crate::services::settings_service::SettingsService;
use std::path::Path;
use std::sync::Arc;
use tauri::State;

#[tauri::command]
pub fn settings_get(service: State<'_, Arc<SettingsService>>) -> SettingsView {
    service.load_view()
}

#[tauri::command]
pub fn settings_save(
    service: State<'_, Arc<SettingsService>>,
    settings: LauncherSettings,
) -> Result<SettingsView, String> {
    service.save(settings)
}

#[tauri::command]
pub async fn java_detect(service: State<'_, Arc<SettingsService>>) -> Result<JavaDetectionResult, String> {
    let service = Arc::clone(service.inner());
    tauri::async_runtime::spawn_blocking(move || service.detect_java())
        .await
        .map_err(|_| "Java 检测任务异常终止".to_string())
}

#[tauri::command]
pub async fn java_inspect(path: String) -> Result<JavaRuntime, String> {
    tauri::async_runtime::spawn_blocking(move || {
        let trimmed = path.trim();
        if trimmed.is_empty() || trimmed.len() > 1024 || trimmed.chars().any(|c| c.is_control()) {
            return Err("Java 路径格式无效".to_string());
        }
        java::inspect_java(Path::new(trimmed))
    })
    .await
    .map_err(|_| "Java 检测任务异常终止".to_string())?
}
