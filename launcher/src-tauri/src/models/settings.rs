use serde::{Deserialize, Serialize};

pub const SETTINGS_MANIFEST_VERSION: u32 = 1;

/// Persisted launcher settings. Contains no credentials.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase", default)]
pub struct LauncherSettings {
    pub manifest_version: u32,
    pub window_width: u32,
    pub window_height: u32,
    pub java_path: Option<String>,
    pub min_memory_mb: u32,
    pub max_memory_mb: u32,
    pub jvm_arguments: Vec<String>,
    pub game_directory: Option<String>,
    pub cache_directory: Option<String>,
}

impl Default for LauncherSettings {
    fn default() -> Self {
        Self {
            manifest_version: SETTINGS_MANIFEST_VERSION,
            window_width: 854,
            window_height: 480,
            java_path: None,
            min_memory_mb: 256,
            max_memory_mb: 1024,
            jvm_arguments: Vec::new(),
            game_directory: None,
            cache_directory: None,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct SettingsView {
    pub settings: LauncherSettings,
    pub default_game_directory: String,
    pub default_cache_directory: String,
    pub warning: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct JavaRuntime {
    pub path: String,
    pub version: String,
    pub major: u32,
    pub vendor: String,
    pub architecture: String,
    pub java8_compatible: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct JavaDetectionResult {
    pub runtimes: Vec<JavaRuntime>,
    pub selected_path: Option<String>,
    pub warning: Option<String>,
}
