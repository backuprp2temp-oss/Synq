//! SoundCloud: sign-in with the browser's session cookies, and everything else over api-v2,
//! the api SoundCloud's own web player uses.
//!
//! The Android port plays through Media3, so it takes the catalogue and the stream addresses
//! from this crate and plays them itself. The sign-in is the same on both: the listener signs
//! in at soundcloud.com and hands the session's cookies over, and the app keeps them.

mod api;
mod auth;
mod client;
mod comments;
mod fans;
#[cfg(feature = "desktop")]
mod hls;
#[cfg(feature = "desktop")]
mod license;
#[cfg(any(feature = "desktop", feature = "android"))]
mod links;
#[cfg(feature = "desktop")]
mod playback;
#[cfg(feature = "desktop")]
mod segments;
mod transcoding;
mod waveform;
mod wire;

use std::sync::Arc;

use anyhow::{Context as _, Result};
use music::features::{
    AccountPages, ArtistBios, CollectionRadio, CommentLikes, CommentWriting, Comments, FixedCovers,
    Playcounts, PlaylistArrival, PlaylistCovers, PlaylistOrder, PlaylistVisibility, Qualities,
    Radio, Reposts, ServerShares, TrackOpensDetails, Waveforms,
};
use music::{Arrival, Features, Shape, UserProfile};

/// Reads a soundcloud.com, w.soundcloud.com, or `soundcloud://` link without fetching the network.
#[cfg(any(feature = "desktop", feature = "android"))]
pub fn read_link(text: &str) -> Option<music::link::Linked> {
    links::read(text)
}

pub use auth::{Credentials, cookies, credentials_from};
pub use client::{Renewal, SoundCloudClient};
pub use transcoding::{Stream, locate_stream};

/// The credential the session holds now, as the owner of it keeps it.
///
/// The session fills the credential in as it goes, so the account's own id and every cookie the
/// service renewed are in it. The owner of the credential is the only one that may write it, and
/// this is what it writes.
pub async fn credential(client: &SoundCloudClient) -> Result<String> {
    let credentials = client.credentials().await;
    serde_json::to_string(&credentials).context("cannot serialize the soundcloud credential")
}

/// One SoundCloud account opened for a catalogue-only client, such as Android.
///
/// The account holds no sign-in of its own: the caller keeps the credential in whatever store
/// it owns, and the session only reads the catalogue while it is open.
pub struct SoundCloudSession {
    /// The listener profile SoundCloud reported.
    pub profile: UserProfile,
    /// The catalogue the account reads.
    pub api: Arc<SoundCloudClient>,
    /// What the account can do beyond listing and playing, fixed while it is open.
    pub features: Features,
}

/// Opens one SoundCloud account and answers the catalogue it serves.
///
/// The credential is used to open the session and is not written anywhere: a client that keeps
/// one stores it itself. SoundCloud is asked who the listener is, so a refused sign-in fails
/// here rather than in the first catalogue read.
pub async fn open(credentials: Credentials) -> Result<SoundCloudSession> {
    let (client, profile) = SoundCloudClient::open(credentials)
        .await
        .context("cannot reach soundcloud with that sign-in")?;
    let api = Arc::new(client);
    Ok(SoundCloudSession {
        profile,
        features: features(&api),
        api,
    })
}

/// What a SoundCloud account offers.
pub fn features(api: &Arc<SoundCloudClient>) -> Features {
    Features::default()
        .fact(ArtistBios)
        .with::<dyn Radio>(api.clone())
        .with::<dyn CollectionRadio>(api.clone())
        // a cover can be uploaded, but api-v2 has no call that takes one off
        .with::<dyn PlaylistCovers>(api.clone())
        .fact(FixedCovers)
        .with::<dyn PlaylistOrder>(api.clone())
        .with::<dyn PlaylistVisibility>(api.clone())
        // a link is the item's permalink, which only api-v2 knows
        .with::<dyn ServerShares>(api.clone())
        .with::<dyn Comments>(api.clone())
        .with::<dyn CommentLikes>(api.clone())
        .with::<dyn CommentWriting>(api.clone())
        .with::<dyn Reposts>(api.clone())
        .with::<dyn Waveforms>(api.clone())
        .fact(Playcounts)
        // a playlist's rows carry no date, and new tracks go to the end
        .fact(PlaylistArrival(Arrival::OldestFirst))
        // anyone can upload, so every account's page is an artist page
        .fact(AccountPages::Artists)
        .fact(wire::BANNER_SHAPE)
        // most uploads came out on no album, and the one a track names is at best a set it
        // was later put on
        .fact(TrackOpensDetails)
        .fact(Qualities(transcoding::QUALITIES))
}

/// The shape of a SoundCloud library: the account's own saved music, which the service keeps.
pub const SHAPE: Shape = Shape::Saved;

#[cfg(feature = "desktop")]
mod desktop {
    use std::sync::Arc;

    use anyhow::{Context as _, Result};
    use async_trait::async_trait;
    use music::{
        InputSource, MusicProvider, PromptSink, ProviderSession, SignIn, SignInFailure,
        SignInProblem, SignInPrompt, WebSignIn,
    };

    use super::{auth, client, features, playback, wire};

    /// The page the sign-in window opens.
    const SIGN_IN_URL: &str = "https://soundcloud.com/signin";
    /// Once the cookies land, the window navigates here on its own.
    const LANDING: &str = "soundcloud.com";
    /// The cookie filter runs on bare domains (see `webview`'s `matches`), so no leading dot.
    const COOKIE_DOMAIN: &str = "soundcloud.com";
    /// Shows the sign-in form alone, filling the window, rather than the web player's page under it.
    const SIGN_IN_STYLE: &str = include_str!("signin.css");

    /// SoundCloud as the app sees it before an account is chosen: how to sign in, and the session
    /// a sign-in or a stored one opens.
    pub struct SoundCloudProvider;

    impl SoundCloudProvider {
        pub fn new() -> Self {
            Self
        }

        /// Signs in with pasted or captured cookies and keeps them for the next launch.
        async fn connect(input: &str) -> Result<ProviderSession> {
            let since = auth::sign_outs();
            let cookies = auth::cookies(input)?;
            let credentials = auth::Credentials {
                cookies,
                user: None,
            };
            log::info!(
                "soundcloud: signing in with {} cookies; renews itself: {}, anti-bot cookie: {}",
                credentials.cookies.len(),
                credentials.renewable(),
                credentials.cookies.contains_key(auth::DATADOME),
            );
            let (client, me) = client::SoundCloudClient::connect(credentials, Some(since))
                .await
                .context("cannot reach soundcloud with that session")?;
            Ok(session(client, wire::profile(&me)))
        }

        async fn restore_stored() -> Result<Option<ProviderSession>> {
            let since = auth::sign_outs();
            let Some(credentials) = auth::load() else {
                return Ok(None);
            };
            match client::SoundCloudClient::connect(credentials, Some(since)).await {
                Ok((client, me)) => Ok(Some(session(client, wire::profile(&me)))),
                Err(error) if music::trouble::offline(&format!("{error:#}")) => Err(error),
                // a refused account ends the session rather than being waited on to come back
                Err(error) if refused(&error) => Err(error),
                Err(error) => {
                    log::warn!("soundcloud: the stored session is no longer usable: {error:#}");
                    Ok(None)
                }
            }
        }
    }

    impl Default for SoundCloudProvider {
        fn default() -> Self {
            Self::new()
        }
    }

    /// A new sign-in's session, checked with SoundCloud and holding nothing on disk yet.
    fn session(client: client::SoundCloudClient, profile: music::UserProfile) -> ProviderSession {
        let api = Arc::new(client.clone());
        ProviderSession {
            profile,
            playback: playback::factory(client),
            shape: super::SHAPE,
            authenticated: true,
            features: features(&api),
            api,
        }
    }

    /// Whether SoundCloud refused the session itself, rather than failing to answer.
    fn refused(error: &anyhow::Error) -> bool {
        error.chain().any(|cause| {
            cause
                .downcast_ref::<SignInFailure>()
                .is_some_and(|failure| failure.0 == SignInProblem::Credentials)
        })
    }

    #[async_trait]
    impl MusicProvider for SoundCloudProvider {
        fn name(&self) -> &'static str {
            "SoundCloud"
        }

        fn slug(&self) -> &'static str {
            "soundcloud"
        }

        fn reach(&self) -> Option<String> {
            Some("api-v2.soundcloud.com".to_owned())
        }

        fn link(&self, link: &str) -> Option<music::link::Linked> {
            super::links::read(link)
        }

        fn sign_in_options(&self) -> Vec<SignIn> {
            vec![SignIn::Secret]
        }

        fn stored(&self) -> bool {
            auth::load().is_some()
        }

        fn public_art(&self) -> bool {
            // artwork lives on i1.sndcdn.com, open to anyone with the url
            true
        }

        fn protected(&self) -> bool {
            // label releases stream only under Widevine
            true
        }

        async fn restore(&self) -> Result<Option<ProviderSession>> {
            Self::restore_stored().await
        }

        async fn sign_in(
            &self,
            method: SignIn,
            prompt: PromptSink,
            mut input: InputSource,
        ) -> Result<ProviderSession> {
            match method {
                SignIn::Secret | SignIn::Default => {
                    prompt(SignInPrompt::Secret);
                    let cookies = input.recv().await.context("sign-in was cancelled")?;
                    Self::connect(&cookies).await
                }
                SignIn::Anonymous => anyhow::bail!("soundcloud has no anonymous sign-in"),
                SignIn::Path(_) => anyhow::bail!("soundcloud does not sign in with a folder path"),
                SignIn::Credentials { .. } => {
                    anyhow::bail!("soundcloud does not sign in with a server address")
                }
            }
        }

        fn sign_out(&self) {
            auth::forget();
        }

        fn web_sign_in(&self) -> Option<WebSignIn> {
            Some(WebSignIn {
                url: SIGN_IN_URL,
                landing: LANDING,
                domain: COOKIE_DOMAIN,
                proof: auth::PROOF,
                // DataDome scores api calls against the agent the window presented, so both say
                // the same WebKit engine the Linux backend actually runs.
                agent: Some(auth::AGENT),
                style: Some(SIGN_IN_STYLE),
            })
        }
    }
}

#[cfg(feature = "desktop")]
pub use desktop::SoundCloudProvider;
