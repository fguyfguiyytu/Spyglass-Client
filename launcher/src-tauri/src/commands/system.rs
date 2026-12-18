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
