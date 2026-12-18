//! Official version catalog fetching and managed game-instance lifecycle.
//!
//! Creating an instance only creates its isolated directory skeleton and
//! metadata. It explicitly reports `not_installed` until the real Minecraft and
//! Forge installer exists; no fake installed state is produced.

use crate::models::versions::{
    CreateInstanceRequest, ForgeVersion, GameInstance, InstancesMetadata, MinecraftVersion,
    StoredInstance, VersionCatalog, INSTANCES_MANIFEST_VERSION,
};
use crate::storage::instances::{valid_forge_version, InstancesRepository};
use crate::utils::time::unix_time_ms;
use serde_json::Value;
use std::fs;
use std::path::{Path, PathBuf};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

pub const TARGET_MINECRAFT: &str = "1.8.9";
pub const TARGET_FORGE: &str = "11.15.1.2318";
pub const VERSION_MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
pub const FORGE_MAVEN_METADATA_URL: &str =
    "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml";

pub struct VersionsService {
    repository: InstancesRepository,
    instances_root: PathBuf,
}

impl VersionsService {
    pub fn new(data_root: &Path) -> Result<Self, String> {
        let repository = InstancesRepository::new(data_root)?;
        let instances_root = data_root.join("instances");
        fs::create_dir_all(&instances_root).map_err(|_| "无法创建游戏实例根目录".to_string())?;
        Ok(Self { repository, instances_root })
    }

    pub fn get_instance(&self, instance_id: &str) -> Result<GameInstance, String> {
        let metadata = self.repository.load()?;
        let stored = metadata
            .instances
            .iter()
            .find(|instance| instance.id == instance_id)
            .ok_or_else(|| "找不到指定的游戏实例".to_string())?;
        Ok(self.to_public(stored))
    }

    pub fn list_instances(&self) -> Result<Vec<GameInstance>, String> {
        let metadata = self.repository.load()?;
        let mut instances: Vec<GameInstance> = metadata.instances.iter().map(|stored| self.to_public(stored)).collect();
        instances.sort_by(|a, b| b.created_at.cmp(&a.created_at).then_with(|| a.name.cmp(&b.name)));
        Ok(instances)
    }

    pub fn create_instance(&self, request: CreateInstanceRequest) -> Result<GameInstance, String> {
        let name = validate_name(&request.name)?;
        let minecraft_version = request.minecraft_version.trim().to_string();
        let forge_version = request.forge_version.trim().to_string();
        if minecraft_version != TARGET_MINECRAFT {
            return Err("当前仅支持创建 Minecraft 1.8.9 实例".to_string());
        }
        if !valid_forge_version(&forge_version) {
            return Err("Forge 版本格式无效".to_string());
        }
        let mut metadata = self.repository.load()?;
        self.ensure_instances_root()?;
        let id = allocate_id(&slugify(&name), &metadata, &self.instances_root);
        let directory = self.instances_root.join(&id);
        fs::create_dir_all(&directory).map_err(|_| "无法创建实例目录".to_string())?;
        for sub in ["mods", "config", "resourcepacks", "saves"] {
            if fs::create_dir_all(directory.join(sub)).is_err() {
                let _ = fs::remove_dir_all(&directory);
                return Err(format!("无法创建实例子目录 {}", sub));
            }
        }
        let stored = StoredInstance {
            id: id.clone(),
            name: name.clone(),
            minecraft_version,
            loader: "forge".to_string(),
            loader_version: forge_version,
            created_at: now_millis(),
        };
        metadata.manifest_version = INSTANCES_MANIFEST_VERSION;
        metadata.format = "spyglass-instances".to_string();
        metadata.instances.push(stored.clone());
        if let Err(error) = self.repository.save(&metadata) {
            let _ = fs::remove_dir_all(&directory);
            return Err(error);
        }
        Ok(self.to_public(&stored))
    }

    pub fn copy_instance(&self, instance_id: &str) -> Result<GameInstance, String> {
        let mut metadata = self.repository.load()?;
        let source = metadata
            .instances
            .iter()
            .find(|instance| instance.id == instance_id)
            .cloned()
            .ok_or_else(|| "找不到要复制的实例".to_string())?;
        self.ensure_instances_root()?;
        let source_dir = self.safe_instance_dir(&source.id)?;
        if !source_dir.is_dir() {
            return Err("实例目录不存在，无法复制".to_string());
        }
        let base_id = format!("{}-copy", source.id);
        let limit = 54usize.saturating_sub(base_id.len());
        let id = allocate_id(&truncate_ascii(&base_id, limit.max(1)), &metadata, &self.instances_root);
        let target_dir = self.instances_root.join(&id);
        copy_directory_contents(&source_dir, &target_dir)?;
        let copied_name = copy_name(&source.name);
        let copy = StoredInstance {
            id,
            name: copied_name,
            minecraft_version: source.minecraft_version,
            loader: source.loader,
            loader_version: source.loader_version,
            created_at: now_millis(),
        };
        metadata.instances.push(copy.clone());
        if let Err(error) = self.repository.save(&metadata) {
            let _ = fs::remove_dir_all(&target_dir);
            return Err(error);
        }
        Ok(self.to_public(&copy))
    }

    pub fn delete_instance(&self, instance_id: &str) -> Result<Vec<GameInstance>, String> {
        let mut metadata = self.repository.load()?;
        let index = metadata
            .instances
            .iter()
            .position(|instance| instance.id == instance_id)
            .ok_or_else(|| "找不到要删除的实例".to_string())?;
        let directory = self.safe_instance_dir(instance_id)?;
        if directory.exists() {
            fs::remove_dir_all(&directory).map_err(|_| "无法删除实例目录，请检查文件占用或权限".to_string())?;
        }
        metadata.instances.remove(index);
        self.repository.save(&metadata)?;
        self.list_instances()
    }

    fn ensure_instances_root(&self) -> Result<(), String> {
        if let Ok(metadata) = fs::symlink_metadata(&self.instances_root) {
            if metadata.file_type().is_symlink() || !metadata.is_dir() {
                return Err("实例根目录不是安全目录".to_string());
            }
        } else {
            fs::create_dir_all(&self.instances_root).map_err(|_| "无法创建实例根目录".to_string())?;
        }
        Ok(())
    }

    fn safe_instance_dir(&self, instance_id: &str) -> Result<PathBuf, String> {
        if instance_id.is_empty()
            || instance_id.len() > 64
            || !instance_id.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-')
        {
            return Err("实例 ID 格式无效".to_string());
        }
        self.ensure_instances_root()?;
        let root = fs::canonicalize(&self.instances_root).map_err(|_| "无法解析实例根目录".to_string())?;
        let directory = self.instances_root.join(instance_id);
        if directory.exists() {
            let link_meta = fs::symlink_metadata(&directory).map_err(|_| "无法检查实例目录".to_string())?;
            if link_meta.file_type().is_symlink() || !link_meta.is_dir() {
                return Err("实例目录不是安全目录".to_string());
            }
            let canonical = fs::canonicalize(&directory).map_err(|_| "无法解析实例目录".to_string())?;
            if !canonical.starts_with(&root) {
                return Err("实例目录超出受管根目录".to_string());
            }
            return Ok(directory);
        }
        Ok(directory)
    }

    fn to_public(&self, stored: &StoredInstance) -> GameInstance {
        let directory = self.instances_root.join(&stored.id);
        let install_state = if directory.join(".spyglass-installed").is_file() {
            "installed"
        } else {
            "not_installed"
        };
        GameInstance {
            id: stored.id.clone(),
            name: stored.name.clone(),
            minecraft_version: stored.minecraft_version.clone(),
            loader: stored.loader.clone(),
            loader_version: stored.loader_version.clone(),
            directory: display_path(&directory),
            created_at: stored.created_at,
            install_state: install_state.to_string(),
        }
    }
}

fn validate_name(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.chars().count() > 48 || trimmed.chars().any(|c| c.is_control()) {
        return Err("实例名称必须为 1–48 个可见字符".to_string());
    }
    Ok(trimmed.to_string())
}

fn copy_name(source: &str) -> String {
    let suffix = " Copy";
    let max_source = 48usize.saturating_sub(suffix.len());
    let chars: Vec<char> = source.chars().collect();
    let base: String = chars.into_iter().take(max_source).collect();
    format!("{}{}", base.trim_end(), suffix)
}

fn slugify(name: &str) -> String {
    let mut slug = String::new();
    let mut last_dash = false;
    for character in name.to_ascii_lowercase().chars() {
        if character.is_ascii_alphanumeric() {
            slug.push(character);
            last_dash = false;
        } else if !last_dash && !slug.is_empty() {
            slug.push('-');
            last_dash = true;
        }
    }
    let trimmed = slug.trim_matches('-').to_string();
    let base = if trimmed.is_empty() { "instance".to_string() } else { trimmed };
    truncate_ascii(&base, 36)
}

fn truncate_ascii(value: &str, max: usize) -> String {
    value.chars().take(max).collect::<String>().trim_end_matches('-').to_string()
}

fn allocate_id(base: &str, metadata: &InstancesMetadata, root: &Path) -> String {
    let safe_base = if base.is_empty() { "instance" } else { base };
    let mut candidate = safe_base.to_string();
    let mut counter = 2usize;
    while metadata.instances.iter().any(|instance| instance.id == candidate) || root.join(&candidate).exists() {
        candidate = format!("{}-{}", safe_base, counter);
        counter += 1;
    }
    candidate
}

fn now_millis() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as u64).unwrap_or(0)
}

fn display_path(path: &Path) -> String {
    let text = path.to_string_lossy();
    text.strip_prefix(r"\\?\").unwrap_or(&text).to_string()
}

fn copy_directory_contents(source: &Path, target: &Path) -> Result<(), String> {
    fs::create_dir_all(target).map_err(|_| "无法创建实例副本目录".to_string())?;
    let entries = fs::read_dir(source).map_err(|_| "无法读取实例目录".to_string())?;
    for entry in entries.filter_map(Result::ok) {
        let path = entry.path();
        let metadata = fs::symlink_metadata(&path).map_err(|_| "无法检查实例文件".to_string())?;
        if metadata.file_type().is_symlink() {
            continue;
        }
        let destination = target.join(entry.file_name());
        if metadata.is_dir() {
            copy_directory_contents(&path, &destination)?;
        } else if metadata.is_file() {
            fs::copy(&path, &destination).map_err(|_| "复制实例文件失败".to_string())?;
        }
    }
    Ok(())
}

pub fn parse_mojang_manifest(json_text: &str) -> Result<(String, String, Vec<MinecraftVersion>), String> {
    let value: Value = serde_json::from_str(json_text).map_err(|_| "Mojang 版本清单不是有效 JSON".to_string())?;
    let latest_release = value.pointer("/latest/release").and_then(Value::as_str).unwrap_or("").to_string();
    let latest_snapshot = value.pointer("/latest/snapshot").and_then(Value::as_str).unwrap_or("").to_string();
    let versions = value
        .get("versions")
        .and_then(Value::as_array)
        .ok_or_else(|| "Mojang 版本清单缺少 versions 数组".to_string())?;
    let parsed: Vec<MinecraftVersion> = versions
        .iter()
        .filter_map(|version| {
            let id = version.get("id").and_then(Value::as_str)?.trim();
            if id.is_empty() || id.len() > 64 || id.chars().any(|c| c.is_control()) {
                return None;
            }
            Some(MinecraftVersion {
                id: id.to_string(),
                version_type: version.get("type").and_then(Value::as_str).unwrap_or("unknown").to_string(),
                release_time: version.get("releaseTime").and_then(Value::as_str).unwrap_or("").to_string(),
            })
        })
        .collect();
    if parsed.is_empty() {
        return Err("Mojang 版本清单没有可用版本".to_string());
    }
    Ok((latest_release, latest_snapshot, parsed))
}

pub fn parse_forge_maven(xml: &str, minecraft_version: &str) -> Vec<ForgeVersion> {
    let prefix = format!("{}-", minecraft_version);
    let mut versions: Vec<ForgeVersion> = Vec::new();
    let mut rest = xml;
    while let Some(start) = rest.find("<version>") {
        let after = &rest[start + "<version>".len()..];
        let Some(end) = after.find("</version>") else {
            break;
        };
        let full = after[..end].trim();
        rest = &after[end + "</version>".len()..];
        if let Some(raw_forge) = full.strip_prefix(&prefix) {
            // Forge 1.8.9 artifacts use both `1.8.9-11.15.1.1875` and
            // `1.8.9-11.15.1.2318-1.8.9`; the display version keeps the actual
            // Maven artifact while the numeric forge version normalizes both.
            let forge = raw_forge.strip_suffix(&format!("-{}", minecraft_version)).unwrap_or(raw_forge);
            if valid_forge_version(forge)
                && !versions.iter().any(|existing| existing.forge_version == forge)
            {
                versions.push(ForgeVersion {
                    minecraft_version: minecraft_version.to_string(),
                    forge_version: forge.to_string(),
                    full_version: full.to_string(),
                });
            }
        }
    }
    versions.sort_by(|a, b| {
        let left: Vec<u32> = a.forge_version.split('.').filter_map(|p| p.parse().ok()).collect();
        let right: Vec<u32> = b.forge_version.split('.').filter_map(|p| p.parse().ok()).collect();
        right.cmp(&left)
    });
    versions
}

pub fn fetch_catalog() -> Result<VersionCatalog, String> {
    let agent = ureq::AgentBuilder::new()
        .timeout_connect(Duration::from_secs(10))
        .timeout(Duration::from_secs(20))
        .user_agent("SpyglassLauncher/0.1.0")
        .build();
    let manifest_text = agent
        .get(VERSION_MANIFEST_URL)
        .call()
        .map_err(|error| format!("无法获取 Mojang 官方版本清单: {}", describe_http(&error)))?
        .into_string()
        .map_err(|_| "无法读取 Mojang 官方版本清单".to_string())?;
    let (latest_release, latest_snapshot, minecraft_versions) = parse_mojang_manifest(&manifest_text)?;
    let mut warnings = Vec::new();
    let forge_versions = match agent.get(FORGE_MAVEN_METADATA_URL).call() {
        Ok(response) => match response.into_string() {
            Ok(xml) => parse_forge_maven(&xml, TARGET_MINECRAFT),
            Err(_) => {
                warnings.push("无法读取 Forge Maven 版本元数据；Forge 列表为空".to_string());
                Vec::new()
            }
        },
        Err(error) => {
            warnings.push(format!("无法获取 Forge 官方版本列表: {}；Forge 列表为空", describe_http(&error)));
            Vec::new()
        }
    };
    if forge_versions.is_empty() && warnings.is_empty() {
        warnings.push("Forge Maven 元数据中没有找到 Minecraft 1.8.9 的构建".to_string());
    }
    Ok(VersionCatalog {
        latest_release,
        latest_snapshot,
        minecraft_versions,
        forge_versions,
        target_minecraft: TARGET_MINECRAFT.to_string(),
        target_forge: TARGET_FORGE.to_string(),
        fetched_at_ms: unix_time_ms(),
        warnings,
    })
}

fn describe_http(error: &ureq::Error) -> String {
    match error {
        ureq::Error::Status(status, _) => format!("HTTP {}", status),
        ureq::Error::Transport(transport) => format!("网络错误 ({:?})", transport.kind()),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-versions-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()))
    }

    #[test]
    fn creates_copies_lists_and_deletes_managed_instances() {
        let root = temp_root("lifecycle");
        let service = VersionsService::new(&root).unwrap();
        assert!(service.list_instances().unwrap().is_empty());
        let created = service
            .create_instance(CreateInstanceRequest {
                name: "My PvP".to_string(),
                minecraft_version: "1.8.9".to_string(),
                forge_version: "11.15.1.2318".to_string(),
            })
            .unwrap();
        assert_eq!("my-pvp", created.id);
        assert_eq!("My PvP", created.name);
        assert_eq!("forge", created.loader);
        assert_eq!("11.15.1.2318", created.loader_version);
        assert_eq!("not_installed", created.install_state);
        assert!(Path::new(&created.directory).join("mods").is_dir());
        assert!(Path::new(&created.directory).join("saves").is_dir());
        fs::write(Path::new(&created.directory).join("mods").join("example.txt"), b"data").unwrap();

        let copied = service.copy_instance(&created.id).unwrap();
        assert_eq!("my-pvp-copy", copied.id);
        assert_eq!("My PvP Copy", copied.name);
        assert_eq!(b"data", fs::read(Path::new(&copied.directory).join("mods").join("example.txt")).unwrap().as_slice());
        assert_eq!(2, service.list_instances().unwrap().len());

        let remaining = service.delete_instance(&created.id).unwrap();
        assert_eq!(1, remaining.len());
        assert!(!Path::new(&created.directory).exists());
        assert!(Path::new(&copied.directory).exists());
        let leftover = service.delete_instance(&copied.id).unwrap();
        assert!(leftover.is_empty());
        assert!(!Path::new(&copied.directory).exists());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_invalid_or_traversal_instance_input() {
        let root = temp_root("validation");
        let service = VersionsService::new(&root).unwrap();
        let request = |name: &str, mc: &str, forge: &str| CreateInstanceRequest {
            name: name.to_string(), minecraft_version: mc.to_string(), forge_version: forge.to_string(),
        };
        assert!(service.create_instance(request(" ", "1.8.9", "11.15.1.2318")).is_err());
        assert!(service.create_instance(request("bad\u{0007}", "1.8.9", "11.15.1.2318")).is_err());
        assert!(service.create_instance(request("x", "1.20.1", "11.15.1.2318")).is_err());
        assert!(service.create_instance(request("x", "1.8.9", "../bad")).is_err());
        assert!(service.delete_instance("../escape").is_err());
        assert!(service.copy_instance("missing").is_err());
        let repeated = service.create_instance(request("Same", "1.8.9", "11.15.1.2318")).unwrap();
        let second = service.create_instance(request("Same", "1.8.9", "11.15.1.2318")).unwrap();
        assert_ne!(repeated.id, second.id);
        assert_eq!("same-2", second.id);
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn parses_mojang_manifest_and_forge_maven_versions() {
        let manifest = r#"{"latest":{"release":"1.21.4","snapshot":"25w02a"},"versions":[{"id":"1.8.9","type":"release","releaseTime":"2015-12-09T09:15:00+00:00"},{"id":"25w02a","type":"snapshot","releaseTime":"2025-01-08T12:00:00+00:00"}]}"#;
        let (release, snapshot, versions) = parse_mojang_manifest(manifest).unwrap();
        assert_eq!("1.21.4", release);
        assert_eq!("25w02a", snapshot);
        assert_eq!(2, versions.len());
        assert_eq!("1.8.9", versions[0].id);
        assert!(parse_mojang_manifest("bad").is_err());
        let xml = "<metadata><versioning><versions><version>1.8.9-11.15.1.2318-1.8.9</version><version>1.8.9-11.15.1.2319</version><version>1.7.10-10.13.4.1614</version><version>1.8.9-11.15.1.2318-1.8.9</version></versions></versioning></metadata>";
        let forge = parse_forge_maven(xml, "1.8.9");
        assert_eq!(2, forge.len());
        assert_eq!("11.15.1.2319", forge[0].forge_version);
        assert_eq!("11.15.1.2318", forge[1].forge_version);
        assert_eq!("1.8.9-11.15.1.2318-1.8.9", forge[1].full_version);
    }
}
