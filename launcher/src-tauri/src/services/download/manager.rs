//! Bounded concurrent download queue with SHA-1/SHA-256 verification, retries,
//! validated resume, atomic commit and throttled progress callbacks.
//!
//! Production requests are restricted to official HTTPS hosts. The manager
//! never receives paths or URLs from the React frontend directly; higher-level
//! installer services construct validated requests.

use super::task::{
    resolve_safe_destination, validate_download_url, validate_hash, DownloadRequest, DownloadSnapshot,
    DownloadState, ValidatedJob, MAX_LABEL_LENGTH, MAX_QUEUE_LENGTH,
};
use super::verifier::{verify_file, HashAlgorithm};
use std::collections::BTreeMap;
use std::fs::{self, OpenOptions};
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Condvar, Mutex};
use std::thread;
use std::time::{Duration, Instant};

const DEFAULT_MAX_CONCURRENCY: usize = 2;
const DEFAULT_MAX_RETRIES: u32 = 2;
const RETRY_BACKOFF_MS: u64 = 120;
const PROGRESS_INTERVAL: Duration = Duration::from_millis(120);
const READ_BUFFER_SIZE: usize = 32 * 1024;

/// Official download hosts permitted for installer metadata and artifacts.
pub const OFFICIAL_DOWNLOAD_HOSTS: &[&str] = &[
    "piston-meta.mojang.com",
    "piston-data.mojang.com",
    "launcher.mojang.com",
    "launchermeta.mojang.com",
    "libraries.minecraft.net",
    "resources.download.minecraft.net",
    "maven.minecraftforge.net",
    "files.minecraftforge.net",
];

type Listener = Arc<dyn Fn(&DownloadSnapshot) + Send + Sync>;

struct Shared {
    root: PathBuf,
    agent: ureq::Agent,
    allowed_hosts: Vec<String>,
    allow_insecure_local: bool,
    max_concurrency: usize,
    max_retries: u32,
    tasks: Mutex<BTreeMap<String, DownloadSnapshot>>,
    active: Mutex<usize>,
    active_changed: Condvar,
    state_changed: Condvar,
    counter: AtomicU64,
    listener: Mutex<Option<Listener>>,
}

#[derive(Clone)]
pub struct DownloadManager {
    shared: Arc<Shared>,
}

impl DownloadManager {
    pub fn new(root: &Path) -> Result<Self, String> {
        let hosts: Vec<String> = OFFICIAL_DOWNLOAD_HOSTS.iter().map(|host| host.to_string()).collect();
        Self::new_with_options(root, hosts, false, DEFAULT_MAX_CONCURRENCY, DEFAULT_MAX_RETRIES)
    }

    pub fn new_with_options(
        root: &Path,
        allowed_hosts: Vec<String>,
        allow_insecure_local: bool,
        max_concurrency: usize,
        max_retries: u32,
    ) -> Result<Self, String> {
        if root.exists() {
            let metadata = fs::symlink_metadata(root).map_err(|_| "无法检查下载根目录".to_string())?;
            if metadata.file_type().is_symlink() || !metadata.is_dir() {
                return Err("下载根目录不是安全目录".to_string());
            }
        } else {
            fs::create_dir_all(root).map_err(|_| "无法创建下载根目录".to_string())?;
        }
        let canonical = fs::canonicalize(root).map_err(|_| "无法解析下载根目录".to_string())?;
        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(10))
            .timeout_read(Duration::from_secs(30))
            .redirects(0)
            .user_agent("SpyglassLauncher/0.1.0")
            .build();
        Ok(Self {
            shared: Arc::new(Shared {
                root: canonical,
                agent,
                allowed_hosts,
                allow_insecure_local,
                max_concurrency: max_concurrency.clamp(1, 4),
                max_retries: max_retries.min(5),
                tasks: Mutex::new(BTreeMap::new()),
                active: Mutex::new(0),
                active_changed: Condvar::new(),
                state_changed: Condvar::new(),
                counter: AtomicU64::new(1),
                listener: Mutex::new(None),
            }),
        })
    }

    pub fn set_listener(&self, listener: Listener) {
        if let Ok(mut slot) = self.shared.listener.lock() {
            *slot = Some(listener);
        }
    }

    pub fn enqueue(&self, request: DownloadRequest) -> Result<DownloadSnapshot, String> {
        let label = request.label.trim();
        if label.is_empty() || label.chars().count() > MAX_LABEL_LENGTH || label.chars().any(|c| c.is_control()) {
            return Err(format!("下载任务名称必须为 1–{} 个可见字符", MAX_LABEL_LENGTH));
        }
        let host_filter: Vec<String> = if self.shared.allow_insecure_local {
            let mut hosts = self.shared.allowed_hosts.clone();
            if !hosts.iter().any(|h| h == "127.0.0.1") {
                hosts.push("127.0.0.1".to_string());
            }
            hosts
        } else {
            self.shared.allowed_hosts.clone()
        };
        validate_download_url(&request.url, &host_filter, self.shared.allow_insecure_local)?;
        let relative_path = request.relative_path.trim().to_string();
        let destination = resolve_safe_destination(&self.shared.root, &relative_path)?;
        let expected_sha256 = validate_hash(request.expected_sha256.as_deref(), HashAlgorithm::Sha256)?;
        let expected_sha1 = validate_hash(request.expected_sha1.as_deref(), HashAlgorithm::Sha1)?;
        if expected_sha256.is_none() && expected_sha1.is_none() {
            return Err("每个下载任务必须提供 SHA-1 或 SHA-256 校验值".to_string());
        }
        let id = format!("dl-{}", self.shared.counter.fetch_add(1, Ordering::SeqCst));
        let snapshot = DownloadSnapshot {
            id: id.clone(),
            label: label.to_string(),
            relative_path: relative_path.clone(),
            state: DownloadState::Queued,
            downloaded_bytes: 0,
            total_bytes: None,
            speed_bps: 0,
            eta_seconds: None,
            attempts: 0,
            verified: false,
            error: None,
        };
        {
            let mut tasks = lock(&self.shared.tasks);
            let active_count = tasks
                .values()
                .filter(|task| matches!(task.state, DownloadState::Queued | DownloadState::Downloading))
                .count();
            if active_count >= MAX_QUEUE_LENGTH {
                return Err(format!("下载队列已满（最多 {} 个活动任务）", MAX_QUEUE_LENGTH));
            }
            // Keep a bounded history of finished tasks; active tasks are never evicted.
            while tasks.len() >= 256 {
                let oldest_finished = tasks
                    .iter()
                    .find(|(_, task)| matches!(task.state, DownloadState::Completed | DownloadState::Failed))
                    .map(|(key, _)| key.clone());
                match oldest_finished {
                    Some(key) => {
                        tasks.remove(&key);
                    }
                    None => break,
                }
            }
            tasks.insert(id.clone(), snapshot.clone());
        }
        emit(&self.shared, &snapshot);
        let job = ValidatedJob {
            id,
            label: label.to_string(),
            url: request.url.trim().to_string(),
            destination,
            relative_path,
            expected_sha256,
            expected_sha1,
        };
        let shared = Arc::clone(&self.shared);
        let spawn = thread::Builder::new().name("spyglass-download".to_string()).spawn(move || {
            let _slot = Slot::acquire(&shared);
            run_job(&shared, job);
        });
        if spawn.is_err() {
            let failed = update(&self.shared, &snapshot.id, |task| {
                task.state = DownloadState::Failed;
                task.error = Some("无法创建下载工作线程".to_string());
            });
            if let Some(task) = failed {
                emit(&self.shared, &task);
            }
            return Err("无法创建下载工作线程".to_string());
        }
        Ok(snapshot)
    }

    pub fn get(&self, id: &str) -> Option<DownloadSnapshot> {
        lock(&self.shared.tasks).get(id).cloned()
    }

    pub fn list(&self) -> Vec<DownloadSnapshot> {
        lock(&self.shared.tasks).values().cloned().collect()
    }

    /// Waits until a task reaches Completed or Failed without busy polling.
    pub fn wait_for(&self, id: &str, timeout: Duration) -> Result<DownloadSnapshot, String> {
        let deadline = Instant::now() + timeout;
        let mut tasks = lock(&self.shared.tasks);
        loop {
            let snapshot = tasks.get(id).cloned().ok_or_else(|| "找不到下载任务".to_string())?;
            if matches!(snapshot.state, DownloadState::Completed | DownloadState::Failed) {
                return Ok(snapshot);
            }
            let now = Instant::now();
            if now >= deadline {
                return Err(format!("下载任务超时: {}", snapshot.label));
            }
            let (guard, _) = self
                .shared
                .state_changed
                .wait_timeout(tasks, deadline - now)
                .unwrap_or_else(|poisoned| poisoned.into_inner());
            tasks = guard;
        }
    }
}

fn lock<T>(mutex: &Mutex<T>) -> std::sync::MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

struct Slot {
    shared: Arc<Shared>,
}

impl Slot {
    fn acquire(shared: &Arc<Shared>) -> Self {
        let mut active = lock(&shared.active);
        while *active >= shared.max_concurrency {
            active = shared.active_changed.wait(active).unwrap_or_else(|poisoned| poisoned.into_inner());
        }
        *active += 1;
        drop(active);
        Self { shared: Arc::clone(shared) }
    }
}

impl Drop for Slot {
    fn drop(&mut self) {
        let mut active = lock(&self.shared.active);
        *active = active.saturating_sub(1);
        self.shared.active_changed.notify_one();
    }
}

fn emit(shared: &Shared, snapshot: &DownloadSnapshot) {
    let listener = lock(&shared.listener).clone();
    if let Some(listener) = listener {
        listener(snapshot);
    }
    shared.state_changed.notify_all();
}

fn update<F: FnOnce(&mut DownloadSnapshot)>(shared: &Shared, id: &str, change: F) -> Option<DownloadSnapshot> {
    let updated = {
        let mut tasks = lock(&shared.tasks);
        let snapshot = tasks.get_mut(id)?;
        change(snapshot);
        snapshot.clone()
    };
    emit(shared, &updated);
    Some(updated)
}

struct AttemptError {
    message: String,
    retryable: bool,
}

impl AttemptError {
    fn retryable(message: impl Into<String>) -> Self {
        Self { message: message.into(), retryable: true }
    }

    fn fatal(message: impl Into<String>) -> Self {
        Self { message: message.into(), retryable: false }
    }
}

fn run_job(shared: &Shared, job: ValidatedJob) {
    // Re-validate right before touching the filesystem to close the race window.
    let destination = match resolve_safe_destination(&shared.root, &job.relative_path) {
        Ok(path) => path,
        Err(error) => {
            fail_task(shared, &job.id, error, 0);
            return;
        }
    };
    if destination.is_file() && matches_expected(&destination, &job) {
        let size = fs::metadata(&destination).map(|meta| meta.len()).unwrap_or(0);
        update(shared, &job.id, |task| {
            task.state = DownloadState::Completed;
            task.downloaded_bytes = size;
            task.total_bytes = Some(size);
            task.speed_bps = 0;
            task.eta_seconds = None;
            task.verified = true;
            task.error = None;
        });
        return;
    }
    let Some(parent) = destination.parent() else {
        fail_task(shared, &job.id, "下载目标路径无效".to_string(), 0);
        return;
    };
    if fs::create_dir_all(parent).is_err() {
        fail_task(shared, &job.id, "无法创建下载目标目录".to_string(), 0);
        return;
    }
    let parent_valid = fs::canonicalize(parent).map(|canon| canon.starts_with(&shared.root)).unwrap_or(false);
    if !parent_valid {
        fail_task(shared, &job.id, "下载目标目录超出受管根目录".to_string(), 0);
        return;
    }
    let file_name = destination.file_name().and_then(|name| name.to_str()).unwrap_or("download.bin");
    let part_path = parent.join(format!(".{}.{}.part", file_name, job.id));
    let max_attempts = shared.max_retries.saturating_add(1);

    for attempt in 1..=max_attempts {
        update(shared, &job.id, |task| {
            task.state = DownloadState::Downloading;
            task.attempts = attempt;
            task.error = None;
        });
        match attempt_download(shared, &job, &part_path) {
            Ok(total_bytes) => {
                if !matches_expected(&part_path, &job) {
                    let _ = fs::remove_file(&part_path);
                    let message = expected_mismatch_message(&job);
                    fail_task(shared, &job.id, message, attempt);
                    return;
                }
                if let Err(error) = fs::rename(&part_path, &destination) {
                    let _ = fs::remove_file(&part_path);
                    fail_task(shared, &job.id, format!("无法提交已验证的下载文件: {}", error.kind()), attempt);
                    return;
                }
                let size = fs::metadata(&destination).map(|meta| meta.len()).unwrap_or(0);
                update(shared, &job.id, |task| {
                    task.state = DownloadState::Completed;
                    task.downloaded_bytes = size;
                    task.total_bytes = total_bytes.or(Some(size));
                    task.speed_bps = 0;
                    task.eta_seconds = None;
                    task.verified = true;
                    task.error = None;
                });
                return;
            }
            Err(error) if error.retryable && attempt < max_attempts => {
                update(shared, &job.id, |task| {
                    task.error = Some(format!("{}，正在重试 ({}/{})", error.message, attempt, max_attempts - 1));
                });
                thread::sleep(Duration::from_millis(RETRY_BACKOFF_MS * attempt as u64));
            }
            Err(error) => {
                let _ = fs::remove_file(&part_path);
                fail_task(shared, &job.id, error.message, attempt);
                return;
            }
        }
    }
}

fn matches_expected(path: &Path, job: &ValidatedJob) -> bool {
    if let Some(expected) = &job.expected_sha256 {
        if verify_file(path, HashAlgorithm::Sha256, expected).is_err() {
            return false;
        }
    }
    if let Some(expected) = &job.expected_sha1 {
        if verify_file(path, HashAlgorithm::Sha1, expected).is_err() {
            return false;
        }
    }
    true
}

fn expected_mismatch_message(job: &ValidatedJob) -> String {
    if job.expected_sha256.is_some() {
        "SHA-256 校验失败，已丢弃临时文件且未写入目标位置".to_string()
    } else {
        "SHA-1 校验失败，已丢弃临时文件且未写入目标位置".to_string()
    }
}

fn fail_task(shared: &Shared, id: &str, message: String, attempts: u32) {
    update(shared, id, |task| {
        task.state = DownloadState::Failed;
        task.speed_bps = 0;
        task.eta_seconds = None;
        task.verified = false;
        task.attempts = attempts;
        task.error = Some(message);
    });
}

fn attempt_download(shared: &Shared, job: &ValidatedJob, part_path: &Path) -> Result<Option<u64>, AttemptError> {
    let existing = fs::metadata(part_path).map(|meta| meta.len()).unwrap_or(0);
    let mut request = shared.agent.get(&job.url);
    if existing > 0 {
        request = request.set("Range", &format!("bytes={}-", existing));
    }
    let response = match request.call() {
        Ok(response) => response,
        Err(ureq::Error::Status(416, _)) if existing > 0 => {
            let _ = fs::remove_file(part_path);
            return Err(AttemptError::retryable("服务器拒绝续传范围，已重置临时文件"));
        }
        Err(ureq::Error::Status(code, _)) if code == 408 || code == 429 || (500..=599).contains(&code) => {
            return Err(AttemptError::retryable(format!("下载失败 (HTTP {})", code)));
        }
        Err(ureq::Error::Status(code, _)) => {
            return Err(AttemptError::fatal(format!("下载失败 (HTTP {})", code)));
        }
        Err(ureq::Error::Transport(transport)) => {
            return Err(AttemptError::retryable(format!("下载网络错误 ({:?})", transport.kind())));
        }
    };
    let status = response.status();
    let (offset, total, append) = if status == 206 {
        if existing == 0 {
            return Err(AttemptError::retryable("服务器返回了意外的部分内容响应"));
        }
        let content_range = response.header("Content-Range").unwrap_or("");
        let expected_prefix = format!("bytes {}-", existing);
        if !content_range.starts_with(&expected_prefix) {
            let _ = fs::remove_file(part_path);
            return Err(AttemptError::retryable("服务器续传范围与本地文件不匹配，已重置临时文件"));
        }
        let total = content_range
            .split('/')
            .nth(1)
            .and_then(|value| if value == "*" { None } else { value.parse::<u64>().ok() })
            .or_else(|| {
                response
                    .header("Content-Length")
                    .and_then(|value| value.parse::<u64>().ok())
                    .map(|length| length.saturating_add(existing))
            });
        (existing, total, true)
    } else if status == 200 {
        let total = response
            .header("Content-Length")
            .and_then(|value| value.parse::<u64>().ok());
        (0, total, false)
    } else if (300..=399).contains(&status) {
        return Err(AttemptError::fatal(format!("下载被重定向 (HTTP {})；出于安全原因不自动跟随", status)));
    } else {
        return Err(AttemptError::retryable(format!("下载返回意外状态 HTTP {}", status)));
    };

    let mut options = OpenOptions::new();
    options.write(true).create(true);
    if append {
        options.append(true);
    } else {
        options.truncate(true);
    }
    let mut file = options.open(part_path).map_err(|error| {
        AttemptError::fatal(format!("无法打开下载临时文件: {}", error.kind()))
    })?;
    let mut reader = response.into_reader();
    let mut buffer = [0u8; READ_BUFFER_SIZE];
    let started = Instant::now();
    let mut last_emit = Instant::now();
    let mut downloaded = offset;

    loop {
        match reader.read(&mut buffer) {
            Ok(0) => break,
            Ok(read) => {
                if let Err(error) = file.write_all(&buffer[..read]) {
                    return Err(AttemptError::fatal(format!("写入下载临时文件失败: {}", error.kind())));
                }
                downloaded = downloaded.saturating_add(read as u64);
                if last_emit.elapsed() >= PROGRESS_INTERVAL {
                    emit_progress(shared, &job.id, downloaded, offset, total, started.elapsed());
                    last_emit = Instant::now();
                }
            }
            Err(_) => return Err(AttemptError::retryable("读取下载数据流失败")),
        }
    }
    file.sync_all().map_err(|error| {
        AttemptError::fatal(format!("无法刷新下载临时文件: {}", error.kind()))
    })?;
    if let Some(expected_total) = total {
        if downloaded < expected_total {
            emit_progress(shared, &job.id, downloaded, offset, total, started.elapsed());
            return Err(AttemptError::retryable("下载数据不完整"));
        }
    }
    let elapsed = started.elapsed();
    let speed = speed_bps(downloaded.saturating_sub(offset), elapsed);
    let eta = eta_seconds(total, downloaded, speed);
    update(shared, &job.id, |task| {
        task.downloaded_bytes = downloaded;
        task.total_bytes = total.or(Some(downloaded));
        task.speed_bps = speed;
        task.eta_seconds = eta;
    });
    Ok(total.or(Some(downloaded)))
}

fn emit_progress(shared: &Shared, id: &str, downloaded: u64, offset: u64, total: Option<u64>, elapsed: Duration) {
    let speed = speed_bps(downloaded.saturating_sub(offset), elapsed);
    let eta = eta_seconds(total, downloaded, speed);
    update(shared, id, |task| {
        task.downloaded_bytes = downloaded;
        task.total_bytes = total.or(Some(downloaded));
        task.speed_bps = speed;
        task.eta_seconds = eta;
    });
}

fn speed_bps(delta_bytes: u64, elapsed: Duration) -> u64 {
    let seconds = elapsed.as_secs_f64();
    if seconds <= 0.0001 || delta_bytes == 0 {
        return 0;
    }
    (delta_bytes as f64 / seconds) as u64
}

fn eta_seconds(total: Option<u64>, downloaded: u64, speed_bps: u64) -> Option<u64> {
    let total = total?;
    if total <= downloaded {
        return Some(0);
    }
    if speed_bps == 0 {
        return None;
    }
    Some(((total - downloaded) as f64 / speed_bps as f64).ceil() as u64)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::services::download::verifier::compute_bytes_hash;
    use std::net::TcpListener;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-download-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()))
    }

    fn test_manager(root: &Path, retries: u32) -> DownloadManager {
        DownloadManager::new_with_options(root, vec!["127.0.0.1".to_string()], true, 2, retries).unwrap()
    }

    fn serve(responses: Vec<(u16, Vec<u8>)>) -> (String, thread::JoinHandle<()>) {
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        let port = listener.local_addr().unwrap().port();
        let handle = thread::spawn(move || {
            for (status, body) in responses {
                let Ok((mut stream, _)) = listener.accept() else { return };
                let mut buffer = [0u8; 4096];
                let _ = stream.read(&mut buffer);
                let reason = if status == 200 { "OK" } else { "Error" };
                let header = format!(
                    "HTTP/1.1 {} {}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                    status, reason, body.len()
                );
                let _ = stream.write_all(header.as_bytes());
                let _ = stream.write_all(&body);
                let _ = stream.flush();
            }
        });
        (format!("http://127.0.0.1:{}/artifact.bin", port), handle)
    }

    fn wait_terminal(manager: &DownloadManager, id: &str) -> DownloadSnapshot {
        let deadline = Instant::now() + Duration::from_secs(8);
        loop {
            let snapshot = manager.get(id).expect("task exists");
            if matches!(snapshot.state, DownloadState::Completed | DownloadState::Failed) {
                return snapshot;
            }
            assert!(Instant::now() < deadline, "download did not finish: {:?}", snapshot);
            thread::sleep(Duration::from_millis(20));
        }
    }

    #[test]
    fn downloads_verifies_sha256_and_atomically_commits() {
        let body = b"verified-download-payload".to_vec();
        let sha256 = compute_bytes_hash(&body, HashAlgorithm::Sha256);
        let (url, server) = serve(vec![(200, body.clone())]);
        let root = temp_root("commit");
        let manager = test_manager(&root, 0);
        let snapshot = manager.enqueue(DownloadRequest {
            label: "Artifact".to_string(),
            url,
            relative_path: "libraries/example/artifact.bin".to_string(),
            expected_sha256: Some(sha256.clone()),
            expected_sha1: None,
        }).unwrap();
        let done = wait_terminal(&manager, &snapshot.id);
        assert_eq!(DownloadState::Completed, done.state);
        assert!(done.verified);
        assert_eq!(body.len() as u64, done.downloaded_bytes);
        assert_eq!(Some(body.len() as u64), done.total_bytes);
        assert_eq!(1, done.attempts);
        assert!(done.error.is_none());
        let destination = root.join("libraries/example/artifact.bin");
        assert_eq!(body, fs::read(&destination).unwrap());
        let leftovers: Vec<_> = fs::read_dir(destination.parent().unwrap()).unwrap()
            .filter_map(Result::ok)
            .filter(|entry| entry.file_name().to_string_lossy().ends_with(".part"))
            .collect();
        assert!(leftovers.is_empty());
        server.join().unwrap();
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn hash_mismatch_fails_and_never_commits_unverified_file() {
        let body = b"tampered-download-payload".to_vec();
        let expected = compute_bytes_hash(b"expected-different-payload", HashAlgorithm::Sha256);
        let (url, server) = serve(vec![(200, body)]);
        let root = temp_root("mismatch");
        let manager = test_manager(&root, 0);
        let snapshot = manager.enqueue(DownloadRequest {
            label: "Tampered".to_string(),
            url,
            relative_path: "cache/tampered.bin".to_string(),
            expected_sha256: Some(expected),
            expected_sha1: None,
        }).unwrap();
        let done = wait_terminal(&manager, &snapshot.id);
        assert_eq!(DownloadState::Failed, done.state);
        assert!(!done.verified);
        assert!(done.error.unwrap().contains("SHA-256"));
        let directory = root.join("cache");
        assert!(!directory.join("tampered.bin").exists());
        let leftovers: Vec<_> = fs::read_dir(&directory).unwrap()
            .filter_map(Result::ok)
            .filter(|entry| entry.file_name().to_string_lossy().contains(".part"))
            .collect();
        assert!(leftovers.is_empty());
        server.join().unwrap();
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn retries_transient_http_error_then_commits_after_sha1_verification() {
        let body = b"eventual-success".to_vec();
        let sha1 = compute_bytes_hash(&body, HashAlgorithm::Sha1);
        let (url, server) = serve(vec![(500, b"temporary".to_vec()), (200, body.clone())]);
        let root = temp_root("retry");
        let manager = test_manager(&root, 2);
        let snapshot = manager.enqueue(DownloadRequest {
            label: "Retryable".to_string(),
            url,
            relative_path: "cache/retry.bin".to_string(),
            expected_sha256: None,
            expected_sha1: Some(sha1),
        }).unwrap();
        let done = wait_terminal(&manager, &snapshot.id);
        assert_eq!(DownloadState::Completed, done.state);
        assert!(done.verified);
        assert_eq!(2, done.attempts);
        assert_eq!(body, fs::read(root.join("cache/retry.bin")).unwrap());
        server.join().unwrap();
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_untrusted_urls_traversal_and_missing_hashes_before_network() {
        let root = temp_root("validation");
        let manager = test_manager(&root, 0);
        let base = |url: &str, path: &str, hash: Option<String>| DownloadRequest {
            label: "Invalid".to_string(),
            url: url.to_string(),
            relative_path: path.to_string(),
            expected_sha256: hash,
            expected_sha1: None,
        };
        let good_hash = Some("a".repeat(64));
        assert!(manager.enqueue(base("http://evil.example/a.bin", "a.bin", good_hash.clone())).is_err());
        assert!(manager.enqueue(base("http://127.0.0.1:1/a.bin", "../escape.bin", good_hash.clone())).is_err());
        assert!(manager.enqueue(base("http://127.0.0.1:1/a.bin", "a.bin", None)).is_err());
        assert!(manager.enqueue(base("http://127.0.0.1:1/a.bin", "a.bin", Some("bad".to_string()))).is_err());
        assert!(manager.list().is_empty());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn existing_verified_file_is_reused_without_network() {
        let root = temp_root("cache-hit");
        let manager = test_manager(&root, 0);
        let destination = root.join("cache").join("existing.bin");
        fs::create_dir_all(destination.parent().unwrap()).unwrap();
        let body = b"already-verified";
        fs::write(&destination, body).unwrap();
        let snapshot = manager.enqueue(DownloadRequest {
            label: "Cached".to_string(),
            url: "http://127.0.0.1:1/never-contacted.bin".to_string(),
            relative_path: "cache/existing.bin".to_string(),
            expected_sha256: Some(compute_bytes_hash(body, HashAlgorithm::Sha256)),
            expected_sha1: None,
        }).unwrap();
        let done = wait_terminal(&manager, &snapshot.id);
        assert_eq!(DownloadState::Completed, done.state);
        assert!(done.verified);
        assert_eq!(0, done.attempts);
        assert_eq!(body, fs::read(&destination).unwrap().as_slice());
        let _ = fs::remove_dir_all(&root);
    }
}
