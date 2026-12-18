use serde::{Deserialize, Serialize};

pub const INSTANCES_MANIFEST_VERSION: u32 = 1;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct GameInstance {
    pub id: String,
    pub name: String,
    pub minecraft_version: String,
    pub loader: String,
    pub loader_version: String,
    pub directory: String,
    pub created_at: u64,
    /// Honest install state: "not_installed" until the real game/Forge installer exists.
    pub install_state: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct StoredInstance {
    pub id: String,
    pub name: String,
    pub minecraft_version: String,
    pub loader: String,
    pub loader_version: String,
    pub created_at: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct InstancesMetadata {
    #[serde(default = "manifest_version")]
    pub manifest_version: u32,
    #[serde(default = "format_marker")]
    pub format: String,
    #[serde(default)]
    pub instances: Vec<StoredInstance>,
}

fn manifest_version() -> u32 {
    INSTANCES_MANIFEST_VERSION
}

fn format_marker() -> String {
    "spyglass-instances".to_string()
}

impl Default for InstancesMetadata {
    fn default() -> Self {
        Self { manifest_version: INSTANCES_MANIFEST_VERSION, format: format_marker(), instances: Vec::new() }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct CreateInstanceRequest {
    pub name: String,
    pub minecraft_version: String,
    pub forge_version: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct MinecraftVersion {
    pub id: String,
    pub version_type: String,
    pub release_time: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct ForgeVersion {
    pub minecraft_version: String,
    pub forge_version: String,
    pub full_version: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct VersionCatalog {
    pub latest_release: String,
    pub latest_snapshot: String,
    pub minecraft_versions: Vec<MinecraftVersion>,
    pub forge_versions: Vec<ForgeVersion>,
    pub target_minecraft: String,
    pub target_forge: String,
    pub fetched_at_ms: u64,
    pub warnings: Vec<String>,
}
