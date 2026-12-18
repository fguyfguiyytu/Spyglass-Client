//! OAuth 2.0 PKCE (S256), random state generation and strict query encoding.
//! Pure-Rust helpers with no network or filesystem side effects.

use rand::rngs::OsRng;
use rand::RngCore;
use sha2::{Digest, Sha256};

pub const AUTHORIZE_ENDPOINT: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize";
pub const TOKEN_ENDPOINT: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
pub const SCOPE: &str = "XboxLive.signin offline_access";

pub fn random_url_safe(byte_len: usize) -> String {
    let mut bytes = vec![0u8; byte_len];
    OsRng.fill_bytes(&mut bytes);
    base64_url_no_pad(&bytes)
}

pub fn code_verifier() -> String {
    // 32 random bytes encode to 43 URL-safe characters (within RFC 7636's 43..128).
    random_url_safe(32)
}

pub fn state_token() -> String {
    random_url_safe(32)
}

pub fn code_challenge(verifier: &str) -> String {
    let digest = Sha256::digest(verifier.as_bytes());
    base64_url_no_pad(&digest)
}

pub fn base64_url_no_pad(input: &[u8]) -> String {
    const ALPHABET: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    let mut output = String::with_capacity((input.len() * 4 + 2) / 3);
    let mut index = 0;
    while index + 3 <= input.len() {
        let n = ((input[index] as u32) << 16) | ((input[index + 1] as u32) << 8) | input[index + 2] as u32;
        output.push(ALPHABET[((n >> 18) & 63) as usize] as char);
        output.push(ALPHABET[((n >> 12) & 63) as usize] as char);
        output.push(ALPHABET[((n >> 6) & 63) as usize] as char);
        output.push(ALPHABET[(n & 63) as usize] as char);
        index += 3;
    }
    let remaining = input.len() - index;
    if remaining == 1 {
        let n = (input[index] as u32) << 16;
        output.push(ALPHABET[((n >> 18) & 63) as usize] as char);
        output.push(ALPHABET[((n >> 12) & 63) as usize] as char);
    } else if remaining == 2 {
        let n = ((input[index] as u32) << 16) | ((input[index + 1] as u32) << 8);
        output.push(ALPHABET[((n >> 18) & 63) as usize] as char);
        output.push(ALPHABET[((n >> 12) & 63) as usize] as char);
        output.push(ALPHABET[((n >> 6) & 63) as usize] as char);
    }
    output
}

pub fn percent_encode(value: &str) -> String {
    let mut encoded = String::with_capacity(value.len());
    for byte in value.bytes() {
        let safe = byte.is_ascii_alphanumeric() || matches!(byte, b'-' | b'_' | b'.' | b'~');
        if safe {
            encoded.push(byte as char);
        } else {
            encoded.push_str(&format!("%{:02X}", byte));
        }
    }
    encoded
}

pub fn percent_decode(value: &str) -> String {
    let bytes = value.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut index = 0;
    while index < bytes.len() {
        match bytes[index] {
            b'+' => {
                out.push(b' ');
                index += 1;
            }
            b'%' if index + 2 < bytes.len() + 1 && index + 2 <= bytes.len() - 1 => {
                let high = (bytes[index + 1] as char).to_digit(16);
                let low = (bytes[index + 2] as char).to_digit(16);
                if let (Some(h), Some(l)) = (high, low) {
                    out.push((h * 16 + l) as u8);
                    index += 3;
                } else {
                    out.push(b'%');
                    index += 1;
                }
            }
            byte => {
                out.push(byte);
                index += 1;
            }
        }
    }
    String::from_utf8_lossy(&out).into_owned()
}

pub fn parse_query(query: &str) -> Vec<(String, String)> {
    let mut pairs = Vec::new();
    for part in query.split('&') {
        if part.is_empty() {
            continue;
        }
        let mut pieces = part.splitn(2, '=');
        let key = percent_decode(pieces.next().unwrap_or(""));
        let value = percent_decode(pieces.next().unwrap_or(""));
        pairs.push((key, value));
    }
    pairs
}

pub fn build_authorize_url(client_id: &str, redirect_uri: &str, state: &str, challenge: &str) -> String {
    format!(
        "{}?client_id={}&response_type=code&redirect_uri={}&response_mode=query&scope={}&state={}&code_challenge={}&code_challenge_method=S256&prompt=select_account",
        AUTHORIZE_ENDPOINT,
        percent_encode(client_id),
        percent_encode(redirect_uri),
        percent_encode(SCOPE),
        percent_encode(state),
        percent_encode(challenge)
    )
}

/// Reads `code` and `state` from an HTTP request target, returning only when
/// the state matches exactly. Error callbacks are mapped to a safe message.
pub fn parse_callback(target: &str, expected_state: &str) -> Result<String, String> {
    let query = target.split('?').nth(1).unwrap_or("").split(' ').next().unwrap_or("");
    let params = parse_query(query);
    let mut code: Option<String> = None;
    let mut state: Option<String> = None;
    let mut error: Option<String> = None;
    for (key, value) in params {
        match key.as_str() {
            "code" => code = Some(value),
            "state" => state = Some(value),
            "error" => error = Some(value),
            _ => {}
        }
    }
    if let Some(err) = error {
        return Err(format!("Microsoft 授权被取消或拒绝 ({})", sanitize_error_code(&err)));
    }
    if state.as_deref() != Some(expected_state) {
        return Err("OAuth 回调 state 校验失败，已拒绝该响应".to_string());
    }
    match code {
        Some(value) if !value.trim().is_empty() && value.len() <= 4096 => Ok(value),
        _ => Err("OAuth 回调缺少授权码".to_string()),
    }
}

fn sanitize_error_code(value: &str) -> String {
    value.chars().filter(|c| c.is_ascii_alphanumeric() || *c == '_' || *c == '-').take(64).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rfc7636_test_vector_matches() {
        let verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
        assert_eq!(code_challenge(verifier), "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
    }

    #[test]
    fn random_values_are_url_safe_and_unique() {
        let first = code_verifier();
        let second = code_verifier();
        assert_eq!(43, first.len());
        assert_ne!(first, second);
        assert!(first.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-' || b == b'_'));
        assert_eq!(43, code_challenge(&first).len());
    }

    #[test]
    fn authorize_url_encodes_scope_and_pkce_params() {
        let url = build_authorize_url("client-id", "http://localhost:1234", "state&x", "challenge");
        assert!(url.starts_with(AUTHORIZE_ENDPOINT));
        assert!(url.contains("client_id=client-id"));
        assert!(url.contains("response_type=code"));
        assert!(url.contains("redirect_uri=http%3A%2F%2Flocalhost%3A1234"));
        assert!(url.contains("scope=XboxLive.signin%20offline_access"));
        assert!(url.contains("state=state%26x"));
        assert!(url.contains("code_challenge_method=S256"));
    }

    #[test]
    fn callback_rejects_wrong_state_and_missing_code() {
        assert_eq!("abc", parse_callback("/callback?code=abc&state=s1", "s1").unwrap());
        assert!(parse_callback("/callback?code=abc&state=wrong", "s1").is_err());
        assert!(parse_callback("/callback?code=abc&state=s1&error=access_denied", "s1").is_err());
        assert!(parse_callback("/callback?state=s1", "s1").is_err());
    }

    #[test]
    fn percent_decode_round_trip() {
        let source = "a b/c?d=e%f";
        assert_eq!(source, percent_decode(&percent_encode(source)));
    }
}
