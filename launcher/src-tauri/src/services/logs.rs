//! Launcher runtime log writer and read-only access to managed launcher,
//! installer, game and crash logs. All file access stays inside the managed
//! data root and never reads arbitrary frontend-supplied paths.

use crate::models::logs::{LogExportResult, LogFileEntry, LogReadResult};
use crate::services::versions_service::VersionsService;
use std::fs::{self, File, OpenOptions};
use std::io::{Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};

const MAX_LOG_FILE_BYTES: u64 = 2 * 1024 * 1024;
const MAX_TAIL_BYTES: u64 = 128 * 1024;
const MAX_MESSAGE_CHARS: usize = 2048;
const MAX_LISTED_FILES: usize = 60;
const MAX_EXPORT_FILE_BYTES: u64 = 64 * 1024 * 1024;
const MAX_EXPORT_TOTAL_BYTES: u64 = 256 * 1024 * 1024;

pub struct LauncherLog {
    logs_dir: PathBuf,
    file: PathBuf,
    write_lock: Mutex<()>,
}

impl LauncherLog {
    pub fn new(data_root: &Path) -> Result<Self, String> {
        let logs_dir = data_root.join("logs");
        if let Ok(metadata) = fs::symlink_metadata(&logs_dir) {
            if metadata.file_type().is_symlink() || !metadata.is_dir() {
                return Err("启动器日志目录不是安全目录".to_string());
            }
        } else {
            fs::create_dir_all(&logs_dir).map_err(|_| "无法创建启动器日志目录".to_string())?;
        }
        let canonical = fs::canonicalize(&logs_dir).map_err(|_| "无法解析启动器日志目录".to_string())?;
        let file = canonical.join("launcher.log");
        Ok(Self { logs_dir: canonical, file, write_lock: Mutex::new(()) })
    }

    pub fn logs_dir(&self) -> &Path {
        &self.logs_dir
    }

    pub fn info(&self, target: &str, message: impl AsRef<str>) {
        self.append("INFO", target, message.as_ref());
    }

    pub fn warn(&self, target: &str, message: impl AsRef<str>) {
        self.append("WARN", target, message.as_ref());
    }

    pub fn error(&self, target: &str, message: impl AsRef<str>) {
        self.append("ERROR", target, message.as_ref());
    }

    fn append(&self, level: &str, target: &str, message: &str) {
        let _guard = self.write_lock.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        // Rotate the runtime log once it grows beyond the cap. Keep one backup.
        if let Ok(metadata) = fs::metadata(&self.file) {
            if metadata.len() >= MAX_LOG_FILE_BYTES {
                let backup = self.logs_dir.join("launcher.log.1");
                let _ = fs::remove_file(&backup);
                let _ = fs::rename(&self.file, &backup);
            }
        }
        let safe_target: String = target
            .chars()
            .filter(|c| c.is_ascii_alphanumeric() || *c == '-' || *c == '_')
            .take(32)
            .collect();
        let mut safe_message = String::new();
        for character in message.chars() {
            if safe_message.chars().count() >= MAX_MESSAGE_CHARS {
                break;
            }
            if character == '\n' || character == '\r' || character == '\t' {
                safe_message.push(' ');
            } else if !character.is_control() {
                safe_message.push(character);
            }
        }
        let line = format!("[{}] [{}] [{}] {}\n", now_millis(), level, safe_target, safe_message.trim());
        if let Ok(mut file) = OpenOptions::new().create(true).append(true).open(&self.file) {
            let _ = file.write_all(line.as_bytes());
            let _ = file.flush();
        }
    }
}

pub struct LogsService {
    data_root: PathBuf,
    versions: Arc<VersionsService>,
    launcher_log: Arc<LauncherLog>,
}

struct LocatedLog {
    entry: LogFileEntry,
    path: PathBuf,
}

impl LogsService {
    pub fn new(
        data_root: &Path,
        versions: Arc<VersionsService>,
        launcher_log: Arc<LauncherLog>,
    ) -> Result<Self, String> {
        let canonical = fs::canonicalize(data_root).map_err(|_| "无法解析启动器数据目录".to_string())?;
        Ok(Self { data_root: canonical, versions, launcher_log })
    }

    pub fn list(&self) -> Vec<LogFileEntry> {
        self.discover().into_iter().map(|located| located.entry).collect()
    }

    pub fn read(&self, id: &str) -> Result<LogReadResult, String> {
        let located = self
            .discover()
            .into_iter()
            .find(|located| located.entry.id == id)
            .ok_or_else(|| "找不到该日志文件或无权读取".to_string())?;
        let (content, truncated) = read_tail(&located.path, MAX_TAIL_BYTES)?;
        Ok(LogReadResult { entry: located.entry, content, truncated })
    }

    /// Opens the managed logs folder or reveals the selected log file in the
    /// system file manager. Optional `entry_id` must match a discovered log.
    pub fn reveal(&self, entry_id: Option<&str>) -> Result<(), String> {
        let target: PathBuf = match entry_id {
            Some(id) if !id.trim().is_empty() => self
                .discover()
                .into_iter()
                .find(|located| located.entry.id == id)
                .map(|located| located.path)
                .ok_or_else(|| "找不到要打开的日志文件".to_string())?,
            _ => self.launcher_log.logs_dir().to_path_buf(),
        };
        open_in_file_manager(&target)
    }

    /// Stores verified, discovered logs in a compressed archive under the
    /// launcher-managed `logs/exports` directory. No frontend paths are used.
    pub fn export(&self, entry_id: Option<&str>) -> Result<LogExportResult, String> {
        let all = self.discover();
        let selected: Vec<LocatedLog> = match entry_id.map(str::trim).filter(|id| !id.is_empty()) {
            Some(id) => vec![
                all.into_iter()
                    .find(|located| located.entry.id == id)
                    .ok_or_else(|| "找不到要导出的日志文件".to_string())?,
            ],
            None => all,
        };
        let scope = if entry_id.map(str::trim).filter(|id| !id.is_empty()).is_some() { "log" } else { "logs" };
        self.export_located(selected, scope)
    }

    /// Automatically archives the newest game output and crash reports for a
    /// managed instance after an abnormal exit. Returns `None` when no managed
    /// logs exist or the instance id is invalid.
    pub fn auto_export_crash_bundle(&self, instance_id: &str) -> Option<LogExportResult> {
        if instance_id.is_empty()
            || instance_id.len() > 64
            || !instance_id.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-')
        {
            return None;
        }
        let mut selected: Vec<LocatedLog> = self
            .discover()
            .into_iter()
            .filter(|located| {
                located.entry.instance_id.as_deref() == Some(instance_id)
                    && (located.entry.category == "crash" || located.entry.category == "game")
            })
            .collect();
        selected.truncate(8);
        if selected.is_empty() {
            return None;
        }
        self.export_located(selected, &format!("crash-{}", instance_id)).ok()
    }

    fn export_located(&self, selected: Vec<LocatedLog>, scope: &str) -> Result<LogExportResult, String> {
        if selected.is_empty() {
            return Err("当前没有可导出的日志文件".to_string());
        }
        let mut total_bytes = 0u64;
        for located in &selected {
            let size = fs::metadata(&located.path).map_err(|_| "无法读取日志文件信息".to_string())?.len();
            if size > MAX_EXPORT_FILE_BYTES {
                return Err("所选日志文件过大，无法导出".to_string());
            }
            total_bytes = total_bytes.saturating_add(size);
            if total_bytes > MAX_EXPORT_TOTAL_BYTES {
                return Err("日志导出总大小超过上限".to_string());
            }
        }
        let logs_dir = self.launcher_log.logs_dir();
        let export_dir = logs_dir.join("exports");
        if let Ok(metadata) = fs::symlink_metadata(&export_dir) {
            if metadata.file_type().is_symlink() || !metadata.is_dir() {
                return Err("日志导出目录不安全".to_string());
            }
        } else {
            fs::create_dir_all(&export_dir).map_err(|_| "无法创建日志导出目录".to_string())?;
        }
        let canonical_export = fs::canonicalize(&export_dir).map_err(|_| "无法解析日志导出目录".to_string())?;
        if !canonical_export.starts_with(&self.data_root) {
            return Err("日志导出目录超出受管目录".to_string());
        }
        let stamp = now_millis();
        let mut file_name = format!("spyglass-{}-{}.zip", scope, stamp);
        let mut suffix = 1u32;
        while canonical_export.join(&file_name).exists() {
            file_name = format!("spyglass-{}-{}-{}.zip", scope, stamp, suffix);
            suffix += 1;
        }
        let final_path = canonical_export.join(&file_name);
        let temp_path = canonical_export.join(format!("{}.part", file_name));
        let result = write_log_archive(&temp_path, &selected);
        if let Err(error) = result {
            let _ = fs::remove_file(&temp_path);
            return Err(error);
        }
        fs::rename(&temp_path, &final_path).map_err(|_| {
            let _ = fs::remove_file(&temp_path);
            "无法保存日志导出文件".to_string()
        })?;
        let size_bytes = fs::metadata(&final_path).map(|metadata| metadata.len()).unwrap_or(0);
        Ok(LogExportResult {
            file_name,
            relative_path: format!("logs/exports/{}", final_path.file_name().unwrap_or_default().to_string_lossy()),
            size_bytes,
            included_files: selected.len() as u32,
        })
    }

    fn discover(&self) -> Vec<LocatedLog> {
        let mut located: Vec<LocatedLog> = Vec::new();
        // Launcher runtime logs.
        for (file_name, title) in [("launcher.log", "Launcher runtime log"), ("launcher.log.1", "Launcher runtime log (previous)")] {
            let path = self.launcher_log.logs_dir().join(file_name);
            if let Some(entry) = self.describe(&path, file_name, "launcher", title, None, None) {
                located.push(LocatedLog { entry, path });
            }
        }
        // Instance install, game and crash logs.
        if let Ok(instances) = self.versions.list_instances() {
            for instance in instances {
                let Some(directory) = safe_instance_dir(&self.data_root, &instance.directory) else {
                    continue;
                };
                let logs_dir = directory.join("logs");
                if let Ok(read_dir) = fs::read_dir(&logs_dir) {
                    for entry in read_dir.filter_map(Result::ok) {
                        let name = entry.file_name().to_string_lossy().to_string();
                        let (category, title) = if name == "install.log" {
                            ("install", "Installer log".to_string())
                        } else if name.starts_with("game-") && name.ends_with(".log") {
                            ("game", format!("Game log {}", name.trim_start_matches("game-").trim_end_matches(".log")))
                        } else {
                            continue;
                        };
                        if let Some(entry_info) = self.describe(
                            &entry.path(),
                            &name,
                            category,
                            &title,
                            Some(&instance.id),
                            Some(&instance.name),
                        ) {
                            let id = format!("instance:{}:{}:{}", instance.id, category, name);
                            located.push(LocatedLog {
                                entry: LogFileEntry { id, ..entry_info },
                                path: entry.path(),
                            });
                        }
                    }
                }
                let crash_dir = directory.join("crash-reports");
                if let Ok(read_dir) = fs::read_dir(&crash_dir) {
                    for entry in read_dir.filter_map(Result::ok) {
                        let name = entry.file_name().to_string_lossy().to_string();
                        if !name.starts_with("crash-") || !name.ends_with(".txt") {
                            continue;
                        }
                        if let Some(entry_info) = self.describe(
                            &entry.path(),
                            &name,
                            "crash",
                            &format!("Crash report {}", name.trim_start_matches("crash-").trim_end_matches(".txt")),
                            Some(&instance.id),
                            Some(&instance.name),
                        ) {
                            let id = format!("instance:{}:crash:{}", instance.id, name);
                            located.push(LocatedLog {
                                entry: LogFileEntry { id, ..entry_info },
                                path: entry.path(),
                            });
                        }
                    }
                }
            }
        }
        located.sort_by(|a, b| {
            b.entry
                .modified_at_ms
                .cmp(&a.entry.modified_at_ms)
                .then_with(|| a.entry.id.cmp(&b.entry.id))
        });
        located.truncate(MAX_LISTED_FILES);
        located
    }

    fn describe(
        &self,
        path: &Path,
        file_name: &str,
        category: &str,
        title: &str,
        instance_id: Option<&str>,
        instance_name: Option<&str>,
    ) -> Option<LogFileEntry> {
        let link_meta = fs::symlink_metadata(path).ok()?;
        if link_meta.file_type().is_symlink() || !link_meta.is_file() {
            return None;
        }
        let canonical = fs::canonicalize(path).ok()?;
        if !canonical.starts_with(&self.data_root) {
            return None;
        }
        let metadata = fs::metadata(&canonical).ok()?;
        let relative = canonical
            .strip_prefix(&self.data_root)
            .ok()
            .map(|path| path.to_string_lossy().replace('\\', "/"))
            .unwrap_or_else(|| file_name.to_string());
        let id = match category {
            "launcher" => format!("launcher:{}", file_name),
            _ => format!("instance:{}:{}:{}", instance_id?, category, file_name),
        };
        Some(LogFileEntry {
            id,
            category: category.to_string(),
            title: title.to_string(),
            instance_id: instance_id.map(str::to_string),
            instance_name: instance_name.map(str::to_string),
            relative_path: relative,
            size_bytes: metadata.len(),
            modified_at_ms: metadata
                .modified()
                .ok()
                .and_then(|time| time.duration_since(UNIX_EPOCH).ok())
                .map(|duration| duration.as_millis() as u64)
                .unwrap_or(0),
        })
    }
}

fn safe_instance_dir(data_root: &Path, directory: &str) -> Option<PathBuf> {
    let path = Path::new(directory);
    let link_meta = fs::symlink_metadata(path).ok()?;
    if link_meta.file_type().is_symlink() || !link_meta.is_dir() {
        return None;
    }
    let canonical = fs::canonicalize(path).ok()?;
    // Instances must live under the launcher-managed data root.
    canonical.starts_with(data_root).then_some(canonical)
}

fn read_tail(path: &Path, max_bytes: u64) -> Result<(String, bool), String> {
    let mut file = File::open(path).map_err(|_| "无法打开日志文件".to_string())?;
    let length = file.metadata().map_err(|_| "无法读取日志信息".to_string())?.len();
    let truncated = length > max_bytes;
    if truncated {
        file.seek(SeekFrom::Start(length - max_bytes)).map_err(|_| "无法读取日志尾部".to_string())?;
    }
    let mut bytes = Vec::with_capacity(length.min(max_bytes) as usize);
    file.take(max_bytes).read_to_end(&mut bytes).map_err(|_| "读取日志内容失败".to_string())?;
    Ok((String::from_utf8_lossy(&bytes).into_owned(), truncated))
}

fn now_millis() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|duration| duration.as_millis() as u64).unwrap_or(0)
}

fn write_log_archive(path: &Path, logs: &[LocatedLog]) -> Result<(), String> {
    let file = File::create(path).map_err(|_| "无法创建日志压缩包".to_string())?;
    let mut archive = zip::ZipWriter::new(file);
    let options = zip::write::FileOptions::default().compression_method(zip::CompressionMethod::Deflated);
    let mut used_names: std::collections::HashSet<String> = std::collections::HashSet::new();
    for located in logs {
        let file_name = Path::new(&located.entry.relative_path)
            .file_name()
            .map(|name| name.to_string_lossy().to_string())
            .filter(|name| !name.is_empty() && !name.contains("..") && !name.contains(['/', '\\', ':']))
            .ok_or_else(|| "日志文件名无效".to_string())?;
        let owner = located
            .entry
            .instance_id
            .clone()
            .unwrap_or_else(|| "launcher".to_string())
            .chars()
            .filter(|c| c.is_ascii_alphanumeric() || *c == '-' || *c == '_')
            .collect::<String>();
        let category: String = located
            .entry
            .category
            .chars()
            .filter(|c| c.is_ascii_alphanumeric())
            .collect();
        let mut entry_name = format!("{}/{}/{}", category, owner, file_name);
        let mut suffix = 1u32;
        while !used_names.insert(entry_name.clone()) {
            entry_name = format!("{}/{}/{}-{}", category, owner, file_name, suffix);
            suffix += 1;
        }
        archive
            .start_file(entry_name, options)
            .map_err(|_| "无法写入日志压缩包".to_string())?;
        let mut source = File::open(&located.path).map_err(|_| "无法读取日志文件".to_string())?;
        std::io::copy(&mut source, &mut archive).map_err(|_| "无法压缩日志文件".to_string())?;
    }
    let mut file = archive.finish().map_err(|_| "无法完成日志压缩包".to_string())?;
    file.flush().map_err(|_| "无法写入日志压缩包".to_string())?;
    file.sync_all().map_err(|_| "无法刷新日志压缩包".to_string())?;
    Ok(())
}

fn open_in_file_manager(path: &Path) -> Result<(), String> {
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        use std::process::Command;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        let mut command = Command::new("explorer.exe");
        if path.is_file() {
            command.arg(format!("/select,{}", path.to_string_lossy()));
        } else {
            command.arg(path);
        }
        command.creation_flags(CREATE_NO_WINDOW);
        command.spawn().map(|_| ()).map_err(|_| "无法打开资源管理器".to_string())
    }
    #[cfg(not(target_os = "windows"))]
    {
        let _ = path;
        Err("打开日志文件夹仅支持 Windows".to_string())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::models::versions::CreateInstanceRequest;

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-logs-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()))
    }

    fn setup(name: &str) -> (PathBuf, Arc<LauncherLog>, LogsService, PathBuf) {
        let root = temp_root(name);
        fs::create_dir_all(&root).unwrap();
        let log = Arc::new(LauncherLog::new(&root).unwrap());
        log.info("launcher", "Spyglass Launcher 0.1.0 started\nsecond-line");
        let versions = Arc::new(VersionsService::new(&root).unwrap());
        let instance = versions
            .create_instance(CreateInstanceRequest {
                name: "Test Instance".to_string(),
                minecraft_version: "1.8.9".to_string(),
                forge_version: "11.15.1.2318".to_string(),
            })
            .unwrap();
        let service = LogsService::new(&root, versions, Arc::clone(&log)).unwrap();
        (root, log, service, PathBuf::from(instance.directory))
    }

    #[test]
    fn lists_and_reads_launcher_install_game_and_crash_logs() {
        let (root, log, service, instance) = setup("list-read");
        fs::create_dir_all(instance.join("logs")).unwrap();
        fs::create_dir_all(instance.join("crash-reports")).unwrap();
        fs::write(instance.join("logs").join("install.log"), b"[install] done").unwrap();
        fs::write(instance.join("logs").join("game-123.log"), b"game output line").unwrap();
        fs::write(instance.join("crash-reports").join("crash-2026-12-18.txt"), b"java.lang.RuntimeException").unwrap();
        log.warn("downloads", "failed sample");
        let list = service.list();
        let categories: Vec<&str> = list.iter().map(|entry| entry.category.as_str()).collect();
        assert!(categories.contains(&"launcher"));
        assert!(categories.contains(&"install"));
        assert!(categories.contains(&"game"));
        assert!(categories.contains(&"crash"));
        let install = list.iter().find(|entry| entry.category == "install").unwrap();
        assert_eq!(Some("Test Instance"), install.instance_name.as_deref());
        let read = service.read(&install.id).unwrap();
        assert_eq!("[install] done", read.content);
        assert!(!read.truncated);
        let launcher = list.iter().find(|entry| entry.category == "launcher").unwrap();
        let runtime = service.read(&launcher.id).unwrap();
        assert!(runtime.content.contains("[launcher]"));
        assert!(runtime.content.contains("Spyglass Launcher 0.1.0 started second-line"));
        let crash = list.iter().find(|entry| entry.category == "crash").unwrap();
        assert!(service.read(&crash.id).unwrap().content.contains("RuntimeException"));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_unknown_ids_and_path_traversal() {
        let (root, _log, service, _instance) = setup("safety");
        assert!(service.read("instance:missing:game:game-1.log").is_err());
        assert!(service.read("../../Windows/win.ini").is_err());
        assert!(service.read("logs/launcher.log").is_err());
        assert!(service.reveal(Some("../../outside.log")).is_err());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn reading_large_logs_returns_tail_and_truncated_flag() {
        let (root, _log, service, _instance) = setup("tail");
        let mut big = vec![b'a'; MAX_TAIL_BYTES as usize + 5000];
        big.extend_from_slice(b"TAIL-MARKER");
        fs::write(root.join("logs").join("launcher.log"), &big).unwrap();
        let launcher = service.list().into_iter().find(|entry| entry.id == "launcher:launcher.log").unwrap();
        let read = service.read(&launcher.id).unwrap();
        assert!(read.truncated);
        assert!(read.content.len() <= MAX_TAIL_BYTES as usize);
        assert!(read.content.ends_with("TAIL-MARKER"));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn launcher_log_sanitizes_control_characters_and_rotates() {
        let root = temp_root("rotate");
        fs::create_dir_all(&root).unwrap();
        let log = LauncherLog::new(&root).unwrap();
        log.info("test", "line1\r\nline2\u{0007}");
        let active = log.logs_dir().join("launcher.log");
        let content = fs::read_to_string(&active).unwrap();
        assert!(content.contains("line1  line2"));
        assert!(!content.contains('\u{0007}'));

        fs::write(&active, vec![b'a'; MAX_LOG_FILE_BYTES as usize]).unwrap();
        log.info("rotate", "fresh line after rotation");
        let backup = log.logs_dir().join("launcher.log.1");
        assert_eq!(fs::metadata(&backup).unwrap().len(), MAX_LOG_FILE_BYTES);
        let rotated = fs::read_to_string(&active).unwrap();
        assert!(rotated.contains("[INFO] [rotate] fresh line after rotation"));
        assert!(!rotated.contains("aaaa"));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn exports_selected_or_all_logs_to_a_managed_zip() {
        let (root, _log, service, instance) = setup("export");
        fs::create_dir_all(instance.join("logs")).unwrap();
        fs::create_dir_all(instance.join("crash-reports")).unwrap();
        fs::write(instance.join("logs").join("install.log"), b"[install] done").unwrap();
        fs::write(instance.join("crash-reports").join("crash-2026-12-18.txt"), b"boom").unwrap();

        assert!(service.export(Some("../../outside")).is_err());
        let single = service.export(Some("instance:test-instance:install:install.log"));
        let single = if single.is_err() {
            let install = service.list().into_iter().find(|entry| entry.category == "install").unwrap();
            service.export(Some(&install.id)).unwrap()
        } else {
            single.unwrap()
        };
        assert_eq!(single.included_files, 1);
        assert!(single.file_name.starts_with("spyglass-log-") && single.file_name.ends_with(".zip"));
        let single_path = root.join("logs").join("exports").join(&single.file_name);
        let mut archive = zip::ZipArchive::new(File::open(&single_path).unwrap()).unwrap();
        assert_eq!(archive.len(), 1);
        let mut text = String::new();
        archive.by_index(0).unwrap().read_to_string(&mut text).unwrap();
        assert_eq!(text, "[install] done");

        let all = service.export(None).unwrap();
        assert_eq!(all.included_files, service.list().len() as u32);
        let all_path = root.join("logs").join("exports").join(&all.file_name);
        let archive = zip::ZipArchive::new(File::open(&all_path).unwrap()).unwrap();
        assert_eq!(archive.len(), service.list().len());

        let crash_path = instance.join("crash-reports").join("crash-2026-12-18.txt");
        let game_path = instance.join("logs").join("game-123.log");
        fs::write(&game_path, b"game output").unwrap();
        fs::write(&crash_path, b"automatic crash").unwrap();
        let instance_id = service.list().into_iter().find_map(|entry| entry.instance_id).unwrap();
        let automatic = service.auto_export_crash_bundle(&instance_id).unwrap();
        assert_eq!(automatic.included_files, 2);
        assert!(automatic.file_name.starts_with("spyglass-crash-"));
        assert!(service.auto_export_crash_bundle("missing").is_none());
        assert!(service.auto_export_crash_bundle("../bad").is_none());
        let _ = fs::remove_dir_all(&root);
    }
}
