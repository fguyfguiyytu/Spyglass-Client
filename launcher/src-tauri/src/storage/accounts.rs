//! Atomic JSON metadata repository for non-secret account summaries.
//! Token material is never accepted by this type.

use crate::services::auth::models::{AccountMetadata, StoredAccountMetadata};
use std::fs::{self, OpenOptions};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

pub struct AccountRepository {
    root: PathBuf,
    metadata_file: PathBuf,
}

impl AccountRepository {
    pub fn new(config_root: &Path) -> Result<Self, String> {
        let metadata_file = config_root.join("accounts.json");
        fs::create_dir_all(config_root).map_err(|_| "无法创建启动器配置目录".to_string())?;
        Ok(Self { root: config_root.to_path_buf(), metadata_file })
    }

    pub fn load(&self) -> Result<AccountMetadata, String> {
        match fs::read_to_string(&self.metadata_file) {
            Ok(text) => {
                let metadata: AccountMetadata =
                    serde_json::from_str(&text).map_err(|_| "账号元数据文件损坏，未做自动覆盖".to_string())?;
                validate_metadata(&metadata)?;
                Ok(metadata)
            }
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(AccountMetadata::default()),
            Err(_) => Err("无法读取账号元数据文件".to_string()),
        }
    }

    pub fn save(&self, metadata: &AccountMetadata) -> Result<(), String> {
        validate_metadata(metadata)?;
        let json = serde_json::to_string_pretty(metadata).map_err(|_| "无法序列化账号元数据".to_string())?;
        let mut payload = json.into_bytes();
        payload.push(b'\n');
        let nonce = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|duration| duration.as_nanos())
            .unwrap_or(0);
        let temp = self.root.join(format!("accounts.json.tmp-{}-{}", std::process::id(), nonce));
        let write_result = (|| -> Result<(), String> {
            let mut file = OpenOptions::new()
                .write(true)
                .create_new(true)
                .open(&temp)
                .map_err(|_| "无法创建账号元数据临时文件".to_string())?;
            file.write_all(&payload).map_err(|_| "无法写入账号元数据".to_string())?;
            file.sync_all().map_err(|_| "无法刷新账号元数据".to_string())?;
            drop(file);
            fs::rename(&temp, &self.metadata_file).map_err(|_| "无法提交账号元数据".to_string())
        })();
        if write_result.is_err() {
            let _ = fs::remove_file(&temp);
        }
        write_result
    }
}

fn validate_metadata(metadata: &AccountMetadata) -> Result<(), String> {
    if metadata.manifest_version != 1 {
        return Err("不支持的账号元数据版本".to_string());
    }
    let mut seen = std::collections::HashSet::new();
    for account in &metadata.accounts {
        validate_account(account)?;
        if !seen.insert(account.id.clone()) {
            return Err("账号元数据包含重复 ID".to_string());
        }
    }
    if let Some(active) = &metadata.active_account_id {
        if !metadata.accounts.iter().any(|account| account.id == *active) {
            return Err("当前账号引用不存在".to_string());
        }
    }
    Ok(())
}

pub fn validate_account(account: &StoredAccountMetadata) -> Result<(), String> {
    let valid_id = !account.id.is_empty()
        && account.id.len() <= 64
        && account.id.bytes().all(|byte| byte.is_ascii_lowercase() || byte.is_ascii_digit() || byte == b'-');
    if !valid_id {
        return Err("账号 ID 格式无效".to_string());
    }
    let name_chars = account.name.chars().count();
    if account.name.trim().is_empty()
        || name_chars > 32
        || account.name.chars().any(|character| character.is_control())
    {
        return Err("账号名格式无效".to_string());
    }
    if account.account_type != "microsoft" {
        return Err("不支持的账号类型".to_string());
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_root(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("spyglass-accounts-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()))
    }

    #[test]
    fn metadata_round_trip_and_atomic_overwrite() {
        let root = temp_root("roundtrip");
        let repo = AccountRepository::new(&root).unwrap();
        assert_eq!(0, repo.load().unwrap().accounts.len());
        let mut metadata = AccountMetadata {
            manifest_version: 1,
            accounts: vec![StoredAccountMetadata {
                id: "0123456789abcdef0123456789abcdef".to_string(),
                name: "PlayerOne".to_string(),
                account_type: "microsoft".to_string(),
                needs_reauth: false,
            }],
            active_account_id: Some("0123456789abcdef0123456789abcdef".to_string()),
        };
        repo.save(&metadata).unwrap();
        let loaded = repo.load().unwrap();
        assert_eq!(metadata, loaded);
        metadata.accounts[0].needs_reauth = true;
        repo.save(&metadata).unwrap();
        assert!(repo.load().unwrap().accounts[0].needs_reauth);
        let leftovers: Vec<_> = fs::read_dir(&root).unwrap()
            .filter_map(Result::ok)
            .filter(|entry| entry.file_name().to_string_lossy().contains(".tmp-"))
            .collect();
        assert!(leftovers.is_empty());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn corrupted_metadata_is_not_overwritten() {
        let root = temp_root("corrupt");
        let repo = AccountRepository::new(&root).unwrap();
        fs::write(root.join("accounts.json"), b"{not valid json").unwrap();
        assert!(repo.load().is_err());
        assert_eq!(b"{not valid json", fs::read(root.join("accounts.json")).unwrap().as_slice());
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_unsafe_or_inconsistent_metadata() {
        let root = temp_root("invalid");
        let repo = AccountRepository::new(&root).unwrap();
        let mut metadata = AccountMetadata {
            manifest_version: 1,
            accounts: vec![StoredAccountMetadata {
                id: "../escape".to_string(),
                name: "Bad".to_string(),
                account_type: "microsoft".to_string(),
                needs_reauth: false,
            }],
            active_account_id: None,
        };
        assert!(repo.save(&metadata).is_err());
        metadata.accounts[0].id = "validid".to_string();
        metadata.active_account_id = Some("missing".to_string());
        assert!(repo.save(&metadata).is_err());
        let _ = fs::remove_dir_all(&root);
    }
}
