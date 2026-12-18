//! Stateful Microsoft account service used by Tauri commands.
//!
//! A PKCE + loopback authorization is run on a background thread. Tokens are
//! only exchanged in Rust and stored in Windows Credential Manager; frontend
//! responses contain only non-secret profile summaries and safe status text.

use super::models::{
    AccountMetadata, AccountSummary, AuthBeginResult, AuthPollResult, AuthStatus, MinecraftProfile,
    MinecraftSession, StoredAccountMetadata, StoredTokens,
};
use super::oauth::{self, AuthFailure, AuthHttp};
use super::pkce::{build_authorize_url, code_challenge, code_verifier, parse_callback, state_token};
use super::token_store::{credential_target, TokenStore};
use crate::storage::accounts::AccountRepository;
use std::io::{Read, Write};
use std::net::{TcpListener, TcpStream};
use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};

pub const CLIENT_ID_ENV: &str = "SPYGLASS_MICROSOFT_CLIENT_ID";
pub const OAUTH_CONFIG_FILE: &str = "oauth.json";
const CALLBACK_TIMEOUT_SECONDS: u64 = 300;

#[derive(Debug, Clone)]
pub struct AuthConfig {
    client_id: Option<String>,
    redirect_uri: Option<String>,
}

impl AuthConfig {
    pub fn from_env() -> Self {
        Self::from_client_id(std::env::var(CLIENT_ID_ENV).ok())
    }

    /// Reads the public application (client) ID from the environment variable
    /// first, then from a non-secret `oauth.json` (`{"clientId":"..."}`) in the
    /// launcher config directory. No secret is stored in that file.
    pub fn from_env_or_file(config_root: &Path) -> Self {
        Self::from_sources(config_root, std::env::var(CLIENT_ID_ENV).ok())
    }

    pub(crate) fn from_sources(config_root: &Path, env_value: Option<String>) -> Self {
        let file_value = std::fs::read_to_string(config_root.join(OAUTH_CONFIG_FILE))
            .ok()
            .and_then(|text| serde_json::from_str::<serde_json::Value>(&text).ok());
        let from_file = file_value
            .as_ref()
            .and_then(|value| value.get("clientId").and_then(serde_json::Value::as_str).map(str::to_string));
        let from_env = Self::from_client_id(env_value);
        let mut config = if from_env.is_configured() {
            from_env
        } else {
            Self::from_client_id(from_file)
        };
        let redirect = file_value
            .as_ref()
            .and_then(|value| value.get("redirectUri").and_then(serde_json::Value::as_str))
            .map(str::trim)
            .filter(|value| !value.is_empty())
            .map(str::to_string);
        config.redirect_uri = redirect;
        config
    }

    pub fn from_client_id(raw: Option<String>) -> Self {
        let client_id = raw.and_then(|value| {
            let trimmed = value.trim().to_string();
            let valid = trimmed.len() >= 8
                && trimmed.len() <= 128
                && trimmed.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-' || b == b'_' || b == b'.');
            if valid { Some(trimmed) } else { None }
        });
        Self { client_id, redirect_uri: None }
    }

    pub fn client_id(&self) -> Option<&str> {
        self.client_id.as_deref()
    }

    pub fn redirect_uri(&self) -> Option<&str> {
        self.redirect_uri.as_deref()
    }

    pub fn is_configured(&self) -> bool {
        self.client_id.is_some()
    }

    pub fn setup_hint(&self) -> Option<String> {
        if self.is_configured() {
            None
        } else {
            Some(format!(
                "尚未配置 Microsoft OAuth 应用。请在启动器配置目录的 {} 中设置非敏感字段 {{\"clientId\":\"...\",\"redirectUri\":\"http://localhost:53682\"}}（或设置环境变量 {}），并在 Microsoft Entra 管理中心 → 应用注册 → Authentication：添加平台“移动和桌面应用程序”、自定义重定向 URI 填 http://localhost:53682，并在“高级设置”启用“允许公共客户端流”。注意：Minecraft Java 登录还要求该应用 ID 获得 Mojang 白名单批准（https://aka.ms/mce-reviewappid）。然后重启启动器。不要在启动器输入框中输入 Microsoft 密码。",
                OAUTH_CONFIG_FILE, CLIENT_ID_ENV
            ))
        }
    }
}

#[derive(Clone)]
pub struct LaunchSession {
    pub profile_id: String,
    pub name: String,
    pub access_token: String,
}

impl std::fmt::Debug for LaunchSession {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("LaunchSession")
            .field("profile_id", &self.profile_id)
            .field("name", &self.name)
            .field("access_token", &"<redacted>")
            .finish()
    }
}

#[derive(Debug, Clone)]
struct AuthFlow {
    status: String,
    stage: String,
    account: Option<AccountSummary>,
    error: Option<String>,
}

impl Default for AuthFlow {
    fn default() -> Self {
        Self { status: "idle".to_string(), stage: "idle".to_string(), account: None, error: None }
    }
}

pub struct AuthService {
    repository: Arc<AccountRepository>,
    token_store: Arc<dyn TokenStore>,
    config: AuthConfig,
    http: AuthHttp,
    flow: Arc<Mutex<AuthFlow>>,
    cancel: Arc<AtomicBool>,
}

impl AuthService {
    pub fn new(
        config_root: &Path,
        config: AuthConfig,
        token_store: Arc<dyn TokenStore>,
        http: AuthHttp,
    ) -> Result<Self, String> {
        let repository = Arc::new(AccountRepository::new(config_root)?);
        Ok(Self {
            repository,
            token_store,
            config,
            http,
            flow: Arc::new(Mutex::new(AuthFlow::default())),
            cancel: Arc::new(AtomicBool::new(false)),
        })
    }

    pub fn status(&self) -> Result<AuthStatus, String> {
        let metadata = self.repository.load()?;
        let flow = self.current_flow();
        let mut accounts = summaries(&metadata);
        if flow.status == "success" {
            for account in &mut accounts {
                if let Some(active) = &flow.account {
                    if account.id == active.id {
                        account.clone_from(active);
                        account.active = metadata.active_account_id.as_deref() == Some(account.id.as_str());
                    }
                }
            }
        }
        Ok(AuthStatus {
            configured: self.config.is_configured(),
            pending: flow.status == "pending",
            accounts,
            active_account_id: metadata.active_account_id,
            setup_hint: self.config.setup_hint(),
            redirect_uri: self.config.redirect_uri().map(str::to_string),
        })
    }

    pub fn begin(&self) -> Result<AuthBeginResult, String> {
        let client_id = self.config.client_id().ok_or_else(|| self.config.setup_hint().unwrap_or_else(|| "OAuth 未配置".to_string()))?.to_string();
        {
            let flow = self.flow.lock().map_err(|_| "认证状态不可用".to_string())?;
            if flow.status == "pending" {
                return Err("已有 Microsoft 登录流程正在进行，请先完成或取消".to_string());
            }
        }
        let (listener, redirect_uri) = match self.config.redirect_uri() {
            Some(uri) => {
                let port = loopback_redirect_port(uri).ok_or_else(|| {
                    format!("oauth.json 的 redirectUri 无效：必须是 http://localhost[:端口] 或 http://127.0.0.1[:端口]（无路径/查询参数）：{}", uri)
                })?;
                let listener = TcpListener::bind(("127.0.0.1", port)).map_err(|error| {
                    format!("无法监听已配置的 OAuth 回调地址 {}：{}（端口可能被占用，请在 oauth.json 修改 redirectUri 并在 Entra 同步注册）", uri, error.kind())
                })?;
                (listener, uri.to_string())
            }
            None => {
                let listener = TcpListener::bind("127.0.0.1:0").map_err(|_| "无法创建本地 OAuth 回调端口".to_string())?;
                let port = listener.local_addr().map_err(|_| "无法读取本地 OAuth 回调端口".to_string())?.port();
                (listener, format!("http://localhost:{}", port))
            }
        };
        listener.set_nonblocking(true).map_err(|_| "无法配置本地 OAuth 回调端口".to_string())?;
        let verifier = code_verifier();
        let expected_state = state_token();
        let challenge = code_challenge(&verifier);
        let auth_url = build_authorize_url(&client_id, &redirect_uri, &expected_state, &challenge);

        self.cancel.store(false, Ordering::SeqCst);
        self.set_flow(AuthFlow {
            status: "pending".to_string(),
            stage: "waiting_callback".to_string(),
            account: None,
            error: None,
        });

        let repository = Arc::clone(&self.repository);
        let token_store = Arc::clone(&self.token_store);
        let flow = Arc::clone(&self.flow);
        let cancel = Arc::clone(&self.cancel);
        let http = self.http.clone();
        let flow_redirect_uri = redirect_uri.clone();
        thread::Builder::new()
            .name("spyglass-auth".to_string())
            .spawn(move || {
                run_auth_flow(
                    listener,
                    &client_id,
                    &flow_redirect_uri,
                    &verifier,
                    &expected_state,
                    &http,
                    &repository,
                    &token_store,
                    &flow,
                    &cancel,
                );
            })
            .map_err(|_| {
                self.set_flow(AuthFlow {
                    status: "error".to_string(),
                    stage: "start_failed".to_string(),
                    account: None,
                    error: Some("无法启动认证工作线程".to_string()),
                });
                "无法启动认证工作线程".to_string()
            })?;

        let browser_opened = open_system_browser(&auth_url);
        Ok(AuthBeginResult {
            auth_url,
            browser_opened,
            expires_in_seconds: CALLBACK_TIMEOUT_SECONDS,
            redirect_uri,
        })
    }

    pub fn poll(&self) -> AuthPollResult {
        let flow = self.current_flow();
        AuthPollResult {
            status: flow.status,
            stage: flow.stage,
            account: flow.account,
            error: flow.error,
        }
    }

    pub fn cancel(&self) -> Result<(), String> {
        self.cancel.store(true, Ordering::SeqCst);
        let mut flow = self.flow.lock().map_err(|_| "认证状态不可用".to_string())?;
        if flow.status == "pending" {
            flow.status = "cancelled".to_string();
            flow.stage = "cancelled".to_string();
            flow.error = None;
        }
        Ok(())
    }

    pub fn switch_account(&self, account_id: &str) -> Result<AuthStatus, String> {
        let mut metadata = self.repository.load()?;
        if !metadata.accounts.iter().any(|account| account.id == account_id) {
            return Err("找不到要切换的账号".to_string());
        }
        metadata.active_account_id = Some(account_id.to_string());
        self.repository.save(&metadata)?;
        self.status()
    }

    pub fn remove_account(&self, account_id: &str) -> Result<AuthStatus, String> {
        let mut metadata = self.repository.load()?;
        if !metadata.accounts.iter().any(|account| account.id == account_id) {
            return Err("找不到要删除的账号".to_string());
        }
        // Remove the secret first so a failed metadata write cannot leave a hidden credential.
        self.token_store.delete(&credential_target(account_id))?;
        metadata.accounts.retain(|account| account.id != account_id);
        if metadata.active_account_id.as_deref() == Some(account_id) {
            metadata.active_account_id = metadata.accounts.first().map(|account| account.id.clone());
        }
        self.repository.save(&metadata)?;
        self.status()
    }

    /// Validates the selected/active account, refreshing the Minecraft session
    /// through Microsoft OAuth when the cached Minecraft token is absent or expired.
    pub fn validate_account(&self, requested_id: Option<&str>) -> Result<AccountSummary, String> {
        let mut metadata = self.repository.load()?;
        let target_id = requested_id
            .map(str::to_string)
            .or_else(|| metadata.active_account_id.clone())
            .or_else(|| metadata.accounts.first().map(|account| account.id.clone()))
            .ok_or_else(|| "还没有已保存的 Microsoft 账号".to_string())?;
        let index = metadata
            .accounts
            .iter()
            .position(|account| account.id == target_id)
            .ok_or_else(|| "找不到要验证的账号".to_string())?;
        let stored = match self.token_store.load(&credential_target(&target_id))? {
            Some(secret) => serde_json::from_str::<StoredTokens>(&secret).ok(),
            None => None,
        };
        let Some(tokens) = stored else {
            metadata.accounts[index].needs_reauth = true;
            let _ = self.repository.save(&metadata);
            return Err("该账号缺少安全凭据，请删除后重新登录 Microsoft 账号".to_string());
        };

        if !tokens.minecraft_access_token.is_empty() && tokens.minecraft_expires_at > oauth::unix_seconds() + 60 {
            match oauth::fetch_profile(&self.http, &tokens.minecraft_access_token) {
                Ok(profile) => {
                    return self.persist_validated_profile(&mut metadata, index, &profile);
                }
                Err(_) => {
                    // Cached Minecraft token was rejected; fall through to refresh token.
                }
            }
        }

        let client_id = self.config.client_id().ok_or_else(|| self.config.setup_hint().unwrap_or_else(|| "OAuth 未配置".to_string()))?;
        match oauth::refresh_session(&self.http, client_id, &tokens.refresh_token) {
            Ok(session) => {
                self.store_session_tokens(&session)?;
                self.persist_validated_profile(&mut metadata, index, &session.profile)
            }
            Err(failure) => {
                if failure.reauth_required {
                    metadata.accounts[index].needs_reauth = true;
                    let _ = self.repository.save(&metadata);
                }
                Err(failure.message)
            }
        }
    }

    /// Returns a short-lived launch session for the selected/active account.
    /// Tokens remain inside the Rust launcher and are never returned to the UI.
    pub fn launch_session(&self, requested_id: Option<&str>) -> Result<LaunchSession, String> {
        let mut metadata = self.repository.load()?;
        let target_id = requested_id
            .map(str::to_string)
            .or_else(|| metadata.active_account_id.clone())
            .or_else(|| metadata.accounts.first().map(|account| account.id.clone()))
            .ok_or_else(|| "还没有已保存的 Microsoft 账号，请先在 Accounts 中登录".to_string())?;
        let index = metadata
            .accounts
            .iter()
            .position(|account| account.id == target_id)
            .ok_or_else(|| "找不到要启动游戏的账号".to_string())?;
        let stored = match self.token_store.load(&credential_target(&target_id))? {
            Some(secret) => serde_json::from_str::<StoredTokens>(&secret).ok(),
            None => None,
        };
        let Some(tokens) = stored else {
            metadata.accounts[index].needs_reauth = true;
            let _ = self.repository.save(&metadata);
            return Err("该账号缺少安全凭据，请重新登录 Microsoft 账号".to_string());
        };
        if !tokens.minecraft_access_token.is_empty() && tokens.minecraft_expires_at > oauth::unix_seconds() + 60 {
            if let Ok(profile) = oauth::fetch_profile(&self.http, &tokens.minecraft_access_token) {
                self.persist_validated_profile(&mut metadata, index, &profile)?;
                return Ok(LaunchSession {
                    profile_id: profile.id.replace('-', "").to_ascii_lowercase(),
                    name: profile.name,
                    access_token: tokens.minecraft_access_token,
                });
            }
        }
        let client_id = self
            .config
            .client_id()
            .ok_or_else(|| self.config.setup_hint().unwrap_or_else(|| "OAuth 未配置".to_string()))?;
        match oauth::refresh_session(&self.http, client_id, &tokens.refresh_token) {
            Ok(session) => {
                self.store_session_tokens(&session)?;
                self.persist_validated_profile(&mut metadata, index, &session.profile)?;
                Ok(LaunchSession {
                    profile_id: session.profile.id.replace('-', "").to_ascii_lowercase(),
                    name: session.profile.name.clone(),
                    access_token: session.minecraft_access_token,
                })
            }
            Err(failure) => {
                if failure.reauth_required {
                    metadata.accounts[index].needs_reauth = true;
                    let _ = self.repository.save(&metadata);
                }
                Err(failure.message)
            }
        }
    }

    fn persist_validated_profile(
        &self,
        metadata: &mut AccountMetadata,
        index: usize,
        profile: &MinecraftProfile,
    ) -> Result<AccountSummary, String> {
        metadata.accounts[index].name = profile.name.clone();
        metadata.accounts[index].needs_reauth = false;
        self.repository.save(metadata)?;
        let active = metadata.active_account_id.as_deref() == Some(metadata.accounts[index].id.as_str());
        Ok(AccountSummary {
            id: metadata.accounts[index].id.clone(),
            name: metadata.accounts[index].name.clone(),
            account_type: "microsoft".to_string(),
            active,
            needs_reauth: false,
        })
    }

    fn store_session_tokens(&self, session: &MinecraftSession) -> Result<(), String> {
        let tokens = StoredTokens {
            refresh_token: session.refresh_token.clone(),
            minecraft_access_token: session.minecraft_access_token.clone(),
            minecraft_expires_at: session.minecraft_expires_at,
        };
        let encoded = serde_json::to_string(&tokens).map_err(|_| "无法编码认证凭据".to_string())?;
        self.token_store.store(&credential_target(&session.profile.id), &encoded)
    }

    fn set_flow(&self, next: AuthFlow) {
        if let Ok(mut flow) = self.flow.lock() {
            *flow = next;
        }
    }

    fn current_flow(&self) -> AuthFlow {
        self.flow.lock().map(|flow| flow.clone()).unwrap_or_else(|_| AuthFlow {
            status: "error".to_string(),
            stage: "state_unavailable".to_string(),
            account: None,
            error: Some("认证状态不可用".to_string()),
        })
    }
}

fn summaries(metadata: &AccountMetadata) -> Vec<AccountSummary> {
    metadata
        .accounts
        .iter()
        .map(|account| AccountSummary {
            id: account.id.clone(),
            name: account.name.clone(),
            account_type: account.account_type.clone(),
            active: metadata.active_account_id.as_deref() == Some(account.id.as_str()),
            needs_reauth: account.needs_reauth,
        })
        .collect()
}

#[allow(clippy::too_many_arguments)]
fn run_auth_flow(
    listener: TcpListener,
    client_id: &str,
    redirect_uri: &str,
    verifier: &str,
    expected_state: &str,
    http: &AuthHttp,
    repository: &Arc<AccountRepository>,
    token_store: &Arc<dyn TokenStore>,
    flow: &Arc<Mutex<AuthFlow>>,
    cancel: &Arc<AtomicBool>,
) {
    let code = match wait_for_callback(listener, expected_state, cancel) {
        Ok(code) => code,
        Err(message) => {
            if cancel.load(Ordering::SeqCst) {
                set_shared_flow(flow, "cancelled", "cancelled", None, None);
            } else {
                set_shared_flow(flow, "error", "waiting_callback", None, Some(message));
            }
            return;
        }
    };
    if cancel.load(Ordering::SeqCst) {
        set_shared_flow(flow, "cancelled", "cancelled", None, None);
        return;
    }
    set_shared_flow(flow, "pending", "exchanging_token", None, None);
    let session = match oauth::complete_authorization(http, client_id, &code, verifier, redirect_uri) {
        Ok(session) => session,
        Err(failure) => {
            if cancel.load(Ordering::SeqCst) {
                set_shared_flow(flow, "cancelled", "cancelled", None, None);
            } else {
                set_shared_flow(flow, "error", stage_for_failure(&failure), None, Some(failure.message));
            }
            return;
        }
    };
    if cancel.load(Ordering::SeqCst) {
        set_shared_flow(flow, "cancelled", "cancelled", None, None);
        return;
    }

    let encoded = match serde_json::to_string(&StoredTokens {
        refresh_token: session.refresh_token.clone(),
        minecraft_access_token: session.minecraft_access_token.clone(),
        minecraft_expires_at: session.minecraft_expires_at,
    }) {
        Ok(encoded) => encoded,
        Err(_) => {
            set_shared_flow(flow, "error", "saving", None, Some("无法编码认证凭据".to_string()));
            return;
        }
    };
    if let Err(error) = token_store.store(&credential_target(&session.profile.id), &encoded) {
        set_shared_flow(flow, "error", "saving", None, Some(error));
        return;
    }

    let mut metadata = match repository.load() {
        Ok(metadata) => metadata,
        Err(error) => {
            let _ = token_store.delete(&credential_target(&session.profile.id));
            set_shared_flow(flow, "error", "saving", None, Some(error));
            return;
        }
    };
    let existing = metadata.accounts.iter().position(|account| account.id == session.profile.id);
    let stored = StoredAccountMetadata {
        id: session.profile.id.clone(),
        name: session.profile.name.clone(),
        account_type: "microsoft".to_string(),
        needs_reauth: false,
    };
    if let Some(index) = existing {
        metadata.accounts[index] = stored;
    } else {
        metadata.accounts.push(stored);
    }
    metadata.manifest_version = 1;
    metadata.active_account_id = Some(session.profile.id.clone());
    if let Err(error) = repository.save(&metadata) {
        let _ = token_store.delete(&credential_target(&session.profile.id));
        set_shared_flow(flow, "error", "saving", None, Some(error));
        return;
    }
    if cancel.load(Ordering::SeqCst) {
        set_shared_flow(flow, "cancelled", "cancelled", None, None);
        return;
    }
    let account = AccountSummary {
        id: session.profile.id.clone(),
        name: session.profile.name.clone(),
        account_type: "microsoft".to_string(),
        active: true,
        needs_reauth: false,
    };
    set_shared_flow(flow, "success", "complete", Some(account), None);
}

fn stage_for_failure(failure: &AuthFailure) -> &'static str {
    if failure.reauth_required {
        "reauth_required"
    } else {
        "authentication_failed"
    }
}

fn set_shared_flow(
    flow: &Arc<Mutex<AuthFlow>>,
    status: &str,
    stage: &str,
    account: Option<AccountSummary>,
    error: Option<String>,
) {
    if let Ok(mut guard) = flow.lock() {
        *guard = AuthFlow {
            status: status.to_string(),
            stage: stage.to_string(),
            account,
            error,
        };
    }
}

fn wait_for_callback(
    listener: TcpListener,
    expected_state: &str,
    cancel: &Arc<AtomicBool>,
) -> Result<String, String> {
    let deadline = Instant::now() + Duration::from_secs(CALLBACK_TIMEOUT_SECONDS);
    loop {
        if cancel.load(Ordering::SeqCst) {
            return Err("已取消登录".to_string());
        }
        if Instant::now() >= deadline {
            return Err("登录超时，请重新开始 Microsoft 账号登录".to_string());
        }
        match listener.accept() {
            Ok((mut stream, _)) => {
                let _ = stream.set_read_timeout(Some(Duration::from_secs(3)));
                let mut buffer = [0u8; 8192];
                let read = stream.read(&mut buffer).unwrap_or(0);
                let request = String::from_utf8_lossy(&buffer[..read]);
                let request_line = request.lines().next().unwrap_or("");
                let mut parts = request_line.split_whitespace();
                let method = parts.next().unwrap_or("");
                let target = parts.next().unwrap_or("/");
                if method != "GET" {
                    respond(&mut stream, 405, "Method Not Allowed", "仅支持 GET 回调");
                    continue;
                }
                let result = parse_callback(target, expected_state);
                let (status_code, status_text, message, title) = match &result {
                    Ok(_) => (200, "OK", "Microsoft 账号验证成功，请返回 Spyglass Launcher。", "登录成功"),
                    Err(error) => (400, "Bad Request", error.as_str(), "登录未完成"),
                };
                respond(&mut stream, status_code, status_text, &format!("<h1>{}</h1><p>{}</p>", title, escape_html(message)));
                return result;
            }
            Err(error) if error.kind() == std::io::ErrorKind::WouldBlock => {
                thread::sleep(Duration::from_millis(70));
            }
            Err(_) => return Err("读取本地 OAuth 回调失败".to_string()),
        }
    }
}

fn respond(stream: &mut TcpStream, status: u16, reason: &str, body_html: &str) {
    let body = format!(
        "<!doctype html><html lang=\"zh-CN\"><meta charset=\"utf-8\"><title>Spyglass Launcher</title><body style=\"background:#0a0c12;color:#f3f7ff;font-family:Segoe UI,Arial,sans-serif;display:grid;place-items:center;min-height:90vh\"><div style=\"padding:32px 40px;border:1px solid rgba(255,255,255,.08);border-radius:16px;background:#111827;max-width:520px\">{}</div></body></html>",
        body_html
    );
    let response = format!(
        "HTTP/1.1 {} {}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: {}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n{}",
        status,
        reason,
        body.as_bytes().len(),
        body
    );
    let _ = stream.write_all(response.as_bytes());
    let _ = stream.flush();
}

fn loopback_redirect_port(uri: &str) -> Option<u16> {
    let rest = uri.strip_prefix("http://")?.trim_end_matches('/');
    if rest.is_empty() || rest.contains('/') || rest.contains('?') || rest.contains('#') || rest.contains('@') {
        return None;
    }
    let (host, port_text) = match rest.rsplit_once(':') {
        Some((host, port)) => (host, Some(port)),
        None => (rest, None),
    };
    if host != "localhost" && host != "127.0.0.1" {
        return None;
    }
    let port = match port_text {
        Some(text) => {
            if text.is_empty() || text.len() > 5 || !text.bytes().all(|b| b.is_ascii_digit()) {
                return None;
            }
            text.parse::<u16>().ok()?
        }
        None => 80,
    };
    if port == 0 {
        return None;
    }
    Some(port)
}

fn escape_html(value: &str) -> String {
    value
        .replace('&', "&amp;")
        .replace('<', "&lt;")
        .replace('>', "&gt;")
        .replace('"', "&quot;")
}

fn open_system_browser(url: &str) -> bool {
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

#[cfg(test)]
mod tests {
    use super::*;
    use crate::services::auth::token_store::MemoryTokenStore;

    fn temp_root(name: &str) -> std::path::PathBuf {
        std::env::temp_dir().join(format!("spyglass-auth-{}-{}-{}", name, std::process::id(),
            std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_nanos()))
    }

    #[test]
    fn config_requires_valid_client_id_and_provides_hint() {
        assert!(!AuthConfig::from_client_id(None).is_configured());
        assert!(AuthConfig::from_client_id(Some("short".to_string())).setup_hint().is_some());
        assert!(AuthConfig::from_client_id(Some("bad spaces".to_string())).setup_hint().unwrap().contains(CLIENT_ID_ENV));
        let configured = AuthConfig::from_client_id(Some("12345678-1234-1234-1234-123456789abc".to_string()));
        assert!(configured.is_configured());
        assert!(configured.setup_hint().is_none());
    }

    #[test]
    fn client_id_can_come_from_env_or_non_secret_config_file() {
        let root = temp_root("config-file");
        std::fs::create_dir_all(&root).unwrap();
        let env_id = "12345678-1234-1234-1234-123456789abc";
        let file_id = "87654321-4321-4321-4321-cba987654321";
        std::fs::write(root.join(OAUTH_CONFIG_FILE), format!("{{\"clientId\":\"{}\",\"redirectUri\":\"http://localhost:53682\"}}", file_id)).unwrap();
        assert_eq!(Some(env_id), AuthConfig::from_sources(&root, Some(env_id.to_string())).client_id());
        assert_eq!(Some(file_id), AuthConfig::from_sources(&root, None).client_id());
        assert_eq!(Some("http://localhost:53682"), AuthConfig::from_sources(&root, None).redirect_uri());
        assert_eq!(Some(file_id), AuthConfig::from_sources(&root, Some("bad id".to_string())).client_id());
        assert_eq!(Some(53682), loopback_redirect_port("http://localhost:53682"));
        assert_eq!(Some(80), loopback_redirect_port("http://localhost"));
        assert_eq!(Some(8080), loopback_redirect_port("http://127.0.0.1:8080/"));
        assert_eq!(None, loopback_redirect_port("https://localhost:53682"));
        assert_eq!(None, loopback_redirect_port("http://evil.example:53682"));
        assert_eq!(None, loopback_redirect_port("http://localhost:53682/callback"));
        std::fs::write(root.join(OAUTH_CONFIG_FILE), "not json").unwrap();
        assert!(!AuthConfig::from_sources(&root, None).is_configured());
        let _ = std::fs::remove_dir_all(&root);
    }

    #[test]
    fn begin_without_client_id_fails_honestly_without_network() {
        let root = temp_root("unconfigured");
        let service = AuthService::new(
            &root,
            AuthConfig::from_client_id(None),
            Arc::new(MemoryTokenStore::default()),
            AuthHttp::new(),
        )
        .unwrap();
        let error = service.begin().unwrap_err();
        assert!(error.contains(CLIENT_ID_ENV));
        assert_eq!("idle", service.poll().status);
        assert!(!service.status().unwrap().configured);
        let _ = std::fs::remove_dir_all(&root);
    }

    #[test]
    fn cancel_and_status_never_expose_tokens() {
        let root = temp_root("status");
        let service = AuthService::new(
            &root,
            AuthConfig::from_client_id(None),
            Arc::new(MemoryTokenStore::default()),
            AuthHttp::new(),
        )
        .unwrap();
        service.cancel().unwrap();
        let poll = service.poll();
        assert_eq!("idle", poll.status);
        let status = service.status().unwrap();
        assert!(status.accounts.is_empty());
        assert!(status.active_account_id.is_none());
        assert!(status.redirect_uri.is_none());
        let serialized = serde_json::to_string(&status).unwrap();
        assert!(!serialized.to_lowercase().contains("token"));
        let _ = std::fs::remove_dir_all(&root);
    }
}
