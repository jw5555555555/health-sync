use axum::http::{header::AUTHORIZATION, HeaderMap};

use crate::error::AppError;

/// Constant-time token comparison with timing independent of the caller-supplied bytes.
fn constant_time_eq(provided: &[u8], expected: &[u8]) -> bool {
    let mut diff = provided.len() ^ expected.len();
    for (i, &exp_byte) in expected.iter().enumerate() {
        let prov_byte = provided.get(i).copied().unwrap_or(0);
        diff |= (prov_byte ^ exp_byte) as usize;
    }
    std::hint::black_box(diff) == 0
}

pub fn verify_bearer_token(headers: &HeaderMap, expected_token: &str) -> Result<(), AppError> {
    if expected_token.is_empty() {
        return Ok(());
    }

    let raw_auth = headers
        .get(AUTHORIZATION)
        .and_then(|v| v.to_str().ok())
        .unwrap_or("");

    let Some(token_part) = raw_auth.strip_prefix("Bearer ") else {
        return Err(AppError::Unauthorized("Missing Bearer token"));
    };

    let provided = token_part.trim();
    if !constant_time_eq(provided.as_bytes(), expected_token.as_bytes()) {
        return Err(AppError::Forbidden("Invalid Bearer token"));
    }

    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use axum::http::HeaderValue;

    #[test]
    fn auth_disabled_when_empty_token() {
        let headers = HeaderMap::new();
        assert!(verify_bearer_token(&headers, "").is_ok());
    }

    #[test]
    fn auth_rejects_missing_and_invalid_tokens() {
        let mut headers = HeaderMap::new();
        assert!(matches!(
            verify_bearer_token(&headers, "secret"),
            Err(AppError::Unauthorized(_))
        ));

        headers.insert(AUTHORIZATION, HeaderValue::from_static("Basic abc"));
        assert!(matches!(
            verify_bearer_token(&headers, "secret"),
            Err(AppError::Unauthorized(_))
        ));

        headers.insert(AUTHORIZATION, HeaderValue::from_static("Bearer wrong"));
        assert!(matches!(
            verify_bearer_token(&headers, "secret"),
            Err(AppError::Forbidden(_))
        ));

        headers.insert(AUTHORIZATION, HeaderValue::from_static("Bearer  secret "));
        assert!(verify_bearer_token(&headers, "secret").is_ok());
    }
}
