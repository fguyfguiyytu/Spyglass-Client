//! Real Minecraft 1.8.9 + Forge 11.15.1.2318 installer.
//!
//! Every vanilla library/client/asset is downloaded through `DownloadManager`,
//! which verifies SHA-1 and commits atomically. Forge libraries are installed
//! by the official Forge installer loaded through a tiny headless Java 8 bridge
//! (the official JAR's own checksum checks apply); the two legacy client
//! runtime libraries not fetched by that installer are downloaded and verified
//! by our SHA-1 downloader. A completion marker is written only after all
//! steps and verification succeed.

use crate::models::install::{InstallJobSnapshot, InstallState};
use crate::models::versions::GameInstance;
use crate::services::download::verifier::{compute_bytes_hash, compute_file_hash, verify_file, HashAlgorithm};
use crate::services::download::{DownloadManager, DownloadRequest, DownloadSnapshot, DownloadState};
use crate::services::settings_service::SettingsService;
use crate::services::versions_service::{parse_forge_maven, VersionsService, VERSION_MANIFEST_URL};
use crate::utils::time::unix_time_ms;
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};
use std::fs::{self, File, OpenOptions};
use std::io::{Read, Write};
use std::path::{Component, Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};
use zip::ZipArchive;

const BRIDGE_CLASS: &[u8] = include_bytes!("../../resources/ForgeHeadless.class");
const INSTALL_BATCH_SIZE: usize = 48;
const TASK_TIMEOUT_SECONDS: u64 = 300;
const FORGE_TIMEOUT_SECONDS: u64 = 600;
const FORGE_METADATA_URL: &str = "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml";
const LIBRARIES_BASE: &str = "https://libraries.minecraft.net/";
const ASSETS_BASE: &str = "https://resources.download.minecraft.net/";

type InstallListener = Arc<dyn Fn(&InstallJobSnapshot) + Send + Sync>;

#[derive(Clone)]
struct PlannedFile {
    label: String,
    url: String,
    relative_path: String,
    sha1: String,
    cache: bool,
}

struct CacheStore {
    root: PathBuf,
    downloads: DownloadManager,
    relative_prefix: Option<String>,
}

impl CacheStore {
    fn relative_path(&self, path: &str) -> String {
        match &self.relative_prefix {
            Some(prefix) => format!("{}/{}", prefix, path),
            None => path.to_string(),
        }
    }

    fn disk_path(&self, relative_path: &str) -> PathBuf {
        self.root.join(path_from_slash(relative_path))
    }

    fn enqueue(&self, mut request: DownloadRequest) -> Result<DownloadSnapshot, String> {
        request.relative_path = self.relative_path(&request.relative_path);
        self.downloads.enqueue(request)
    }

    fn wait_for(&self, id: &str, timeout: Duration) -> Result<DownloadSnapshot, String> {
        self.downloads.wait_for(id, timeout)
    }
}

#[derive(Clone)]
struct NativeJar {
    relative_path: String,
    exclude: Vec<String>,
}

struct InstallInner {
    versions: Arc<VersionsService>,
    settings: Arc<SettingsService>,
    downloads: DownloadManager,
    data_root: PathBuf,
    jobs: Mutex<HashMap<String, InstallJobSnapshot>>,
    running: Mutex<HashSet<String>>,
    listener: Mutex<Option<InstallListener>>,
}

#[derive(Clone)]
pub struct InstallerService {
    inner: Arc<InstallInner>,
}

impl InstallerService {
    pub fn new(
        versions: Arc<VersionsService>,
        settings: Arc<SettingsService>,
        downloads: DownloadManager,
        data_root: &Path,
    ) -> Result<Self, String> {
        fs::create_dir_all(data_root).map_err(|_| "无法创建启动器数据目录".to_string())?;
        let canonical = fs::canonicalize(data_root).map_err(|_| "无法解析启动器数据目录".to_string())?;
        Ok(Self {
            inner: Arc::new(InstallInner {
                versions,
                settings,
                downloads,
                data_root: canonical,
                jobs: Mutex::new(HashMap::new()),
                running: Mutex::new(HashSet::new()),
                listener: Mutex::new(None),
            }),
        })
    }

    pub fn set_listener(&self, listener: InstallListener) {
        if let Ok(mut slot) = self.inner.listener.lock() {
            *slot = Some(listener);
        }
    }

    pub fn list_jobs(&self) -> Vec<InstallJobSnapshot> {
        let jobs = lock(&self.inner.jobs);
        let mut list: Vec<InstallJobSnapshot> = jobs.values().cloned().collect();
        list.sort_by(|a, b| b.started_at.cmp(&a.started_at));
        list
    }

    pub fn get_job(&self, instance_id: &str) -> Option<InstallJobSnapshot> {
        lock(&self.inner.jobs).get(instance_id).cloned()
    }

    pub fn start_install(&self, instance_id: &str) -> Result<InstallJobSnapshot, String> {
        let instance = self.inner.versions.get_instance(instance_id)?;
        if instance.install_state == "installed" {
            return Err("该实例已经安装完成，无需重复安装".to_string());
        }
        if instance.minecraft_version != "1.8.9" || instance.loader != "forge" {
            return Err("当前安装器仅支持 Minecraft 1.8.9 + Forge".to_string());
        }
        {
            let mut running = lock(&self.inner.running);
            if !running.insert(instance.id.clone()) {
                return Err("该实例已有安装任务正在进行，请等待完成".to_string());
            }
        }
        let log_path = Path::new(&instance.directory).join("logs").join("install.log");
        let snapshot = InstallJobSnapshot {
            instance_id: instance.id.clone(),
            instance_name: instance.name.clone(),
            state: InstallState::Running,
            stage: "preparing".to_string(),
            message: "准备安装 Minecraft 1.8.9 与 Forge…".to_string(),
            completed_tasks: 0,
            total_tasks: 0,
            percent: 0,
            started_at: unix_time_ms(),
            finished_at: None,
            error: None,
            log_path: log_path.to_string_lossy().replace('\\', "/"),
        };
        {
            lock(&self.inner.jobs).insert(instance.id.clone(), snapshot.clone());
        }
        emit(&self.inner, &snapshot);
        let inner = Arc::clone(&self.inner);
        let job_instance = instance.clone();
        let job_log = log_path.clone();
        let spawn = thread::Builder::new()
            .name("spyglass-installer".to_string())
            .spawn(move || run_install(&inner, job_instance, job_log));
        if spawn.is_err() {
            lock(&self.inner.running).remove(&instance.id);
            fail(&self.inner, &instance.id, "无法创建安装工作线程".to_string(), &snapshot.log_path);
            return Err("无法创建安装工作线程".to_string());
        }
        Ok(snapshot)
    }
}

fn lock<T>(mutex: &Mutex<T>) -> std::sync::MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn emit(inner: &InstallInner, snapshot: &InstallJobSnapshot) {
    let listener = lock(&inner.listener).clone();
    if let Some(listener) = listener {
        listener(snapshot);
    }
}

fn update_job<F: FnOnce(&mut InstallJobSnapshot)>(
    inner: &InstallInner,
    instance_id: &str,
    change: F,
) -> Option<InstallJobSnapshot> {
    let snapshot = {
        let mut jobs = lock(&inner.jobs);
        let job = jobs.get_mut(instance_id)?;
        change(job);
        job.clone()
    };
    emit(inner, &snapshot);
    Some(snapshot)
}

fn set_stage(inner: &InstallInner, instance_id: &str, stage: &str, message: impl Into<String>, percent: u8) {
    let message = message.into();
    append_log_for(inner, instance_id, &format!("[{}] {} ({}%)", stage, message, percent));
    update_job(inner, instance_id, |job| {
        job.state = InstallState::Running;
        job.stage = stage.to_string();
        job.message = message;
        job.percent = percent.min(99);
        job.error = None;
    });
}

fn append_log_for(inner: &InstallInner, instance_id: &str, message: &str) {
    let path = lock(&inner.jobs).get(instance_id).map(|job| job.log_path.clone());
    if let Some(path) = path {
        append_log(Path::new(&path), message);
    }
}

fn append_log(path: &Path, message: &str) {
    if let Some(parent) = path.parent() {
        let _ = fs::create_dir_all(parent);
    }
    if let Ok(mut file) = OpenOptions::new().create(true).append(true).open(path) {
        let _ = writeln!(file, "{} {}", unix_time_ms(), message);
    }
}

fn fail(inner: &InstallInner, instance_id: &str, message: String, log_path: &str) {
    append_log(Path::new(log_path), &format!("[failed] {}", message));
    let _ = update_job(inner, instance_id, |job| {
        job.state = InstallState::Failed;
        job.error = Some(message.clone());
        job.finished_at = Some(unix_time_ms());
        job.stage = "failed".to_string();
        job.message = "安装失败，详见错误信息与日志".to_string();
    });
    lock(&inner.running).remove(instance_id);
}

fn run_install(inner: &InstallInner, instance: GameInstance, log_path: PathBuf) {
    let id = instance.id.clone();
    if let Some(parent) = log_path.parent() {
        let _ = fs::create_dir_all(parent);
    }
    match install_inner(inner, &instance, &log_path) {
        Ok((forge_version_id, base_file_count)) => {
            let marker = Path::new(&instance.directory).join(".spyglass-installed");
            let contents = json!({
                "minecraft": "1.8.9",
                "forge": instance.loader_version,
                "forgeVersionId": forge_version_id,
                "verifiedFiles": base_file_count,
                "installedAt": unix_time_ms()
            });
            if let Err(error) = fs::write(&marker, serde_json::to_string_pretty(&contents).unwrap_or_default()) {
                fail(inner, &id, format!("无法写入安装完成标记: {}", error.kind()), &log_path.to_string_lossy());
                return;
            }
            append_log(&log_path, "[complete] Minecraft 1.8.9 + Forge installation completed");
            let _ = update_job(inner, &id, |job| {
                job.state = InstallState::Completed;
                job.stage = "complete".to_string();
                job.message = format!("Minecraft 1.8.9 + Forge {} 安装并校验完成", instance.loader_version);
                job.percent = 100;
                job.finished_at = Some(unix_time_ms());
                job.error = None;
            });
            lock(&inner.running).remove(&id);
        }
        Err(error) => fail(inner, &id, error, &log_path.to_string_lossy()),
    }
}

fn install_inner(
    inner: &InstallInner,
    instance: &GameInstance,
    log_path: &Path,
) -> Result<(String, usize), String> {
    let id = instance.id.as_str();
    set_stage(inner, id, "preparing", "检查 Java 8 与官方安装清单…", 1);
    let java_path = inner
        .settings
        .detect_java()
        .selected_path
        .ok_or_else(|| "未检测到兼容 Minecraft 1.8.9 的 Java 8，请先在 Settings 中指定 Java 8".to_string())?;
    let instance_dir = validated_instance_dir(inner, instance)?;
    fs::create_dir_all(&instance_dir).map_err(|_| "无法创建实例目录".to_string())?;
    let prefix = format!("instances/{}", id);
    let view = inner.settings.load_view();
    let cache_root = view
        .settings
        .cache_directory
        .as_deref()
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from(&view.default_cache_directory));
    fs::create_dir_all(&cache_root).map_err(|_| "无法创建资源缓存目录".to_string())?;
    let cache_root = fs::canonicalize(&cache_root).map_err(|_| "无法解析资源缓存目录".to_string())?;
    let cache_relative = cache_root
        .strip_prefix(&inner.data_root)
        .ok()
        .and_then(|relative| relative.to_str())
        .map(|relative| relative.replace('\\', "/"))
        .filter(|relative| !relative.is_empty());
    let cache_downloads = if cache_relative.is_some() {
        inner.downloads.clone()
    } else {
        DownloadManager::new(&cache_root)?
    };
    let cache = CacheStore { root: cache_root.clone(), downloads: cache_downloads, relative_prefix: cache_relative };
    append_log(log_path, &format!("[cache] using resource cache {}", plain_path(&cache_root)));

    // 1. Resolve official Minecraft 1.8.9 version JSON.
    let manifest_text = http_get_text(VERSION_MANIFEST_URL)?;
    let manifest: Value = serde_json::from_str(&manifest_text).map_err(|_| "Mojang 版本清单不是有效 JSON".to_string())?;
    let version_url = manifest
        .get("versions")
        .and_then(Value::as_array)
        .and_then(|versions| {
            versions.iter().find(|version| version.get("id").and_then(Value::as_str) == Some("1.8.9"))
        })
        .and_then(|version| version.get("url"))
        .and_then(Value::as_str)
        .ok_or_else(|| "Mojang 官方版本清单中没有 Minecraft 1.8.9".to_string())?
        .to_string();
    if !version_url.starts_with("https://piston-meta.mojang.com/") && !version_url.starts_with("https://launchermeta.mojang.com/") {
        return Err("Minecraft 版本元数据 URL 来源无效".to_string());
    }
    let version_text = http_get_text(&version_url)?;
    let version_json: Value = serde_json::from_str(&version_text).map_err(|_| "Minecraft 1.8.9 版本 JSON 无效".to_string())?;
    if version_json.get("id").and_then(Value::as_str) != Some("1.8.9") {
        return Err("官方版本 JSON 的 ID 不是 1.8.9".to_string());
    }
    let versions_dir = instance_dir.join("versions").join("1.8.9");
    fs::create_dir_all(&versions_dir).map_err(|_| "无法创建版本目录".to_string())?;
    fs::write(versions_dir.join("1.8.9.json"), version_text.as_bytes())
        .map_err(|_| "无法保存 1.8.9.json".to_string())?;

    // 2. Verify and persist the official asset index.
    let asset_index_id = version_json
        .pointer("/assetIndex/id").and_then(Value::as_str)
        .filter(|value| safe_asset_id(value))
        .ok_or_else(|| "版本 JSON 缺少有效 assetIndex.id".to_string())?
        .to_string();
    let asset_index_url = version_json.pointer("/assetIndex/url").and_then(Value::as_str).ok_or_else(|| "缺少资产索引 URL".to_string())?;
    let asset_index_sha1 = version_json.pointer("/assetIndex/sha1").and_then(Value::as_str).ok_or_else(|| "缺少资产索引 SHA-1".to_string())?;
    let asset_index_text = http_get_text(asset_index_url)?;
    if compute_bytes_hash(asset_index_text.as_bytes(), HashAlgorithm::Sha1) != asset_index_sha1.to_ascii_lowercase() {
        return Err("官方资产索引 SHA-1 校验失败".to_string());
    }
    let asset_index_json: Value = serde_json::from_str(&asset_index_text).map_err(|_| "资产索引不是有效 JSON".to_string())?;
    let indexes_dir = cache_root.join("indexes");
    fs::create_dir_all(&indexes_dir).map_err(|_| "无法创建资产索引目录".to_string())?;
    fs::write(indexes_dir.join(format!("{}.json", asset_index_id)), asset_index_text.as_bytes())
        .map_err(|_| "无法保存资产索引".to_string())?;

    // 3. Build the verified download plan.
    let mut planned: Vec<PlannedFile> = Vec::new();
    let mut seen_paths: HashMap<String, String> = HashMap::new();
    let mut add_file = |label: String, url: String, relative: String, sha1: String, cache: bool| -> Result<(), String> {
        if !HashAlgorithm::Sha1.is_valid_hex(&sha1.to_ascii_lowercase()) {
            return Err(format!("官方元数据缺少有效 SHA-1: {}", label));
        }
        if !relative_inside_instance(&relative) {
            return Err(format!("官方元数据包含不安全的库路径: {}", relative));
        }
        if let Some(existing) = seen_paths.get(&relative) {
            if existing != &sha1.to_ascii_lowercase() {
                return Err(format!("同一路径存在冲突的校验哈希: {}", relative));
            }
            return Ok(());
        }
        seen_paths.insert(relative.clone(), sha1.to_ascii_lowercase());
        planned.push(PlannedFile { label, url, relative_path: relative, sha1: sha1.to_ascii_lowercase(), cache });
        Ok(())
    };

    let client_url = version_json.pointer("/downloads/client/url").and_then(Value::as_str).ok_or_else(|| "缺少 Minecraft 客户端下载 URL".to_string())?;
    let client_sha1 = version_json.pointer("/downloads/client/sha1").and_then(Value::as_str).ok_or_else(|| "缺少 Minecraft 客户端 SHA-1".to_string())?;
    add_file("Minecraft 1.8.9 客户端".to_string(), client_url.to_string(), "versions/1.8.9/1.8.9.jar".to_string(), client_sha1.to_string(), false)?;

    let (library_files, native_jars) = plan_libraries(&version_json)?;
    for file in library_files {
        add_file(file.label, file.url, file.relative_path, file.sha1, false)?;
    }

    let objects = asset_index_json.get("objects").and_then(Value::as_object).ok_or_else(|| "资产索引缺少 objects".to_string())?;
    let mut seen_assets = HashSet::new();
    for (name, object) in objects {
        let hash = object.get("hash").and_then(Value::as_str).ok_or_else(|| format!("资产 {} 缺少 hash", name))?.to_ascii_lowercase();
        if !HashAlgorithm::Sha1.is_valid_hex(&hash) {
            return Err(format!("资产 {} 的 hash 无效", name));
        }
        if let Some(size) = object.get("size").and_then(Value::as_u64) {
            if size > 512 * 1024 * 1024 {
                return Err(format!("资产 {} 大小异常", name));
            }
        }
        if seen_assets.insert(hash.clone()) {
            let prefix2 = &hash[..2];
            add_file(
                format!("资产 {}", name),
                format!("{}{}/{}", ASSETS_BASE, prefix2, hash),
                format!("assets/objects/{}/{}", prefix2, hash),
                hash,
                true,
            )?;
        }
    }

    let total = planned.len();
    append_log(log_path, &format!("[plan] {} official files to download and verify", total));
    update_job(inner, id, |job| {
        job.total_tasks = total as u32;
        job.completed_tasks = 0;
        job.stage = "downloading_minecraft".to_string();
    });

    // 4. Download with verified SHA-1 in bounded batches.
    let mut completed = 0usize;
    let mut index = 0usize;
    while index < total {
        let end = (index + INSTALL_BATCH_SIZE).min(total);
        let mut batch_ids: Vec<(String, String, bool)> = Vec::new();
        let mut first_error: Option<String> = None;
        for file in &planned[index..end] {
            let request = DownloadRequest {
                label: file.label.clone(),
                url: file.url.clone(),
                relative_path: if file.cache { file.relative_path.clone() } else { format!("{}/{}", prefix, file.relative_path) },
                expected_sha256: None,
                expected_sha1: Some(file.sha1.clone()),
            };
            let enqueued = if file.cache { cache.enqueue(request) } else { inner.downloads.enqueue(request) };
            match enqueued {
                Ok(snapshot) => batch_ids.push((snapshot.id, file.label.clone(), file.cache)),
                Err(error) => {
                    if first_error.is_none() {
                        first_error = Some(format!("无法加入下载队列 [{}]: {}", file.label, error));
                    }
                    break;
                }
            }
        }
        for (task_id, label, from_cache) in batch_ids {
            let result = if from_cache {
                cache.wait_for(&task_id, Duration::from_secs(TASK_TIMEOUT_SECONDS))
            } else {
                inner.downloads.wait_for(&task_id, Duration::from_secs(TASK_TIMEOUT_SECONDS))
            };
            match result {
                Ok(snapshot) if snapshot.state == DownloadState::Completed => {
                    completed += 1;
                    let percent = (2 + (completed * 63 / total.max(1))) as u8;
                    update_job(inner, id, |job| {
                        job.completed_tasks = completed as u32;
                        job.total_tasks = total as u32;
                        job.percent = percent.min(65);
                        job.stage = "downloading_minecraft".to_string();
                        job.message = format!("正在下载并校验 Minecraft 1.8.9 文件 ({}/{})", completed, total);
                    });
                }
                Ok(snapshot) => {
                    if first_error.is_none() {
                        first_error = Some(format!("下载校验失败 [{}]: {}", label, snapshot.error.unwrap_or_else(|| "未知错误".to_string())));
                    }
                }
                Err(error) => {
                    if first_error.is_none() {
                        first_error = Some(format!("下载等待失败 [{}]: {}", label, error));
                    }
                }
            }
        }
        if let Some(error) = first_error {
            return Err(error);
        }
        index = end;
    }

    // 5. Extract Windows natives from verified native JARs.
    set_stage(inner, id, "extracting_natives", "解压 LWJGL/JInput 原生库…", 67);
    let natives_dir = versions_dir.join("natives");
    if natives_dir.exists() {
        fs::remove_dir_all(&natives_dir).map_err(|_| "无法清理旧的 natives 目录".to_string())?;
    }
    fs::create_dir_all(&natives_dir).map_err(|_| "无法创建 natives 目录".to_string())?;
    for native_jar in &native_jars {
        let jar_path = instance_dir.join(path_from_slash(&native_jar.relative_path));
        extract_natives(&jar_path, &natives_dir, &native_jar.exclude)?;
    }
    append_log(log_path, "[natives] extracted native libraries");

    // 6. Run official Forge installer through the headless Java 8 bridge.
    set_stage(inner, id, "install_forge", format!("运行官方 Forge {} 安装器…", instance.loader_version), 72);
    let forge_version_id = install_forge(inner, instance, &instance_dir, &java_path, log_path, &prefix, &cache)?;
    set_stage(inner, id, "verifying", "校验已安装的 Minecraft 与 Forge 文件…", 96);
    verify_installation(&instance_dir, &cache.root, &version_json, &planned)?;
    append_log(log_path, "[verify] base Minecraft files, resource cache and Forge libraries verified");
    Ok((forge_version_id, completed))
}

fn validated_instance_dir(inner: &InstallInner, instance: &GameInstance) -> Result<PathBuf, String> {
    if instance.id.is_empty()
        || instance.id.len() > 64
        || !instance.id.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-')
    {
        return Err("实例 ID 无效".to_string());
    }
    let root = fs::canonicalize(inner.data_root.join("instances")).map_err(|_| "无法解析实例根目录".to_string())?;
    let directory = fs::canonicalize(&instance.directory).map_err(|_| "实例目录不存在".to_string())?;
    if !directory.starts_with(&root) || directory == root {
        return Err("实例目录超出受管根目录".to_string());
    }
    Ok(directory)
}

fn plan_libraries(version_json: &Value) -> Result<(Vec<PlannedFile>, Vec<NativeJar>), String> {
    let libraries = version_json.get("libraries").and_then(Value::as_array).ok_or_else(|| "版本 JSON 缺少 libraries".to_string())?;
    let mut files = Vec::new();
    let mut natives = Vec::new();
    for library in libraries {
        if !library_allowed_on_windows(library) {
            continue;
        }
        let name = library.get("name").and_then(Value::as_str).unwrap_or("library");
        if let Some(artifact) = library.pointer("/downloads/artifact") {
            if let (Some(url), Some(path), Some(sha1)) = (
                artifact.get("url").and_then(Value::as_str).filter(|text| !text.is_empty()),
                artifact.get("path").and_then(Value::as_str).filter(|text| !text.is_empty()),
                artifact.get("sha1").and_then(Value::as_str).filter(|text| !text.is_empty()),
            ) {
                if relative_inside_instance(path) {
                    files.push(PlannedFile {
                        label: format!("库 {}", name),
                        url: url.to_string(),
                        relative_path: format!("libraries/{}", path),
                        sha1: sha1.to_string(),
                        cache: false,
                    });
                }
            }
        }
        if let Some(template) = library.pointer("/natives/windows").and_then(Value::as_str) {
            let classifier_key = template.replace("${arch}", "64");
            if let Some(classifier) = library.get("downloads").and_then(|d| d.get("classifiers")).and_then(|c| c.get(&classifier_key)) {
                if let (Some(url), Some(path), Some(sha1)) = (
                    classifier.get("url").and_then(Value::as_str).filter(|text| !text.is_empty()),
                    classifier.get("path").and_then(Value::as_str).filter(|text| !text.is_empty()),
                    classifier.get("sha1").and_then(Value::as_str).filter(|text| !text.is_empty()),
                ) {
                    if relative_inside_instance(path) {
                        files.push(PlannedFile {
                            label: format!("原生库 {}", name),
                            url: url.to_string(),
                            relative_path: format!("libraries/{}", path),
                            sha1: sha1.to_string(),
                            cache: false,
                        });
                        let exclude = library.pointer("/extract/exclude").and_then(Value::as_array)
                            .map(|items| items.iter().filter_map(Value::as_str).map(str::to_string).collect())
                            .unwrap_or_default();
                        natives.push(NativeJar { relative_path: format!("libraries/{}", path), exclude });
                    }
                }
            }
        }
    }
    Ok((files, natives))
}

pub(crate) fn library_allowed_on_windows(library: &Value) -> bool {
    let rules = match library.get("rules") {
        None => return true,
        Some(Value::Null) => return true,
        Some(rules) => rules,
    };
    let mut allowed = false;
    let mut apply = |rule: &Value| {
        if !rule_matches_windows(rule) {
            return;
        }
        match rule.get("action").and_then(Value::as_str) {
            Some("allow") => allowed = true,
            Some("disallow") => allowed = false,
            _ => {}
        }
    };
    match rules {
        Value::Array(items) => {
            for rule in items {
                apply(rule);
            }
        }
        Value::Object(_) => apply(rules),
        _ => {}
    }
    allowed
}

fn rule_matches_windows(rule: &Value) -> bool {
    if let Some(os) = rule.get("os").and_then(Value::as_object) {
        if let Some(name) = os.get("name").and_then(Value::as_str) {
            if name != "windows" {
                return false;
            }
        }
    }
    if rule.get("features").is_some() {
        return false;
    }
    true
}

fn relative_inside_instance(path: &str) -> bool {
    if path.is_empty() || path.len() > 400 || path.starts_with('/') || path.starts_with('\\') || path.contains(':') || path.contains('\\') {
        return false;
    }
    Path::new(path).components().all(|component| matches!(component, Component::Normal(_)))
}

fn safe_asset_id(value: &str) -> bool {
    !value.is_empty() && value.len() <= 32 && value.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-' || b == b'_')
}

fn path_from_slash(relative: &str) -> PathBuf {
    relative.split('/').fold(PathBuf::new(), |path, part| path.join(part))
}

/// Removes the Windows verbatim `\\?\` prefix; Java 8 does not understand it in
/// classpath or command-line path arguments.
pub(crate) fn plain_path(path: &Path) -> String {
    let text = path.to_string_lossy();
    text.strip_prefix(r"\\?\").unwrap_or(&text).to_string()
}

fn http_get_text(url: &str) -> Result<String, String> {
    let agent = ureq::AgentBuilder::new()
        .timeout_connect(Duration::from_secs(10))
        .timeout_read(Duration::from_secs(30))
        .redirects(0)
        .user_agent("SpyglassLauncher/0.1.0")
        .build();
    match agent.get(url).call() {
        Ok(response) if response.status() == 200 => {
            let mut text = String::new();
            response.into_reader().take(8 * 1024 * 1024).read_to_string(&mut text).map_err(|_| "读取官方元数据失败".to_string())?;
            Ok(text)
        }
        Ok(response) => Err(format!("官方元数据返回意外状态 HTTP {}", response.status())),
        Err(ureq::Error::Status(code, _)) => Err(format!("获取官方元数据失败 (HTTP {})", code)),
        Err(ureq::Error::Transport(transport)) => Err(format!("获取官方元数据网络错误 ({:?})", transport.kind())),
    }
}

fn fetch_sha1(url: &str) -> Result<String, String> {
    let text = http_get_text(url)?;
    let token = text.split_whitespace().next().unwrap_or("").trim().to_ascii_lowercase();
    if !HashAlgorithm::Sha1.is_valid_hex(&token) {
        return Err("官方 SHA-1 文件格式无效".to_string());
    }
    Ok(token)
}

fn install_forge(
    inner: &InstallInner,
    instance: &GameInstance,
    instance_dir: &Path,
    java_path: &str,
    log_path: &Path,
    prefix: &str,
    cache: &CacheStore,
) -> Result<String, String> {
    let metadata = http_get_text(FORGE_METADATA_URL)?;
    let versions = parse_forge_maven(&metadata, "1.8.9");
    let matched = versions
        .iter()
        .find(|version| version.forge_version == instance.loader_version)
        .ok_or_else(|| format!("Forge 官方 Maven 元数据中找不到 1.8.9 的 {} 构建", instance.loader_version))?;
    let full = matched.full_version.clone();
    let installer_url = format!("https://maven.minecraftforge.net/net/minecraftforge/forge/{}/forge-{}-installer.jar", full, full);
    let installer_sha1 = fetch_sha1(&format!("{}.sha1", installer_url))?;
    let installer_relative = format!("forge/{}/forge-{}-installer.jar", full, full);
    let snapshot = cache.enqueue(DownloadRequest {
        label: format!("Forge {} 官方安装器", full),
        url: installer_url,
        relative_path: installer_relative.clone(),
        expected_sha256: None,
        expected_sha1: Some(installer_sha1),
    })?;
    let completed = cache.wait_for(&snapshot.id, Duration::from_secs(TASK_TIMEOUT_SECONDS))?;
    if completed.state != DownloadState::Completed {
        return Err(format!("Forge 安装器下载失败: {}", completed.error.unwrap_or_else(|| "未知错误".to_string())));
    }
    let installer_jar = cache.disk_path(&installer_relative);
    append_log(log_path, "[forge] official installer downloaded and SHA-1 verified");

    let profiles = instance_dir.join("launcher_profiles.json");
    if !profiles.exists() {
        let minimal = json!({
            "profiles": {"spyglass": {"name": "Spyglass", "lastVersionId": "1.8.9"}},
            "selectedProfile": "spyglass",
            "clientToken": ""
        });
        fs::write(&profiles, serde_json::to_vec_pretty(&minimal).unwrap_or_default())
            .map_err(|_| "无法创建 Forge 安装器需要的 launcher_profiles.json".to_string())?;
    }
    let bridge_dir = cache.root.join("installer-bridge");
    fs::create_dir_all(&bridge_dir).map_err(|_| "无法创建 Forge 桥接目录".to_string())?;
    fs::write(bridge_dir.join("ForgeHeadless.class"), BRIDGE_CLASS).map_err(|_| "无法写入 Forge 桥接类".to_string())?;

    let classpath = format!(
        "{}{}{}",
        plain_path(&bridge_dir),
        if cfg!(windows) { ";" } else { ":" },
        plain_path(&installer_jar)
    );
    let mut command = Command::new(java_path);
    command
        .arg("-Djava.awt.headless=true")
        .arg("-cp")
        .arg(classpath)
        .arg("ForgeHeadless")
        .arg(plain_path(instance_dir))
        .stdin(Stdio::null());
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        command.creation_flags(CREATE_NO_WINDOW);
    }
    let log_file = OpenOptions::new().create(true).append(true).open(log_path).map_err(|_| "无法打开安装日志".to_string())?;
    let log_err = log_file.try_clone().map_err(|_| "无法打开安装日志".to_string())?;
    command.stdout(Stdio::from(log_file)).stderr(Stdio::from(log_err));
    let mut child = command.spawn().map_err(|_| "无法启动官方 Forge 安装器（Java 8 不可执行）".to_string())?;
    let deadline = Instant::now() + Duration::from_secs(FORGE_TIMEOUT_SECONDS);
    let status = loop {
        match child.try_wait() {
            Ok(Some(status)) => break status,
            Ok(None) => {
                if Instant::now() >= deadline {
                    let _ = child.kill();
                    return Err("官方 Forge 安装器执行超时".to_string());
                }
                thread::sleep(Duration::from_millis(150));
            }
            Err(_) => return Err("无法监控官方 Forge 安装器进程".to_string()),
        }
    };
    if !status.success() {
        return Err(format!("官方 Forge 安装器失败，退出码 {:?}，详见安装日志", status.code()));
    }
    let versions_dir = instance_dir.join("versions");
    let mut forge_version_id: Option<String> = None;
    if let Ok(entries) = fs::read_dir(&versions_dir) {
        for entry in entries.filter_map(Result::ok) {
            let name = entry.file_name().to_string_lossy().to_string();
            if name == "1.8.9" || !name.starts_with("1.8.9-forge") || !entry.path().is_dir() {
                continue;
            }
            let json_path = entry.path().join(format!("{}.json", name));
            if let Ok(text) = fs::read_to_string(&json_path) {
                if let Ok(value) = serde_json::from_str::<Value>(&text) {
                    if value.get("inheritsFrom").and_then(Value::as_str) == Some("1.8.9") {
                        forge_version_id = Some(name);
                        break;
                    }
                }
            }
        }
    }
    let forge_version_id = forge_version_id.ok_or_else(|| "Forge 安装器未生成预期的版本 JSON".to_string())?;
    append_log(log_path, &format!("[forge] installed version {}", forge_version_id));

    // Ensure the two legacy client libraries that Forge's installer treats as server-side are present and verified.
    for name in ["net.minecraft:launchwrapper:1.12", "org.ow2.asm:asm-all:5.0.3"] {
        let maven_path = maven_path_from_name(name)?;
        let relative_lib = format!("libraries/{}", maven_path);
        let destination = instance_dir.join(path_from_slash(&relative_lib));
        let sha1 = fetch_sha1(&format!("{}{}.sha1", LIBRARIES_BASE, maven_path))?;
        let already_valid = destination.is_file() && verify_file(&destination, HashAlgorithm::Sha1, &sha1).is_ok();
        if !already_valid {
            let snapshot = inner.downloads.enqueue(DownloadRequest {
                label: format!("Forge 客户端运行库 {}", name),
                url: format!("{}{}", LIBRARIES_BASE, maven_path),
                relative_path: format!("{}/{}", prefix, relative_lib),
                expected_sha256: None,
                expected_sha1: Some(sha1),
            })?;
            let completed = inner.downloads.wait_for(&snapshot.id, Duration::from_secs(TASK_TIMEOUT_SECONDS))?;
            if completed.state != DownloadState::Completed {
                return Err(format!("Forge 客户端运行库下载校验失败 [{}]: {}", name, completed.error.unwrap_or_else(|| "未知错误".to_string())));
            }
        }
    }

    let generated_text = fs::read_to_string(versions_dir.join(&forge_version_id).join(format!("{}.json", forge_version_id)))
        .map_err(|_| "无法读取 Forge 生成的版本 JSON".to_string())?;
    let generated: Value = serde_json::from_str(&generated_text).map_err(|_| "Forge 版本 JSON 无效".to_string())?;
    let verified_forge = verify_forge_libraries(instance_dir, &generated, log_path)?;
    append_log(log_path, &format!("[verify] {} Forge libraries passed SHA-1 verification", verified_forge));
    Ok(forge_version_id)
}

fn forge_library_required(library: &Value, name: &str) -> bool {
    match library.get("clientreq").and_then(Value::as_bool) {
        Some(false) => false,
        Some(true) => true,
        None => {
            name.starts_with("net.minecraftforge:forge:")
                || name == "net.minecraft:launchwrapper:1.12"
                || name == "org.ow2.asm:asm-all:5.0.3"
        }
    }
}

fn forge_library_checksum(library: &Value) -> Option<String> {
    library
        .get("checksums")
        .and_then(Value::as_array)
        .and_then(|list| {
            list.iter()
                .filter_map(Value::as_str)
                .map(|value| value.trim().to_ascii_lowercase())
                .find(|value| value.len() == 40 && HashAlgorithm::Sha1.is_valid_hex(value))
        })
}

fn verify_forge_libraries(instance_dir: &Path, generated: &Value, log_path: &Path) -> Result<usize, String> {
    let libraries = generated
        .get("libraries")
        .and_then(Value::as_array)
        .ok_or_else(|| "Forge 版本 JSON 缺少 libraries".to_string())?;
    let mut verified = 0usize;
    for library in libraries {
        let Some(name) = library.get("name").and_then(Value::as_str) else {
            return Err("Forge 版本 JSON 库条目缺少名称".to_string());
        };
        if !forge_library_required(library, name) {
            continue;
        }
        let maven_path = maven_path_from_name(name)?;
        let destination = instance_dir.join("libraries").join(path_from_slash(&maven_path));
        if !destination.is_file() {
            return Err(format!("Forge 安装器未提供所需客户端库: {}", name));
        }
        let expected = match forge_library_checksum(library) {
            Some(checksum) => checksum,
            None => {
                let base = library
                    .get("url")
                    .and_then(Value::as_str)
                    .unwrap_or(LIBRARIES_BASE);
                if base != "https://maven.minecraftforge.net/" && base != LIBRARIES_BASE {
                    return Err(format!("Forge 库来源不在官方白名单: {}", name));
                }
                match fetch_sha1(&format!("{}{}.sha1", base, maven_path)) {
                    Ok(value) => value,
                    Err(_) => fetch_sha1(&format!("{}{}.sha1", LIBRARIES_BASE, maven_path))
                        .map_err(|_| format!("无法获取 Forge 库官方 SHA-1: {}", name))?,
                }
            }
        };
        if let Err(error) = verify_file(&destination, HashAlgorithm::Sha1, &expected) {
            append_log(log_path, &format!("[verify] Forge library failed: {} ({})", name, error));
            return Err(format!("Forge 库 SHA-1 校验失败: {}", name));
        }
        verified += 1;
    }
    Ok(verified)
}

pub(crate) fn maven_path_from_name(name: &str) -> Result<String, String> {
    let clean = name.split('@').next().unwrap_or(name);
    let parts: Vec<&str> = clean.split(':').collect();
    if parts.len() < 3 || parts.len() > 4 || parts.iter().any(|part| part.is_empty() || !part.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'_' || b == b'-')) {
        return Err(format!("无效的 Maven 库坐标: {}", name));
    }
    let group = parts[0].replace('.', "/");
    let artifact = parts[1];
    let version = parts[2];
    let classifier = if parts.len() == 4 { format!("-{}", parts[3]) } else { String::new() };
    Ok(format!("{}/{}/{}/{}-{}{}.jar", group, artifact, version, artifact, version, classifier))
}

fn extract_natives(jar_path: &Path, destination: &Path, exclude: &[String]) -> Result<(), String> {
    let file = File::open(jar_path).map_err(|_| "无法打开已下载的原生库 JAR".to_string())?;
    let mut archive = ZipArchive::new(file).map_err(|_| "原生库 JAR 无法读取".to_string())?;
    fs::create_dir_all(destination).map_err(|_| "无法创建 natives 目录".to_string())?;
    for index in 0..archive.len() {
        let mut entry = archive.by_index(index).map_err(|_| "读取原生库条目失败".to_string())?;
        let raw_name = entry.name().to_string();
        if entry.is_dir() || raw_name.is_empty() || raw_name.contains('/') || raw_name.contains('\\') || raw_name.contains(':') || raw_name.contains("..") {
            continue;
        }
        if exclude.iter().any(|prefix| raw_name.starts_with(prefix)) || raw_name.eq_ignore_ascii_case("MANIFEST.MF") {
            continue;
        }
        let out_path = destination.join(&raw_name);
        let mut out = File::create(&out_path).map_err(|_| "无法写入原生库文件".to_string())?;
        std::io::copy(&mut entry, &mut out).map_err(|_| "解压原生库失败".to_string())?;
    }
    Ok(())
}

fn verify_installation(instance_dir: &Path, cache_root: &Path, base_version: &Value, planned: &[PlannedFile]) -> Result<(), String> {
    // Base client and libraries were verified before atomic commit; verify their presence and re-check client hash.
    if !instance_dir.join("versions").join("1.8.9").join("1.8.9.jar").is_file() {
        return Err("Minecraft 客户端 JAR 缺失".to_string());
    }
    if let Some(expected) = base_version.pointer("/downloads/client/sha1").and_then(Value::as_str) {
        let actual = compute_file_hash(&instance_dir.join("versions").join("1.8.9").join("1.8.9.jar"), HashAlgorithm::Sha1)?;
        if actual != expected.to_ascii_lowercase() {
            return Err("Minecraft 客户端 JAR 哈希校验不一致".to_string());
        }
    }
    let natives_dir = instance_dir.join("versions").join("1.8.9").join("natives");
    let native_files = fs::read_dir(&natives_dir).map_err(|_| "natives 目录缺失".to_string())?.filter_map(Result::ok).count();
    if native_files == 0 {
        return Err("未解压出任何原生库文件".to_string());
    }
    let mut missing = Vec::new();
    for file in planned {
        let path = if file.cache {
            cache_root.join(path_from_slash(&file.relative_path))
        } else {
            instance_dir.join(path_from_slash(&file.relative_path))
        };
        if !path.is_file() {
            missing.push(file.relative_path.clone());
        } else if file.cache || file.relative_path.starts_with("libraries/") {
            if compute_file_hash(&path, HashAlgorithm::Sha1)? != file.sha1 {
                return Err(format!("已安装文件校验失败: {}", file.relative_path));
            }
        }
    }
    if let Some(first) = missing.first() {
        return Err(format!("安装后缺少文件: {}", first));
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-installer-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()))
    }

    #[test]
    fn verifies_forge_library_sha1_and_rejects_tampering() {
        let root = temp_root("forge-verify");
        let instance = root.join("instance");
        let lib = instance.join("libraries").join("a").join("b").join("1").join("b-1.jar");
        fs::create_dir_all(lib.parent().unwrap()).unwrap();
        fs::write(&lib, b"official-library-bytes").unwrap();
        let sha1 = compute_bytes_hash(b"official-library-bytes", HashAlgorithm::Sha1);
        let generated = serde_json::json!({
            "libraries": [
                {"name": "a:b:1", "clientreq": true, "checksums": [sha1, "0123456789abcdef0123456789abcdef"]},
                {"name": "skip:server:1", "clientreq": false, "checksums": ["ffffffffffffffffffffffffffffffffffffffff"]}
            ]
        });
        let log = root.join("install.log");
        assert_eq!(verify_forge_libraries(&instance, &generated, &log).unwrap(), 1);
        fs::write(&lib, b"tampered-library-bytes").unwrap();
        let error = verify_forge_libraries(&instance, &generated, &log).unwrap_err();
        assert!(error.contains("Forge 库 SHA-1 校验失败"));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn plans_windows_libraries_and_natives_with_rules() {
        let version = serde_json::json!({
            "libraries": [
                {"name": "a:lib:1", "downloads": {"artifact": {"path": "a/lib/1/lib-1.jar", "url": "https://libraries.minecraft.net/a/lib/1/lib-1.jar", "sha1": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}}},
                {"name": "osx:only:1", "rules": [{"action": "allow", "os": {"name": "osx"}}], "downloads": {"artifact": {"path": "osx/only/only-1.jar", "url": "https://libraries.minecraft.net/x.jar", "sha1": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}}},
                {"name": "n:native:1", "natives": {"windows": "natives-windows-${arch}"}, "extract": {"exclude": ["META-INF/"]}, "downloads": {"classifiers": {"natives-windows-64": {"path": "n/native/1/native-1-natives-windows-64.jar", "url": "https://libraries.minecraft.net/n.jar", "sha1": "cccccccccccccccccccccccccccccccccccccccc"}}}},
                {"name": "both:platform:1", "rules": [{"action": "allow"}, {"action": "disallow", "os": {"name": "osx"}}], "downloads": {"artifact": {"path": "both/platform/1/platform-1.jar", "url": "https://libraries.minecraft.net/b.jar", "sha1": "dddddddddddddddddddddddddddddddddddddddd"}}}
            ]
        });
        let (files, natives) = plan_libraries(&version).unwrap();
        assert_eq!(3, files.len());
        assert_eq!("libraries/a/lib/1/lib-1.jar", files[0].relative_path);
        assert_eq!("libraries/n/native/1/native-1-natives-windows-64.jar", files[1].relative_path);
        assert_eq!("libraries/both/platform/1/platform-1.jar", files[2].relative_path);
        assert_eq!(1, natives.len());
        assert_eq!("libraries/n/native/1/native-1-natives-windows-64.jar", natives[0].relative_path);
        assert_eq!(vec!["META-INF/".to_string()], natives[0].exclude);
    }

    #[test]
    fn rejects_unsafe_library_paths_and_builds_maven_paths() {
        assert!(!relative_inside_instance("a/../evil.jar"));
        assert!(!relative_inside_instance("../evil.jar"));
        assert!(!relative_inside_instance("a/../evil.jar"));
        assert!(!relative_inside_instance("C:\\evil.jar"));
        assert_eq!("net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar",
            maven_path_from_name("net.minecraft:launchwrapper:1.12").unwrap());
        assert_eq!("org/scala-lang/scala-library/2.11.1/scala-library-2.11.1.jar",
            maven_path_from_name("org.scala-lang:scala-library:2.11.1").unwrap());
        assert!(maven_path_from_name("broken").is_err());
    }

    #[test]
    fn extracts_only_simple_native_entries_and_honours_exclusions() {
        let root = temp_root("natives");
        fs::create_dir_all(&root).unwrap();
        let jar = root.join("native.jar");
        {
            let file = File::create(&jar).unwrap();
            let mut writer = zip::ZipWriter::new(file);
            let options = zip::write::FileOptions::default().compression_method(zip::CompressionMethod::Deflated);
            writer.start_file("lwjgl64.dll", options).unwrap();
            writer.write_all(b"native-dll").unwrap();
            writer.start_file("META-INF/MANIFEST.MF", options).unwrap();
            writer.write_all(b"manifest").unwrap();
            writer.start_file("../escape.dll", options).unwrap();
            writer.write_all(b"bad").unwrap();
            writer.finish().unwrap();
        }
        let out = root.join("natives");
        extract_natives(&jar, &out, &["META-INF/".to_string()]).unwrap();
        assert_eq!(b"native-dll", fs::read(out.join("lwjgl64.dll")).unwrap().as_slice());
        assert!(!out.join("MANIFEST.MF").exists());
        assert!(!root.join("escape.dll").exists());
        let _ = fs::remove_dir_all(&root);
    }
}
