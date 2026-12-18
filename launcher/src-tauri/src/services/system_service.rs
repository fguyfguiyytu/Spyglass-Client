use crate::core::constants::{
    FOUNDATION_PHASE, IPC_PROTOCOL_VERSION, LAUNCHER_NAME, TARGET_FORGE, TARGET_JAVA, TARGET_MINECRAFT,
};
use crate::models::app_info::{AppInfo, PingResponse};
use crate::utils::time::unix_time_ms;

/// Human-readable platform label derived from Rust's compile-time target info.
pub fn platform_label() -> String {
    match std::env::consts::OS {
        "windows" => "Windows".to_string(),
        "macos" => "macOS".to_string(),
        "linux" => "Linux".to_string(),
        other => capitalize(other),
    }
}

/// Human-readable CPU architecture label derived from the compile target.
pub fn architecture_label() -> String {
    match std::env::consts::ARCH {
        "x86_64" => "x64".to_string(),
        "x86" => "x86".to_string(),
        "aarch64" => "ARM64".to_string(),
        "arm" => "ARM".to_string(),
        other => other.to_string(),
    }
}

pub fn build_profile() -> &'static str {
    if cfg!(debug_assertions) {
        "development"
    } else {
        "release"
    }
}

/// Builds the metadata payload from compile-time constants only; no filesystem
/// or network access happens here.
pub fn build_app_info() -> AppInfo {
    AppInfo {
        name: LAUNCHER_NAME.to_string(),
        version: env!("CARGO_PKG_VERSION").to_string(),
        tauri_version: tauri::VERSION.to_string(),
        target_minecraft: TARGET_MINECRAFT.to_string(),
        target_forge: TARGET_FORGE.to_string(),
        target_java: TARGET_JAVA.to_string(),
        platform: platform_label(),
        architecture: architecture_label(),
        build_profile: build_profile().to_string(),
        foundation_phase: FOUNDATION_PHASE.to_string(),
    }
}

/// Generates a fresh handshake response each time the UI invokes the command.
pub fn build_ping_response() -> PingResponse {
    PingResponse {
        message: "pong".to_string(),
        protocol_version: IPC_PROTOCOL_VERSION.to_string(),
        server_time_ms: unix_time_ms(),
        runtime: format!("Rust · {} {} (Tauri {})", LAUNCHER_NAME, env!("CARGO_PKG_VERSION"), tauri::VERSION),
    }
}

/// Returns the public project URL for a fixed resource key. The frontend can
/// never supply an arbitrary URL to the system browser command.
pub fn project_link(resource: &str) -> Result<&'static str, String> {
    match resource {
        "repository" => Ok("https://github.com/fguyfguiyytu/Spyglass-Client"),
        "issues" => Ok("https://github.com/fguyfguiyytu/Spyglass-Client/issues"),
        "appid_review" => Ok("https://github.com/fguyfguiyytu/Spyglass-Client/blob/main/docs/APPID-REVIEW.md"),
        "releases" => Ok("https://github.com/fguyfguiyytu/Spyglass-Client/releases"),
        _ => Err("未知的项目链接".to_string()),
    }
}

pub fn open_project_link(resource: &str) -> Result<(), String> {
    let url = project_link(resource)?;
    if open_external_url(url) {
        Ok(())
    } else {
        Err("无法调用系统默认浏览器打开项目链接".to_string())
    }
}

fn open_external_url(url: &str) -> bool {
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        return std::process::Command::new("rundll32.exe")
            .arg("url.dll,FileProtocolHandler")
            .arg(url)
            .creation_flags(CREATE_NO_WINDOW)
            .spawn()
            .is_ok();
    }
    #[cfg(target_os = "macos")]
    {
        return std::process::Command::new("open").arg(url).spawn().is_ok();
    }
    #[cfg(all(unix, not(target_os = "macos")))]
    {
        return std::process::Command::new("xdg-open").arg(url).spawn().is_ok();
    }
    #[allow(unreachable_code)]
    false
}

fn capitalize(value: &str) -> String {
    let mut chars = value.chars();
    match chars.next() {
        None => String::new(),
        Some(first) => first.to_uppercase().collect::<String>() + chars.as_str(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn app_info_reports_locked_target_versions() {
        let info = build_app_info();
        assert_eq!(info.name, "Spyglass Launcher");
        assert_eq!(info.version, env!("CARGO_PKG_VERSION"));
        assert_eq!(info.target_minecraft, "1.8.9");
        assert_eq!(info.target_forge, "11.15.1.2318");
        assert_eq!(info.target_java, "Java 8 (JDK)");
        assert!(!info.tauri_version.is_empty());
        assert!(!info.platform.is_empty());
        assert!(!info.architecture.is_empty());
    }

    #[test]
    fn ping_response_contains_real_time_and_protocol() {
        let before = unix_time_ms();
        let ping = build_ping_response();
        let after = unix_time_ms();
        assert_eq!(ping.message, "pong");
        assert_eq!(ping.protocol_version, "1");
        assert!(ping.server_time_ms >= before);
        assert!(ping.server_time_ms <= after);
        assert!(ping.runtime.contains("Tauri"));
    }

    #[test]
    fn camel_case_wire_shape_matches_typescript_contract() {
        let json = serde_json::to_value(build_app_info()).expect("serialize app info");
        assert!(json.get("tauriVersion").is_some());
        assert!(json.get("targetMinecraft").is_some());
        assert!(json.get("targetForge").is_some());
        assert!(json.get("targetJava").is_some());
        assert!(json.get("buildProfile").is_some());
        assert!(json.get("foundationPhase").is_some());

        let ping = serde_json::to_value(build_ping_response()).expect("serialize ping");
        assert_eq!(ping["message"], "pong");
        assert!(ping.get("protocolVersion").is_some());
        assert!(ping.get("serverTimeMs").is_some());
        assert!(ping.get("runtime").is_some());
    }

    #[test]
    fn project_links_are_limited_to_known_https_destinations() {
        assert_eq!(project_link("repository").unwrap(), "https://github.com/fguyfguiyytu/Spyglass-Client");
        assert_eq!(project_link("issues").unwrap(), "https://github.com/fguyfguiyytu/Spyglass-Client/issues");
        assert_eq!(
            project_link("appid_review").unwrap(),
            "https://github.com/fguyfguiyytu/Spyglass-Client/blob/main/docs/APPID-REVIEW.md"
        );
        assert_eq!(project_link("releases").unwrap(), "https://github.com/fguyfguiyytu/Spyglass-Client/releases");
        assert!(project_link("https://example.com").is_err());
        assert!(project_link("file:///C:/Windows/System32/calc.exe").is_err());
        assert!(project_link("").is_err());
    }

    #[test]
    fn platform_and_architecture_labels_are_non_empty() {
        assert!(!platform_label().trim().is_empty());
        assert!(!architecture_label().trim().is_empty());
        #[cfg(target_arch = "x86_64")]
        assert_eq!(architecture_label(), "x64");
        #[cfg(target_os = "windows")]
        assert_eq!(platform_label(), "Windows");
    }
}
