use std::sync::{Arc, OnceLock, RwLock};

use anyhow::{Context as _, Result};
use music::MusicApi;
use tokio::runtime::Runtime;
use youtube::GuestClient;

use crate::dto::{
    AlbumDto, ArtistDto, HomeDto, InitializeDto, PlaylistDto, SearchDto, StreamSourceDto,
};

static RUNTIME: OnceLock<Runtime> = OnceLock::new();
static CLIENT: OnceLock<RwLock<Option<Arc<GuestClient>>>> = OnceLock::new();

/// Initializes the guest client with the Android app's cache directory.
pub(crate) fn initialize(cache_root: &str) -> Result<InitializeDto> {
    let guest =
        GuestClient::new(cache_root).context("cannot initialize the YouTube guest client")?;
    let slot = CLIENT.get_or_init(|| RwLock::new(None));
    let mut client = slot
        .write()
        .map_err(|_| anyhow::anyhow!("the YouTube client lock is poisoned"))?;
    *client = Some(Arc::new(guest));
    Ok(InitializeDto { ready: true })
}

/// Searches YouTube Music for songs matching `query`.
pub(crate) async fn search(query: &str) -> Result<SearchDto> {
    let client = client()?;
    let api = client.api();
    let tracks = api
        .search(query)
        .await
        .context("cannot search YouTube Music")?;
    Ok(SearchDto {
        tracks: tracks
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
    })
}

/// Reads the guest session's home page.
pub(crate) async fn home() -> Result<HomeDto> {
    let client = client()?;
    let api = client.api();
    let home = api
        .home()
        .await
        .context("cannot read the YouTube home page")?;
    Ok(HomeDto::from_home(&home))
}

/// Reads a playlist and its tracks.
pub(crate) async fn playlist(id: &str) -> Result<PlaylistDto> {
    let client = client()?;
    let api = client.api();
    let detail = api
        .playlist(id)
        .await
        .context("cannot read the YouTube playlist")?;
    Ok(PlaylistDto {
        playlist: crate::dto::PlaylistSummaryDto::from_playlist(&detail.playlist),
        tracks: detail
            .tracks
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
    })
}

/// Reads an album and its tracks.
pub(crate) async fn album(id: &str) -> Result<AlbumDto> {
    let client = client()?;
    let api = client.api();
    let detail = api
        .album(id)
        .await
        .context("cannot read the YouTube album")?;
    Ok(AlbumDto {
        album: crate::dto::AlbumSummaryDto::from_album(&detail.album),
        tracks: detail
            .tracks
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
    })
}

/// Reads an artist page.
pub(crate) async fn artist(id: &str) -> Result<ArtistDto> {
    let client = client()?;
    let api = client.api();
    let artist = api
        .artist(id)
        .await
        .context("cannot read the YouTube artist page")?;
    Ok(ArtistDto::from_artist(id.to_owned(), &artist))
}

/// Resolves a track to a playable HTTP audio stream.
pub(crate) async fn stream_source(track_id: &str) -> Result<StreamSourceDto> {
    let client = client()?;
    let source = client
        .stream_source(track_id)
        .await
        .context("cannot resolve the YouTube stream source")?;
    Ok(StreamSourceDto::from(&source))
}

/// Takes the proof-of-origin binding the YouTube client is waiting on.
pub(crate) fn take_potoken_request() -> Option<String> {
    music::potoken::wanted()
}

/// Gives a freshly minted proof-of-origin token to the YouTube client.
pub(crate) fn give_potoken(binding: &str, token: &str) {
    music::potoken::give(binding, token.to_owned());
}

/// Records that minting a proof-of-origin token failed.
pub(crate) fn potoken_failed() {
    music::potoken::failed();
}

/// Reports whether a fresh proof-of-origin token exists for `binding`.
pub(crate) fn has_potoken(binding: &str) -> bool {
    music::potoken::minted(binding).is_some()
}

/// The explicit Tokio runtime used by every native operation.
fn runtime() -> Result<&'static Runtime> {
    Ok(RUNTIME.get_or_init(|| {
        Runtime::new().expect("cannot create the Tokio runtime for the YouTube client")
    }))
}

/// Runs `operation` on the native Tokio runtime.
pub(crate) fn block_on<T>(operation: impl Future<Output = Result<T>>) -> Result<T> {
    runtime()?.block_on(operation)
}

/// The initialized guest client.
fn client() -> Result<Arc<GuestClient>> {
    let slot = CLIENT.get_or_init(|| RwLock::new(None));
    let client = slot
        .read()
        .map_err(|_| anyhow::anyhow!("the YouTube client lock is poisoned"))?;
    client
        .clone()
        .context("the YouTube client has not been initialized")
}
