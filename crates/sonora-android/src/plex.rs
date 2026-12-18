//! The Plex provider, as Android sees it.
//!
//! This is the Android composition root's one place that names a concrete provider. Everything
//! above it speaks the provider-neutral session contract, so a second provider needs no change
//! to the bridge, the queue, or the screens.

use std::sync::{Arc, Mutex, PoisonError};

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use plex::PlexClient;
use provider_session::{CatalogSession, OpenedSession, SessionServices};
use serde::{Deserialize, Serialize};

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{PlexLinkDto, PlexSectionDto, PlexServerDto, ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// The id this provider is known by in the app and on the wire.
pub(crate) const PROVIDER: &str = "plex";

/// The name the provider is shown by.
pub(crate) const NAME: &str = "Plex";

/// How this installation is known to plex.tv.
///
/// Plex lists every client that signed in by its identifier, so one install keeps one identifier
/// for good, and the device name is what the server's device list shows.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub(crate) struct PlexIdentity {
    /// The client id this installation signs in under.
    pub client_id: String,
    /// The name this installation goes by on the server's device list.
    pub device: String,
}

impl PlexIdentity {
    /// The identity a fresh install starts with.
    pub(crate) fn fresh() -> Self {
        Self {
            client_id: plex::auth::make_client_id(),
            device: NAME.to_owned(),
        }
    }
}

/// The file the installation's identity is kept in, below the app's private data directory.
const IDENTITY_FILE: &str = "plex-identity.json";

/// Reads the identity the app keeps, or makes a fresh one.
///
/// The identifier is kept so the next sign-in is the same client on the account, which is what
/// Plex lists the account's clients by.
pub(crate) fn read_identity(data_root: &std::path::Path) -> Result<PlexIdentity> {
    let file = data_root.join(IDENTITY_FILE);
    if let Ok(bytes) = std::fs::read(&file)
        && let Ok(known) = serde_json::from_slice::<PlexIdentity>(&bytes)
        && !known.client_id.is_empty()
    {
        return Ok(known);
    }
    let fresh = PlexIdentity::fresh();
    write_identity(data_root, &fresh)?;
    Ok(fresh)
}

/// Keeps the identity, so the next sign-in is the same client on the account.
pub(crate) fn write_identity(data_root: &std::path::Path, identity: &PlexIdentity) -> Result<()> {
    let file = data_root.join(IDENTITY_FILE);
    let bytes =
        serde_json::to_vec_pretty(identity).context("cannot serialize the plex identity")?;
    std::fs::write(&file, bytes).context("cannot store the plex identity")?;
    Ok(())
}

/// The Plex opener, which turns a kept credential into an open session.
pub(crate) struct PlexOpener {
    /// How this installation is known to plex.tv, which the sign-in may name better.
    identity: Arc<Mutex<PlexIdentity>>,
}

impl PlexOpener {
    /// Builds the opener around the installation's identity.
    pub(crate) fn new(identity: Arc<Mutex<PlexIdentity>>) -> Self {
        Self { identity }
    }
}

#[async_trait]
impl AccountOpener for PlexOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        Ok(AccountCredential::token(payload))
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Token { json } = credential else {
            anyhow::bail!("a plex account signs in through plex.tv")
        };
        let stored: plex::auth::Credentials =
            serde_json::from_str(json).context("the kept plex credential does not read")?;
        let identity = self
            .identity
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .clone();
        let session = plex::open(stored, &identity.client_id, &identity.device)
            .await
            .context("cannot open the Plex account")?;
        Ok(opened(session.profile, session.api))
    }
}

/// Builds the provider-neutral session one opened Plex account serves.
pub(crate) fn opened(profile: music::UserProfile, api: Arc<PlexClient>) -> OpenedSession {
    let source: Arc<dyn SourceResolver> = Arc::new(PlexSource {
        client: api.clone(),
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    OpenedSession {
        catalog: CatalogSession {
            profile,
            features: plex::features(&api),
            api,
            shape: plex::SHAPE,
            authenticated: true,
        },
        services,
    }
}

/// The playback source of a Plex account.
///
/// Plex keeps its access token out of the stream address, so the player needs the header that
/// carries it. The header is made afresh for every song and is never kept.
struct PlexSource {
    client: Arc<PlexClient>,
}

#[async_trait]
impl SourceResolver for PlexSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        _quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let details = self.client.details(track_id).await?;
        let part = details
            .part
            .as_deref()
            .context("plex has no file for the track")?;
        let url = format!("{}{}", self.client.server_uri(), part);
        Ok(StreamSourceDto::Http {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url,
            headers: [("X-Plex-Token".to_owned(), self.client.token().to_owned())]
                .into_iter()
                .collect(),
            duration_ms: details.duration.map(|duration| duration.as_millis() as u64),
            mime_type: None,
            codec: String::new(),
            bitrate: 0,
            loudness: loudness_of(details.loudness).map(Into::into),
        })
    }
}

/// The loudness Plex measured, as the player reads it.
///
/// The server says in LUFS when it has analysed the track, and in the file's own ReplayGain when
/// it has only read the tags.
fn loudness_of(loudness: Option<plex::Loudness>) -> Option<music::Loudness> {
    let loudness = loudness?;
    if let Some(lufs) = loudness.lufs {
        return Some(music::Loudness {
            lufs,
            peak: loudness.peak,
        });
    }
    loudness
        .gain_db
        .map(|gain_db| music::Loudness::replay_gain(gain_db, loudness.peak))
}

/// The Plex sign-in in progress, waiting for the listener's approval and their choices.
pub(crate) struct PlexLink {
    /// The pin the listener approves.
    id: u64,
    /// The code the listener approves.
    code: String,
    /// The account token, once the listener has approved.
    token: Option<String>,
    /// The servers the account can use, once the token is there.
    servers: Vec<plex::link::ServerChoice>,
    /// The music libraries of the chosen server.
    sections: Vec<plex::link::SectionChoice>,
    /// The server the listener chose.
    server: Option<String>,
    /// The music library the listener chose.
    section: Option<String>,
    /// The account that was opened, once the choices were settled.
    opened: Option<PlexOpened>,
}

/// The Plex account a sign-in opened.
#[derive(Clone)]
pub(crate) struct PlexOpened {
    /// The credential the app keeps encrypted.
    pub credentials: plex::auth::Credentials,
    /// The name of the server the account reads.
    pub server: String,
    /// The name of the account on plex.tv.
    pub account: String,
    /// The client that reads the account's catalogue.
    pub client: PlexClient,
    /// The listener profile the server reported.
    pub profile: music::UserProfile,
}

impl PlexLink {
    /// The code the listener approves, which the app shows while it waits.
    pub(crate) fn code(&self) -> &str {
        &self.code
    }

    /// Starts a sign-in: plex.tv is asked for a pin and the address it is approved at.
    pub(crate) async fn start(identity: &PlexIdentity) -> Result<(Self, PlexLinkDto)> {
        let link = plex::link::start(&identity.client_id, &identity.device).await?;
        let dto = PlexLinkDto {
            code: link.code.clone(),
            url: link.url.clone(),
        };
        Ok((
            Self {
                id: link.id,
                code: link.code,
                token: None,
                servers: Vec::new(),
                sections: Vec::new(),
                server: None,
                section: None,
                opened: None,
            },
            dto,
        ))
    }

    /// Where the sign-in stands.
    ///
    /// The pin is asked about once, the servers are listed once the listener has approved it,
    /// and the account is opened once the server and the library are settled.
    pub(crate) async fn status(&mut self, identity: &PlexIdentity) -> Result<PlexState> {
        if let Some(opened) = &self.opened {
            return Ok(PlexState::Ready(Box::new(opened.clone())));
        }
        let token = match self.token.clone() {
            Some(token) => token,
            None => {
                let claimed =
                    plex::link::claimed(&identity.client_id, &identity.device, self.id, &self.code)
                        .await?;
                let Some(token) = claimed else {
                    return Ok(PlexState::Pending);
                };
                self.token = Some(token.clone());
                self.servers =
                    plex::link::servers(&identity.client_id, &identity.device, &token).await?;
                token
            }
        };

        if self.server.is_none() {
            if self.servers.is_empty() {
                anyhow::bail!("this plex account has no media server");
            }
            if self.servers.len() > 1 {
                return Ok(PlexState::ChooseServer(
                    self.servers
                        .iter()
                        .map(|server| PlexServerDto {
                            id: server.id.clone(),
                            name: server.name.clone(),
                            detail: server.detail.clone(),
                        })
                        .collect(),
                ));
            }
            self.server = Some(self.servers[0].id.clone());
        }
        let server = self
            .server
            .clone()
            .context("the plex account has no server to read")?;

        if self.sections.is_empty() {
            self.sections =
                plex::link::sections(&identity.client_id, &identity.device, &token, &server)
                    .await?;
        }
        if self.sections.is_empty() {
            anyhow::bail!("the plex server has no music library");
        }
        if self.section.is_none() {
            if self.sections.len() > 1 {
                return Ok(PlexState::ChooseSection(
                    self.sections
                        .iter()
                        .map(|section| PlexSectionDto {
                            key: section.key.clone(),
                            title: section.title.clone(),
                        })
                        .collect(),
                ));
            }
            self.section = Some(self.sections[0].key.clone());
        }
        let section = self
            .section
            .clone()
            .context("the plex account has no music library to show")?;

        let opened = plex::link::open(
            &identity.client_id,
            &identity.device,
            &token,
            &server,
            &section,
        )
        .await?;
        let opened = PlexOpened {
            server: opened.credentials.server.name.clone(),
            account: opened.credentials.user.name.clone(),
            credentials: opened.credentials,
            client: opened.client,
            profile: opened.profile,
        };
        self.opened = Some(opened.clone());
        Ok(PlexState::Ready(Box::new(opened)))
    }

    /// The listener chose the server the account is read from.
    pub(crate) fn choose_server(&mut self, id: &str) -> Result<()> {
        if !self.servers.iter().any(|server| server.id == id) {
            anyhow::bail!("that plex server is not on the account");
        }
        self.server = Some(id.to_owned());
        self.sections.clear();
        self.section = None;
        self.opened = None;
        Ok(())
    }

    /// The listener chose the music library the account shows.
    pub(crate) fn choose_section(&mut self, key: &str) -> Result<()> {
        if !self.sections.iter().any(|section| section.key == key) {
            anyhow::bail!("that plex library is not on the server");
        }
        self.section = Some(key.to_owned());
        self.opened = None;
        Ok(())
    }
}

/// Where a Plex sign-in stands.
pub(crate) enum PlexState {
    /// The listener has not approved the pin yet.
    Pending,
    /// The account has several servers, and the listener has to pick one.
    ChooseServer(Vec<PlexServerDto>),
    /// The server has several music libraries, and the listener has to pick one.
    ChooseSection(Vec<PlexSectionDto>),
    /// The account is open, and the credential is ready to keep.
    Ready(Box<PlexOpened>),
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The credential the app keeps is the provider's own, so it reads back the way Plex wrote it.
    #[test]
    fn a_plex_credential_is_read_as_the_providers_own_json() {
        let payload = r#"{
            "token": "plex-token",
            "server": {
                "id": "machine-1",
                "name": "Living Room",
                "token": "server-token",
                "uri": "https://plex.example.test"
            },
            "section": { "key": "3", "title": "Music" },
            "user": { "id": "42", "name": "Listener", "avatar": null }
        }"#;

        let credential = AccountCredential::token(payload);
        let AccountCredential::Token { json } = credential else {
            panic!("a plex credential is a token");
        };
        let stored: plex::auth::Credentials = serde_json::from_str(&json).unwrap();

        assert_eq!(stored.token, "plex-token");
        assert_eq!(stored.server.id, "machine-1");
        assert_eq!(stored.section.key, "3");
        assert_eq!(stored.user.name, "Listener");
    }

    /// A server that is not the account's own is refused, so a wrong id cannot open an account.
    #[test]
    fn a_chosen_server_must_be_on_the_account() {
        let mut link = link();
        link.servers.push(plex::link::ServerChoice {
            id: "machine-1".to_owned(),
            name: "Living Room".to_owned(),
            detail: None,
        });

        assert!(link.choose_server("machine-2").is_err());
        link.choose_server("machine-1").unwrap();
        assert_eq!(link.server.as_deref(), Some("machine-1"));
    }

    /// The library the listener chose is the one the account opens, not the first one listed.
    #[test]
    fn a_chosen_library_is_the_one_the_account_opens() {
        let mut link = link();
        link.sections.push(plex::link::SectionChoice {
            key: "3".to_owned(),
            title: "Music".to_owned(),
        });
        link.sections.push(plex::link::SectionChoice {
            key: "4".to_owned(),
            title: "Podcasts".to_owned(),
        });

        assert!(link.choose_section("5").is_err());
        link.choose_section("4").unwrap();
        assert_eq!(link.section.as_deref(), Some("4"));
    }

    /// A sign-in that waits for the listener, with nothing chosen yet.
    fn link() -> PlexLink {
        PlexLink {
            id: 1,
            code: "ABCD".to_owned(),
            token: None,
            servers: Vec::new(),
            sections: Vec::new(),
            server: None,
            section: None,
            opened: None,
        }
    }
}
