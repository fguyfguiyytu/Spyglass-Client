//! Narrow Tauri command surface for Microsoft account authentication.
//! No command accepts or returns access/refresh tokens or arbitrary paths.

use crate::services::auth::models::{
    AccountSummary, AuthBeginResult, AuthPollResult, AuthStatus,
};
use crate::services::auth::service::AuthService;
use std::sync::Arc;
use tauri::State;

#[tauri::command]
pub fn auth_status(service: State<'_, Arc<AuthService>>) -> Result<AuthStatus, String> {
    service.status()
}

#[tauri::command]
pub fn auth_begin(service: State<'_, Arc<AuthService>>) -> Result<AuthBeginResult, String> {
    service.begin()
}

#[tauri::command]
pub fn auth_poll(service: State<'_, Arc<AuthService>>) -> AuthPollResult {
    service.poll()
}

#[tauri::command]
pub fn auth_cancel(service: State<'_, Arc<AuthService>>) -> Result<(), String> {
    service.cancel()
}

#[tauri::command]
pub async fn accounts_validate(
    service: State<'_, Arc<AuthService>>,
    account_id: Option<String>,
) -> Result<AccountSummary, String> {
    let service = Arc::clone(service.inner());
    tauri::async_runtime::spawn_blocking(move || service.validate_account(account_id.as_deref()))
        .await
        .map_err(|_| "账号验证任务异常终止".to_string())?
}

#[tauri::command]
pub fn accounts_switch(
    service: State<'_, Arc<AuthService>>,
    account_id: String,
) -> Result<AuthStatus, String> {
    service.switch_account(&account_id)
}

#[tauri::command]
pub fn accounts_remove(
    service: State<'_, Arc<AuthService>>,
    account_id: String,
) -> Result<AuthStatus, String> {
    service.remove_account(&account_id)
}
