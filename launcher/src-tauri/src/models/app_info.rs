use serde::{Deserialize, Serialize};

/// Read-only launcher metadata returned by the `get_app_info` Tauri command.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AppInfo {
    pub name: String,
    pub version: String,
    pub tauri_version: String,
    pub target_minecraft: String,
    pub target_forge: String,
    pub target_java: String,
    pub platform: String,
    pub architecture: String,
    pub build_profile: String,
    pub foundation_phase: String,
}

/// Real backend reply used by the UI to confirm the Rust <-> React IPC bridge.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct PingResponse {
    pub message: String,
    pub protocol_version: String,
    pub server_time_ms: u64,
    pub runtime: String,
}
