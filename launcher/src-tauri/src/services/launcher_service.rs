//! Structured Minecraft 1.8.9 Forge JVM launch and process monitoring.

use crate::models::launch::GameStatus;
use crate::models::versions::GameInstance;
use crate::services::auth::service::{AuthService, LaunchSession};
use crate::services::installer::{library_allowed_on_windows, maven_path_from_name, plain_path};
use crate::services::settings_service::{validate_jvm_arguments, SettingsService};
use crate::services::versions_service::VersionsService;
use crate::utils::time::unix_time_ms;
use serde_json::Value;
use std::collections::HashSet;
use std::fs::{self, OpenOptions};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;

type StatusListener = Arc<dyn Fn(&GameStatus) + Send + Sync>;

pub struct LauncherService {
    settings: Arc<SettingsService>,
    auth: Arc<AuthService>,
    versions: Arc<VersionsService>,
    status: Mutex<GameStatus>,
    listener: Mutex<Option<StatusListener>>,
}

struct LaunchCommand {
    executable: String,
    args: Vec<String>,
    working_dir: PathBuf,
    log_path: PathBuf,
}

impl LauncherService {
    pub fn new(
        settings: Arc<SettingsService>,
        auth: Arc<AuthService>,
        versions: Arc<VersionsService>,
        data_root: &Path,
    ) -> Result<Self, String> {
        fs::create_dir_all(data_root).map_err(|_| "无法创建启动器数据目录".to_string())?;
        fs::canonicalize(data_root).map_err(|_| "无法解析启动器数据目录".to_string())?;
        Ok(Self {
            settings,
            auth,
            versions,
            status: Mutex::new(GameStatus::default()),
            listener: Mutex::new(None),
        })
    }

    pub fn set_listener(&self, listener: StatusListener) {
        if let Ok(mut slot) = self.listener.lock() {
            *slot = Some(listener);
        }
    }

    pub fn status(&self) -> GameStatus {
        lock(&self.status).clone()
    }

    pub fn launch(&self, instance_id: Option<String>) -> Result<GameStatus, String> {
        if lock(&self.status).state == "running" {
            return Err("Minecraft 正在运行中，请等待当前游戏进程退出".to_string());
        }
        let instance = match instance_id.as_deref() {
            Some(id) => self.versions.get_instance(id)?,
            None => self
                .versions
                .list_instances()?
                .into_iter()
                .find(|instance| instance.install_state == "installed")
                .ok_or_else(|| "尚未安装任何游戏实例，请先在 Versions 中安装 Minecraft 1.8.9 与 Forge".to_string())?,
        };
        if instance.install_state != "installed" {
            return Err("该实例尚未安装游戏文件，请先在 Versions 中点击“安装游戏”".to_string());
        }
        let java_path = self
            .settings
            .detect_java()
            .selected_path
            .ok_or_else(|| "未检测到兼容 Minecraft 1.8.9 的 Java 8，请先在 Settings 中配置".to_string())?;
        let session = self.auth.launch_session(None)?;
        let view = self.settings.load_view();
        let settings = view.settings;
        let spec = build_launch_command(
            &instance,
            &java_path,
            &settings,
            &session,
            Some(Path::new(&view.default_game_directory)),
            Some(Path::new(&view.default_cache_directory)),
        )?;
        let log_path = spec.log_path.clone();
        if let Some(parent) = log_path.parent() {
            fs::create_dir_all(parent).map_err(|_| "无法创建游戏日志目录".to_string())?;
        }
        let log_file = OpenOptions::new()
            .create(true)
            .append(true)
            .open(&log_path)
            .map_err(|_| "无法创建游戏日志文件".to_string())?;
        let log_err = log_file.try_clone().map_err(|_| "无法打开游戏日志文件".to_string())?;
        let mut command = Command::new(&spec.executable);
        command
            .args(&spec.args)
            .current_dir(&spec.working_dir)
            .stdin(Stdio::null())
            .stdout(Stdio::from(log_file))
            .stderr(Stdio::from(log_err));
        #[cfg(target_os = "windows")]
        {
            use std::os::windows::process::CommandExt;
            const CREATE_NO_WINDOW: u32 = 0x0800_0000;
            command.creation_flags(CREATE_NO_WINDOW);
        }
        let child = command.spawn().map_err(|error| format!("无法启动 Java 8 游戏进程: {}", error.kind()))?;
        let pid = child.id();
        let snapshot = GameStatus {
            state: "running".to_string(),
            instance_id: Some(instance.id.clone()),
            instance_name: Some(instance.name.clone()),
            pid: Some(pid),
            started_at: Some(unix_time_ms()),
            finished_at: None,
            exit_code: None,
            log_path: Some(log_path.to_string_lossy().replace('\\', "/")),
            message: format!("Minecraft 1.8.9 Forge 正在运行（{}）", instance.name),
        };
        *lock(&self.status) = snapshot.clone();
        emit(&self, &snapshot);
        let service_status = self.status_snapshot_for_monitor();
        let listener = lock(&self.listener).clone();
        let instance_for_monitor = instance.clone();
        let log_for_monitor = snapshot.log_path.clone();
        thread::Builder::new()
            .name("spyglass-game-monitor".to_string())
            .spawn(move || monitor_process(child, service_status, listener, instance_for_monitor, log_for_monitor))
            .map_err(|_| "无法创建游戏进程监控线程".to_string())?;
        Ok(snapshot)
    }

    fn status_snapshot_for_monitor(&self) -> Arc<Mutex<GameStatus>> {
        Arc::new(Mutex::new(self.status()))
    }
}

fn lock<T>(mutex: &Mutex<T>) -> std::sync::MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn emit(service: &LauncherService, snapshot: &GameStatus) {
    let callback = lock(&service.listener).clone();
    if let Some(callback) = callback {
        callback(snapshot);
    }
}

fn monitor_process(
    mut child: Child,
    status_slot: Arc<Mutex<GameStatus>>,
    listener: Option<StatusListener>,
    instance: GameInstance,
    log_path: Option<String>,
) {
    loop {
        match child.try_wait() {
            Ok(Some(exit)) => {
                let success = exit.success();
                let snapshot = GameStatus {
                    state: if success { "exited".to_string() } else { "failed".to_string() },
                    instance_id: Some(instance.id.clone()),
                    instance_name: Some(instance.name.clone()),
                    pid: Some(child.id()),
                    started_at: lock(&status_slot).started_at,
                    finished_at: Some(unix_time_ms()),
                    exit_code: exit.code(),
                    log_path: log_path.clone(),
                    message: if success {
                        format!("Minecraft 已退出（{}）", instance.name)
                    } else {
                        format!("Minecraft 异常退出，退出码 {:?}；请查看游戏日志", exit.code())
                    },
                };
                *lock(&status_slot) = snapshot.clone();
                if let Some(callback) = listener {
                    callback(&snapshot);
                }
                return;
            }
            Ok(None) => thread::sleep(Duration::from_millis(300)),
            Err(_) => {
                let snapshot = GameStatus {
                    state: "failed".to_string(),
                    instance_id: Some(instance.id.clone()),
                    instance_name: Some(instance.name.clone()),
                    pid: Some(child.id()),
                    started_at: lock(&status_slot).started_at,
                    finished_at: Some(unix_time_ms()),
                    exit_code: None,
                    log_path: log_path.clone(),
                    message: "无法监控 Minecraft 游戏进程".to_string(),
                };
                *lock(&status_slot) = snapshot.clone();
                if let Some(callback) = listener {
                    callback(&snapshot);
                }
                return;
            }
        }
    }
}

fn build_launch_command(
    instance: &GameInstance,
    java_path: &str,
    settings: &crate::models::settings::LauncherSettings,
    session: &LaunchSession,
    default_game_dir: Option<&Path>,
    default_cache_dir: Option<&Path>,
) -> Result<LaunchCommand, String> {
    let instance_dir = fs::canonicalize(&instance.directory).map_err(|_| "实例目录不存在".to_string())?;
    if !instance_dir.join(".spyglass-installed").is_file() {
        return Err("实例尚未安装完成，无法启动".to_string());
    }
    let versions_dir = instance_dir.join("versions");
    let base_json_path = versions_dir.join("1.8.9").join("1.8.9.json");
    let base_json: Value = serde_json::from_str(
        &fs::read_to_string(&base_json_path).map_err(|_| "缺少 Minecraft 1.8.9 版本 JSON".to_string())?,
    )
    .map_err(|_| "Minecraft 1.8.9 版本 JSON 无效".to_string())?;
    let (forge_id, forge_json) = find_forge_version(&versions_dir)?;
    let main_class = forge_json
        .get("mainClass")
        .and_then(Value::as_str)
        .or_else(|| base_json.get("mainClass").and_then(Value::as_str))
        .ok_or_else(|| "版本 JSON 缺少 mainClass".to_string())?
        .to_string();
    if main_class == "net.minecraft.client.main.Main" {
        return Err("实例版本 JSON 不是 Forge 启动入口".to_string());
    }
    let libraries_dir = instance_dir.join("libraries");
    let mut classpath_entries: Vec<String> = Vec::new();
    let mut seen: HashSet<String> = HashSet::new();
    let mut add_classpath = |path: PathBuf| -> Result<(), String> {
        let canonical = fs::canonicalize(&path).map_err(|_| format!("启动所需库文件缺失: {}", path.display()))?;
        if !canonical.is_file() {
            return Err(format!("启动所需库文件不是普通文件: {}", path.display()));
        }
        let key = plain_path(&canonical);
        if seen.insert(key.to_ascii_lowercase()) {
            classpath_entries.push(key);
        }
        Ok(())
    };
    if let Some(libraries) = forge_json.get("libraries").and_then(Value::as_array) {
        for library in libraries {
            let name = library.get("name").and_then(Value::as_str).ok_or_else(|| "Forge 版本 JSON 库条目缺少名称".to_string())?;
            let path = libraries_dir.join(path_from_slash(&maven_path_from_name(name)?));
            let client_required = library.get("clientreq").and_then(Value::as_bool) != Some(false)
                && (library.get("clientreq").and_then(Value::as_bool) == Some(true)
                    || name == "net.minecraft:launchwrapper:1.12"
                    || name == "org.ow2.asm:asm-all:5.0.3"
                    || name.starts_with("net.minecraftforge:forge:"));
            if path.is_file() {
                add_classpath(path)?;
            } else if client_required {
                return Err(format!("Forge 客户端库缺失: {}", name));
            }
        }
    }
    if let Some(libraries) = base_json.get("libraries").and_then(Value::as_array) {
        for library in libraries {
            if !library_allowed_on_windows(library) {
                continue;
            }
            if let Some(artifact_path) = library.pointer("/downloads/artifact/path").and_then(Value::as_str) {
                add_classpath(libraries_dir.join(path_from_slash(artifact_path)))?;
            } else if let Some(name) = library.get("name").and_then(Value::as_str) {
                if library.pointer("/natives/windows").is_none() {
                    add_classpath(libraries_dir.join(path_from_slash(&maven_path_from_name(name)?)))?;
                }
            }
        }
    }
    add_classpath(versions_dir.join("1.8.9").join("1.8.9.jar"))?;
    let classpath = classpath_entries.join(if cfg!(windows) { ";" } else { ":" });
    let natives_dir = versions_dir.join("1.8.9").join("natives");
    if !natives_dir.is_dir() {
        return Err("缺少已解压的 natives 原生库目录".to_string());
    }
    let asset_index_id = base_json
        .pointer("/assetIndex/id")
        .and_then(Value::as_str)
        .ok_or_else(|| "版本 JSON 缺少 assetIndex.id".to_string())?;
    let configured_game = settings
        .game_directory
        .as_deref()
        .map(PathBuf::from)
        .or_else(|| default_game_dir.map(Path::to_path_buf))
        .unwrap_or_else(|| instance_dir.clone());
    fs::create_dir_all(&configured_game).map_err(|_| "无法创建游戏目录".to_string())?;
    let game_link = fs::symlink_metadata(&configured_game).map_err(|_| "无法读取游戏目录".to_string())?;
    if game_link.file_type().is_symlink() || !game_link.is_dir() {
        return Err("游戏目录不安全或不是目录".to_string());
    }
    let game_dir = fs::canonicalize(&configured_game).map_err(|_| "无法解析游戏目录".to_string())?;
    let configured_cache = settings
        .cache_directory
        .as_deref()
        .map(PathBuf::from)
        .or_else(|| default_cache_dir.map(Path::to_path_buf));
    let assets_dir = match configured_cache {
        Some(candidate) if candidate.join("indexes").join(format!("{}.json", asset_index_id)).is_file() => {
            let link = fs::symlink_metadata(&candidate).map_err(|_| "无法读取资源缓存目录".to_string())?;
            if link.file_type().is_symlink() || !link.is_dir() {
                return Err("资源缓存目录不安全或不是目录".to_string());
            }
            fs::canonicalize(&candidate).map_err(|_| "无法解析资源缓存目录".to_string())?
        }
        _ => instance_dir.join("assets"),
    };
    if !assets_dir.join("indexes").join(format!("{}.json", asset_index_id)).is_file() {
        return Err("缺少 Minecraft 资源索引文件".to_string());
    }
    let custom_jvm = validate_jvm_arguments(&settings.jvm_arguments)?;
    let mut args: Vec<String> = Vec::new();
    args.push(format!("-Xms{}M", settings.min_memory_mb));
    args.push(format!("-Xmx{}M", settings.max_memory_mb));
    args.extend(custom_jvm);
    args.push(format!("-Djava.library.path={}", plain_path(&natives_dir)));
    args.push("-Dminecraft.launcher.brand=SpyglassLauncher".to_string());
    args.push(format!("-Dminecraft.launcher.version={}", env!("CARGO_PKG_VERSION")));
    args.push("-cp".to_string());
    args.push(classpath);
    args.push(main_class);

    let template = forge_json
        .get("minecraftArguments")
        .and_then(Value::as_str)
        .or_else(|| base_json.get("minecraftArguments").and_then(Value::as_str))
        .ok_or_else(|| "版本 JSON 缺少 minecraftArguments".to_string())?;
    let replacements: [(&str, String); 10] = [
        ("${auth_player_name}", session.name.clone()),
        ("${version_name}", forge_id.clone()),
        ("${game_directory}", plain_path(&game_dir)),
        ("${assets_root}", plain_path(&assets_dir)),
        ("${assets_index_name}", asset_index_id.to_string()),
        ("${auth_uuid}", session.profile_id.clone()),
        ("${auth_access_token}", session.access_token.clone()),
        ("${user_properties}", "{}".to_string()),
        ("${user_type}", "mojang".to_string()),
        ("${version_type}", "release".to_string()),
    ];
    for token in template.split_whitespace() {
        let mut value = token.to_string();
        for (placeholder, replacement) in &replacements {
            if value.contains(placeholder) {
                value = value.replace(placeholder, replacement);
            }
        }
        if value.contains("${") {
            return Err(format!("版本模板包含未支持的占位符: {}", value));
        }
        args.push(value);
    }
    args.push("--width".to_string());
    args.push(settings.window_width.to_string());
    args.push("--height".to_string());
    args.push(settings.window_height.to_string());
    if args.iter().any(|arg| arg == &session.access_token && session.access_token.is_empty()) {
        return Err("认证会话缺少访问令牌".to_string());
    }
    Ok(LaunchCommand {
        executable: java_path.to_string(),
        args,
        working_dir: game_dir.clone(),
        log_path: instance_dir.join("logs").join(format!("game-{}.log", unix_time_ms())),
    })
}

fn find_forge_version(versions_dir: &Path) -> Result<(String, Value), String> {
    let entries = fs::read_dir(versions_dir).map_err(|_| "无法读取版本目录".to_string())?;
    for entry in entries.filter_map(Result::ok) {
        let name = entry.file_name().to_string_lossy().to_string();
        if name == "1.8.9" || !name.starts_with("1.8.9-forge") || !entry.path().is_dir() {
            continue;
        }
        let json_path = entry.path().join(format!("{}.json", name));
        if let Ok(text) = fs::read_to_string(&json_path) {
            if let Ok(value) = serde_json::from_str::<Value>(&text) {
                if value.get("inheritsFrom").and_then(Value::as_str) == Some("1.8.9") {
                    return Ok((name, value));
                }
            }
        }
    }
    Err("未找到 Forge 1.8.9 版本 JSON，请重新安装实例".to_string())
}

fn path_from_slash(relative: &str) -> PathBuf {
    relative.split('/').fold(PathBuf::new(), |path, part| path.join(part))
}

#[cfg(test)]
mod tests {
    use crate::models::settings::LauncherSettings;
    use std::time::{SystemTime, UNIX_EPOCH};

    use super::*;

    fn temp_instance(name: &str) -> (PathBuf, GameInstance) {
        let root = std::env::temp_dir().join(format!("spyglass-launch-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()));
        let dir = root.join("instance");
        let versions = dir.join("versions");
        let libs = dir.join("libraries");
        fs::create_dir_all(versions.join("1.8.9").join("natives")).unwrap();
        fs::create_dir_all(&libs).unwrap();
        fs::create_dir_all(dir.join("assets").join("indexes")).unwrap();
        fs::create_dir_all(dir.join("logs")).unwrap();
        fs::write(dir.join(".spyglass-installed"), b"{}").unwrap();
        fs::write(versions.join("1.8.9").join("1.8.9.jar"), b"client").unwrap();
        fs::write(dir.join("assets").join("indexes").join("1.8.json"), b"{}").unwrap();
        let base = serde_json::json!({
            "id": "1.8.9",
            "mainClass": "net.minecraft.client.main.Main",
            "minecraftArguments": "--username ${auth_player_name} --version ${version_name} --gameDir ${game_directory} --assetsDir ${assets_root} --assetIndex ${assets_index_name} --uuid ${auth_uuid} --accessToken ${auth_access_token} --userProperties ${user_properties} --userType ${user_type}",
            "assetIndex": {"id": "1.8"},
            "libraries": [{"name": "a:base:1", "downloads": {"artifact": {"path": "a/base/1/base-1.jar"}}}]
        });
        fs::write(versions.join("1.8.9").join("1.8.9.json"), serde_json::to_vec(&base).unwrap()).unwrap();
        fs::create_dir_all(libs.join("a/base/1")).unwrap();
        fs::write(libs.join("a/base/1/base-1.jar"), b"base").unwrap();
        let forge_id = "1.8.9-forge1.8.9-11.15.1.2318-1.8.9";
        let forge = serde_json::json!({
            "id": forge_id,
            "inheritsFrom": "1.8.9",
            "mainClass": "net.minecraft.launchwrapper.Launch",
            "minecraftArguments": "--username ${auth_player_name} --version ${version_name} --gameDir ${game_directory} --assetsDir ${assets_root} --assetIndex ${assets_index_name} --uuid ${auth_uuid} --accessToken ${auth_access_token} --userProperties ${user_properties} --userType ${user_type} --tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker",
            "libraries": [
                {"name": "net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9"},
                {"name": "net.minecraft:launchwrapper:1.12"},
                {"name": "org.ow2.asm:asm-all:5.0.3"},
                {"name": "jline:jline:2.13", "clientreq": false}
            ]
        });
        fs::create_dir_all(versions.join(forge_id)).unwrap();
        fs::write(versions.join(forge_id).join(format!("{}.json", forge_id)), serde_json::to_vec(&forge).unwrap()).unwrap();
        for relative in [
            "net/minecraftforge/forge/1.8.9-11.15.1.2318-1.8.9/forge-1.8.9-11.15.1.2318-1.8.9.jar",
            "net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar",
            "org/ow2/asm/asm-all/5.0.3/asm-all-5.0.3.jar",
        ] {
            let path = libs.join(path_from_slash(relative));
            fs::create_dir_all(path.parent().unwrap()).unwrap();
            fs::write(path, b"lib").unwrap();
        }
        let instance = GameInstance {
            id: "test-instance".to_string(),
            name: "Test".to_string(),
            minecraft_version: "1.8.9".to_string(),
            loader: "forge".to_string(),
            loader_version: "11.15.1.2318".to_string(),
            directory: dir.to_string_lossy().into_owned(),
            created_at: 1,
            install_state: "installed".to_string(),
        };
        (root, instance)
    }

    #[test]
    fn builds_structured_launch_command_with_forge_main_and_redacted_debug() {
        let (root, instance) = temp_instance("command");
        let session = LaunchSession {
            profile_id: "abcdef0123456789abcdef0123456789".to_string(),
            name: "TestPlayer".to_string(),
            access_token: "dummy-access-token-for-unit-test".to_string(),
        };
        assert!(!format!("{:?}", session).contains("dummy-access-token"));
        let mut settings = LauncherSettings::default();
        settings.min_memory_mb = 512;
        settings.max_memory_mb = 2048;
        settings.jvm_arguments = vec!["-XX:+UseG1GC".to_string()];
        let spec = build_launch_command(&instance, "java.exe", &settings, &session, None, None).unwrap();
        assert_eq!("java.exe", spec.executable);
        assert!(spec.working_dir.ends_with("instance"));
        let cp_index = spec.args.iter().position(|arg| arg == "-cp").unwrap();
        assert_eq!("net.minecraft.launchwrapper.Launch", spec.args[cp_index + 2]);
        assert!(spec.args.contains(&"-Xms512M".to_string()));
        assert!(spec.args.contains(&"-Xmx2048M".to_string()));
        assert!(spec.args.contains(&"-XX:+UseG1GC".to_string()));
        assert!(spec.args.iter().any(|arg| arg == "net.minecraftforge.fml.common.launcher.FMLTweaker"));
        assert!(spec.args.iter().any(|arg| arg == "TestPlayer"));
        assert!(spec.args.iter().any(|arg| arg == "dummy-access-token-for-unit-test"));
        assert!(spec.args.windows(2).any(|pair| pair[0] == "--width" && pair[1] == "854"));
        assert!(spec.args.windows(2).any(|pair| pair[0] == "--height" && pair[1] == "480"));
        assert!(spec.args.iter().any(|arg| arg == "abcdef0123456789abcdef0123456789"));
        let classpath = spec.args.iter().find(|arg| arg.contains("launchwrapper-1.12.jar")).unwrap();
        assert!(classpath.contains("forge-1.8.9-11.15.1.2318-1.8.9.jar"));
        assert!(classpath.contains("asm-all-5.0.3.jar"));
        assert!(classpath.contains("1.8.9.jar"));
        assert!(!classpath.contains("jline"));
        fs::remove_dir_all(&root).ok();
    }

    #[test]
    fn uses_configured_game_and_cache_directories_when_present() {
        let (root, instance) = temp_instance("custom-dirs");
        let custom_game = root.join("custom-game");
        let custom_cache = root.join("custom-cache");
        fs::create_dir_all(custom_cache.join("indexes")).unwrap();
        fs::write(custom_cache.join("indexes").join("1.8.json"), b"{}").unwrap();
        let session = LaunchSession {
            profile_id: "abcdef0123456789abcdef0123456789".to_string(),
            name: "TestPlayer".to_string(),
            access_token: "dummy-access-token-for-unit-test".to_string(),
        };
        let mut settings = LauncherSettings::default();
        settings.game_directory = Some(custom_game.to_string_lossy().into_owned());
        settings.cache_directory = Some(custom_cache.to_string_lossy().into_owned());
        let default_game = root.join("default-game");
        let default_cache = root.join("default-cache");
        let spec = build_launch_command(&instance, "java.exe", &settings, &session, Some(&default_game), Some(&default_cache)).unwrap();
        let game = fs::canonicalize(&custom_game).unwrap();
        let cache = fs::canonicalize(&custom_cache).unwrap();
        assert_eq!(spec.working_dir, game);
        assert!(spec.args.iter().any(|arg| arg == &plain_path(&game)));
        assert!(spec.args.iter().any(|arg| arg == &plain_path(&cache)));
        assert!(!spec.args.iter().any(|arg| arg == &plain_path(&default_game)));
        assert!(!default_game.exists());

        settings.game_directory = None;
        settings.cache_directory = None;
        let spec = build_launch_command(&instance, "java.exe", &settings, &session, Some(&default_game), Some(&default_cache)).unwrap();
        assert_eq!(spec.working_dir, fs::canonicalize(&default_game).unwrap());
        assert!(spec.args.iter().any(|arg| arg.ends_with("instance\\assets") || arg.ends_with("instance/assets")));
        fs::remove_dir_all(&root).ok();
    }

    #[test]
    fn refuses_to_build_command_for_uninstalled_instance() {
        let (root, mut instance) = temp_instance("uninstalled");
        fs::remove_file(Path::new(&instance.directory).join(".spyglass-installed")).unwrap();
        instance.install_state = "not_installed".to_string();
        let session = LaunchSession {
            profile_id: "abc".to_string(),
            name: "Test".to_string(),
            access_token: "token".to_string(),
        };
        let error = match build_launch_command(&instance, "java.exe", &LauncherSettings::default(), &session, None, None) {
            Err(error) => error,
            Ok(_) => panic!("expected launch command to be rejected"),
        };
        assert!(error.contains("尚未安装"));
        fs::remove_dir_all(&root).ok();
    }
}
