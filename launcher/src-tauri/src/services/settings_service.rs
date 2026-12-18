//! Launcher settings validation, persistence and Java runtime selection.

use crate::models::settings::{
    JavaDetectionResult, JavaRuntime, LauncherSettings, SettingsView, SETTINGS_MANIFEST_VERSION,
};
use crate::services::java;
use crate::storage::settings::{LoadedSettings, SettingsRepository};
use std::fs;
use std::path::{Component, Path, PathBuf};

const MAX_JVM_ARGUMENTS: usize = 128;
const MAX_JVM_ARGUMENT_LENGTH: usize = 2048;
const MIN_MEMORY_MB: u32 = 256;
const MAX_MEMORY_MB: u32 = 131_072;

pub struct SettingsService {
    repository: SettingsRepository,
    default_game_directory: PathBuf,
    default_cache_directory: PathBuf,
}

impl SettingsService {
    pub fn new(config_root: &Path, data_root: &Path) -> Result<Self, String> {
        let repository = SettingsRepository::new(config_root)?;
        Ok(Self {
            repository,
            default_game_directory: data_root.join("minecraft"),
            default_cache_directory: data_root.join("cache"),
        })
    }

    pub fn load_view(&self) -> SettingsView {
        match self.repository.load() {
            LoadedSettings::Valid(settings) => match self.validate_common(settings, false) {
                Ok(clean) => self.view(clean, None),
                Err(error) => self.view(LauncherSettings::default(), Some(format!("已保存的设置无效，当前使用默认值且未覆盖原文件: {}", error))),
            },
            LoadedSettings::Missing => self.view(LauncherSettings::default(), None),
            LoadedSettings::Unusable(warning) => self.view(LauncherSettings::default(), Some(warning)),
        }
    }

    pub fn save(&self, settings: LauncherSettings) -> Result<SettingsView, String> {
        let clean = self.validate_common(settings, true)?;
        self.repository.save(&clean)?;
        Ok(self.view(clean, None))
    }

    pub fn detect_java(&self) -> JavaDetectionResult {
        let manual = match self.repository.load() {
            LoadedSettings::Valid(settings) => settings.java_path,
            _ => None,
        };
        let mut warning: Option<String> = None;
        let mut runtimes = java::discover_runtimes();
        let mut manual_runtime: Option<JavaRuntime> = None;
        if let Some(path_text) = manual.as_deref().map(str::trim).filter(|value| !value.is_empty()) {
            match java::inspect_java(Path::new(path_text)) {
                Ok(runtime) => {
                    manual_runtime = Some(runtime.clone());
                    if !runtimes.iter().any(|existing| paths_equal(&existing.path, &runtime.path)) {
                        runtimes.push(runtime.clone());
                    }
                    if !runtime.java8_compatible {
                        warning = Some(format!(
                            "当前指定的 Java {} 不兼容 Minecraft 1.8.9（需要 Java 8）；自动检测将优先选择兼容的 Java 8。",
                            runtime.version
                        ));
                    }
                }
                Err(error) => {
                    warning = Some(format!("当前指定的 Java 路径不可用：{}。可重新检测或修改 Java 路径。", error));
                }
            }
        }
        java::sort_runtimes(&mut runtimes);
        let selected: Option<JavaRuntime> = manual_runtime
            .filter(|runtime| runtime.java8_compatible && runtimes.iter().any(|item| paths_equal(&item.path, &runtime.path)))
            .or_else(|| runtimes.iter().find(|runtime| runtime.java8_compatible).cloned());
        if selected.is_none() && warning.is_none() {
            warning = Some("未检测到兼容 Minecraft 1.8.9 的 Java 8，请安装 64 位 JDK/JRE 8 或手动指定 java.exe 路径。".to_string());
        }
        JavaDetectionResult {
            selected_path: selected.map(|runtime| runtime.path),
            runtimes,
            warning,
        }
    }

    fn view(&self, settings: LauncherSettings, warning: Option<String>) -> SettingsView {
        SettingsView {
            settings,
            default_game_directory: self.default_game_directory.to_string_lossy().into_owned(),
            default_cache_directory: self.default_cache_directory.to_string_lossy().into_owned(),
            warning,
        }
    }

    fn validate_common(&self, mut settings: LauncherSettings, inspect_java: bool) -> Result<LauncherSettings, String> {
        settings.manifest_version = SETTINGS_MANIFEST_VERSION;
        if settings.window_width < 320 || settings.window_width > 7680 {
            return Err("游戏窗口宽度必须在 320 到 7680 之间".to_string());
        }
        if settings.window_height < 240 || settings.window_height > 4320 {
            return Err("游戏窗口高度必须在 240 到 4320 之间".to_string());
        }
        if settings.min_memory_mb < MIN_MEMORY_MB || settings.min_memory_mb > MAX_MEMORY_MB {
            return Err(format!("最小内存必须在 {} MB 到 {} MB 之间", MIN_MEMORY_MB, MAX_MEMORY_MB));
        }
        if settings.max_memory_mb < MIN_MEMORY_MB || settings.max_memory_mb > MAX_MEMORY_MB {
            return Err(format!("最大内存必须在 {} MB 到 {} MB 之间", MIN_MEMORY_MB, MAX_MEMORY_MB));
        }
        if settings.min_memory_mb > settings.max_memory_mb {
            return Err("最小内存不能大于最大内存".to_string());
        }
        settings.jvm_arguments = validate_jvm_arguments(&settings.jvm_arguments)?;

        settings.java_path = match settings.java_path.as_deref().map(str::trim).filter(|value| !value.is_empty()) {
            Some(raw) => {
                validate_path_text(raw, "Java 路径")?;
                if inspect_java {
                    let runtime = java::inspect_java(Path::new(raw))?;
                    if !runtime.java8_compatible {
                        return Err(format!(
                            "所选 Java 版本为 {}（主版本 {}），Minecraft 1.8.9 需要 Java 8",
                            runtime.version, runtime.major
                        ));
                    }
                    Some(runtime.path)
                } else {
                    Some(raw.to_string())
                }
            }
            None => None,
        };
        settings.game_directory = normalize_optional_directory(settings.game_directory, "游戏目录")?;
        settings.cache_directory = normalize_optional_directory(settings.cache_directory, "资源缓存目录")?;
        Ok(settings)
    }
}

fn paths_equal(first: &str, second: &str) -> bool {
    let left = fs::canonicalize(first).unwrap_or_else(|_| PathBuf::from(first));
    let right = fs::canonicalize(second).unwrap_or_else(|_| PathBuf::from(second));
    if cfg!(target_os = "windows") {
        left.to_string_lossy().eq_ignore_ascii_case(&right.to_string_lossy())
    } else {
        left == right
    }
}

pub fn validate_jvm_arguments(arguments: &[String]) -> Result<Vec<String>, String> {
    if arguments.len() > MAX_JVM_ARGUMENTS {
        return Err(format!("自定义 JVM 参数最多 {} 个", MAX_JVM_ARGUMENTS));
    }
    let mut cleaned = Vec::new();
    for argument in arguments {
        let trimmed = argument.trim();
        if trimmed.is_empty() {
            continue;
        }
        if trimmed.len() > MAX_JVM_ARGUMENT_LENGTH {
            return Err("单个 JVM 参数过长".to_string());
        }
        if trimmed.chars().any(|character| character.is_control()) {
            return Err("JVM 参数包含非法控制字符".to_string());
        }
        let lower = trimmed.to_ascii_lowercase();
        let dangerous = lower.starts_with("-javaagent")
            || lower.starts_with("-agentlib")
            || lower.starts_with("-agentpath")
            || lower.starts_with("-xrun")
            || lower.starts_with("-xx:onerror")
            || lower.starts_with("-xx:onoutofmemoryerror")
            || lower.starts_with("-xx:compilecommand")
            || lower.starts_with("-djava.security.manager")
            || lower == "-jar"
            || trimmed.starts_with('@');
        if dangerous {
            return Err(format!("出于安全原因不允许使用 JVM 参数：{}", trimmed));
        }
        cleaned.push(trimmed.to_string());
    }
    Ok(cleaned)
}

fn validate_path_text(raw: &str, label: &str) -> Result<(), String> {
    if raw.len() > 1024 {
        return Err(format!("{}过长", label));
    }
    if raw.chars().any(|character| character.is_control()) {
        return Err(format!("{}包含非法控制字符", label));
    }
    if !Path::new(raw).is_absolute() {
        return Err(format!("{}必须是绝对路径", label));
    }
    if Path::new(raw).components().any(|component| matches!(component, Component::ParentDir)) {
        return Err(format!("{}不能包含上级目录 (..)", label));
    }
    Ok(())
}

fn normalize_optional_directory(value: Option<String>, label: &str) -> Result<Option<String>, String> {
    let Some(raw) = value.as_deref().map(str::trim).filter(|text| !text.is_empty()) else {
        return Ok(None);
    };
    validate_path_text(raw, label)?;
    let path = Path::new(raw);
    if path.exists() {
        let metadata = fs::symlink_metadata(path).map_err(|_| format!("无法检查{}", label))?;
        if metadata.file_type().is_symlink() {
            return Err(format!("{}不能是符号链接", label));
        }
        if !metadata.is_dir() {
            return Err(format!("{}必须是文件夹", label));
        }
        let canonical = fs::canonicalize(path).map_err(|_| format!("无法解析{}", label))?;
        let text = canonical.to_string_lossy();
        return Ok(Some(text.strip_prefix(r"\\?\").unwrap_or(&text).to_string()));
    }
    Ok(Some(raw.to_string()))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-settings-service-{}-{}-{}", name, std::process::id(),
            std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_nanos()))
    }

    fn service(name: &str) -> (SettingsService, PathBuf) {
        let root = temp_root(name);
        let svc = SettingsService::new(&root.join("config"), &root.join("data")).unwrap();
        (svc, root)
    }

    #[test]
    fn defaults_are_valid_and_saved_settings_round_trip() {
        let (svc, root) = service("roundtrip");
        let initial = svc.load_view();
        assert!(initial.warning.is_none());
        assert_eq!(854, initial.settings.window_width);
        assert_eq!(1024, initial.settings.max_memory_mb);
        assert!(initial.default_game_directory.ends_with("minecraft"));

        let mut settings = initial.settings.clone();
        settings.window_width = 1280;
        settings.window_height = 720;
        settings.min_memory_mb = 512;
        settings.max_memory_mb = 4096;
        settings.jvm_arguments = vec!["-XX:+UseG1GC".to_string(), " -XX:+DisableExplicitGC ".to_string(), "".to_string()];
        let saved = svc.save(settings).unwrap();
        assert_eq!(vec!["-XX:+UseG1GC".to_string(), "-XX:+DisableExplicitGC".to_string()], saved.settings.jvm_arguments);
        // Re-open the same repository to confirm actual persistence.
        let reopened = SettingsService::new(&root.join("config"), &root.join("data")).unwrap().load_view();
        assert_eq!(1280, reopened.settings.window_width);
        assert_eq!(4096, reopened.settings.max_memory_mb);
        assert_eq!(2, reopened.settings.jvm_arguments.len());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_invalid_memory_and_window_ranges() {
        let (svc, root) = service("validation");
        let mut settings = LauncherSettings::default();
        settings.min_memory_mb = 2048;
        settings.max_memory_mb = 1024;
        assert!(svc.save(settings.clone()).unwrap_err().contains("最小内存"));
        settings.min_memory_mb = 256;
        settings.window_width = 10;
        assert!(svc.save(settings.clone()).unwrap_err().contains("宽度"));
        settings.window_width = 854;
        settings.max_memory_mb = 999_999;
        assert!(svc.save(settings).unwrap_err().contains("最大内存"));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn blocks_dangerous_jvm_arguments() {
        assert!(validate_jvm_arguments(&["-javaagent:C:\\evil.jar".to_string()]).is_err());
        assert!(validate_jvm_arguments(&["-agentlib:jdwp=transport=dt_socket".to_string()]).is_err());
        assert!(validate_jvm_arguments(&["-XX:OnError=calc.exe".to_string()]).is_err());
        assert!(validate_jvm_arguments(&["@argfile".to_string()]).is_err());
        assert!(validate_jvm_arguments(&["-jar".to_string()]).is_err());
        assert!(validate_jvm_arguments(&["-Xmx2G".to_string(), "-Dspyglass.test=true".to_string()]).is_ok());
    }

    #[test]
    fn rejects_relative_traversal_and_non_directory_paths() {
        let (svc, root) = service("paths");
        let mut settings = LauncherSettings::default();
        settings.game_directory = Some("relative\\minecraft".to_string());
        assert!(svc.save(settings.clone()).unwrap_err().contains("绝对路径"));
        settings.game_directory = Some("C:\\Games\\..\\Windows".to_string());
        assert!(svc.save(settings.clone()).unwrap_err().contains("上级目录"));
        let file = root.join("a-file");
        fs::create_dir_all(&root).unwrap();
        fs::write(&file, b"x").unwrap();
        settings.game_directory = Some(file.to_string_lossy().into_owned());
        assert!(svc.save(settings).unwrap_err().contains("文件夹"));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn manual_java_path_must_be_java8_when_saved() {
        let (svc, root) = service("java");
        let mut settings = LauncherSettings::default();
        settings.java_path = Some("not-existing".to_string());
        assert!(svc.save(settings).is_err());
        let detection = svc.detect_java();
        // Never fabricates a runtime; selected path is only present when a real compatible runtime was found.
        if let Some(path) = &detection.selected_path {
            assert!(detection.runtimes.iter().any(|runtime| &runtime.path == path && runtime.java8_compatible));
        }
        let _ = fs::remove_dir_all(&root);
    }
}
