use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub enum InstallState {
    Queued,
    Running,
    Completed,
    Failed,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct InstallJobSnapshot {
    pub instance_id: String,
    pub instance_name: String,
    pub state: InstallState,
    pub stage: String,
    pub message: String,
    pub completed_tasks: u32,
    pub total_tasks: u32,
    pub percent: u8,
    pub started_at: u64,
    pub finished_at: Option<u64>,
    pub error: Option<String>,
    pub log_path: String,
}
