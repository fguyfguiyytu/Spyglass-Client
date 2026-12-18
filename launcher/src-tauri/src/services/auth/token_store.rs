//! Secure token persistence abstraction backed by Windows Credential Manager.
//! Secrets are never written to JSON files or logs.

use std::collections::HashMap;
use std::sync::Mutex;

pub trait TokenStore: Send + Sync {
    fn store(&self, target: &str, secret: &str) -> Result<(), String>;
    fn load(&self, target: &str) -> Result<Option<String>, String>;
    fn delete(&self, target: &str) -> Result<(), String>;
}

pub fn credential_target(account_id: &str) -> String {
    format!("SpyglassLauncher/minecraft/{}", account_id)
}

/// In-memory store for unit tests only; never used by the running launcher.
#[derive(Default)]
pub struct MemoryTokenStore {
    entries: Mutex<HashMap<String, String>>,
}

impl TokenStore for MemoryTokenStore {
    fn store(&self, target: &str, secret: &str) -> Result<(), String> {
        self.entries
            .lock()
            .map_err(|_| "内存令牌存储已损坏".to_string())?
            .insert(target.to_string(), secret.to_string());
        Ok(())
    }

    fn load(&self, target: &str) -> Result<Option<String>, String> {
        Ok(self
            .entries
            .lock()
            .map_err(|_| "内存令牌存储已损坏".to_string())?
            .get(target)
            .cloned())
    }

    fn delete(&self, target: &str) -> Result<(), String> {
        if let Ok(mut entries) = self.entries.lock() {
            entries.remove(target);
        }
        Ok(())
    }
}

#[cfg(windows)]
mod windows_impl {
    use super::TokenStore;
    use std::ffi::c_void;
    use std::ptr;

    const CRED_TYPE_GENERIC: u32 = 1;
    const CRED_PERSIST_LOCAL_MACHINE: u32 = 2;
    const ERROR_NOT_FOUND: u32 = 1168;

    #[repr(C)]
    struct FileTime {
        low: u32,
        high: u32,
    }

    #[repr(C)]
    struct CredentialW {
        flags: u32,
        cred_type: u32,
        target_name: *const u16,
        comment: *const u16,
        last_written: FileTime,
        credential_blob_size: u32,
        credential_blob: *mut u8,
        persist: u32,
        attribute_count: u32,
        attributes: *mut c_void,
        target_alias: *const u16,
        user_name: *const u16,
    }

    #[link(name = "advapi32")]
    extern "system" {
        fn CredWriteW(credential: *const CredentialW, flags: u32) -> i32;
        fn CredReadW(target_name: *const u16, cred_type: u32, flags: u32, credential: *mut *mut CredentialW) -> i32;
        fn CredDeleteW(target_name: *const u16, cred_type: u32, flags: u32) -> i32;
        fn CredFree(buffer: *mut c_void);
    }

    fn wide(value: &str) -> Vec<u16> {
        value.encode_utf16().chain(std::iter::once(0)).collect()
    }

    pub struct WindowsCredentialStore;

    impl TokenStore for WindowsCredentialStore {
        fn store(&self, target: &str, secret: &str) -> Result<(), String> {
            let target_wide = wide(target);
            let user_wide = wide("Spyglass Launcher");
            // Keep a mutable copy so the Windows API can read the blob for the duration of the call.
            let mut blob = secret.as_bytes().to_vec();
            if blob.is_empty() || blob.len() > 2560 {
                return Err("凭据大小超出 Windows 凭据存储限制".to_string());
            }
            let credential = CredentialW {
                flags: 0,
                cred_type: CRED_TYPE_GENERIC,
                target_name: target_wide.as_ptr(),
                comment: ptr::null(),
                last_written: FileTime { low: 0, high: 0 },
                credential_blob_size: blob.len() as u32,
                credential_blob: blob.as_mut_ptr(),
                persist: CRED_PERSIST_LOCAL_MACHINE,
                attribute_count: 0,
                attributes: ptr::null_mut(),
                target_alias: ptr::null(),
                user_name: user_wide.as_ptr(),
            };
            let ok = unsafe { CredWriteW(&credential, 0) };
            if ok == 0 {
                return Err(format!("无法写入 Windows 凭据存储 (错误 {})", std::io::Error::last_os_error().raw_os_error().unwrap_or(0)));
            }
            Ok(())
        }

        fn load(&self, target: &str) -> Result<Option<String>, String> {
            let target_wide = wide(target);
            let mut credential: *mut CredentialW = ptr::null_mut();
            let ok = unsafe { CredReadW(target_wide.as_ptr(), CRED_TYPE_GENERIC, 0, &mut credential) };
            if ok == 0 {
                let code = std::io::Error::last_os_error().raw_os_error().unwrap_or(0) as u32;
                if code == ERROR_NOT_FOUND {
                    return Ok(None);
                }
                return Err(format!("无法读取 Windows 凭据存储 (错误 {})", code));
            }
            if credential.is_null() {
                return Ok(None);
            }
            let result = unsafe {
                let cred = &*credential;
                if cred.credential_blob.is_null() || cred.credential_blob_size == 0 {
                    Ok(Some(String::new()))
                } else {
                    let slice = std::slice::from_raw_parts(cred.credential_blob, cred.credential_blob_size as usize);
                    Ok(Some(String::from_utf8_lossy(slice).into_owned()))
                }
            };
            unsafe { CredFree(credential as *mut c_void) };
            result
        }

        fn delete(&self, target: &str) -> Result<(), String> {
            let target_wide = wide(target);
            let ok = unsafe { CredDeleteW(target_wide.as_ptr(), CRED_TYPE_GENERIC, 0) };
            if ok == 0 {
                let code = std::io::Error::last_os_error().raw_os_error().unwrap_or(0) as u32;
                if code != ERROR_NOT_FOUND {
                    return Err(format!("无法删除 Windows 凭据存储条目 (错误 {})", code));
                }
            }
            Ok(())
        }
    }
}

#[cfg(windows)]
pub use windows_impl::WindowsCredentialStore;

#[cfg(not(windows))]
pub struct WindowsCredentialStore;

#[cfg(not(windows))]
impl TokenStore for WindowsCredentialStore {
    fn store(&self, _target: &str, _secret: &str) -> Result<(), String> {
        Err("Windows 凭据存储仅支持 Windows 10/11".to_string())
    }

    fn load(&self, _target: &str) -> Result<Option<String>, String> {
        Err("Windows 凭据存储仅支持 Windows 10/11".to_string())
    }

    fn delete(&self, _target: &str) -> Result<(), String> {
        Err("Windows 凭据存储仅支持 Windows 10/11".to_string())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn memory_store_round_trips_and_deletes() {
        let store = MemoryTokenStore::default();
        assert_eq!(None, store.load("target").unwrap());
        store.store("target", "secret").unwrap();
        assert_eq!(Some("secret".to_string()), store.load("target").unwrap());
        store.delete("target").unwrap();
        assert_eq!(None, store.load("target").unwrap());
    }

    #[test]
    fn credential_target_is_scoped_per_account() {
        assert_eq!("SpyglassLauncher/minecraft/abc123", credential_target("abc123"));
        assert_ne!(credential_target("a"), credential_target("b"));
    }

    #[cfg(windows)]
    #[test]
    fn windows_credential_manager_round_trip_with_cleanup() {
        let store = WindowsCredentialStore;
        let target = format!("SpyglassLauncher/test/{}", std::process::id());
        let _ = store.delete(&target);
        store.store(&target, "round-trip-value").expect("store credential");
        assert_eq!(Some("round-trip-value".to_string()), store.load(&target).expect("load credential"));
        store.delete(&target).expect("delete credential");
        assert_eq!(None, store.load(&target).expect("deleted credential absent"));
    }
}
