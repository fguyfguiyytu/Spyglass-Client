//! Download queue and installer commands. The frontend cannot supply arbitrary
//! URLs or filesystem paths; installs only operate on validated managed instances.

use crate::models::install::InstallJobSnapshot;
use crate::services::download::{DownloadManager, DownloadSnapshot};
use crate::services::installer::InstallerService;
use std::sync::Arc;
use tauri::State;

#[tauri::command]
pub fn downloads_list(manager: State<'_, Arc<DownloadManager>>) -> Vec<DownloadSnapshot> {
    manager.list()
}

#[tauri::command]
pub fn installs_list(service: State<'_, Arc<InstallerService>>) -> Vec<InstallJobSnapshot> {
    service.list_jobs()
}

#[tauri::command]
pub fn instances_install(
    service: State<'_, Arc<InstallerService>>,
    instance_id: String,
) -> Result<InstallJobSnapshot, String> {
    service.start_install(&instance_id)
}
