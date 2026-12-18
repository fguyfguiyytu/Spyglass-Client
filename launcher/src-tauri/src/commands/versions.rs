//! Version catalog and managed instance commands.

use crate::models::versions::{CreateInstanceRequest, GameInstance, VersionCatalog};
use crate::services::versions_service::{fetch_catalog, VersionsService};
use std::sync::Arc;
use tauri::State;

#[tauri::command]
pub async fn versions_catalog() -> Result<VersionCatalog, String> {
    tauri::async_runtime::spawn_blocking(fetch_catalog)
        .await
        .map_err(|_| "版本目录获取任务异常终止".to_string())?
}

#[tauri::command]
pub fn instances_list(service: State<'_, Arc<VersionsService>>) -> Result<Vec<GameInstance>, String> {
    service.list_instances()
}

#[tauri::command]
pub async fn instances_create(
    service: State<'_, Arc<VersionsService>>,
    request: CreateInstanceRequest,
) -> Result<GameInstance, String> {
    let service = Arc::clone(service.inner());
    tauri::async_runtime::spawn_blocking(move || service.create_instance(request))
        .await
        .map_err(|_| "创建实例任务异常终止".to_string())?
}

#[tauri::command]
pub async fn instances_copy(
    service: State<'_, Arc<VersionsService>>,
    instance_id: String,
) -> Result<GameInstance, String> {
    let service = Arc::clone(service.inner());
    tauri::async_runtime::spawn_blocking(move || service.copy_instance(&instance_id))
        .await
        .map_err(|_| "复制实例任务异常终止".to_string())?
}

#[tauri::command]
pub async fn instances_delete(
    service: State<'_, Arc<VersionsService>>,
    instance_id: String,
) -> Result<Vec<GameInstance>, String> {
    let service = Arc::clone(service.inner());
    tauri::async_runtime::spawn_blocking(move || service.delete_instance(&instance_id))
        .await
        .map_err(|_| "删除实例任务异常终止".to_string())?
}
