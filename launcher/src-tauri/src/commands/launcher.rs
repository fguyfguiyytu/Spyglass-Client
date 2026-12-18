//! Game launch and process status commands. Authentication tokens never leave
//! the Rust backend; only safe process status snapshots are returned.

use crate::models::launch::GameStatus;
use crate::services::launcher_service::LauncherService;
use crate::services::logs::LauncherLog;
use std::sync::Arc;
use tauri::State;

#[tauri::command]
pub fn launch_game(
    service: State<'_, Arc<LauncherService>>,
    log: State<'_, Arc<LauncherLog>>,
    instance_id: Option<String>,
) -> Result<GameStatus, String> {
    match service.launch(instance_id) {
        Ok(status) => {
            log.info(
                "launch",
                format!(
                    "Launch requested for '{}' (pid {:?})",
                    status.instance_name.as_deref().unwrap_or("unknown"),
                    status.pid
                ),
            );
            Ok(status)
        }
        Err(error) => {
            log.warn("launch", format!("Launch rejected: {}", error));
            Err(error)
        }
    }
}

#[tauri::command]
pub fn game_status(service: State<'_, Arc<LauncherService>>) -> GameStatus {
    service.status()
}
