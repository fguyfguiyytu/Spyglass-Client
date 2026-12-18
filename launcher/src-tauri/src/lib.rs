//! Spyglass Launcher library entry point.
//!
//! Exposes metadata/IPC, Microsoft account authentication, settings, versions,
//! verified downloads and Minecraft 1.8.9 + Forge installation commands.

pub mod commands;
pub mod core;
pub mod models;
pub mod services;
pub mod storage;
pub mod utils;

use services::auth::oauth::AuthHttp;
use services::auth::service::{AuthConfig, AuthService};
use services::auth::token_store::WindowsCredentialStore;
use services::download::manager::OFFICIAL_DOWNLOAD_HOSTS;
use services::download::{DownloadManager, DownloadState};
use services::installer::InstallerService;
use services::launcher_service::LauncherService;
use services::logs::{LauncherLog, LogsService};
use services::settings_service::SettingsService;
use services::updater::UpdaterService;
use services::versions_service::VersionsService;
use std::collections::HashMap;
use std::sync::{Arc, Mutex};
use tauri::{Emitter, Manager};

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .setup(|app| {
            let config_root = app
                .path()
                .app_config_dir()
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error.to_string()))?;
            let auth_service = Arc::new(AuthService::new(
                &config_root,
                AuthConfig::from_env_or_file(&config_root),
                Arc::new(WindowsCredentialStore),
                AuthHttp::new(),
            )
            .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            app.manage(Arc::clone(&auth_service));
            let data_root = app
                .path()
                .app_data_dir()
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error.to_string()))?;
            let launcher_log = Arc::new(LauncherLog::new(&data_root)
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            launcher_log.info(
                "launcher",
                format!(
                    "Spyglass Launcher v{} starting on {} ({})",
                    env!("CARGO_PKG_VERSION"),
                    std::env::consts::OS,
                    std::env::consts::ARCH
                ),
            );
            app.manage(Arc::clone(&launcher_log));
            let settings_service = Arc::new(SettingsService::new(&config_root, &data_root)
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            app.manage(Arc::clone(&settings_service));
            let versions_service = Arc::new(VersionsService::new(&data_root)
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            app.manage(Arc::clone(&versions_service));
            let logs_service = Arc::new(LogsService::new(&data_root, Arc::clone(&versions_service), Arc::clone(&launcher_log))
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            app.manage(Arc::clone(&logs_service));
            let updater_service = Arc::new(UpdaterService::new(&data_root, Some(Arc::clone(&launcher_log)))
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            app.manage(updater_service);
            let hosts: Vec<String> = OFFICIAL_DOWNLOAD_HOSTS.iter().map(|host| host.to_string()).collect();
            let download_manager = DownloadManager::new_with_options(&data_root, hosts, false, 4, 2)
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?;
            let event_handle = app.handle().clone();
            let download_log = Arc::clone(&launcher_log);
            let last_downloads = Arc::new(Mutex::new(HashMap::<String, DownloadState>::new()));
            download_manager.set_listener(Arc::new(move |snapshot| {
                if let Ok(mut states) = last_downloads.lock() {
                    if states.get(&snapshot.id) != Some(&snapshot.state) {
                        states.insert(snapshot.id.clone(), snapshot.state);
                        match snapshot.state {
                            DownloadState::Completed => download_log.info(
                                "downloads",
                                format!("Verified and saved {} ({}) in {} attempt(s)", snapshot.label, snapshot.relative_path, snapshot.attempts),
                            ),
                            DownloadState::Failed => download_log.warn(
                                "downloads",
                                format!(
                                    "Download failed: {} - {}",
                                    snapshot.label,
                                    snapshot.error.as_deref().unwrap_or("unknown error")
                                ),
                            ),
                            _ => {}
                        }
                        if states.len() > 512 {
                            states.clear();
                            states.insert(snapshot.id.clone(), snapshot.state);
                        }
                    }
                }
                let _ = event_handle.emit("download-progress", snapshot.clone());
            }));
            app.manage(Arc::new(download_manager.clone()));
            let installer_service = InstallerService::new(
                Arc::clone(&versions_service),
                Arc::clone(&settings_service),
                download_manager,
                &data_root,
            )
            .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?;
            let install_handle = app.handle().clone();
            let install_log = Arc::clone(&launcher_log);
            let last_install_stages = Arc::new(Mutex::new(HashMap::<String, String>::new()));
            installer_service.set_listener(Arc::new(move |snapshot| {
                if let Ok(mut stages) = last_install_stages.lock() {
                    if stages.get(&snapshot.instance_id) != Some(&snapshot.stage) {
                        stages.insert(snapshot.instance_id.clone(), snapshot.stage.clone());
                        if snapshot.stage == "failed" {
                            install_log.warn(
                                "installer",
                                format!(
                                    "Install failed for '{}': {}",
                                    snapshot.instance_name,
                                    snapshot.error.as_deref().unwrap_or("unknown error")
                                ),
                            );
                        } else {
                            install_log.info(
                                "installer",
                                format!("{} [{}%] {} - {}", snapshot.instance_name, snapshot.percent, snapshot.stage, snapshot.message),
                            );
                        }
                    }
                }
                let _ = install_handle.emit("install-progress", snapshot.clone());
            }));
            app.manage(Arc::new(installer_service));
            let launcher_service = LauncherService::new(
                Arc::clone(&settings_service),
                Arc::clone(&auth_service),
                Arc::clone(&versions_service),
                &data_root,
            )
            .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?;
            let game_handle = app.handle().clone();
            let game_log = Arc::clone(&launcher_log);
            let crash_logs = Arc::clone(&logs_service);
            let last_game_states = Arc::new(Mutex::new(HashMap::<String, String>::new()));
            launcher_service.set_listener(Arc::new(move |snapshot| {
                if let Ok(mut states) = last_game_states.lock() {
                    let key = snapshot.instance_id.clone().unwrap_or_else(|| "default".to_string());
                    if states.get(&key) != Some(&snapshot.state) {
                        states.insert(key, snapshot.state.clone());
                        match snapshot.state.as_str() {
                            "running" => game_log.info(
                                "game",
                                format!("Game process started: {} (pid {:?})", snapshot.instance_name.as_deref().unwrap_or("unknown"), snapshot.pid),
                            ),
                            "exited" => game_log.info(
                                "game",
                                format!("Game process exited: {} (code {:?})", snapshot.instance_name.as_deref().unwrap_or("unknown"), snapshot.exit_code),
                            ),
                            "failed" => game_log.warn("game", format!("Game process failed: {}", snapshot.message)),
                            _ => {}
                        }
                        let abnormal = snapshot.state == "failed"
                            || (snapshot.state == "exited" && snapshot.exit_code != Some(0));
                        if abnormal {
                            if let Some(instance_id) = snapshot.instance_id.as_deref() {
                                if let Some(export) = crash_logs.auto_export_crash_bundle(instance_id) {
                                    game_log.warn(
                                        "game",
                                        format!(
                                            "Automatic crash bundle saved: {} ({} file(s), {} bytes)",
                                            export.relative_path, export.included_files, export.size_bytes
                                        ),
                                    );
                                }
                            }
                        }
                    }
                }
                let _ = game_handle.emit("game-status", snapshot.clone());
            }));
            app.manage(Arc::new(launcher_service));
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            commands::system::get_app_info,
            commands::system::ping_backend,
            commands::system::open_project_link,
            commands::auth::auth_status,
            commands::auth::auth_begin,
            commands::auth::auth_poll,
            commands::auth::auth_cancel,
            commands::auth::accounts_validate,
            commands::auth::accounts_switch,
            commands::auth::accounts_remove,
            commands::settings::settings_get,
            commands::settings::settings_save,
            commands::settings::java_detect,
            commands::settings::java_inspect,
            commands::versions::versions_catalog,
            commands::versions::instances_list,
            commands::versions::instances_create,
            commands::versions::instances_copy,
            commands::versions::instances_delete,
            commands::installer::downloads_list,
            commands::installer::installs_list,
            commands::installer::instances_install,
            commands::launcher::launch_game,
            commands::launcher::game_status,
            commands::logs::logs_list,
            commands::logs::logs_read,
            commands::logs::logs_reveal,
            commands::logs::logs_export,
            commands::updater::updates_check,
            commands::updater::updates_download,
            commands::updater::updates_run_installer
        ])
        .run(tauri::generate_context!())
        .expect("error while running Spyglass Launcher");
}
