use crate::models::app_info::{AppInfo, PingResponse};
use crate::services::system_service::{build_app_info, build_ping_response};

/// Tauri command: returns real compile-time launcher and target metadata.
#[tauri::command]
pub fn get_app_info() -> AppInfo {
    build_app_info()
}

/// Tauri command: proves the IPC bridge is responsive and returns server time.
#[tauri::command]
pub fn ping_backend() -> PingResponse {
    build_ping_response()
}

/// Opens one of the fixed public project links in the system default browser.
#[tauri::command]
pub fn open_project_link(resource: String) -> Result<(), String> {
    crate::services::system_service::open_project_link(&resource)
}
