//! What a Plex sign-in leaves behind, and where the desktop app keeps it.

use serde::{Deserialize, Serialize};

/// What a sign-in leaves behind: the account's token, the one server and music library it was
/// pointed at, and who the account is.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct Credentials {
    /// The plex.tv token of the account, which finds the server again when its address changes.
    pub token: String,
    pub server: Server,
    pub section: Section,
    pub user: User,
}

/// The server the account was pointed at.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct Server {
    /// The server's machine identifier, which stays the same however it is reached.
    pub id: String,
    pub name: String,
    /// The token that opens this server. For a server the account owns it is the account's own.
    pub token: String,
    /// The address that last answered, with no trailing slash.
    pub uri: String,
}

/// The music library of the server that Sonora shows.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct Section {
    pub key: String,
    pub title: String,
}

/// The account on plex.tv.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct User {
    pub id: String,
    pub name: String,
    pub avatar: Option<String>,
}

/// The identifier this installation signs in to plex.tv under.
///
/// Plex lists every client that signed in by it, so one install keeps one identifier for good.
/// The desktop app keeps it in a file beside the sign-in; a client that keeps its own credential
/// keeps it wherever it keeps that.
pub fn make_client_id() -> String {
    (0..4)
        .map(|_| format!("{:08x}", fastrand::u32(..)))
        .collect::<Vec<_>>()
        .join("")
}

#[cfg(feature = "desktop")]
mod files {
    use std::path::PathBuf;

    use anyhow::{Context as _, Result};
    use music::credentials;

    use super::Credentials;

    /// The file the client identifier is kept in, beside the sign-in.
    const CLIENT_ID_FILE: &str = "client-id";

    /// Where the account with slug `slug` keeps its sign-in.
    fn path(slug: &str) -> PathBuf {
        credentials::dir(slug).join(credentials::FILE)
    }

    /// This install's identifier on plex.tv. Plex lists every client that signed in by it, so it
    /// is made once, kept in the first account's folder and shared by every account, and a new one
    /// would show up as a new device on the account.
    pub fn client_id() -> Result<String> {
        let file = credentials::dir(crate::SLUG).join(CLIENT_ID_FILE);
        if let Ok(bytes) = std::fs::read(&file)
            && let Ok(known) = String::from_utf8(bytes)
            && !known.trim().is_empty()
        {
            return Ok(known.trim().to_owned());
        }
        let made = super::make_client_id();
        credentials::write(&file, made.as_bytes()).context("cannot store the plex client id")?;
        Ok(made)
    }

    /// The sign-in kept for the account `slug`, or `None` when there is none or it is missing a part.
    pub fn load(slug: &str) -> Option<Credentials> {
        let bytes = std::fs::read(path(slug)).ok()?;
        let mut credentials: Credentials = serde_json::from_slice(&bytes).ok()?;
        credentials.server.uri = credentials.server.uri.trim_end_matches('/').to_owned();
        match credentials.token.is_empty() || credentials.server.id.is_empty() {
            true => None,
            false => Some(credentials),
        }
    }

    pub fn store(slug: &str, stored: &Credentials) -> Result<()> {
        let bytes =
            serde_json::to_vec_pretty(stored).context("cannot serialize plex credentials")?;
        credentials::write(&path(slug), &bytes).context("cannot store plex credentials")
    }

    pub fn forget(slug: &str) {
        credentials::remove(&path(slug));
    }
}

#[cfg(feature = "desktop")]
pub use files::{client_id, forget, load, store};

#[cfg(test)]
mod tests {
    use super::*;

    /// The credential the desktop app keeps and an Android app stores encrypted: the same shape,
    /// so a sign-in made on one reads on the other.
    #[test]
    fn a_credential_survives_the_trip_through_json() {
        let stored = Credentials {
            token: "plex-token".to_owned(),
            server: Server {
                id: "machine-1".to_owned(),
                name: "Living Room".to_owned(),
                token: "server-token".to_owned(),
                uri: "https://plex.example.test".to_owned(),
            },
            section: Section {
                key: "3".to_owned(),
                title: "Music".to_owned(),
            },
            user: User {
                id: "42".to_owned(),
                name: "Listener".to_owned(),
                avatar: Some("https://plex.example.test/avatar".to_owned()),
            },
        };

        let json = serde_json::to_string(&stored).unwrap();
        let read: Credentials = serde_json::from_str(&json).unwrap();

        assert_eq!(read.token, "plex-token");
        assert_eq!(read.server.id, "machine-1");
        assert_eq!(read.server.name, "Living Room");
        assert_eq!(read.server.token, "server-token");
        assert_eq!(read.server.uri, "https://plex.example.test");
        assert_eq!(read.section.key, "3");
        assert_eq!(read.section.title, "Music");
        assert_eq!(read.user.id, "42");
        assert_eq!(read.user.name, "Listener");
        assert_eq!(
            read.user.avatar.as_deref(),
            Some("https://plex.example.test/avatar")
        );
    }

    /// Plex lists every client that signed in by its identifier, so one install keeps one.
    #[test]
    fn a_client_id_is_thirty_two_hex_digits() {
        let id = make_client_id();

        assert_eq!(id.len(), 32);
        assert!(id.chars().all(|c| c.is_ascii_hexdigit()));
    }
}
