//! Read-only log access and safe file-manager reveal commands. The frontend
//! never supplies filesystem paths, only an opaque id returned by `logs_list`.

use crate::models::logs::{LogExportResult, LogFileEntry, LogReadResult};
use crate::services::logs::LogsService;
use std::sync::Arc;
use tauri::State;

#[tauri::command]
pub fn logs_list(service: State<'_, Arc<LogsService>>) -> Vec<LogFileEntry> {
    service.list()
}

#[tauri::command]
pub fn logs_read(service: State<'_, Arc<LogsService>>, entry_id: String) -> Result<LogReadResult, String> {
    service.read(&entry_id)
}

#[tauri::command]
pub fn logs_reveal(service: State<'_, Arc<LogsService>>, entry_id: Option<String>) -> Result<(), String> {
    service.reveal(entry_id.as_deref())
}

#[tauri::command]
pub fn logs_export(service: State<'_, Arc<LogsService>>, entry_id: Option<String>) -> Result<LogExportResult, String> {
    service.export(entry_id.as_deref())
}
