//! The music libraries of a Plex Media Server: the pin sign-in, browsing, lyrics and streams.

pub mod auth;
mod client;
pub mod link;
#[cfg(feature = "desktop")]
mod lyrics;
#[cfg(feature = "desktop")]
mod playback;
mod smart;
mod tv;
mod wire;

use std::sync::Arc;

use anyhow::{Context as _, Result};
use music::features::{
    ArtistBios, CollectionRadio, Downloads, Keeps, PlainDownloads, Playcounts, PlaylistOrder,
    Radio, SmartPlaylists,
};
use music::{Catalog, Features, MusicApi as _, Shape, UserProfile};

pub use client::{Loudness, PlexClient};
#[cfg(feature = "desktop")]
pub use lyrics::PlexLyrics;

/// The name the provider and its lyrics source go by. It is saved in settings and in the lyrics
/// cache, so it must not change.
pub const NAME: &str = "Plex";
/// The slug of the provider and of its first account.
pub const SLUG: &str = "plex";

/// One Plex account and the server it was pointed at.
///
/// The account holds no sign-in of its own: the caller keeps the credential in whatever store it
/// owns, and the session only reads the catalogue while it is open.
pub struct PlexSession {
    /// The listener profile the server reported.
    pub profile: UserProfile,
    /// The catalogue the account reads.
    pub api: Arc<PlexClient>,
    /// What the account can do beyond listing and playing, fixed while it is open.
    pub features: Features,
}

/// Opens one Plex account from a credential the caller keeps.
///
/// The client id and the device name are how Plex knows which client is asking, so a caller that
/// keeps its own credential keeps both of them beside it.
pub async fn open(stored: auth::Credentials, client_id: &str, device: &str) -> Result<PlexSession> {
    let client = PlexClient::new(stored, client_id.to_owned(), device.to_owned())?;
    let profile = client
        .profile()
        .await
        .context("cannot reach the plex server")?;
    let api = Arc::new(client.clone());
    Ok(PlexSession {
        profile,
        features: features(&api),
        api,
    })
}

/// What a Plex account offers.
///
/// Plex keeps smart playlists, ratings and plays of its own, so the account answers for all of
/// them.
pub fn features(api: &Arc<PlexClient>) -> Features {
    Features::default()
        .fact(ArtistBios)
        .with::<dyn Radio>(api.clone())
        .with::<dyn CollectionRadio>(api.clone())
        .with::<dyn SmartPlaylists>(api.clone())
        .with::<dyn PlaylistOrder>(api.clone())
        .fact(Playcounts)
        .fact(Keeps)
        .fact(Downloads)
        .fact(PlainDownloads)
}

/// The shape of a Plex library: the whole catalogue of one server, which only the files behind it
/// change.
pub const SHAPE: Shape = Shape::Catalog(Catalog::Fixed);

/// A smaller copy of a Plex cover that still covers `edge` physical pixels, for the artwork
/// cache. `None` for a url no Plex server handed out.
pub fn thumbnail_at(cover: &str, edge: u32) -> Option<String> {
    client::thumbnail_at(cover, edge)
}

#[cfg(feature = "desktop")]
mod desktop {
    use std::sync::Arc;
    use std::time::Duration;

    use anyhow::{Context as _, Result};
    use async_trait::async_trait;
    use music::{
        AccountChoice, AccountChoices, AccountKind, InputSource, MusicApi as _, MusicProvider,
        PlaybackFactory, ProviderSession, SignIn, SignInFailure, SignInProblem, SignInPrompt,
        credentials,
    };

    use crate::PlexClient;
    use crate::auth;
    use crate::link;

    /// The prompt a sign-in asks the listener through.
    type PromptSink = music::PromptSink;

    /// How often the sign-in pin is asked whether the listener has approved it yet.
    const POLL: Duration = Duration::from_millis(1500);
    /// How long the listener has to approve the pin. Plex drops an unapproved one after this.
    const PATIENCE: Duration = Duration::from_secs(15 * 60);

    /// One Plex account and the server it was pointed at. The first account goes by the provider's
    /// own slug, and every further one by a slug of its own, which also names the folder its
    /// sign-in is kept in.
    pub struct PlexProvider {
        slug: &'static str,
    }

    impl PlexProvider {
        pub fn new() -> Self {
            Self { slug: crate::SLUG }
        }

        /// A smaller copy of a Plex cover that still covers `edge` physical pixels, for the artwork
        /// cache. `None` for a url no Plex server handed out.
        pub fn thumbnail_at(cover: &str, edge: u32) -> Option<String> {
            crate::thumbnail_at(cover, edge)
        }

        /// The account kept under `slug`, one of the provider's further accounts.
        fn slot(slug: &'static str) -> Self {
            Self { slug }
        }

        /// Signs in to plex.tv in the listener's browser window, then settles on one server and one
        /// music library, asking only when the account has more than one of either.
        async fn link(
            slug: &'static str,
            prompt: &PromptSink,
            input: &mut InputSource,
        ) -> Result<ProviderSession> {
            let client_id = auth::client_id()?;
            let device = device_name();

            let link = link::start(&client_id, &device).await?;
            prompt(SignInPrompt::Window(link.url.clone()));
            let token = tokio::time::timeout(PATIENCE, async {
                loop {
                    if let Some(token) =
                        link::claimed(&client_id, &device, link.id, &link.code).await?
                    {
                        return Ok::<_, anyhow::Error>(token);
                    }
                    tokio::time::sleep(POLL).await;
                }
            })
            .await
            .map_err(|_| SignInFailure(SignInProblem::Cancelled))??;

            let mut servers = link::servers(&client_id, &device, &token).await?;
            if servers.is_empty() {
                anyhow::bail!("this plex account has no media server");
            }
            let server = match servers.len() {
                1 => servers.remove(0),
                _ => {
                    let choices = servers.iter().map(server_choice).collect();
                    let picked = pick(prompt, input, AccountKind::Server, choices).await?;
                    servers
                        .into_iter()
                        .find(|server| server.id == picked)
                        .context("that plex server is not on the account")?
                }
            };

            let mut sections = link::sections(&client_id, &device, &token, &server.id).await?;
            if sections.is_empty() {
                anyhow::bail!("the plex server has no music library");
            }
            let section = match sections.len() {
                1 => sections.remove(0),
                _ => {
                    let choices = sections.iter().map(section_choice).collect();
                    let picked = pick(prompt, input, AccountKind::Library, choices).await?;
                    sections
                        .into_iter()
                        .find(|section| section.key == picked)
                        .context("that plex library is not on the server")?
                }
            };

            let opened = link::open(&client_id, &device, &token, &server.id, &section.key).await?;
            // The desktop keeps several accounts, so the client remembers the one it belongs to.
            opened.client.remember_account(slug);
            auth::store(slug, &opened.credentials)?;
            Ok(session(opened.client, opened.profile))
        }

        async fn restore_stored(slug: &'static str) -> Result<Option<ProviderSession>> {
            let Some(stored) = auth::load(slug) else {
                return Ok(None);
            };
            let client = PlexClient::new(stored, auth::client_id()?, device_name())?;
            client.remember_account(slug);
            match client.profile().await {
                Ok(profile) => Ok(Some(session(client, profile))),
                Err(error) if music::trouble::offline(&format!("{error:#}")) => Err(error),
                Err(error) if error.chain().any(|cause| cause.is::<SignInFailure>()) => {
                    log::warn!("plex: the stored sign-in was refused: {error:#}");
                    auth::forget(slug);
                    Err(error)
                }
                Err(error) => {
                    log::warn!("plex: the stored session is no longer usable: {error:#}");
                    Ok(None)
                }
            }
        }
    }

    impl Default for PlexProvider {
        fn default() -> Self {
            Self::new()
        }
    }

    #[async_trait]
    impl MusicProvider for PlexProvider {
        fn name(&self) -> &'static str {
            crate::NAME
        }

        fn slug(&self) -> &'static str {
            self.slug
        }

        fn kind(&self) -> &'static str {
            crate::SLUG
        }

        fn keeps_several(&self) -> bool {
            true
        }

        fn spare(&self) -> Option<Arc<dyn MusicProvider>> {
            Some(Arc::new(Self::slot(credentials::fresh(crate::SLUG))))
        }

        fn siblings(&self) -> Vec<Arc<dyn MusicProvider>> {
            match self.slug == crate::SLUG {
                true => credentials::slots(crate::SLUG)
                    .into_iter()
                    .map(|slug| Arc::new(Self::slot(slug)) as Arc<dyn MusicProvider>)
                    .collect(),
                false => Vec::new(),
            }
        }

        fn sign_in_options(&self) -> Vec<SignIn> {
            vec![SignIn::Default]
        }

        fn stored(&self) -> bool {
            auth::load(self.slug).is_some()
        }

        fn location(&self) -> Option<String> {
            auth::load(self.slug).map(|stored| stored.server.name)
        }

        fn account_name(&self) -> Option<String> {
            auth::load(self.slug).map(|stored| stored.server.name)
        }

        /// The host of the server's last address, since a self-hosted library has no address in
        /// common with anyone else's.
        fn reach(&self) -> Option<String> {
            let uri = auth::load(self.slug)?.server.uri;
            let host = uri.split_once("://").map_or(uri.as_str(), |(_, rest)| rest);
            let host = match host.strip_prefix('[') {
                Some(bracketed) => bracketed.split(']').next()?,
                None => host.split(['/', ':', '?']).next()?,
            };
            (!host.is_empty()).then(|| host.to_owned())
        }

        fn offline_playback(&self) -> Option<Arc<dyn PlaybackFactory>> {
            let stored = auth::load(self.slug)?;
            let client = auth::client_id()
                .and_then(|id| PlexClient::new(stored, id, device_name()))
                .inspect_err(|error| log::warn!("plex: cannot build an offline client: {error:#}"))
                .ok()?;
            client.remember_account(self.slug);
            Some(crate::playback::factory(client))
        }

        async fn restore(&self) -> Result<Option<ProviderSession>> {
            Self::restore_stored(self.slug).await
        }

        async fn sign_in(
            &self,
            method: SignIn,
            prompt: PromptSink,
            mut input: InputSource,
        ) -> Result<ProviderSession> {
            if !matches!(method, SignIn::Default) {
                anyhow::bail!("plex signs in through plex.tv");
            }
            Self::link(self.slug, &prompt, &mut input).await
        }

        fn sign_out(&self) {
            auth::forget(self.slug);
        }
    }

    /// A signed-in session. Plex playlists cannot be made public or given a picture, so neither is
    /// offered, and only an artist seeds a station of its own.
    fn session(client: PlexClient, profile: music::UserProfile) -> ProviderSession {
        let api = Arc::new(client.clone());
        ProviderSession {
            profile,
            features: crate::features(&api),
            api,
            playback: crate::playback::factory(client),
            shape: crate::SHAPE,
            authenticated: true,
        }
    }

    /// The name this installation goes by on the server's device list.
    fn device_name() -> String {
        gethostname::gethostname().to_string_lossy().into_owned()
    }

    fn server_choice(server: &link::ServerChoice) -> AccountChoice {
        AccountChoice {
            id: server.id.clone(),
            name: server.name.clone(),
            detail: server.detail.clone(),
        }
    }

    fn section_choice(section: &link::SectionChoice) -> AccountChoice {
        AccountChoice {
            id: section.key.clone(),
            name: section.title.clone(),
            detail: None,
        }
    }

    /// Puts a choice to the listener and answers with the id they picked.
    async fn pick(
        prompt: &PromptSink,
        input: &mut InputSource,
        kind: AccountKind,
        choices: Vec<AccountChoice>,
    ) -> Result<String> {
        prompt(SignInPrompt::Accounts(AccountChoices {
            kind,
            accounts: choices,
        }));
        input.recv().await.context("sign-in was cancelled")
    }
}

#[cfg(feature = "desktop")]
pub use desktop::PlexProvider;
