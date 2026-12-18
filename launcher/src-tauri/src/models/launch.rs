use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct GameStatus {
    /// "idle" | "running" | "exited" | "failed"
    pub state: String,
    pub instance_id: Option<String>,
    pub instance_name: Option<String>,
    pub pid: Option<u32>,
    pub started_at: Option<u64>,
    pub finished_at: Option<u64>,
    pub exit_code: Option<i32>,
    pub log_path: Option<String>,
    pub message: String,
}

impl Default for GameStatus {
    fn default() -> Self {
        Self {
            state: "idle".to_string(),
            instance_id: None,
            instance_name: None,
            pid: None,
            started_at: None,
            finished_at: None,
            exit_code: None,
            log_path: None,
            message: "游戏尚未启动".to_string(),
        }
    }
}
