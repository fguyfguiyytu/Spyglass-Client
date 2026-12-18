//! Atomic storage for launcher-managed game instance metadata (non-secret).

use crate::models::versions::{InstancesMetadata, StoredInstance, INSTANCES_MANIFEST_VERSION};
use std::fs::{self, OpenOptions};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

pub struct InstancesRepository {
    root: PathBuf,
    file: PathBuf,
}

impl InstancesRepository {
    pub fn new(root: &Path) -> Result<Self, String> {
        fs::create_dir_all(root).map_err(|_| "无法创建实例元数据目录".to_string())?;
        Ok(Self { root: root.to_path_buf(), file: root.join("instances.json") })
    }

    pub fn load(&self) -> Result<InstancesMetadata, String> {
        match fs::read_to_string(&self.file) {
            Ok(text) => {
                let metadata: InstancesMetadata =
                    serde_json::from_str(&text).map_err(|_| "实例元数据文件损坏，未做自动覆盖".to_string())?;
                if metadata.manifest_version != INSTANCES_MANIFEST_VERSION
                    || metadata.format != "spyglass-instances"
                {
                    return Err("不支持的实例元数据格式，未做自动覆盖".to_string());
                }
                validate(&metadata)?;
                Ok(metadata)
            }
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(InstancesMetadata::default()),
            Err(_) => Err("无法读取实例元数据文件".to_string()),
        }
    }

    pub fn save(&self, metadata: &InstancesMetadata) -> Result<(), String> {
        validate(metadata)?;
        let mut payload = serde_json::to_string_pretty(metadata)
            .map_err(|_| "无法序列化实例元数据".to_string())?
            .into_bytes();
        payload.push(b'\n');
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_nanos()).unwrap_or(0);
        let temp = self.root.join(format!("instances.json.tmp-{}-{}", std::process::id(), nonce));
        let result = (|| -> Result<(), String> {
            let mut file = OpenOptions::new()
                .write(true)
                .create_new(true)
                .open(&temp)
                .map_err(|_| "无法创建实例元数据临时文件".to_string())?;
            file.write_all(&payload).map_err(|_| "无法写入实例元数据".to_string())?;
            file.sync_all().map_err(|_| "无法刷新实例元数据".to_string())?;
            drop(file);
            fs::rename(&temp, &self.file).map_err(|_| "无法提交实例元数据".to_string())
        })();
        if result.is_err() {
            let _ = fs::remove_file(&temp);
        }
        result
    }
}

pub fn validate(metadata: &InstancesMetadata) -> Result<(), String> {
    if metadata.manifest_version != INSTANCES_MANIFEST_VERSION || metadata.format != "spyglass-instances" {
        return Err("不支持的实例元数据格式".to_string());
    }
    let mut seen = std::collections::HashSet::new();
    for instance in &metadata.instances {
        validate_instance(instance)?;
        if !seen.insert(instance.id.clone()) {
            return Err("实例元数据包含重复 ID".to_string());
        }
    }
    Ok(())
}

pub fn validate_instance(instance: &StoredInstance) -> Result<(), String> {
    let valid_id = !instance.id.is_empty()
        && instance.id.len() <= 64
        && instance.id.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-');
    if !valid_id {
        return Err("实例 ID 格式无效".to_string());
    }
    let name_len = instance.name.chars().count();
    if instance.name.trim().is_empty() || name_len > 48 || instance.name.chars().any(|c| c.is_control()) {
        return Err("实例名称格式无效（1–48 个可见字符）".to_string());
    }
    if instance.minecraft_version != "1.8.9" {
        return Err("当前仅支持 Minecraft 1.8.9 实例".to_string());
    }
    if instance.loader != "forge" || !valid_forge_version(&instance.loader_version) {
        return Err("Forge 版本格式无效".to_string());
    }
    Ok(())
}

pub fn valid_forge_version(value: &str) -> bool {
    let parts: Vec<&str> = value.split('.').collect();
    parts.len() == 4
        && parts.iter().all(|part| !part.is_empty() && part.len() <= 5 && part.bytes().all(|b| b.is_ascii_digit()))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-instances-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()))
    }

    fn instance() -> StoredInstance {
        StoredInstance {
            id: "test-instance".to_string(),
            name: "Test Instance".to_string(),
            minecraft_version: "1.8.9".to_string(),
            loader: "forge".to_string(),
            loader_version: "11.15.1.2318".to_string(),
            created_at: 10,
        }
    }

    #[test]
    fn metadata_round_trip_and_atomic_overwrite() {
        let root = temp_root("roundtrip");
        let repo = InstancesRepository::new(&root).unwrap();
        assert_eq!(0, repo.load().unwrap().instances.len());
        let mut metadata = InstancesMetadata::default();
        metadata.instances.push(instance());
        repo.save(&metadata).unwrap();
        assert_eq!(metadata, repo.load().unwrap());
        metadata.instances[0].name = "Renamed".to_string();
        repo.save(&metadata).unwrap();
        assert_eq!("Renamed", repo.load().unwrap().instances[0].name);
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn corrupt_metadata_is_not_overwritten() {
        let root = temp_root("corrupt");
        let repo = InstancesRepository::new(&root).unwrap();
        fs::write(root.join("instances.json"), b"not json").unwrap();
        assert!(repo.load().is_err());
        assert_eq!(b"not json", fs::read(root.join("instances.json")).unwrap().as_slice());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_invalid_ids_versions_and_duplicates() {
        let mut metadata = InstancesMetadata::default();
        let mut bad = instance();
        bad.id = "../escape".to_string();
        metadata.instances.push(bad);
        assert!(validate(&metadata).is_err());
        metadata.instances[0] = instance();
        metadata.instances[0].loader_version = "bad".to_string();
        assert!(validate(&metadata).is_err());
        metadata.instances[0] = instance();
        metadata.instances[0].minecraft_version = "1.20.1".to_string();
        assert!(validate(&metadata).is_err());
        metadata.instances[0] = instance();
        metadata.instances.push(instance());
        assert!(validate(&metadata).is_err());
    }
}
