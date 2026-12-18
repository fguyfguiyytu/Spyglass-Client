//! Real Java runtime discovery and version inspection.
//! Executables are validated by path/name and probed with a structured
//! `java -version` process (no shell string assembly).

use crate::models::settings::JavaRuntime;
use std::collections::HashSet;
use std::env;
use std::fs;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};

pub fn inspect_java(path: &Path) -> Result<JavaRuntime, String> {
    let metadata = fs::metadata(path).map_err(|_| "找不到指定的 Java 可执行文件".to_string())?;
    if !metadata.is_file() {
        return Err("Java 路径不是可执行文件".to_string());
    }
    let canonical = fs::canonicalize(path).map_err(|_| "无法解析 Java 路径".to_string())?;
    let filename = canonical
        .file_name()
        .and_then(|name| name.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();
    if filename != "java.exe" && filename != "java" {
        return Err("请选择 java.exe（Windows）或 java 可执行文件".to_string());
    }
    let output = run_version(&canonical)?;
    let identity = parse_java_output(&output)?;
    Ok(JavaRuntime {
        path: display_path(&canonical),
        version: identity.version,
        major: identity.major,
        vendor: identity.vendor,
        architecture: identity.architecture,
        java8_compatible: identity.major == 8,
    })
}

fn run_version(executable: &Path) -> Result<String, String> {
    let mut command = Command::new(executable);
    command.arg("-version").stdin(Stdio::null()).stdout(Stdio::piped()).stderr(Stdio::piped());
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        command.creation_flags(CREATE_NO_WINDOW);
    }
    let output = command.output().map_err(|_| "无法执行 Java 版本检测".to_string())?;
    if !output.status.success() {
        return Err("Java 版本检测进程返回失败状态".to_string());
    }
    let mut combined = String::from_utf8_lossy(&output.stderr).into_owned();
    combined.push('\n');
    combined.push_str(&String::from_utf8_lossy(&output.stdout));
    if combined.trim().is_empty() {
        return Err("Java 未返回可识别的版本信息".to_string());
    }
    Ok(combined)
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct JavaIdentity {
    pub version: String,
    pub major: u32,
    pub vendor: String,
    pub architecture: String,
}

pub fn parse_java_output(output: &str) -> Result<JavaIdentity, String> {
    let marker = "version \"";
    let start = output.find(marker).ok_or_else(|| "无法从版本输出中识别 Java 版本".to_string())? + marker.len();
    let rest = &output[start..];
    let end = rest.find('"').ok_or_else(|| "Java 版本输出格式异常".to_string())?;
    let version = rest[..end].trim().to_string();
    let major = parse_major(&version)?;
    let first_line = output.lines().next().unwrap_or("");
    let vendor = if output.contains("Temurin") || first_line.contains("Eclipse") {
        "Eclipse Temurin"
    } else if output.contains("AdoptOpenJDK") || output.contains("Adoptium") {
        "Eclipse Adoptium"
    } else if output.contains("Zulu") {
        "Azul Zulu"
    } else if output.contains("Corretto") {
        "Amazon Corretto"
    } else if output.contains("Microsoft") {
        "Microsoft OpenJDK"
    } else if output.contains("OpenJDK") {
        "OpenJDK"
    } else if output.contains("Oracle") || output.contains("Java(TM)") {
        "Oracle Java"
    } else {
        "Java"
    };
    let architecture = if output.contains("64-Bit") || output.contains("amd64") || output.contains("x86_64") {
        "x64"
    } else {
        "x86"
    };
    Ok(JavaIdentity {
        version,
        major,
        vendor: vendor.to_string(),
        architecture: architecture.to_string(),
    })
}

fn parse_major(version: &str) -> Result<u32, String> {
    let numeric_runs: Vec<u32> = version
        .split(|character: char| !character.is_ascii_digit())
        .filter(|part| !part.is_empty())
        .filter_map(|part| part.parse::<u32>().ok())
        .collect();
    if numeric_runs.is_empty() {
        return Err("Java 版本号不包含数字".to_string());
    }
    if numeric_runs[0] == 1 {
        numeric_runs.get(1).copied().ok_or_else(|| "Java 旧式版本号不完整".to_string())
    } else {
        Ok(numeric_runs[0])
    }
}

fn display_path(path: &Path) -> String {
    let text = path.to_string_lossy();
    if let Some(stripped) = text.strip_prefix(r"\\?\") {
        stripped.to_string()
    } else {
        text.into_owned()
    }
}

pub fn candidate_java_paths() -> Vec<PathBuf> {
    let executable = if cfg!(target_os = "windows") { "java.exe" } else { "java" };
    let mut candidates: Vec<PathBuf> = Vec::new();
    if let Ok(java_home) = env::var("JAVA_HOME") {
        candidates.push(PathBuf::from(java_home).join("bin").join(executable));
    }
    if let Ok(path_var) = env::var("PATH") {
        for directory in env::split_paths(&path_var) {
            candidates.push(directory.join(executable));
        }
    }
    #[cfg(target_os = "windows")]
    {
        let mut roots: Vec<PathBuf> = Vec::new();
        if let Ok(program_files) = env::var("ProgramFiles") {
            roots.push(PathBuf::from(&program_files));
        }
        if let Ok(program_files_x86) = env::var("ProgramFiles(x86)") {
            roots.push(PathBuf::from(program_files_x86));
        }
        for root in roots {
            let vendors = ["Java", "Eclipse Adoptium", "Eclipse Foundation", "AdoptOpenJDK", "Microsoft", "Zulu", "BellSoft", "Amazon Corretto"];
            for vendor in vendors {
                let vendor_dir = root.join(vendor);
                if let Ok(entries) = fs::read_dir(&vendor_dir) {
                    for entry in entries.filter_map(Result::ok) {
                        let candidate = entry.path().join("bin").join(executable);
                        candidates.push(candidate);
                    }
                }
            }
        }
    }
    candidates
}

pub fn discover_runtimes() -> Vec<JavaRuntime> {
    let mut seen = HashSet::new();
    let mut runtimes = Vec::new();
    for candidate in candidate_java_paths() {
        if !candidate.is_file() {
            continue;
        }
        let key = fs::canonicalize(&candidate).unwrap_or_else(|_| candidate.clone());
        if !seen.insert(key) {
            continue;
        }
        if let Ok(runtime) = inspect_java(&candidate) {
            runtimes.push(runtime);
        }
    }
    sort_runtimes(&mut runtimes);
    runtimes
}

pub fn sort_runtimes(runtimes: &mut [JavaRuntime]) {
    runtimes.sort_by(|first, second| {
        second.java8_compatible.cmp(&first.java8_compatible)
            .then_with(|| first.major.cmp(&second.major))
            .then_with(|| second.version.cmp(&first.version))
            .then_with(|| first.path.cmp(&second.path))
    });
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_temurin_java8_output() {
        let output = "openjdk version \"1.8.0_504\"\nOpenJDK Runtime Environment Temurin-1.8.0_504+01 (build 1.8.0_504-b01)\nOpenJDK 64-Bit Server VM Temurin-1.8.0_504+01 (build 25.504-b01, mixed mode)\n";
        let identity = parse_java_output(output).unwrap();
        assert_eq!("1.8.0_504", identity.version);
        assert_eq!(8, identity.major);
        assert_eq!("Eclipse Temurin", identity.vendor);
        assert_eq!("x64", identity.architecture);
    }

    #[test]
    fn parses_modern_major_versions_and_vendors() {
        let output = "openjdk version \"17.0.12\" 2024-07-16\nOpenJDK Runtime Environment Microsoft-... (build 17.0.12+8)\nOpenJDK 64-Bit Server VM Microsoft-... (build 17.0.12+8, mixed mode)\n";
        let identity = parse_java_output(output).unwrap();
        assert_eq!(17, identity.major);
        assert_eq!("Microsoft OpenJDK", identity.vendor);
        assert_ne!(8, identity.major);
        let oracle = "java version \"1.8.0_391\"\nJava(TM) SE Runtime Environment (build 1.8.0_391-b13)\nJava HotSpot(TM) 64-Bit Server VM (build 25.391-b13, mixed mode)\n";
        assert_eq!(8, parse_java_output(oracle).unwrap().major);
        assert_eq!("Oracle Java", parse_java_output(oracle).unwrap().vendor);
        assert!(parse_java_output("no java here").is_err());
    }

    #[test]
    fn rejects_non_java_binary_paths() {
        assert!(inspect_java(Path::new("definitely-not-a-java-file")).is_err());
        let current = env::current_exe().unwrap();
        assert!(inspect_java(&current).is_err());
    }

    #[test]
    fn sorts_java8_first() {
        let runtime = |major: u32, path: &str, compatible: bool| JavaRuntime {
            path: path.to_string(), version: if major == 8 { "1.8.0_504".to_string() } else { format!("{}.0.1", major) },
            major, vendor: "Test".to_string(), architecture: "x64".to_string(), java8_compatible: compatible,
        };
        let mut runtimes = vec![runtime(21, "c", false), runtime(8, "b", true), runtime(17, "a", false), runtime(8, "a", true)];
        sort_runtimes(&mut runtimes);
        assert_eq!(8, runtimes[0].major);
        assert_eq!("a", runtimes[0].path);
        assert_eq!("b", runtimes[1].path);
        assert_eq!(17, runtimes[2].major);
    }
}
