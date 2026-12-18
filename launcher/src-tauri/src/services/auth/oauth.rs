//! Official Microsoft OAuth + Xbox Live + XSTS + Minecraft Services chain.
//!
//! Secrets are only held in memory here and are never logged or placed into
//! error messages. Errors contain HTTP status, provider error codes or mapped
//! XErr descriptions only.

use super::models::{MinecraftProfile, MinecraftSession};
use super::pkce::{percent_encode, TOKEN_ENDPOINT};
use serde_json::{json, Value};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

const XBL_ENDPOINT: &str = "https://user.auth.xboxlive.com/user/authenticate";
const XSTS_ENDPOINT: &str = "https://xsts.auth.xboxlive.com/xsts/authorize";
const MC_LOGIN_ENDPOINT: &str = "https://api.minecraftservices.com/authentication/login_with_xbox";
const MC_ENTITLEMENT_ENDPOINT: &str = "https://api.minecraftservices.com/entitlements/mcstore";
const MC_PROFILE_ENDPOINT: &str = "https://api.minecraftservices.com/minecraft/profile";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AuthFailure {
    pub message: String,
    pub reauth_required: bool,
}

impl AuthFailure {
    pub fn new(message: impl Into<String>) -> Self {
        Self { message: message.into(), reauth_required: false }
    }

    pub fn reauth(message: impl Into<String>) -> Self {
        Self { message: message.into(), reauth_required: true }
    }
}

impl std::fmt::Display for AuthFailure {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(&self.message)
    }
}

#[derive(Clone)]
pub struct AuthHttp {
    agent: ureq::Agent,
}

impl Default for AuthHttp {
    fn default() -> Self {
        Self::new()
    }
}

impl AuthHttp {
    pub fn new() -> Self {
        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(10))
            .timeout(Duration::from_secs(25))
            .user_agent("SpyglassLauncher/0.1.0")
            .build();
        Self { agent }
    }

    fn post_form(&self, url: &str, params: &[(&str, &str)]) -> Result<String, AuthFailure> {
        let mut body = String::new();
        for (index, (key, value)) in params.iter().enumerate() {
            if index > 0 {
                body.push('&');
            }
            body.push_str(&percent_encode(key));
            body.push('=');
            body.push_str(&percent_encode(value));
        }
        self.send(
            self.agent
                .post(url)
                .set("Accept", "application/json")
                .set("Content-Type", "application/x-www-form-urlencoded")
                .send_string(&body),
            "Microsoft 令牌服务",
        )
    }

    fn post_json(&self, url: &str, body: &Value, stage: &str) -> Result<String, AuthFailure> {
        let encoded = serde_json::to_string(body).map_err(|_| AuthFailure::new("无法编码认证请求"))?;
        let mut request = self
            .agent
            .post(url)
            .set("Accept", "application/json")
            .set("Content-Type", "application/json");
        // Only Xbox Live/XSTS endpoints use the Xbox contract header; Minecraft
        // Services expects a plain JSON request.
        if url.contains("xboxlive.com") {
            request = request.set("x-xbl-contract-version", "1");
        }
        self.send(request.send_string(&encoded), stage)
    }

    fn get_bearer(&self, url: &str, bearer: &str, stage: &str) -> Result<String, AuthFailure> {
        self.send(
            self.agent
                .get(url)
                .set("Accept", "application/json")
                .set("Authorization", &format!("Bearer {}", bearer))
                .call(),
            stage,
        )
    }

    fn send(&self, result: Result<ureq::Response, ureq::Error>, stage: &str) -> Result<String, AuthFailure> {
        match result {
            Ok(response) => response
                .into_string()
                .map_err(|_| AuthFailure::new(format!("{}返回了无法读取的响应", stage))),
            Err(ureq::Error::Status(status, response)) => {
                let body = response.into_string().unwrap_or_default();
                Err(map_http_failure(stage, status, &body))
            }
            Err(ureq::Error::Transport(transport)) => {
                Err(AuthFailure::new(format!("{}网络请求失败: {}", stage, transport.kind())))
            }
        }
    }
}

#[derive(Debug, Clone)]
struct MicrosoftTokens {
    access_token: String,
    refresh_token: String,
}

pub fn complete_authorization(
    http: &AuthHttp,
    client_id: &str,
    code: &str,
    code_verifier: &str,
    redirect_uri: &str,
) -> Result<MinecraftSession, AuthFailure> {
    let microsoft = exchange_code(http, client_id, code, code_verifier, redirect_uri)?;
    complete_minecraft_chain(http, client_id, &microsoft.access_token, microsoft.refresh_token)
}

pub fn refresh_session(
    http: &AuthHttp,
    client_id: &str,
    refresh_token: &str,
) -> Result<MinecraftSession, AuthFailure> {
    if refresh_token.trim().is_empty() {
        return Err(AuthFailure::reauth("缺少可用的刷新令牌，请重新登录 Microsoft 账号"));
    }
    let body = match http.post_form(
        TOKEN_ENDPOINT,
        &[
            ("grant_type", "refresh_token"),
            ("client_id", client_id),
            ("refresh_token", refresh_token),
            ("scope", "XboxLive.signin offline_access"),
        ],
    ) {
        Ok(body) => body,
        Err(failure) => return Err(failure),
    };
    let json: Value = serde_json::from_str(&body)
        .map_err(|_| AuthFailure::new("Microsoft 刷新响应不是有效 JSON"))?;
    if let Some(error) = json.get("error").and_then(Value::as_str) {
        return Err(token_error_to_failure(error));
    }
    let access_token = json
        .get("access_token")
        .and_then(Value::as_str)
        .filter(|value| !value.is_empty())
        .ok_or_else(|| AuthFailure::new("Microsoft 刷新响应缺少 access_token"))?
        .to_string();
    let next_refresh = json
        .get("refresh_token")
        .and_then(Value::as_str)
        .filter(|value| !value.is_empty())
        .map(str::to_string)
        .unwrap_or_else(|| refresh_token.to_string());
    complete_minecraft_chain(http, client_id, &access_token, next_refresh)
}

fn exchange_code(
    http: &AuthHttp,
    client_id: &str,
    code: &str,
    code_verifier: &str,
    redirect_uri: &str,
) -> Result<MicrosoftTokens, AuthFailure> {
    let body = http.post_form(
        TOKEN_ENDPOINT,
        &[
            ("client_id", client_id),
            ("grant_type", "authorization_code"),
            ("code", code),
            ("redirect_uri", redirect_uri),
            ("code_verifier", code_verifier),
            ("scope", "XboxLive.signin offline_access"),
        ],
    )?;
    let json: Value = serde_json::from_str(&body)
        .map_err(|_| AuthFailure::new("Microsoft 令牌响应不是有效 JSON"))?;
    if let Some(error) = json.get("error").and_then(Value::as_str) {
        return Err(token_error_to_failure(error));
    }
    let access_token = json
        .get("access_token")
        .and_then(Value::as_str)
        .filter(|value| !value.is_empty())
        .ok_or_else(|| AuthFailure::new("Microsoft 令牌响应缺少 access_token"))?
        .to_string();
    let refresh_token = json
        .get("refresh_token")
        .and_then(Value::as_str)
        .filter(|value| !value.is_empty())
        .ok_or_else(|| AuthFailure::new("Microsoft 令牌响应缺少 refresh_token（确认已授权 offline_access）"))?
        .to_string();
    Ok(MicrosoftTokens { access_token, refresh_token })
}

fn token_error_to_failure(error: &str) -> AuthFailure {
    match error {
        "invalid_grant" | "interaction_required" | "consent_required" | "login_required" => {
            AuthFailure::reauth(format!("Microsoft 授权已过期或被撤销 ({}), 请重新登录", error))
        }
        "invalid_client" | "unauthorized_client" => {
            AuthFailure::new(format!("OAuth 应用配置无效 ({}), 请检查 SPYGLASS_MICROSOFT_CLIENT_ID", error))
        }
        other => {
            let safe: String = other
                .chars()
                .filter(|c| c.is_ascii_alphanumeric() || *c == '_' || *c == '-')
                .take(64)
                .collect();
            AuthFailure::new(format!("Microsoft 令牌请求失败 ({})", safe))
        }
    }
}

fn complete_minecraft_chain(
    http: &AuthHttp,
    _client_id: &str,
    microsoft_access_token: &str,
    refresh_token: String,
) -> Result<MinecraftSession, AuthFailure> {
    let (xbl_token, _uhs) = authenticate_xbox(http, microsoft_access_token)?;
    let (xsts_token, uhs) = authorize_xsts(http, &xbl_token)?;
    let (mc_access_token, expires_in) = login_with_xbox(http, &xsts_token, &uhs)?;
    ensure_java_entitlement(http, &mc_access_token)?;
    let profile = fetch_profile(http, &mc_access_token)?;
    let now = unix_seconds();
    let lifetime = expires_in.saturating_sub(60);
    Ok(MinecraftSession {
        profile,
        refresh_token,
        minecraft_access_token: mc_access_token,
        minecraft_expires_at: now.saturating_add(lifetime),
    })
}

fn authenticate_xbox(http: &AuthHttp, microsoft_access_token: &str) -> Result<(String, String), AuthFailure> {
    let payload = json!({
        "Properties": {
            "AuthMethod": "RPS",
            "SiteName": "user.auth.xboxlive.com",
            "RpsTicket": format!("d={}", microsoft_access_token)
        },
        "RelyingParty": "http://auth.xboxlive.com",
        "TokenType": "JWT"
    });
    let body = http.post_json(XBL_ENDPOINT, &payload, "Xbox Live 身份验证")?;
    parse_xbox_token(&body, "Xbox Live 身份验证")
}

fn authorize_xsts(http: &AuthHttp, xbl_token: &str) -> Result<(String, String), AuthFailure> {
    let payload = json!({
        "Properties": {
            "SandboxId": "RETAIL",
            "UserTokens": [xbl_token]
        },
        "RelyingParty": "rp://api.minecraftservices.com/",
        "TokenType": "JWT"
    });
    let body = match http.post_json(XSTS_ENDPOINT, &payload, "XSTS 授权") {
        Ok(body) => body,
        Err(failure) => return Err(failure),
    };
    if let Ok(value) = serde_json::from_str::<Value>(&body) {
        if let Some(xerr) = value.get("XErr").and_then(value_as_i64) {
            return Err(xsts_failure(xerr));
        }
    }
    parse_xbox_token(&body, "XSTS 授权")
}

fn parse_xbox_token(body: &str, stage: &str) -> Result<(String, String), AuthFailure> {
    let value: Value = serde_json::from_str(body)
        .map_err(|_| AuthFailure::new(format!("{}响应不是有效 JSON", stage)))?;
    if let Some(xerr) = value.get("XErr").and_then(value_as_i64) {
        return Err(xsts_failure(xerr));
    }
    let token = value
        .get("Token")
        .and_then(Value::as_str)
        .filter(|token| !token.is_empty())
        .ok_or_else(|| AuthFailure::new(format!("{}响应缺少 Token", stage)))?
        .to_string();
    let uhs = value
        .pointer("/DisplayClaims/xui/0/uhs")
        .and_then(Value::as_str)
        .filter(|uhs| !uhs.is_empty())
        .ok_or_else(|| AuthFailure::new(format!("{}响应缺少用户哈希", stage)))?
        .to_string();
    Ok((token, uhs))
}

fn value_as_i64(value: &Value) -> Option<i64> {
    value.as_i64().or_else(|| value.as_str().and_then(|text| text.parse::<i64>().ok()))
}

pub fn xsts_failure(xerr: i64) -> AuthFailure {
    let message = match xerr {
        2148916233 => "该 Microsoft 账号尚未创建 Xbox 账号；请先登录 xbox.com 完成设置",
        2148916235 => "该账号所在地区当前无法使用 Xbox Live",
        2148916236 | 2148916237 => "该账号需要完成 Xbox 成人验证后才能登录",
        2148916238 => "该账号是未成年人账号，需要加入 Microsoft 家庭组后才能登录",
        _ => "Xbox Live / XSTS 授权失败，请稍后重试或重新登录",
    };
    AuthFailure::new(format!("{} (XErr {})", message, xerr))
}

fn login_with_xbox(http: &AuthHttp, xsts_token: &str, uhs: &str) -> Result<(String, u64), AuthFailure> {
    let payload = json!({
        "identityToken": format!("XBL3.0 x={};{}", uhs, xsts_token)
    });
    let body = http.post_json(MC_LOGIN_ENDPOINT, &payload, "Minecraft Services 登录")?;
    let value: Value = serde_json::from_str(&body)
        .map_err(|_| AuthFailure::new("Minecraft Services 响应不是有效 JSON"))?;
    let token = value
        .get("access_token")
        .and_then(Value::as_str)
        .filter(|token| !token.is_empty())
        .ok_or_else(|| AuthFailure::new("Minecraft Services 响应缺少 access_token"))?
        .to_string();
    let expires_in = value.get("expires_in").and_then(Value::as_u64).unwrap_or(86_400);
    Ok((token, expires_in.max(120)))
}

fn ensure_java_entitlement(http: &AuthHttp, minecraft_access_token: &str) -> Result<(), AuthFailure> {
    let body = http.get_bearer(MC_ENTITLEMENT_ENDPOINT, minecraft_access_token, "Minecraft Java Edition 所有权验证")?;
    let value: Value = serde_json::from_str(&body)
        .map_err(|_| AuthFailure::new("Minecraft 所有权响应不是有效 JSON"))?;
    let items = value.get("items").and_then(Value::as_array);
    let owned = items
        .map(|items| {
            items.iter().any(|item| {
                item.get("name")
                    .and_then(Value::as_str)
                    .map(|name| name == "game_minecraft" || name == "product_minecraft")
                    .unwrap_or(false)
            })
        })
        .unwrap_or(false);
    if !owned {
        return Err(AuthFailure::new("该 Microsoft 账号未检测到 Minecraft Java Edition 所有权"));
    }
    Ok(())
}

pub fn fetch_profile(http: &AuthHttp, minecraft_access_token: &str) -> Result<MinecraftProfile, AuthFailure> {
    let body = http.get_bearer(MC_PROFILE_ENDPOINT, minecraft_access_token, "Minecraft 玩家档案")?;
    let value: Value = serde_json::from_str(&body)
        .map_err(|_| AuthFailure::new("Minecraft 玩家档案响应不是有效 JSON"))?;
    let id = value
        .get("id")
        .and_then(Value::as_str)
        .map(|id| id.trim().to_ascii_lowercase())
        .filter(|id| !id.is_empty() && id.len() <= 64 && id.chars().all(|c| c.is_ascii_hexdigit() || c == '-'))
        .ok_or_else(|| AuthFailure::new("Minecraft 玩家档案缺少有效 ID"))?;
    let name = value
        .get("name")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|name| !name.is_empty() && name.chars().count() <= 32)
        .ok_or_else(|| AuthFailure::new("Minecraft 玩家档案缺少玩家名称"))?
        .to_string();
    Ok(MinecraftProfile { id, name })
}

pub fn unix_seconds() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|duration| duration.as_secs()).unwrap_or(0)
}

fn map_http_failure(stage: &str, status: u16, body: &str) -> AuthFailure {
    let value = serde_json::from_str::<Value>(body).unwrap_or(Value::Null);
    if stage == "Xbox Live 身份验证" || stage == "XSTS 授权" {
        if let Some(xerr) = value.get("XErr").and_then(value_as_i64) {
            return xsts_failure(xerr);
        }
    }
    if stage == "Microsoft 令牌服务" {
        if let Some(error) = value.get("error").and_then(Value::as_str) {
            return token_error_to_failure(error);
        }
    }
    let detail = safe_server_detail(body);
    let suffix = detail.as_ref().map(|text| format!("，服务端返回：{}", text)).unwrap_or_default();
    if stage == "Minecraft Services 登录" && status == 403
        && body.to_ascii_lowercase().contains("invalid app registration")
    {
        return AuthFailure::new(
            "Minecraft 拒绝了此应用注册（Invalid app registration）：当前应用 ID 尚未获得 Mojang 批准，这与你的 Microsoft 账号是否拥有正版无关。请通过官方表单申请 AppID 批准：https://aka.ms/mce-reviewappid（说明：https://aka.ms/AppRegInfo）；获批生效后，在 oauth.json 中使用获批的 clientId 重启启动器再登录。"
        );
    }
    if stage == "Minecraft Services 登录" && status == 403 {
        return AuthFailure::new(format!(
            "Minecraft Services 登录被拒绝 (HTTP 403{})。请确认该 Microsoft 账号已拥有 Minecraft Java Edition（可用官方启动器验证），且 Xbox 档案正常；若刚刚购买，请稍后重试",
            suffix
        ));
    }
    if stage == "Minecraft Services 登录" && status == 401 {
        return AuthFailure::new(format!(
            "Minecraft Services 登录未通过 (HTTP 401{})。请重新登录 Microsoft 账号重试",
            suffix
        ));
    }
    if stage == "Minecraft Java Edition 所有权验证" && (status == 401 || status == 403) {
        return AuthFailure::new("Minecraft Services 拒绝访问：无法验证 Java Edition 所有权");
    }
    if stage == "Minecraft 玩家档案" && status == 404 {
        return AuthFailure::new("该账号尚未创建 Minecraft 玩家档案");
    }
    if status == 429 {
        return AuthFailure::new(format!("{}请求过于频繁，请稍后重试 (HTTP 429)", stage));
    }
    AuthFailure::new(format!("{}失败 (HTTP {}){}", stage, status, suffix))
}

/// Extracts a short, non-sensitive error description from a provider JSON body.
/// Credential-like content (JWTs, Xbox tokens, bearer values) is never surfaced.
fn safe_server_detail(body: &str) -> Option<String> {
    let value = serde_json::from_str::<Value>(body).ok()?;
    for key in ["errorMessage", "error", "errorType", "message", "Message"] {
        if let Some(text) = value.get(key).and_then(Value::as_str) {
            let lower = text.to_ascii_lowercase();
            if lower.contains("eyj") || lower.contains("xbl3.0") || lower.contains("bearer") || lower.contains("token=") {
                continue;
            }
            let cleaned: String = text
                .chars()
                .filter(|c| c.is_ascii_alphanumeric() || matches!(c, ' ' | '-' | '_' | '.' | ':' | '/' | '(' | ')' | ',' | ';'))
                .take(140)
                .collect();
            let trimmed = cleaned.trim();
            if !trimmed.is_empty() {
                return Some(trimmed.to_string());
            }
        }
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn maps_known_xsts_errors_without_leaking_payload() {
        let failure = xsts_failure(2148916233);
        assert!(failure.message.contains("Xbox 账号"));
        assert!(!failure.reauth_required);
        assert!(xsts_failure(2148916238).message.contains("家庭组"));
        assert!(xsts_failure(123).message.contains("XErr 123"));
    }

    #[test]
    fn maps_http_errors_safely() {
        let failure = map_http_failure("XSTS 授权", 401, r#"{"XErr":2148916238,"Message":"secret-token-should-not-appear"}"#);
        assert!(failure.message.contains("家庭组"));
        assert!(!failure.message.contains("secret-token"));
        let grant = map_http_failure("Microsoft 令牌服务", 400, r#"{"error":"invalid_grant","error_description":"refresh_token=abc"}"#);
        assert!(grant.reauth_required);
        assert!(!grant.message.contains("abc"));
        let profile = map_http_failure("Minecraft 玩家档案", 404, "");
        assert!(profile.message.contains("玩家档案"));
    }

    #[test]
    fn token_errors_are_classified() {
        assert!(token_error_to_failure("invalid_grant").reauth_required);
        assert!(!token_error_to_failure("invalid_client").reauth_required);
        assert!(token_error_to_failure("invalid_client").message.contains("SPYGLASS_MICROSOFT_CLIENT_ID"));
    }

    #[test]
    fn minecraft_login_403_includes_safe_provider_detail_and_hint() {
        let failure = map_http_failure(
            "Minecraft Services 登录",
            403,
            r#"{"path":"/authentication/login_with_xbox","errorType":"Forbidden","error":"Forbidden","errorMessage":"The account does not own Minecraft Java Edition."}"#,
        );
        assert!(failure.message.contains("HTTP 403"));
        assert!(failure.message.contains("Minecraft Java Edition"));
        assert!(failure.message.contains("已拥有 Minecraft Java Edition"));
        let unapproved = map_http_failure(
            "Minecraft Services 登录",
            403,
            r#"{"path":"/authentication/login_with_xbox","errorType":"Forbidden","error":"Forbidden","errorMessage":"Invalid app registration, see https://aka.ms/AppRegInfo for more information."}"#,
        );
        assert!(unapproved.message.contains("Minecraft 拒绝了此应用注册"));
        assert!(unapproved.message.contains("尚未获得 Mojang 批准"));
        assert!(unapproved.message.contains("mce-reviewappid"));
        assert!(!unapproved.message.contains("已拥有 Minecraft Java Edition"));
        let token_body = r#"{"errorMessage":"XBL3.0 x=123;secret-jwt-eyJhbGciOi","error":"eyJhbGciOiJIUzI1NiJ9.payload"}"#;
        let hidden = map_http_failure("Minecraft Services 登录", 403, token_body);
        assert!(!hidden.message.contains("secret-jwt"));
        assert!(!hidden.message.contains("eyJ"));
        assert!(hidden.message.contains("HTTP 403"));
        assert_eq!(None, safe_server_detail("<html>Access denied</html>"));
        assert_eq!(Some("service unavailable".to_string()), safe_server_detail(r#"{"message":"service unavailable"}"#));
    }
}
