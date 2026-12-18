use serde::{Deserialize, Serialize};

/// Verified release asset selected for the current Windows x64 launcher.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct UpdateAsset {
    pub name: String,
    /// "nsis", "msi" or "portable".
    pub kind: String,
    pub size_bytes: u64,
    pub sha256: String,
    pub download_url: String,
}

/// Result of checking the project's public GitHub releases. Every value is
/// derived from the upstream response and the compiled launcher version.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct UpdateCheckResult {
    pub current_version: String,
    pub latest_version: String,
    pub update_available: bool,
    pub is_prerelease: bool,
    pub tag_name: String,
    pub release_name: String,
    pub published_at: String,
    pub release_notes: String,
    pub release_url: String,
    pub asset: Option<UpdateAsset>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct UpdateProgress {
    pub downloaded_bytes: u64,
    pub total_bytes: u64,
    pub percent: u8,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct UpdateDownloadResult {
    pub version: String,
    pub file_name: String,
    pub relative_path: String,
    pub size_bytes: u64,
    pub sha256: String,
    pub kind: String,
    pub release_url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct UpdateRunResult {
    pub message: String,
}
