//! Public authentication/account DTOs and persisted secret-free metadata.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AccountSummary {
    pub id: String,
    pub name: String,
    pub account_type: String,
    pub active: bool,
    pub needs_reauth: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AuthStatus {
    pub configured: bool,
    pub pending: bool,
    pub accounts: Vec<AccountSummary>,
    pub active_account_id: Option<String>,
    pub setup_hint: Option<String>,
    pub redirect_uri: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AuthBeginResult {
    pub auth_url: String,
    pub browser_opened: bool,
    pub expires_in_seconds: u64,
    pub redirect_uri: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AuthPollResult {
    /// "idle" | "pending" | "success" | "error" | "cancelled"
    pub status: String,
    pub stage: String,
    pub account: Option<AccountSummary>,
    pub error: Option<String>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AccountMetadata {
    #[serde(default = "manifest_version")]
    pub manifest_version: u32,
    #[serde(default)]
    pub accounts: Vec<StoredAccountMetadata>,
    #[serde(default)]
    pub active_account_id: Option<String>,
}

fn manifest_version() -> u32 {
    1
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct StoredAccountMetadata {
    pub id: String,
    pub name: String,
    #[serde(default = "default_account_type")]
    pub account_type: String,
    #[serde(default)]
    pub needs_reauth: bool,
}

fn default_account_type() -> String {
    "microsoft".to_string()
}

/// Secret material stored only in Windows Credential Manager, never in JSON.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct StoredTokens {
    pub refresh_token: String,
    #[serde(default)]
    pub minecraft_access_token: String,
    #[serde(default)]
    pub minecraft_expires_at: u64,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct MinecraftProfile {
    pub id: String,
    pub name: String,
}

#[derive(Debug, Clone)]
pub struct MinecraftSession {
    pub profile: MinecraftProfile,
    pub refresh_token: String,
    pub minecraft_access_token: String,
    pub minecraft_expires_at: u64,
}
