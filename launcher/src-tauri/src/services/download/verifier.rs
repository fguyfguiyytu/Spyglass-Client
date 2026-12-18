//! Streaming integrity verification for downloaded files (SHA-1 / SHA-256).

use sha1::Sha1;
use sha2::{Digest, Sha256};
use std::fs::File;
use std::io::Read;
use std::path::Path;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum HashAlgorithm {
    Sha1,
    Sha256,
}

impl HashAlgorithm {
    pub fn hex_length(self) -> usize {
        match self {
            HashAlgorithm::Sha1 => 40,
            HashAlgorithm::Sha256 => 64,
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            HashAlgorithm::Sha1 => "SHA-1",
            HashAlgorithm::Sha256 => "SHA-256",
        }
    }

    pub fn is_valid_hex(self, value: &str) -> bool {
        value.len() == self.hex_length() && value.bytes().all(|byte| byte.is_ascii_hexdigit())
    }
}

pub fn compute_file_hash(path: &Path, algorithm: HashAlgorithm) -> Result<String, String> {
    let mut file = File::open(path).map_err(|_| "无法打开文件进行哈希校验".to_string())?;
    stream_hash(&mut file, algorithm)
}

pub fn compute_bytes_hash(bytes: &[u8], algorithm: HashAlgorithm) -> String {
    let mut cursor = std::io::Cursor::new(bytes);
    stream_hash(&mut cursor, algorithm).unwrap_or_default()
}

fn stream_hash<R: Read>(reader: &mut R, algorithm: HashAlgorithm) -> Result<String, String> {
    let mut buffer = [0u8; 64 * 1024];
    match algorithm {
        HashAlgorithm::Sha1 => {
            let mut hasher = Sha1::new();
            loop {
                let read = reader.read(&mut buffer).map_err(|_| "读取文件进行哈希校验失败".to_string())?;
                if read == 0 {
                    break;
                }
                hasher.update(&buffer[..read]);
            }
            Ok(lower_hex(&hasher.finalize()))
        }
        HashAlgorithm::Sha256 => {
            let mut hasher = Sha256::new();
            loop {
                let read = reader.read(&mut buffer).map_err(|_| "读取文件进行哈希校验失败".to_string())?;
                if read == 0 {
                    break;
                }
                hasher.update(&buffer[..read]);
            }
            Ok(lower_hex(&hasher.finalize()))
        }
    }
}

fn lower_hex(bytes: &[u8]) -> String {
    let mut out = String::with_capacity(bytes.len() * 2);
    for byte in bytes {
        out.push_str(&format!("{:02x}", byte));
    }
    out
}

/// Verifies a file without loading it into memory. Comparison is case-insensitive
/// on expected hex input and constant-time on equal-length values.
pub fn verify_file(path: &Path, algorithm: HashAlgorithm, expected_hex: &str) -> Result<String, String> {
    let expected = expected_hex.trim().to_ascii_lowercase();
    if !algorithm.is_valid_hex(&expected) {
        return Err(format!("{} 期望哈希格式无效", algorithm.label()));
    }
    let actual = compute_file_hash(path, algorithm)?;
    if constant_time_eq(actual.as_bytes(), expected.as_bytes()) {
        Ok(actual)
    } else {
        Err(format!("{} 校验失败", algorithm.label()))
    }
}

fn constant_time_eq(first: &[u8], second: &[u8]) -> bool {
    if first.len() != second.len() {
        return false;
    }
    let mut diff: u8 = 0;
    for index in 0..first.len() {
        diff |= first[index] ^ second[index];
    }
    diff == 0
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn temp_file(name: &str, bytes: &[u8]) -> std::path::PathBuf {
        let dir = std::env::temp_dir().join(format!("spyglass-hash-{}-{}-{}", name, std::process::id(),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()));
        fs::create_dir_all(&dir).unwrap();
        let path = dir.join("payload.bin");
        fs::write(&path, bytes).unwrap();
        path
    }

    #[test]
    fn known_sha256_and_sha1_vectors() {
        assert_eq!("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            compute_bytes_hash(b"abc", HashAlgorithm::Sha256));
        assert_eq!("a9993e364706816aba3e25717850c26c9cd0d89d",
            compute_bytes_hash(b"abc", HashAlgorithm::Sha1));
    }

    #[test]
    fn verifies_file_and_rejects_wrong_hash_or_invalid_expected() {
        let path = temp_file("valid", b"abc");
        let sha256 = compute_file_hash(&path, HashAlgorithm::Sha256).unwrap();
        assert_eq!(sha256, verify_file(&path, HashAlgorithm::Sha256, &sha256.to_ascii_uppercase()).unwrap());
        let sha1 = compute_file_hash(&path, HashAlgorithm::Sha1).unwrap();
        assert_eq!(sha1, verify_file(&path, HashAlgorithm::Sha1, &sha1).unwrap());
        let wrong = "0".repeat(64);
        assert!(verify_file(&path, HashAlgorithm::Sha256, &wrong).unwrap_err().contains("SHA-256"));
        assert!(verify_file(&path, HashAlgorithm::Sha256, "not-a-hash").is_err());
        assert!(verify_file(&path.with_file_name("missing"), HashAlgorithm::Sha1, &sha1).is_err());
        let _ = fs::remove_dir_all(path.parent().unwrap());
    }
}
