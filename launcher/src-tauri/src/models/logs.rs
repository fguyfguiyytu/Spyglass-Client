use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct LogFileEntry {
    pub id: String,
    pub category: String,
    pub title: String,
    pub instance_id: Option<String>,
    pub instance_name: Option<String>,
    pub relative_path: String,
    pub size_bytes: u64,
    pub modified_at_ms: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct LogReadResult {
    pub entry: LogFileEntry,
    pub content: String,
    pub truncated: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct LogExportResult {
    pub file_name: String,
    pub relative_path: String,
    pub size_bytes: u64,
    pub included_files: u32,
}
