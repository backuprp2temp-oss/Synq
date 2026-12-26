//! YouTube Music, through ytmusic: the guest catalog, the desktop provider, and the streams
//! fetched with the proof-of-origin token `music::potoken` hands over.

mod client;
mod comments;
mod credits;
mod features;
mod genres;
mod guest;
mod radio;
mod search;
mod sponsorblock;
mod stream;
mod subscriptions;
mod web_search;
mod wire;

mod accounts;
mod ai;
mod auth;
mod auth_client;
#[cfg(any(feature = "desktop", feature = "android"))]
mod cast;
#[cfg(any(feature = "desktop", feature = "android"))]
mod googlecast;
#[cfg(any(feature = "desktop", feature = "android"))]
mod links;
#[cfg(any(feature = "desktop", feature = "android"))]
mod lounge;
#[cfg(any(feature = "desktop", feature = "android"))]
mod lyrics;
#[cfg(feature = "desktop")]
mod playback;
#[cfg(feature = "desktop")]
mod provider;
mod quality;
#[cfg(feature = "desktop")]
mod segments;

#[cfg(feature = "desktop")]
use std::time::Duration;

#[cfg(feature = "desktop")]
use async_trait::async_trait;

pub use accounts::{
    Account as YouTubeAccount, account_by_id, discover as discover_accounts,
    is_credential_rejection,
};
pub use auth::header as normalize_cookie_header;
pub use auth_client::AuthenticatedClient;
pub use client::YouTubeClient;
pub use features::{authenticated_features, catalog_features};
pub use guest::GuestClient;
#[cfg(any(feature = "desktop", feature = "android"))]
pub use lyrics::YouTubeLyrics;

/// Reads a YouTube Music, youtube.com, or youtu.be link without fetching the network.
#[cfg(any(feature = "desktop", feature = "android"))]
pub fn read_link(text: &str) -> Option<music::link::Linked> {
    links::read(text)
}

/// Starts the pure-Rust Google Cast (Cast v2 + YouTube Lounge) remote worker.
#[cfg(any(feature = "desktop", feature = "android"))]
pub fn start_cast(remote: String) -> std::sync::Arc<music::connect::Connect> {
    cast::start(remote, None)
}
#[cfg(feature = "desktop")]
pub use provider::YouTubeProvider;
pub use quality::QUALITIES;
pub use stream::StreamSource;

/// Every collection YouTube Music starts a radio from itself.
const RADIO_SEEDS: &[music::RadioSeed] = &[
    music::RadioSeed::Playlist,
    music::RadioSeed::Album,
    music::RadioSeed::Artist,
];
/// How long a track waits on a minting page that is already attested. Minting there takes
/// milliseconds and the rest is the app's polling, so a track usually starts on a real token.
#[cfg(feature = "desktop")]
const WARM_WAIT: Duration = Duration::from_secs(2);
/// How often a track waiting on a warm page looks for its token.
#[cfg(feature = "desktop")]
const WARM_POLL: Duration = Duration::from_millis(50);

/// Asks the app for the proof-of-origin token the client needs. Every answer comes out of
/// `music::potoken`. The client waits up to [`WARM_WAIT`] when the app has an attested page open,
/// and never on a page that still has to load.
#[cfg(feature = "desktop")]
struct Minter;

#[cfg(feature = "desktop")]
#[async_trait]
impl ytmusic::Minter for Minter {
    async fn mint(&self, binding: &str) -> Option<String> {
        if let Some(token) = music::potoken::token(binding) {
            return Some(token);
        }
        if !music::potoken::warm() {
            return None;
        }
        let deadline = std::time::Instant::now() + WARM_WAIT;
        while std::time::Instant::now() < deadline {
            tokio::time::sleep(WARM_POLL).await;
            if let Some(token) = music::potoken::minted(binding) {
                return Some(token);
            }
        }
        None
    }
}
