//! PKCE (RFC 7636) and OAuth `state` helpers: CSPRNG values, `S256` challenge, unpadded
//! base64url and a constant-time comparison. Pure functions; the only I/O is the OS random source.

use sha2::{Digest, Sha256};

use crate::domain::error::{CoreError, CoreResult, Redacted};

/// Random bytes behind a code verifier: 48 bytes encode to 64 characters, inside the 43-128
/// range RFC 7636 §4.1 allows.
const VERIFIER_BYTES: usize = 48;
/// Random bytes behind `state`: 256 bits (at least 128 required).
const STATE_BYTES: usize = 32;

/// Fills `n` bytes from the operating system CSPRNG (`getrandom`). Failure is an error, never a
/// weaker fallback.
fn random_bytes(n: usize) -> CoreResult<Vec<u8>> {
    let mut buf = vec![0u8; n];
    getrandom::fill(&mut buf)
        .map_err(|e| CoreError::unexpected(format!("random source unavailable: {e}")))?;
    Ok(buf)
}

/// A fresh code verifier: 64 characters of the base64url alphabet (a subset of the RFC 7636
/// unreserved set `[A-Z] / [a-z] / [0-9] / "-" / "." / "_" / "~"`).
pub fn new_verifier() -> CoreResult<Redacted<String>> {
    Ok(Redacted::new(base64url(&random_bytes(VERIFIER_BYTES)?)))
}

/// A fresh `state` value (256 random bits, base64url).
pub fn new_state() -> CoreResult<Redacted<String>> {
    Ok(Redacted::new(base64url(&random_bytes(STATE_BYTES)?)))
}

/// `BASE64URL-ENCODE(SHA256(ASCII(code_verifier)))` without padding (RFC 7636 §4.2, `S256`).
pub fn challenge_s256(verifier: &str) -> String {
    base64url(&Sha256::digest(verifier.as_bytes()))
}

/// True when `v` is a valid code verifier (length and character set of RFC 7636 §4.1).
pub fn is_valid_verifier(v: &str) -> bool {
    (43..=128).contains(&v.len())
        && v.bytes()
            .all(|b| b.is_ascii_alphanumeric() || matches!(b, b'-' | b'.' | b'_' | b'~'))
}

/// Base64url without padding (RFC 4648 §5).
pub fn base64url(bytes: &[u8]) -> String {
    const ALPHABET: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    let mut out = String::with_capacity(bytes.len().div_ceil(3) * 4);
    for chunk in bytes.chunks(3) {
        let b = [
            chunk[0],
            chunk.get(1).copied().unwrap_or(0),
            chunk.get(2).copied().unwrap_or(0),
        ];
        let n = (u32::from(b[0]) << 16) | (u32::from(b[1]) << 8) | u32::from(b[2]);
        let chars = chunk.len() + 1; // 1 byte -> 2 chars, 2 -> 3, 3 -> 4
        for i in 0..chars {
            out.push(ALPHABET[((n >> (18 - 6 * i)) & 0x3f) as usize] as char);
        }
    }
    out
}

/// Compares two secrets in time independent of where they differ (length is not secret).
pub fn constant_time_eq(a: &str, b: &str) -> bool {
    let (a, b) = (a.as_bytes(), b.as_bytes());
    if a.len() != b.len() {
        return false;
    }
    a.iter().zip(b).fold(0u8, |acc, (x, y)| acc | (x ^ y)) == 0
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rfc7636_appendix_b_vector() {
        let verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
        assert!(is_valid_verifier(verifier));
        assert_eq!(
            challenge_s256(verifier),
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        );
    }

    #[test]
    fn rfc4648_base64url_vectors_without_padding() {
        for (input, expected) in [
            ("", ""),
            ("f", "Zg"),
            ("fo", "Zm8"),
            ("foo", "Zm9v"),
            ("foob", "Zm9vYg"),
            ("fooba", "Zm9vYmE"),
            ("foobar", "Zm9vYmFy"),
        ] {
            assert_eq!(base64url(input.as_bytes()), expected);
        }
        assert_eq!(base64url(&[0xfb, 0xff]), "-_8");
    }

    #[test]
    fn verifiers_and_states_are_well_formed_and_distinct() {
        let a = new_verifier().unwrap();
        let b = new_verifier().unwrap();
        assert_eq!(a.expose().len(), 64);
        assert!(is_valid_verifier(a.expose()));
        assert_ne!(a.expose(), b.expose());
        let s = new_state().unwrap();
        assert_eq!(s.expose().len(), 43, "256 bits in unpadded base64url");
        assert_ne!(s.expose(), new_state().unwrap().expose());
    }

    #[test]
    fn verifier_validation_rejects_bad_lengths_and_characters() {
        assert!(!is_valid_verifier(&"a".repeat(42)));
        assert!(is_valid_verifier(&"a".repeat(43)));
        assert!(is_valid_verifier(&"a".repeat(128)));
        assert!(!is_valid_verifier(&"a".repeat(129)));
        assert!(!is_valid_verifier(&format!("{}+", "a".repeat(43))));
    }

    #[test]
    fn constant_time_eq_matches_equality() {
        assert!(constant_time_eq("abc", "abc"));
        assert!(!constant_time_eq("abc", "abd"));
        assert!(!constant_time_eq("abc", "abcd"));
        assert!(constant_time_eq("", ""));
    }
}
