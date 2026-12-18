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
use services::download::DownloadManager;
use services::installer::InstallerService;
use services::launcher_service::LauncherService;
use services::settings_service::SettingsService;
use services::versions_service::VersionsService;
use std::sync::Arc;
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
            let settings_service = Arc::new(SettingsService::new(&config_root, &data_root)
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            app.manage(Arc::clone(&settings_service));
            let versions_service = Arc::new(VersionsService::new(&data_root)
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?);
            app.manage(Arc::clone(&versions_service));
            let hosts: Vec<String> = OFFICIAL_DOWNLOAD_HOSTS.iter().map(|host| host.to_string()).collect();
            let download_manager = DownloadManager::new_with_options(&data_root, hosts, false, 4, 2)
                .map_err(|error| std::io::Error::new(std::io::ErrorKind::Other, error))?;
            let event_handle = app.handle().clone();
            download_manager.set_listener(Arc::new(move |snapshot| {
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
            installer_service.set_listener(Arc::new(move |snapshot| {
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
            launcher_service.set_listener(Arc::new(move |snapshot| {
                let _ = game_handle.emit("game-status", snapshot.clone());
            }));
            app.manage(Arc::new(launcher_service));
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            commands::system::get_app_info,
            commands::system::ping_backend,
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
            commands::launcher::game_status
        ])
        .run(tauri::generate_context!())
        .expect("error while running Spyglass Launcher");
}
