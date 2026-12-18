//! Public download task models and verified request validation.

use super::verifier::HashAlgorithm;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct DownloadRequest {
    /// Human-readable label shown in the download queue.
    pub label: String,
    /// Absolute HTTPS URL on an allow-listed official host.
    pub url: String,
    /// Destination relative to the managed download root. Must not escape it.
    pub relative_path: String,
    /// Optional expected SHA-256 hex digest.
    #[serde(default)]
    pub expected_sha256: Option<String>,
    /// Optional expected SHA-1 hex digest (Minecraft 1.8.9 official metadata).
    #[serde(default)]
    pub expected_sha1: Option<String>,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub enum DownloadState {
    Queued,
    Downloading,
    Completed,
    Failed,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct DownloadSnapshot {
    pub id: String,
    pub label: String,
    pub relative_path: String,
    pub state: DownloadState,
    pub downloaded_bytes: u64,
    pub total_bytes: Option<u64>,
    pub speed_bps: u64,
    pub eta_seconds: Option<u64>,
    pub attempts: u32,
    pub verified: bool,
    pub error: Option<String>,
}

#[derive(Debug, Clone)]
pub struct ValidatedJob {
    pub id: String,
    pub label: String,
    pub url: String,
    pub destination: std::path::PathBuf,
    pub relative_path: String,
    pub expected_sha256: Option<String>,
    pub expected_sha1: Option<String>,
}

pub const MAX_QUEUE_LENGTH: usize = 64;
pub const MAX_LABEL_LENGTH: usize = 80;
pub const MAX_RELATIVE_PATH_LENGTH: usize = 512;

/// Validates the destination as a relative, safe path under the managed root.
/// Rejects absolute paths, drive prefixes, traversal, reserved Windows device
/// names, invalid characters and symlinked existing components.
pub fn resolve_safe_destination(root: &std::path::Path, relative: &str) -> Result<std::path::PathBuf, String> {
    use std::fs;
    use std::path::Component;

    let trimmed = relative.trim();
    if trimmed.is_empty() || trimmed.len() > MAX_RELATIVE_PATH_LENGTH || trimmed.chars().any(|c| c.is_control()) {
        return Err("下载目标相对路径无效".to_string());
    }
    if std::path::Path::new(trimmed).is_absolute() || trimmed.starts_with('/') || trimmed.starts_with('\\') {
        return Err("下载目标必须是受管根目录内的相对路径".to_string());
    }
    let mut path = root.to_path_buf();
    let mut seen_normal = false;
    for component in std::path::Path::new(trimmed).components() {
        match component {
            Component::Normal(part) => {
                let text = part.to_str().ok_or_else(|| "下载目标路径包含无效字符".to_string())?;
                if !is_safe_component(text) {
                    return Err("下载目标路径包含不安全或保留的文件名".to_string());
                }
                path.push(part);
                seen_normal = true;
                if let Ok(metadata) = fs::symlink_metadata(&path) {
                    if metadata.file_type().is_symlink() {
                        return Err("下载目标路径不能包含符号链接".to_string());
                    }
                }
            }
            _ => return Err("下载目标路径不能包含绝对路径、盘符或上级目录".to_string()),
        }
    }
    if !seen_normal || path == root {
        return Err("下载目标路径必须指向根目录内的文件".to_string());
    }
    Ok(path)
}

fn is_safe_component(name: &str) -> bool {
    if name.is_empty() || name == "." || name == ".." {
        return false;
    }
    if name.ends_with('.') || name.ends_with(' ') {
        return false;
    }
    if name.chars().any(|c| matches!(c, '<' | '>' | ':' | '"' | '|' | '?' | '*')) {
        return false;
    }
    let stem = name.split('.').next().unwrap_or(name).trim_end().to_ascii_uppercase();
    let reserved = matches!(stem.as_str(), "CON" | "PRN" | "AUX" | "NUL")
        || ((stem.starts_with("COM") || stem.starts_with("LPT"))
            && stem.len() == 4
            && stem.as_bytes()[3].is_ascii_digit());
    !reserved
}

pub fn validate_hash(value: Option<&str>, algorithm: HashAlgorithm) -> Result<Option<String>, String> {
    match value.map(str::trim).filter(|text| !text.is_empty()) {
        None => Ok(None),
        Some(raw) => {
            let normalized = raw.to_ascii_lowercase();
            if !algorithm.is_valid_hex(&normalized) {
                return Err(format!("{} 期望哈希格式无效", algorithm.label()));
            }
            Ok(Some(normalized))
        }
    }
}

/// Validates URL scheme, rejects embedded credentials and enforces the
/// official host allow-list (tests may explicitly include 127.0.0.1).
pub fn validate_download_url(url: &str, allowed_hosts: &[String], allow_insecure_local: bool) -> Result<(), String> {
    let trimmed = url.trim();
    if trimmed.len() > 2048 || trimmed.chars().any(|c| c.is_control() || c.is_whitespace()) {
        return Err("下载 URL 格式无效".to_string());
    }
    let (scheme, rest) = trimmed.split_once("://").ok_or_else(|| "下载 URL 缺少协议".to_string())?;
    let scheme = scheme.to_ascii_lowercase();
    let authority = rest.split('/').next().unwrap_or("");
    if authority.is_empty() || authority.contains('@') {
        return Err("下载 URL 主机或凭据部分无效".to_string());
    }
    let host_port: Vec<&str> = authority.split(':').collect();
    let host = host_port[0].to_ascii_lowercase();
    let local_test = allow_insecure_local && host == "127.0.0.1";
    if scheme != "https" && !(scheme == "http" && local_test) {
        return Err("下载仅允许 HTTPS（本地回环测试除外）".to_string());
    }
    if !local_test && host_port.len() == 2 && host_port[1] != "443" {
        return Err("下载 URL 不允许非标准端口".to_string());
    }
    if host_port.len() > 2 || !allowed_hosts.iter().any(|allowed| allowed.eq_ignore_ascii_case(&host)) {
        return Err(format!("下载主机不在受信任官方列表中: {}", host));
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::Path;

    #[test]
    fn rejects_traversal_absolute_and_unsafe_destinations() {
        let root = Path::new("C:\\managed-root");
        assert!(resolve_safe_destination(root, "libraries/a/b.jar").is_ok());
        assert!(resolve_safe_destination(root, "../escape").is_err());
        assert!(resolve_safe_destination(root, "a/../../escape").is_err());
        assert!(resolve_safe_destination(root, "C:\\Windows\\evil.dll").is_err());
        assert!(resolve_safe_destination(root, "/etc/passwd").is_err());
        assert!(resolve_safe_destination(root, "mods/CON.txt").is_err());
        assert!(resolve_safe_destination(root, "mods/bad?.jar").is_err());
        assert!(resolve_safe_destination(root, "").is_err());
        assert!(resolve_safe_destination(root, ".").is_err());
    }

    #[test]
    fn validates_urls_against_allowlist() {
        let hosts = vec!["libraries.minecraft.net".to_string(), "piston-meta.mojang.com".to_string()];
        assert!(validate_download_url("https://libraries.minecraft.net/a/b.jar", &hosts, false).is_ok());
        assert!(validate_download_url("http://libraries.minecraft.net/a.jar", &hosts, false).is_err());
        assert!(validate_download_url("https://evil.example/a.jar", &hosts, false).is_err());
        assert!(validate_download_url("https://user:pass@libraries.minecraft.net/a.jar", &hosts, false).is_err());
        assert!(validate_download_url("https://libraries.minecraft.net:8443/a.jar", &hosts, false).is_err());
        assert!(validate_download_url("http://127.0.0.1:9999/a.jar", &hosts, false).is_err());
        let test_hosts = vec!["127.0.0.1".to_string()];
        assert!(validate_download_url("http://127.0.0.1:9999/a.jar", &test_hosts, true).is_ok());
    }

    #[test]
    fn validates_expected_hash_formats() {
        assert_eq!(Some("a".repeat(64)), validate_hash(Some(&"A".repeat(64)), HashAlgorithm::Sha256).unwrap());
        assert!(validate_hash(Some("abc"), HashAlgorithm::Sha256).is_err());
        assert!(validate_hash(Some("abc"), HashAlgorithm::Sha1).is_err());
        assert_eq!(None, validate_hash(None, HashAlgorithm::Sha1).unwrap());
    }
}
