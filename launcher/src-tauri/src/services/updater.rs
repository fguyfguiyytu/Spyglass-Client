//! Secure launcher update check and verified download.
//!
//! The updater only talks to the project's public GitHub repository. Release
//! metadata comes from `api.github.com`; installer bytes come from the release
//! asset URL (including GitHub's redirect to the release CDN). Every redirect
//! target is validated against a fixed HTTPS host allowlist. Downloads are
//! bounded, streamed to a `.part` file, checked against the release's SHA-256
//! digest and committed atomically. The frontend never supplies URLs or paths.

use crate::models::updater::{
    UpdateAsset, UpdateCheckResult, UpdateDownloadResult, UpdateProgress, UpdateRunResult,
};
use crate::services::download::verifier::{verify_file, HashAlgorithm};
use crate::services::installer::plain_path;
use crate::services::logs::LauncherLog;
use crate::utils::time::unix_time_ms;
use serde_json::Value;
use sha2::{Digest, Sha256};
use std::fs::{self, OpenOptions};
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

const UPDATE_RELEASE_API: &str =
    "https://api.github.com/repos/fguyfguiyytu/Spyglass-Client/releases?per_page=30";
const UPDATE_RELEASE_PAGE_PREFIX: &str =
    "https://github.com/fguyfguiyytu/Spyglass-Client/releases/";
const UPDATE_DOWNLOAD_HOSTS: [&str; 4] = [
    "api.github.com",
    "github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
];
const MAX_UPDATE_BYTES: u64 = 512 * 1024 * 1024;
const MAX_SUMS_BYTES: u64 = 256 * 1024;
const MAX_RELEASE_NOTES_CHARS: usize = 6000;
const MAX_REDIRECTS: usize = 5;
const PROGRESS_INTERVAL: Duration = Duration::from_millis(120);

#[derive(Debug, Clone, PartialEq, Eq)]
struct SemVer {
    major: u64,
    minor: u64,
    patch: u64,
}

impl SemVer {
    fn parse(tag: &str) -> Option<Self> {
        let trimmed = tag.trim();
        let trimmed = trimmed.strip_prefix('v').or_else(|| trimmed.strip_prefix('V')).unwrap_or(trimmed);
        // Pre-release suffixes are not treated as installable updates by this updater.
        if trimmed.contains('-') || trimmed.contains('+') {
            return None;
        }
        let mut parts = trimmed.split('.');
        let major = parts.next()?.parse().ok()?;
        let minor = parts.next()?.parse().ok()?;
        let patch = parts.next()?.parse().ok()?;
        if parts.next().is_some() {
            return None;
        }
        Some(Self { major, minor, patch })
    }

    fn key(&self) -> (u64, u64, u64) {
        (self.major, self.minor, self.patch)
    }

    fn display(&self) -> String {
        format!("{}.{}.{}", self.major, self.minor, self.patch)
    }
}

pub struct UpdaterService {
    data_root: PathBuf,
    current_version: String,
    log: Option<Arc<LauncherLog>>,
    downloaded: Mutex<Option<UpdateDownloadResult>>,
}

impl UpdaterService {
    pub fn new(data_root: &Path, log: Option<Arc<LauncherLog>>) -> Result<Self, String> {
        fs::create_dir_all(data_root).map_err(|_| "无法创建启动器数据目录".to_string())?;
        let canonical = fs::canonicalize(data_root).map_err(|_| "无法解析启动器数据目录".to_string())?;
        Ok(Self {
            data_root: canonical,
            current_version: env!("CARGO_PKG_VERSION").to_string(),
            log,
            downloaded: Mutex::new(None),
        })
    }

    pub fn current_version(&self) -> &str {
        &self.current_version
    }

    fn log_info(&self, message: impl AsRef<str>) {
        if let Some(log) = &self.log {
            log.info("updater", message);
        }
    }

    fn log_warn(&self, message: impl AsRef<str>) {
        if let Some(log) = &self.log {
            log.warn("updater", message);
        }
    }

    /// Checks the latest public GitHub release. Stable releases take priority;
    /// when the repository has no stable release yet, the highest validated
    /// semantic-version prerelease is reported with `isPrerelease = true`.
    pub fn check_latest(&self) -> Result<UpdateCheckResult, String> {
        let value = self.fetch_json(UPDATE_RELEASE_API)?;
        let result = self.result_from_releases(&value, |sums_url, digest, asset_name| {
            self.fetch_sha256sums_entry(sums_url, digest, asset_name)
        })?;
        self.log_info(format!(
            "Update check: current {} / latest {} (prerelease={}, updateAvailable={})",
            result.current_version, result.latest_version, result.is_prerelease, result.update_available
        ));
        Ok(result)
    }

    fn result_from_releases<F>(
        &self,
        value: &Value,
        mut resolve_checksum: F,
    ) -> Result<UpdateCheckResult, String>
    where
        F: FnMut(&str, Option<&str>, &str) -> Result<String, String>,
    {
        let releases = value.as_array().ok_or_else(|| "更新服务返回了非预期的数据格式".to_string())?;
        let current = SemVer::parse(&self.current_version)
            .or_else(|| SemVer::parse(&format!("v{}", self.current_version)))
            .ok_or_else(|| "当前启动器版本号无效".to_string())?;

        struct Candidate<'a> {
            version: SemVer,
            prerelease: bool,
            release: &'a Value,
        }
        let mut candidates: Vec<Candidate> = Vec::new();
        for release in releases {
            if release.get("draft").and_then(Value::as_bool) == Some(true) {
                continue;
            }
            let tag = release.get("tag_name").and_then(Value::as_str).unwrap_or("");
            let Some(version) = SemVer::parse(tag) else {
                continue;
            };
            candidates.push(Candidate {
                version,
                prerelease: release.get("prerelease").and_then(Value::as_bool) == Some(true),
                release,
            });
        }
        let stable = candidates
            .iter()
            .filter(|candidate| !candidate.prerelease)
            .max_by_key(|candidate| candidate.version.key());
        let chosen = match stable {
            Some(candidate) => candidate,
            None => candidates
                .iter()
                .max_by_key(|candidate| candidate.version.key())
                .ok_or_else(|| "上游仓库没有可识别的版本发布".to_string())?,
        };

        let release = chosen.release;
        let tag_name = sanitize_text(release.get("tag_name").and_then(Value::as_str).unwrap_or(""), 64);
        let release_name = sanitize_text(
            release.get("name").and_then(Value::as_str).unwrap_or(&tag_name),
            160,
        );
        let published_at = sanitize_text(release.get("published_at").and_then(Value::as_str).unwrap_or(""), 64);
        let release_notes = sanitize_multiline(release.get("body").and_then(Value::as_str).unwrap_or(""));
        let raw_url = release.get("html_url").and_then(Value::as_str).unwrap_or("");
        let release_url = if raw_url.starts_with(UPDATE_RELEASE_PAGE_PREFIX) && safe_url_text(raw_url) {
            raw_url.to_string()
        } else {
            format!("{}{}", UPDATE_RELEASE_PAGE_PREFIX, "tag/".to_string() + &tag_name)
        };

        let mut asset = select_asset(release.get("assets").and_then(Value::as_array));
        if let Some(selected) = asset.as_mut() {
            if selected.sha256.is_empty() {
                // Prefer the release's explicit SHA256SUMS asset when the asset digest is absent.
                let sums = release
                    .get("assets")
                    .and_then(Value::as_array)
                    .and_then(|assets| {
                        assets.iter().find(|item| {
                            let name = item.get("name").and_then(Value::as_str).unwrap_or("");
                            name == "SHA256SUMS.txt" || name.ends_with("-SHA256SUMS.txt")
                        })
                    });
                let sums = sums.ok_or_else(|| "发布资产缺少 SHA-256 摘要，无法验证更新".to_string())?;
                let sums_url = sums
                    .get("browser_download_url")
                    .and_then(Value::as_str)
                    .ok_or_else(|| "发布资产缺少 SHA-256 摘要，无法验证更新".to_string())?;
                validate_download_url(sums_url)?;
                let sums_digest = parse_sha256_digest(sums.get("digest").and_then(Value::as_str));
                let asset_name = selected.name.clone();
                selected.sha256 = resolve_checksum(sums_url, sums_digest.as_deref(), &asset_name)?;
            }
        }

        let update_available = chosen.version.key() > current.key();
        Ok(UpdateCheckResult {
            current_version: current.display(),
            latest_version: chosen.version.display(),
            update_available,
            is_prerelease: chosen.prerelease,
            tag_name,
            release_name,
            published_at,
            release_notes,
            release_url,
            asset,
        })
    }

    fn fetch_sha256sums_entry(
        &self,
        sums_url: &str,
        digest: Option<&str>,
        asset_name: &str,
    ) -> Result<String, String> {
        let text = self.fetch_asset_text(sums_url, digest)?;
        checksum_from_sums(&text, asset_name)
            .ok_or_else(|| format!("SHA256SUMS 中缺少 {} 的校验和", asset_name))
    }

    fn fetch_asset_text(&self, url: &str, expected_sha256: Option<&str>) -> Result<String, String> {
        validate_download_url(url)?;
        let response = open_download(url)?;
        let mut bytes = Vec::new();
        response
            .into_reader()
            .take(MAX_SUMS_BYTES + 1)
            .read_to_end(&mut bytes)
            .map_err(|_| "读取发布校验和失败".to_string())?;
        if bytes.len() as u64 > MAX_SUMS_BYTES {
            return Err("发布校验和文件过大".to_string());
        }
        if let Some(expected) = expected_sha256 {
            let actual = sha256_hex(&bytes);
            if !constant_time_ascii_eq(&actual, &expected.to_ascii_lowercase()) {
                return Err("发布 SHA256SUMS 文件未通过 SHA-256 校验".to_string());
            }
        }
        String::from_utf8(bytes).map_err(|_| "发布校验和文件不是有效 UTF-8".to_string())
    }

    fn fetch_json(&self, url: &str) -> Result<Value, String> {
        let agent = updater_agent();
        match agent
            .get(url)
            .set("Accept", "application/vnd.github+json")
            .set("X-GitHub-Api-Version", "2022-11-28")
            .call()
        {
            Ok(response) if response.status() == 200 => {
                let mut text = String::new();
                response
                    .into_reader()
                    .take(2 * 1024 * 1024)
                    .read_to_string(&mut text)
                    .map_err(|_| "读取更新信息失败".to_string())?;
                serde_json::from_str(&text).map_err(|_| "更新信息不是有效 JSON".to_string())
            }
            Ok(response) => Err(format!("更新服务返回意外状态 HTTP {}", response.status())),
            Err(ureq::Error::Status(403, _)) => {
                Err("GitHub 更新接口暂时拒绝请求（HTTP 403，可能触发匿名访问限流），请稍后再试".to_string())
            }
            Err(ureq::Error::Status(code, _)) => Err(format!("检查更新失败（HTTP {}）", code)),
            Err(ureq::Error::Transport(transport)) => {
                Err(format!("无法连接更新服务（{}）", transport.kind()))
            }
        }
    }

    /// Downloads the latest available installer into the launcher-managed
    /// `updates` directory, verifies SHA-256 and only then commits the file.
    pub fn download_latest<F>(&self, mut on_progress: F) -> Result<UpdateDownloadResult, String>
    where
        F: FnMut(UpdateProgress),
    {
        let check = self.check_latest()?;
        if !check.update_available {
            return Err(format!("当前已是最新版本 v{}，无需下载更新", check.current_version));
        }
        let asset = check
            .asset
            .clone()
            .ok_or_else(|| "最新版本未提供适用于 Windows x64 的安装包".to_string())?;
        self.download_asset(&check.latest_version, &check.release_url, &asset, &mut on_progress)
    }

    fn download_asset<F>(
        &self,
        version: &str,
        release_url: &str,
        asset: &UpdateAsset,
        on_progress: &mut F,
    ) -> Result<UpdateDownloadResult, String>
    where
        F: FnMut(UpdateProgress),
    {
        if asset.size_bytes == 0 || asset.size_bytes > MAX_UPDATE_BYTES {
            return Err("安装包大小无效或超出安全上限".to_string());
        }
        if !HashAlgorithm::Sha256.is_valid_hex(&asset.sha256) {
            return Err("安装包缺少有效的 SHA-256 摘要，已拒绝下载".to_string());
        }
        validate_download_url(&asset.download_url)?;

        let updates_dir = self.data_root.join("updates");
        if let Ok(metadata) = fs::symlink_metadata(&updates_dir) {
            if metadata.file_type().is_symlink() || !metadata.is_dir() {
                return Err("更新目录不安全".to_string());
            }
        } else {
            fs::create_dir_all(&updates_dir).map_err(|_| "无法创建更新目录".to_string())?;
        }
        let canonical_dir = fs::canonicalize(&updates_dir).map_err(|_| "无法解析更新目录".to_string())?;
        if !canonical_dir.starts_with(&self.data_root) {
            return Err("更新目录超出受管数据目录".to_string());
        }
        let file_name = safe_local_file_name(&asset.name)?;
        let final_path = canonical_dir.join(&file_name);
        let temp_path = canonical_dir.join(format!(
            "{}.part-{}-{}",
            file_name,
            std::process::id(),
            unix_time_ms()
        ));
        on_progress(UpdateProgress { downloaded_bytes: 0, total_bytes: asset.size_bytes, percent: 0 });

        let download_result = self.download_into(asset, &temp_path, on_progress);
        let downloaded = match download_result {
            Ok(bytes) => bytes,
            Err(error) => {
                let _ = fs::remove_file(&temp_path);
                self.log_warn(format!("Update download failed: {} ({})", asset.name, error));
                return Err(error);
            }
        };
        if let Err(error) = verify_file(&temp_path, HashAlgorithm::Sha256, &asset.sha256) {
            let _ = fs::remove_file(&temp_path);
            let message = format!("更新安装包未通过 SHA-256 校验，已丢弃临时文件（{}）", error);
            self.log_warn(message.clone());
            return Err(message);
        }
        if let Ok(metadata) = fs::symlink_metadata(&final_path) {
            if metadata.file_type().is_symlink() || !metadata.is_file() {
                let _ = fs::remove_file(&temp_path);
                return Err("更新目标位置已存在非普通文件".to_string());
            }
            // Re-download of the same verified version: replace the previous managed installer.
            if let Err(error) = fs::remove_file(&final_path) {
                let _ = fs::remove_file(&temp_path);
                return Err(format!("无法替换旧的更新安装包: {}", error.kind()));
            }
        }
        if let Err(error) = fs::rename(&temp_path, &final_path) {
            let _ = fs::remove_file(&temp_path);
            return Err(format!("无法保存已校验的更新安装包: {}", error.kind()));
        }
        let size_bytes = downloaded;
        let result = UpdateDownloadResult {
            version: version.to_string(),
            file_name,
            relative_path: format!("updates/{}", final_path.file_name().unwrap_or_default().to_string_lossy()),
            size_bytes,
            sha256: asset.sha256.clone(),
            kind: asset.kind.clone(),
            release_url: release_url.to_string(),
        };
        if let Ok(mut slot) = self.downloaded.lock() {
            *slot = Some(result.clone());
        }
        self.log_info(format!(
            "Verified update downloaded: v{} {} ({} bytes, SHA-256 {})",
            result.version, result.relative_path, result.size_bytes, result.sha256
        ));
        Ok(result)
    }

    fn download_into<F>(
        &self,
        asset: &UpdateAsset,
        temp_path: &Path,
        on_progress: &mut F,
    ) -> Result<u64, String>
    where
        F: FnMut(UpdateProgress),
    {
        let response = open_download(&asset.download_url)?;
        let mut reader = response.into_reader();
        let mut file = OpenOptions::new()
            .create_new(true)
            .write(true)
            .open(temp_path)
            .map_err(|_| "无法创建更新临时文件".to_string())?;
        let mut buffer = [0u8; 64 * 1024];
        let mut downloaded: u64 = 0;
        let mut last_emit = Instant::now();
        loop {
            let read = reader.read(&mut buffer).map_err(|_| "下载更新时发生网络读取错误".to_string())?;
            if read == 0 {
                break;
            }
            let next = downloaded.saturating_add(read as u64);
            if next > asset.size_bytes || next > MAX_UPDATE_BYTES {
                return Err("更新安装包大小超出发布元数据声明，已中止下载".to_string());
            }
            file.write_all(&buffer[..read]).map_err(|_| "写入更新安装包失败".to_string())?;
            downloaded = next;
            if last_emit.elapsed() >= PROGRESS_INTERVAL {
                last_emit = Instant::now();
                let percent = ((downloaded.saturating_mul(100) / asset.size_bytes.max(1)) as u8).min(100);
                on_progress(UpdateProgress { downloaded_bytes: downloaded, total_bytes: asset.size_bytes, percent });
            }
        }
        file.flush().map_err(|_| "刷新更新安装包失败".to_string())?;
        file.sync_all().map_err(|_| "写入更新安装包到磁盘失败".to_string())?;
        if downloaded != asset.size_bytes {
            return Err(format!(
                "更新安装包不完整：收到 {} 字节，预期 {} 字节",
                downloaded, asset.size_bytes
            ));
        }
        on_progress(UpdateProgress { downloaded_bytes: downloaded, total_bytes: asset.size_bytes, percent: 100 });
        Ok(downloaded)
    }

    /// Launches the previously downloaded and verified installer after
    /// re-verifying its SHA-256 immediately before execution. Only the managed
    /// file recorded by this updater can be launched.
    pub fn run_downloaded_installer(&self) -> Result<UpdateRunResult, String> {
        let record = self
            .downloaded
            .lock()
            .map_err(|_| "更新状态不可用".to_string())?
            .clone()
            .ok_or_else(|| "尚未下载并校验更新安装包，请先下载".to_string())?;
        let updates_dir = fs::canonicalize(self.data_root.join("updates"))
            .map_err(|_| "更新目录不存在".to_string())?;
        let path = updates_dir.join(&record.file_name);
        let link_meta = fs::symlink_metadata(&path).map_err(|_| "找不到已下载的更新安装包".to_string())?;
        if link_meta.file_type().is_symlink() || !link_meta.is_file() {
            return Err("更新安装包不是普通文件".to_string());
        }
        let canonical = fs::canonicalize(&path).map_err(|_| "无法解析更新安装包路径".to_string())?;
        if !canonical.starts_with(&self.data_root.join("updates")) {
            return Err("更新安装包超出受管更新目录".to_string());
        }
        verify_file(&canonical, HashAlgorithm::Sha256, &record.sha256)
            .map_err(|_| "更新安装包完整性复验失败，已拒绝运行；请重新下载".to_string())?;
        #[cfg(target_os = "windows")]
        {
            use std::process::Command;
            let plain = plain_path(&canonical);
            let mut command = if record.kind == "msi" {
                let mut cmd = Command::new("msiexec.exe");
                cmd.arg("/i").arg(&plain);
                cmd
            } else if record.kind == "nsis" {
                Command::new(&plain)
            } else {
                return Err("便携版更新不支持自动运行安装程序，请从发布页手动更新".to_string());
            };
            command.spawn().map_err(|_| "无法启动更新安装程序".to_string())?;
            self.log_info(format!("Started verified update installer {}", record.file_name));
            Ok(UpdateRunResult {
                message: "已启动安装程序，请按安装向导完成更新；启动器不会在后台静默覆盖正在运行的程序。".to_string(),
            })
        }
        #[cfg(not(target_os = "windows"))]
        {
            let _ = canonical;
            Err("运行更新安装程序仅支持 Windows".to_string())
        }
    }
}

fn updater_agent() -> ureq::Agent {
    ureq::AgentBuilder::new()
        .timeout_connect(Duration::from_secs(12))
        .timeout_read(Duration::from_secs(45))
        .timeout_write(Duration::from_secs(15))
        .redirects(0)
        .user_agent(concat!("SpyglassLauncher/", env!("CARGO_PKG_VERSION")))
        .build()
}

fn open_download(url: &str) -> Result<ureq::Response, String> {
    let agent = updater_agent();
    let mut current = url.to_string();
    for _ in 0..=MAX_REDIRECTS {
        validate_download_url(&current)?;
        match agent.get(&current).set("Accept", "application/octet-stream").call() {
            Ok(response) if response.status() == 200 => return Ok(response),
            Ok(response) if (300..400).contains(&response.status()) => {
                let location = response
                    .header("Location")
                    .ok_or_else(|| "更新下载重定向缺少 Location".to_string())?;
                current = resolve_redirect(&current, location)?;
            }
            Ok(response) => return Err(format!("更新下载返回意外状态 HTTP {}", response.status())),
            Err(ureq::Error::Status(code, response)) if (300..400).contains(&code) => {
                let location = response
                    .header("Location")
                    .ok_or_else(|| "更新下载重定向缺少 Location".to_string())?;
                current = resolve_redirect(&current, location)?;
            }
            Err(ureq::Error::Status(code, _)) => return Err(format!("下载更新失败（HTTP {}）", code)),
            Err(ureq::Error::Transport(transport)) => {
                return Err(format!("下载更新时网络连接失败（{}）", transport.kind()));
            }
        }
    }
    Err("更新下载重定向次数过多".to_string())
}

fn resolve_redirect(base: &str, location: &str) -> Result<String, String> {
    let location = location.trim();
    if location.starts_with("https://") {
        validate_download_url(location)?;
        return Ok(location.to_string());
    }
    // Only absolute HTTPS redirects are accepted; relative redirects are
    // rejected so a release asset cannot bounce to an arbitrary scheme.
    let _ = base;
    Err("更新下载重定向地址不是受信任的 HTTPS 地址".to_string())
}

fn validate_download_url(url: &str) -> Result<(), String> {
    if url.is_empty() || url.len() > 2048 || url.bytes().any(|b| b.is_ascii_control() || b == b' ') {
        return Err("更新下载 URL 无效".to_string());
    }
    let rest = url
        .strip_prefix("https://")
        .ok_or_else(|| "更新资源仅允许 HTTPS".to_string())?;
    let authority_end = rest.find('/').unwrap_or(rest.len());
    let authority = &rest[..authority_end];
    if authority.is_empty() || authority.contains('@') || authority.contains(':') {
        return Err("更新资源 URL 不得包含凭据或自定义端口".to_string());
    }
    let host = authority.to_ascii_lowercase();
    if !UPDATE_DOWNLOAD_HOSTS.iter().any(|allowed| host == *allowed) {
        return Err("更新资源主机不在受信任列表中".to_string());
    }
    if rest[authority_end..].contains("..") {
        return Err("更新资源 URL 路径无效".to_string());
    }
    Ok(())
}

fn select_asset(assets: Option<&Vec<Value>>) -> Option<UpdateAsset> {
    let assets = assets?;
    let mut nsis: Option<UpdateAsset> = None;
    let mut msi: Option<UpdateAsset> = None;
    let mut portable: Option<UpdateAsset> = None;
    for item in assets {
        let Some(name) = item.get("name").and_then(Value::as_str) else {
            continue;
        };
        let Some(kind) = classify_asset(name) else {
            continue;
        };
        let Some(url) = item.get("browser_download_url").and_then(Value::as_str) else {
            continue;
        };
        if validate_download_url(url).is_err() {
            continue;
        }
        let size_bytes = item.get("size").and_then(Value::as_u64).unwrap_or(0);
        let sha256 = parse_sha256_digest(item.get("digest").and_then(Value::as_str)).unwrap_or_default();
        let candidate = UpdateAsset {
            name: name.to_string(),
            kind: kind.to_string(),
            size_bytes,
            sha256,
            download_url: url.to_string(),
        };
        match kind {
            "nsis" if nsis.is_none() => nsis = Some(candidate),
            "msi" if msi.is_none() => msi = Some(candidate),
            "portable" if portable.is_none() => portable = Some(candidate),
            _ => {}
        }
    }
    nsis.or(msi).or(portable)
}

fn classify_asset(name: &str) -> Option<&'static str> {
    if name.is_empty() || name.len() > 160 || name.chars().any(|c| c.is_control() || matches!(c, '/' | '\\' | ':')) {
        return None;
    }
    let lower = name.to_ascii_lowercase();
    let x64 = lower.contains("x64") || lower.contains("amd64");
    if lower.ends_with("-setup.exe") && x64 && (lower.contains("spyglass") || lower.contains("launcher")) {
        return Some("nsis");
    }
    if lower.ends_with(".msi") && x64 && (lower.contains("spyglass") || lower.contains("launcher")) {
        return Some("msi");
    }
    if lower == "spyglass-launcher.exe" {
        return Some("portable");
    }
    None
}

fn parse_sha256_digest(value: Option<&str>) -> Option<String> {
    let raw = value?.trim();
    let hex = raw.strip_prefix("sha256:")?.trim().to_ascii_lowercase();
    if HashAlgorithm::Sha256.is_valid_hex(&hex) {
        Some(hex)
    } else {
        None
    }
}

fn checksum_from_sums(text: &str, file_name: &str) -> Option<String> {
    for line in text.lines() {
        let line = line.trim();
        if line.is_empty() || line.starts_with('#') {
            continue;
        }
        let mut parts = line.splitn(2, char::is_whitespace);
        let hash = parts.next()?.trim().to_ascii_lowercase();
        if !HashAlgorithm::Sha256.is_valid_hex(&hash) {
            continue;
        }
        let raw_name = parts.next()?.trim().trim_start_matches('*');
        let candidate = raw_name.rsplit(['/', '\\']).next().unwrap_or(raw_name);
        if candidate == file_name {
            return Some(hash);
        }
    }
    None
}

fn sha256_hex(bytes: &[u8]) -> String {
    let mut hasher = Sha256::new();
    hasher.update(bytes);
    let mut out = String::with_capacity(64);
    for byte in hasher.finalize() {
        out.push_str(&format!("{:02x}", byte));
    }
    out
}

fn constant_time_ascii_eq(first: &str, second: &str) -> bool {
    let a = first.as_bytes();
    let b = second.as_bytes();
    if a.len() != b.len() {
        return false;
    }
    let mut diff = 0u8;
    for index in 0..a.len() {
        diff |= a[index] ^ b[index];
    }
    diff == 0
}

fn safe_local_file_name(name: &str) -> Result<String, String> {
    let lower = name.to_ascii_lowercase();
    if !(lower.ends_with(".exe") || lower.ends_with(".msi")) {
        return Err("更新安装包扩展名不受支持".to_string());
    }
    let mut cleaned = String::new();
    for character in name.chars() {
        if character.is_ascii_alphanumeric() || matches!(character, '.' | '_' | '-') {
            cleaned.push(character);
        } else if character == ' ' {
            cleaned.push('_');
        }
    }
    if cleaned.is_empty()
        || cleaned.starts_with('.')
        || cleaned.contains("..")
        || cleaned.len() > 140
        || !(cleaned.to_ascii_lowercase().ends_with(".exe") || cleaned.to_ascii_lowercase().ends_with(".msi"))
    {
        return Err("更新安装包文件名无效".to_string());
    }
    let stem = cleaned.split('.').next().unwrap_or("").to_ascii_uppercase();
    let reserved = matches!(stem.as_str(), "CON" | "PRN" | "AUX" | "NUL")
        || (stem.len() == 4
            && (stem.starts_with("COM") || stem.starts_with("LPT"))
            && stem.as_bytes()[3].is_ascii_digit());
    if reserved {
        return Err("更新安装包文件名为系统保留名称".to_string());
    }
    Ok(cleaned)
}

fn sanitize_text(value: &str, max_chars: usize) -> String {
    value
        .chars()
        .filter(|c| !c.is_control())
        .take(max_chars)
        .collect::<String>()
        .trim()
        .to_string()
}

fn sanitize_multiline(value: &str) -> String {
    value
        .chars()
        .filter(|c| *c == '\n' || *c == '\t' || !c.is_control())
        .take(MAX_RELEASE_NOTES_CHARS)
        .collect::<String>()
        .trim()
        .to_string()
}

fn safe_url_text(value: &str) -> bool {
    !value.is_empty() && value.len() <= 512 && !value.bytes().any(|b| b.is_ascii_control() || b == b' ')
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn temp_root(name: &str) -> PathBuf {
        let root = std::env::temp_dir().join(format!(
            "spyglass-updater-{}-{}-{}",
            name,
            std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()
        ));
        fs::create_dir_all(&root).unwrap();
        root
    }

    fn service(name: &str) -> UpdaterService {
        updater_with_version(name, "0.1.0")
    }

    fn updater_with_version(name: &str, version: &str) -> UpdaterService {
        let root = temp_root(name);
        let mut service = UpdaterService::new(&root, None).unwrap();
        service.current_version = version.to_string();
        service
    }

    fn asset_json(name: &str, size: u64, digest: Option<&str>) -> Value {
        let mut value = json!({
            "name": name,
            "size": size,
            "browser_download_url": format!("https://github.com/fguyfguiyytu/Spyglass-Client/releases/download/v0.2.0/{}", name)
        });
        if let Some(digest) = digest {
            value["digest"] = json!(digest);
        }
        value
    }

    #[test]
    fn parses_semver_and_orders_versions() {
        assert_eq!(Some(SemVer { major: 0, minor: 1, patch: 0 }), SemVer::parse("v0.1.0"));
        assert_eq!(Some(SemVer { major: 1, minor: 12, patch: 3 }), SemVer::parse("1.12.3"));
        assert!(SemVer::parse("v0.1.0-beta").is_none());
        assert!(SemVer::parse("nightly").is_none());
        assert!(SemVer::parse("1.2").is_none());
        assert!(SemVer::parse("1.2.3.4").is_none());
        assert!(SemVer::parse("1.2.3").unwrap().key() > SemVer::parse("1.2.2").unwrap().key());
    }

    #[test]
    fn release_selection_prefers_stable_and_falls_back_to_highest_prerelease() {
        let svc = service("release-selection");
        let digest = format!("sha256:{}", "a".repeat(64));
        let mixed = json!([
            {"tag_name": "v0.2.0", "name": "Beta", "draft": false, "prerelease": true, "assets": [asset_json("Spyglass.Launcher_0.2.0_x64-setup.exe", 100, Some(&digest))]},
            {"tag_name": "v0.1.5", "name": "Stable", "draft": false, "prerelease": false, "html_url": "https://github.com/fguyfguiyytu/Spyglass-Client/releases/tag/v0.1.5", "assets": [asset_json("Spyglass.Launcher_0.1.5_x64-setup.exe", 100, Some(&digest))]},
            {"tag_name": "v9.9.9", "name": "Draft", "draft": true, "prerelease": false, "assets": []}
        ]);
        let result = svc.result_from_releases(&mixed, |_, _, _| panic!("digest present")).unwrap();
        assert_eq!("0.1.5", result.latest_version);
        assert!(result.update_available);
        assert!(!result.is_prerelease);
        assert_eq!("Stable", result.release_name);

        let only_pre = json!([
            {"tag_name": "v0.2.0", "name": "Beta", "draft": false, "prerelease": true, "assets": [asset_json("Spyglass.Launcher_0.2.0_x64-setup.exe", 100, Some(&digest))]},
            {"tag_name": "v0.1.0", "name": "Old", "draft": false, "prerelease": true, "assets": []}
        ]);
        let result = svc.result_from_releases(&only_pre, |_, _, _| panic!("digest present")).unwrap();
        assert_eq!("0.2.0", result.latest_version);
        assert!(result.update_available);
        assert!(result.is_prerelease);
    }

    #[test]
    fn equal_or_older_latest_does_not_offer_update() {
        let svc = service("no-update");
        let digest = format!("sha256:{}", "b".repeat(64));
        let releases = json!([
            {"tag_name": "v0.1.0", "draft": false, "prerelease": true, "assets": [asset_json("Spyglass.Launcher_0.1.0_x64-setup.exe", 100, Some(&digest))]}
        ]);
        let result = svc.result_from_releases(&releases, |_, _, _| panic!("digest present")).unwrap();
        assert!(!result.update_available);
        assert_eq!(result.current_version, result.latest_version);
        assert_eq!("0.1.0", result.latest_version);

        let older = updater_with_version("older", "0.3.0");
        let result = older.result_from_releases(&releases, |_, _, _| panic!("digest present")).unwrap();
        assert!(!result.update_available);
    }

    #[test]
    fn selects_preferred_windows_asset_and_rejects_untrusted_urls() {
        let digest = format!("sha256:{}", "c".repeat(64));
        let assets = vec![
            asset_json("SpyglassClient-0.2.0.jar", 10, Some(&digest)),
            asset_json("Spyglass.Launcher_0.2.0_x64_en-US.msi", 20, Some(&digest)),
            asset_json("Spyglass.Launcher_0.2.0_x64-setup.exe", 30, Some(&digest)),
            asset_json("spyglass-launcher.exe", 40, Some(&digest)),
        ];
        let selected = select_asset(Some(&assets)).unwrap();
        assert_eq!("Spyglass.Launcher_0.2.0_x64-setup.exe", selected.name);
        assert_eq!("nsis", selected.kind);
        assert_eq!(30, selected.size_bytes);
        assert_eq!("c".repeat(64), selected.sha256);

        let msi_only = vec![
            asset_json("Spyglass.Launcher_0.2.0_x64_en-US.msi", 20, None),
            asset_json("spyglass-launcher.exe", 40, None),
        ];
        let selected = select_asset(Some(&msi_only)).unwrap();
        assert_eq!("msi", selected.kind);
        assert!(selected.sha256.is_empty(), "missing digest must remain empty until resolved");

        let portable_only = vec![asset_json("spyglass-launcher.exe", 40, None)];
        assert_eq!("portable", select_asset(Some(&portable_only)).unwrap().kind);

        let mut bad = asset_json("Spyglass.Launcher_0.2.0_x64-setup.exe", 30, Some(&digest));
        bad["browser_download_url"] = json!("https://evil.example.com/setup.exe");
        assert!(select_asset(Some(&vec![bad])).is_none());
        assert!(select_asset(Some(&vec![asset_json("../evil.exe", 1, None)])).is_none());
        assert_eq!(None, select_asset(None));
    }

    #[test]
    fn missing_digest_resolves_from_sha256sums_asset() {
        let svc = service("sums");
        let wanted = "d".repeat(64);
        let releases = json!([
            {
                "tag_name": "v0.2.0", "name": "Next", "draft": false, "prerelease": false,
                "assets": [
                    {"name": "Spyglass.Launcher_0.2.0_x64-setup.exe", "size": 55, "browser_download_url": "https://github.com/fguyfguiyytu/Spyglass-Client/releases/download/v0.2.0/Spyglass.Launcher_0.2.0_x64-setup.exe"},
                    {"name": "SHA256SUMS.txt", "size": 120, "browser_download_url": "https://github.com/fguyfguiyytu/Spyglass-Client/releases/download/v0.2.0/SHA256SUMS.txt"}
                ]
            }
        ]);
        let result = svc
            .result_from_releases(&releases, |url, digest, asset_name| {
                assert!(url.ends_with("/SHA256SUMS.txt"));
                assert!(digest.is_none());
                assert_eq!("Spyglass.Launcher_0.2.0_x64-setup.exe", asset_name);
                let sums = format!("{}  artifacts/Spyglass.Launcher_0.2.0_x64-setup.exe\n", wanted);
                checksum_from_sums(&sums, asset_name).ok_or_else(|| "no checksum".to_string())
            })
            .unwrap();
        assert_eq!(wanted, result.asset.unwrap().sha256);
    }

    #[test]
    fn checksum_parser_handles_star_prefix_subdirectories_and_ignores_bad_lines() {
        let first = "e".repeat(64);
        let second = "f".repeat(64);
        let text = format!("# comment\nnot a hash line\n{} *./dir/Spyglass.Launcher_0.2.0_x64-setup.exe\n{}  other.exe\n", first, second);
        assert_eq!(Some(first), checksum_from_sums(&text, "Spyglass.Launcher_0.2.0_x64-setup.exe"));
        assert_eq!(None, checksum_from_sums(&text, "missing.exe"));
        assert_eq!(Some("a".repeat(64)), parse_sha256_digest(Some(&format!("sha256:{}", "A".repeat(64)))));
        assert_eq!(None, parse_sha256_digest(Some("md5:abc")));
        assert_eq!(None, parse_sha256_digest(None));
    }

    #[test]
    fn download_and_api_urls_are_restricted_to_https_allowlisted_hosts() {
        assert!(validate_download_url("https://api.github.com/repos/fguyfguiyytu/Spyglass-Client/releases").is_ok());
        assert!(validate_download_url("https://github.com/fguyfguiyytu/Spyglass-Client/releases/download/v0.1.0/x.exe").is_ok());
        assert!(validate_download_url("https://release-assets.githubusercontent.com/abc").is_ok());
        assert!(validate_download_url("http://github.com/x").is_err());
        assert!(validate_download_url("https://user:pass@github.com/x").is_err());
        assert!(validate_download_url("https://github.com:8443/x").is_err());
        assert!(validate_download_url("https://evil.example.com/x.exe").is_err());
        assert!(validate_download_url("https://github.com.evil.example/x").is_err());
        assert!(validate_download_url("https://github.com/path/../x").is_err());
        assert!(validate_download_url("").is_err());
        assert!(resolve_redirect("https://github.com/x", "https://evil.example/x").is_err());
        assert!(resolve_redirect("https://github.com/x", "//evil.example/x").is_err());
        assert_eq!(
            "https://release-assets.githubusercontent.com/file",
            resolve_redirect("https://github.com/x", "https://release-assets.githubusercontent.com/file").unwrap()
        );
    }

    #[test]
    fn local_file_names_are_sanitized_and_extensions_checked() {
        assert_eq!("Spyglass_Launcher_0.2.0_x64-setup.exe", safe_local_file_name("Spyglass Launcher 0.2.0_x64-setup.exe").unwrap());
        assert_eq!("Spyglass.Launcher_0.2.0_x64-setup.exe", safe_local_file_name("Spyglass.Launcher_0.2.0_x64-setup.exe").unwrap());
        assert!(safe_local_file_name("payload.bat").is_err());
        assert!(safe_local_file_name("../payload.exe").is_err());
        assert!(safe_local_file_name(".hidden.exe").is_err());
        assert!(safe_local_file_name("CON.exe").is_err());
        assert!(safe_local_file_name("com1.msi").is_err());
        assert!(safe_local_file_name("LPT9.exe").is_err());
        assert!(safe_local_file_name("console.exe").is_ok());
    }

    #[test]
    fn refusing_download_when_no_update_or_no_installer() {
        let root = temp_root("refuse");
        let svc = UpdaterService::new(&root, None).unwrap();
        // Direct unit check of the result gating helpers without network.
        assert_eq!(svc.current_version(), env!("CARGO_PKG_VERSION"));
        assert!(safe_local_file_name("Spyglass.Launcher_0.2.0_x64-setup.exe").is_ok());
        assert!(svc.run_downloaded_installer().is_err());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn sanitizes_release_notes_and_text() {
        assert_eq!("hello", sanitize_text(" he\u{0000}llo\u{0007} ", 20));
        assert_eq!("a\nb\tc", sanitize_multiline("a\nb\tc\u{0007}"));
        assert!(!sanitize_multiline(&"x".repeat(MAX_RELEASE_NOTES_CHARS + 100)).contains('\u{0007}'));
        assert_eq!(MAX_RELEASE_NOTES_CHARS, sanitize_multiline(&"x".repeat(MAX_RELEASE_NOTES_CHARS + 100)).chars().count());
    }

    #[test]
    #[ignore]
    fn live_check_reaches_published_release() {
        let root = temp_root("live");
        let svc = UpdaterService::new(&root, None).unwrap();
        let result = svc.check_latest().expect("network update check should succeed");
        println!("live update check: latest={} prerelease={} available={} asset={:?}",
            result.latest_version, result.is_prerelease, result.update_available, result.asset);
        assert!(!result.latest_version.is_empty());
        assert_eq!(env!("CARGO_PKG_VERSION"), result.current_version);
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    #[ignore]
    fn live_download_verifies_published_installer_and_rejects_tampered_digest() {
        let root = temp_root("live-download");
        let svc = UpdaterService::new(&root, None).unwrap();
        let check = svc.check_latest().expect("network update check should succeed");
        let asset = check.asset.expect("published release should expose a Windows asset");
        let result = svc
            .download_asset(&check.latest_version, &check.release_url, &asset, &mut |_| {})
            .expect("published installer should download and pass SHA-256 verification");
        let path = root.join("updates").join(&result.file_name);
        assert_eq!(asset.size_bytes, result.size_bytes);
        assert_eq!(asset.size_bytes, fs::metadata(&path).unwrap().len());
        assert_eq!(asset.sha256, result.sha256);
        assert!(path.is_file());

        // A wrong digest must fail and leave no committed installer behind.
        let mut bad = asset.clone();
        bad.sha256 = "0".repeat(64);
        let failed = svc.download_asset(&check.latest_version, &check.release_url, &bad, &mut |_| {});
        assert!(failed.is_err());
        let leftovers: Vec<_> = fs::read_dir(root.join("updates"))
            .unwrap()
            .filter_map(Result::ok)
            .filter(|entry| entry.file_name().to_string_lossy().contains(".part-"))
            .collect();
        assert!(leftovers.is_empty(), "temporary updates must be cleaned up");
        let _ = fs::remove_dir_all(&root);
    }
}
