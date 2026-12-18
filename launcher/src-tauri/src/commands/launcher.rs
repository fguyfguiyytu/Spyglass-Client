//! Game launch and process status commands. Authentication tokens never leave
//! the Rust backend; only safe process status snapshots are returned.

use crate::models::launch::GameStatus;
use crate::services::launcher_service::LauncherService;
use std::sync::Arc;
use tauri::State;

#[tauri::command]
pub fn launch_game(
    service: State<'_, Arc<LauncherService>>,
    instance_id: Option<String>,
) -> Result<GameStatus, String> {
    service.launch(instance_id)
}

#[tauri::command]
pub fn game_status(service: State<'_, Arc<LauncherService>>) -> GameStatus {
    service.status()
}
