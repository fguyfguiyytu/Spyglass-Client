//! Atomic persistence for the launcher's own settings file.

use crate::models::settings::{LauncherSettings, SETTINGS_MANIFEST_VERSION};
use std::fs::{self, OpenOptions};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

pub struct SettingsRepository {
    root: PathBuf,
    file: PathBuf,
}

pub enum LoadedSettings {
    Valid(LauncherSettings),
    Missing,
    Unusable(String),
}

impl SettingsRepository {
    pub fn new(root: &Path) -> Result<Self, String> {
        fs::create_dir_all(root).map_err(|_| "无法创建设置目录".to_string())?;
        Ok(Self { root: root.to_path_buf(), file: root.join("settings.json") })
    }

    pub fn path(&self) -> &Path {
        &self.file
    }

    pub fn load(&self) -> LoadedSettings {
        match fs::read_to_string(&self.file) {
            Ok(text) => match serde_json::from_str::<LauncherSettings>(&text) {
                Ok(settings) => {
                    if settings.manifest_version != SETTINGS_MANIFEST_VERSION {
                        LoadedSettings::Unusable("发现不受支持的 settings.json 版本，未覆盖原文件".to_string())
                    } else {
                        LoadedSettings::Valid(settings)
                    }
                }
                Err(_) => LoadedSettings::Unusable("settings.json 损坏或格式未知，当前使用默认值且未覆盖原文件".to_string()),
            },
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => LoadedSettings::Missing,
            Err(_) => LoadedSettings::Unusable("无法读取 settings.json，当前使用默认值".to_string()),
        }
    }

    pub fn save(&self, settings: &LauncherSettings) -> Result<(), String> {
        // Preserve an unrecognized/corrupt existing file instead of silently destroying it.
        if self.file.exists() && !matches!(self.load(), LoadedSettings::Valid(_) | LoadedSettings::Missing) {
            let nonce = SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_nanos()).unwrap_or(0);
            let backup = self.root.join(format!("settings.json.unrecognized-{}", nonce));
            fs::rename(&self.file, &backup).map_err(|_| "无法备份无法识别的 settings.json".to_string())?;
        }
        let mut payload = serde_json::to_string_pretty(settings)
            .map_err(|_| "无法序列化启动器设置".to_string())?
            .into_bytes();
        payload.push(b'\n');
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_nanos()).unwrap_or(0);
        let temp = self.root.join(format!("settings.json.tmp-{}-{}", std::process::id(), nonce));
        let result = (|| -> Result<(), String> {
            let mut file = OpenOptions::new()
                .write(true)
                .create_new(true)
                .open(&temp)
                .map_err(|_| "无法创建设置临时文件".to_string())?;
            file.write_all(&payload).map_err(|_| "无法写入设置临时文件".to_string())?;
            file.sync_all().map_err(|_| "无法刷新设置临时文件".to_string())?;
            drop(file);
            fs::rename(&temp, &self.file).map_err(|_| "无法提交设置文件".to_string())
        })();
        if result.is_err() {
            let _ = fs::remove_file(&temp);
        }
        result
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-settings-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()))
    }

    #[test]
    fn missing_returns_missing_and_round_trips_settings() {
        let root = temp_root("roundtrip");
        let repo = SettingsRepository::new(&root).unwrap();
        assert!(matches!(repo.load(), LoadedSettings::Missing));
        let mut settings = LauncherSettings::default();
        settings.min_memory_mb = 512;
        settings.max_memory_mb = 4096;
        settings.jvm_arguments = vec!["-XX:+UseG1GC".to_string()];
        settings.game_directory = Some("D:\\Games\\Spyglass".to_string());
        repo.save(&settings).unwrap();
        match repo.load() {
            LoadedSettings::Valid(loaded) => assert_eq!(settings, loaded),
            _ => panic!("expected valid settings"),
        }
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn corrupt_file_is_not_overwritten_on_load_and_is_backed_up_on_explicit_save() {
        let root = temp_root("corrupt");
        let repo = SettingsRepository::new(&root).unwrap();
        fs::write(repo.path(), b"not json").unwrap();
        assert!(matches!(repo.load(), LoadedSettings::Unusable(_)));
        assert_eq!(b"not json", fs::read(repo.path()).unwrap().as_slice());
        repo.save(&LauncherSettings::default()).unwrap();
        assert!(matches!(repo.load(), LoadedSettings::Valid(_)));
        let backups: Vec<_> = fs::read_dir(&root).unwrap()
            .filter_map(Result::ok)
            .filter(|entry| entry.file_name().to_string_lossy().contains("unrecognized-"))
            .collect();
        assert_eq!(1, backups.len());
        assert_eq!(b"not json", fs::read(backups[0].path()).unwrap().as_slice());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_unknown_manifest_version_without_overwrite() {
        let root = temp_root("version");
        let repo = SettingsRepository::new(&root).unwrap();
        fs::write(repo.path(), br#"{"manifestVersion":99,"windowWidth":800}"#).unwrap();
        assert!(matches!(repo.load(), LoadedSettings::Unusable(_)));
        assert!(fs::read_to_string(repo.path()).unwrap().contains("\"manifestVersion\":99"));
        let _ = fs::remove_dir_all(&root);
    }
}
