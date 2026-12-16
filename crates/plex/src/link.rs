//! The sign-in a Plex account goes through: a pin the listener approves in a browser, the server
//! the account is pointed at, and the music library the app shows.
//!
//! Every step is a separate call, so an application that shows the listener what they are asked
//! to choose can ask between them: the desktop app puts the server and the library in front of
//! the listener as a choice, while the Android app waits for the approval in a browser and keeps
//! the choice for later.

use std::time::Duration;

use anyhow::{Context as _, Result};
use music::MusicApi as _;

use crate::auth::{Credentials, Section, Server, User};
use crate::client::PlexClient;
use crate::tv;
use crate::wire::{Envelope, Resource};

/// What Plex calls a music library.
const MUSIC: &str = "artist";
/// How long a request to a media server waits.
const TIMEOUT: Duration = Duration::from_secs(20);

/// The pin a sign-in waits for.
#[derive(Clone, Debug)]
pub struct Link {
    /// The pin's own id, which is how plex.tv knows it.
    pub id: u64,
    /// The code the listener approves.
    pub code: String,
    /// The address the listener approves the code at.
    pub url: String,
}

/// One server the account can use.
#[derive(Clone, Debug)]
pub struct ServerChoice {
    /// The server's machine identifier, which stays the same however it is reached.
    pub id: String,
    /// The name the server goes by.
    pub name: String,
    /// Who shares the server with the account, when it is not the account's own.
    pub detail: Option<String>,
}

/// One music library of a server.
#[derive(Clone, Debug)]
pub struct SectionChoice {
    /// The library's key.
    pub key: String,
    /// The library's title.
    pub title: String,
}

/// The account a sign-in opened.
pub struct Opened {
    /// The credential the caller keeps.
    pub credentials: Credentials,
    /// The catalogue the account reads.
    pub client: PlexClient,
    /// The listener profile the server reported.
    pub profile: music::UserProfile,
}

/// Asks plex.tv for a pin and the address the listener approves it at.
pub async fn start(client_id: &str, device: &str) -> Result<Link> {
    let http = tv::tv_client()?;
    let pin = tv::create_pin(&http, client_id, device).await?;
    Ok(Link {
        id: pin.id,
        code: pin.code.clone(),
        url: tv::approval_url(client_id, &pin),
    })
}

/// The account token once the listener has approved the pin, or `None` while they have not.
pub async fn claimed(client_id: &str, device: &str, id: u64, code: &str) -> Result<Option<String>> {
    let http = tv::tv_client()?;
    tv::claimed(&http, client_id, device, id, code).await
}

/// The servers the account can use, its own and the ones shared with it.
pub async fn servers(client_id: &str, device: &str, token: &str) -> Result<Vec<ServerChoice>> {
    let http = tv::tv_client()?;
    let servers = tv::servers(&http, client_id, device, token).await?;
    Ok(servers.into_iter().map(server_choice).collect())
}

/// The music libraries one server serves.
///
/// The server is looked for again through plex.tv, since its address may have moved since the
/// listener last used it.
pub async fn sections(
    client_id: &str,
    device: &str,
    token: &str,
    server_id: &str,
) -> Result<Vec<SectionChoice>> {
    let http = tv::tv_client()?;
    let server = tv::server_client()?;
    let servers = tv::servers(&http, client_id, device, token).await?;
    let found = servers
        .into_iter()
        .find(|server| server.client_identifier == server_id)
        .context("that plex server is not on the account")?;
    let server_token = found
        .access_token
        .clone()
        .unwrap_or_else(|| token.to_owned());
    let uri = tv::reach(
        &server,
        client_id,
        device,
        &server_token,
        &found.connections,
    )
    .await?;
    let listed: Envelope = server
        .get(format!("{uri}/library/sections"))
        .headers(server_headers(client_id, device, &server_token)?)
        .timeout(TIMEOUT)
        .send()
        .await
        .context("cannot reach the plex server")?
        .error_for_status()
        .context("the plex server refused to list its libraries")?
        .json()
        .await
        .context("cannot read the plex libraries")?;
    Ok(listed
        .container
        .directory
        .into_iter()
        .filter(|directory| directory.kind == MUSIC)
        .map(|directory| SectionChoice {
            key: directory.key,
            title: directory.title,
        })
        .collect())
}

/// Opens the account on the chosen server and library.
pub async fn open(
    client_id: &str,
    device: &str,
    token: &str,
    server_id: &str,
    section_key: &str,
) -> Result<Opened> {
    let http = tv::tv_client()?;
    let server = tv::server_client()?;
    let account = tv::account(&http, client_id, device, token).await?;
    let servers = tv::servers(&http, client_id, device, token).await?;
    let found = servers
        .into_iter()
        .find(|server| server.client_identifier == server_id)
        .context("that plex server is not on the account")?;
    let server_token = found
        .access_token
        .clone()
        .unwrap_or_else(|| token.to_owned());
    let uri = tv::reach(
        &server,
        client_id,
        device,
        &server_token,
        &found.connections,
    )
    .await?;
    let listed: Envelope = server
        .get(format!("{uri}/library/sections"))
        .headers(server_headers(client_id, device, &server_token)?)
        .timeout(TIMEOUT)
        .send()
        .await
        .context("cannot reach the plex server")?
        .error_for_status()
        .context("the plex server refused to list its libraries")?
        .json()
        .await
        .context("cannot read the plex libraries")?;
    let section = listed
        .container
        .directory
        .into_iter()
        .find(|directory| directory.kind == MUSIC && directory.key == section_key)
        .context("that plex library is not on the server")?;
    let credentials = Credentials {
        token: token.to_owned(),
        server: Server {
            id: found.client_identifier.clone(),
            name: found.name.clone(),
            token: server_token,
            uri,
        },
        section: Section {
            key: section.key,
            title: section.title,
        },
        user: User {
            id: account.id.to_string(),
            name: match account.title.is_empty() {
                true => account.username,
                false => account.title,
            },
            avatar: account.thumb,
        },
    };
    let client = PlexClient::new(credentials.clone(), client_id.to_owned(), device.to_owned())?;
    let profile = client
        .profile()
        .await
        .context("cannot reach the plex server")?;
    Ok(Opened {
        credentials,
        client,
        profile,
    })
}

/// The headers a media server wants, with the token that opens it.
fn server_headers(
    client_id: &str,
    device: &str,
    server_token: &str,
) -> Result<reqwest::header::HeaderMap> {
    let mut headers = tv::identity(client_id, device);
    headers.insert(
        "x-plex-token",
        reqwest::header::HeaderValue::from_str(server_token)?,
    );
    Ok(headers)
}

/// How one server of the account is named.
fn server_choice(server: Resource) -> ServerChoice {
    ServerChoice {
        id: server.client_identifier,
        name: server.name,
        detail: match server.owned {
            true => None,
            false => server.source_title,
        },
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A server the account owns is its own; a shared one says who shares it.
    #[test]
    fn a_shared_server_names_who_shares_it() {
        let owned = server_choice(Resource {
            name: "Living Room".to_owned(),
            client_identifier: "machine-1".to_owned(),
            owned: true,
            source_title: Some("Someone Else".to_owned()),
            ..Resource::default()
        });
        assert_eq!(owned.id, "machine-1");
        assert_eq!(owned.name, "Living Room");
        assert_eq!(owned.detail, None);

        let shared = server_choice(Resource {
            name: "Friend's House".to_owned(),
            client_identifier: "machine-2".to_owned(),
            owned: false,
            source_title: Some("A Friend".to_owned()),
            ..Resource::default()
        });
        assert_eq!(shared.detail.as_deref(), Some("A Friend"));
    }
}
