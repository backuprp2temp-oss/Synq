//! Sign-in credentials for Deezer: the `arl` session cookie from a browser.
//!
//! The desktop keeps the credential in the provider's own cache folder. Android keeps it in
//! the app's encrypted store, so the reading and writing here stay on the desktop and the
//! shape of the credential is shared.

use anyhow::{Context as _, Result, bail};
use serde::{Deserialize, Serialize};

/// The cookie that proves a signed-in Deezer session.
#[cfg(feature = "desktop")]
pub(crate) const PROOF: &[&str] = &["arl"];

/// A Deezer session, as the provider's own credential.
///
/// The `arl` cookie value alone, not the whole header, and the family profile the account
/// goes on as.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct Credentials {
    /// The `arl` cookie value alone, not the whole header.
    pub arl: String,
    /// The user id of the family profile picked at sign-in, which every connect switches to.
    /// None for an account without family profiles.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub profile: Option<String>,
}

/// Extracts the `arl` value from what the user pastes: a full `Cookie` header, a lone
/// `arl=…` pair, or the bare token. Refuses anything without one.
pub fn arl(input: &str) -> Result<String> {
    let trimmed = input.trim();
    for pair in trimmed.split(';') {
        let pair = pair.trim();
        if let Some((name, value)) = pair.split_once('=')
            && name.trim() == "arl"
        {
            let value = value.trim();
            if valid(value) {
                return Ok(value.to_owned());
            }
            bail!("the arl cookie does not look like one");
        }
    }
    if valid(trimmed) {
        return Ok(trimmed.to_owned());
    }
    bail!("the cookies carry no arl; sign in to deezer.com first");
}

/// Reads the provider's own credential back from its json.
///
/// A credential without an `arl` is refused, so a half-written file never opens a session.
pub fn credentials_from(json: &str) -> Result<Credentials> {
    let credentials: Credentials =
        serde_json::from_str(json).context("the kept deezer credential does not read")?;
    if !valid(&credentials.arl) {
        bail!("the kept deezer credential carries no usable arl");
    }
    Ok(credentials)
}

/// An arl is a hex token in either case, around 192 characters.
fn valid(value: &str) -> bool {
    value.len() >= 32 && value.bytes().all(|byte| byte.is_ascii_hexdigit())
}

/// Where the desktop keeps the credential.
#[cfg(feature = "desktop")]
fn path() -> std::path::PathBuf {
    music::credentials::dir("deezer").join(music::credentials::FILE)
}

/// The credential the desktop kept, when it is still usable.
#[cfg(feature = "desktop")]
pub(crate) fn load() -> Option<Credentials> {
    let bytes = std::fs::read(path()).ok()?;
    let credentials: Credentials = serde_json::from_slice(&bytes).ok()?;
    valid(&credentials.arl).then_some(credentials)
}

/// Keeps the credential on the desktop.
#[cfg(feature = "desktop")]
pub(crate) fn store(credentials: &Credentials) -> Result<()> {
    let bytes =
        serde_json::to_vec_pretty(credentials).context("cannot serialize deezer credentials")?;
    music::credentials::write(&path(), &bytes).context("cannot store deezer credentials")
}

/// Forgets the credential on the desktop.
#[cfg(feature = "desktop")]
pub(crate) fn forget() {
    music::credentials::remove(&path());
}
