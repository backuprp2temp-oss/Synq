use std::sync::OnceLock;
use std::time::Duration;

use anyhow::{Context as _, Result};
use tokio::runtime::Runtime;

use crate::dto::{
    AlbumDto, ArtistDto, GenreDetailDto, GenreDto, HomeDto, InitializeDto, LibraryDto, PlaylistDto,
    SearchDto, SessionDto, StreamSourceDto, YouTubeAccountsDto, YouTubeSignInDto,
};

static RUNTIME: OnceLock<Runtime> = OnceLock::new();

/// How long Android waits for the first useful home page before showing a network failure.
const HOME_TIMEOUT: Duration = Duration::from_secs(30);

/// Initializes the native provider runtime with the Android app's private directories.
pub(crate) fn initialize(cache_root: &str, data_root: &str) -> Result<InitializeDto> {
    crate::runtime::initialize(cache_root, data_root)?;
    Ok(InitializeDto {
        ready: true,
        session: Some(crate::runtime::session()?),
    })
}

/// Finds the YouTube profiles available in one browser cookie session.
pub(crate) async fn discover_youtube_accounts(cookie_header: &str) -> Result<YouTubeAccountsDto> {
    crate::runtime::discover_youtube_accounts(cookie_header).await
}

/// Validates one selected YouTube profile without changing the active provider session.
pub(crate) async fn prepare_youtube_session(
    cookie_header: &str,
    account_id: &str,
) -> Result<YouTubeSignInDto> {
    crate::runtime::prepare_youtube_session(cookie_header, account_id).await
}

/// Makes the prepared YouTube profile active after Android persists its credential.
pub(crate) async fn commit_prepared_youtube_session(account_id: &str) -> Result<SessionDto> {
    crate::runtime::commit_prepared_youtube_session(account_id).await
}

/// Drops a prepared YouTube session without changing the active provider session.
pub(crate) async fn discard_prepared_youtube_session() -> Result<()> {
    crate::runtime::discard_prepared_youtube_session().await
}

/// Returns the active provider session for Android's reconciliation path.
pub(crate) async fn current_session() -> Result<SessionDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    crate::runtime::session()
}

/// Signs out of YouTube and returns to the guest session.
pub(crate) async fn sign_out_youtube() -> Result<SessionDto> {
    crate::runtime::sign_out_youtube().await
}

/// Searches the selected provider for every kind of result matching `query`.
pub(crate) async fn search(query: &str) -> Result<SearchDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let found = api.search_all(query).await;
    Ok(SearchDto {
        tracks: found
            .tracks
            .context("cannot search the provider for songs")?
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
        albums: found
            .albums
            .context("cannot search the provider for albums")?
            .iter()
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
        artists: found
            .artists
            .context("cannot search the provider for artists")?
            .iter()
            .map(crate::dto::ArtistSummaryDto::from_saved)
            .collect(),
        playlists: found
            .playlists
            .context("cannot search the provider for playlists")?
            .iter()
            .map(crate::dto::PlaylistSummaryDto::from_playlist)
            .collect(),
    })
}

/// Reads the selected provider's home page.
pub(crate) async fn home() -> Result<HomeDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let home = tokio::time::timeout(HOME_TIMEOUT, async {
        let mut feed = api.home_paged().await?;
        feed.recv()
            .await
            .transpose()?
            .context("the provider ended its home feed before sending a page")
    })
    .await
    .context("the provider's home page took too long")?
    .context("cannot read the provider's home page")?;
    Ok(HomeDto::from_home(&home))
}

/// Reads the selected provider's saved library.
pub(crate) async fn library() -> Result<LibraryDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let (tracks, albums, artists, playlists) = tokio::join!(
        api.saved_tracks(),
        api.saved_albums(),
        api.saved_artists(),
        api.playlists(),
    );
    Ok(LibraryDto {
        tracks: tracks
            .context("cannot read the provider's saved songs")?
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
        albums: albums
            .context("cannot read the provider's saved albums")?
            .iter()
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
        artists: artists
            .context("cannot read the provider's saved artists")?
            .iter()
            .map(crate::dto::ArtistSummaryDto::from_saved)
            .collect(),
        playlists: playlists
            .context("cannot read the provider's playlists")?
            .iter()
            .map(crate::dto::PlaylistSummaryDto::from_playlist)
            .collect(),
    })
}

/// Reads the selected provider's browse categories.
pub(crate) async fn genres() -> Result<Vec<GenreDto>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let genres = api
        .genres()
        .await
        .context("cannot read the provider's browse categories")?;
    Ok(genres
        .iter()
        .map(crate::dto::GenreDto::from_genre)
        .collect())
}

/// Reads one browse category and its shelves.
pub(crate) async fn genre(id: &str) -> Result<GenreDetailDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let detail = api
        .genre(id)
        .await
        .context("cannot read the provider's browse category")?;
    Ok(crate::dto::GenreDetailDto::from_genre(
        id.to_owned(),
        &detail,
    ))
}

/// Reads a playlist and its tracks from the selected provider.
pub(crate) async fn playlist(id: &str) -> Result<PlaylistDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let detail = api
        .playlist(id)
        .await
        .context("cannot read the provider's playlist")?;
    Ok(PlaylistDto {
        playlist: crate::dto::PlaylistSummaryDto::from_playlist(&detail.playlist),
        tracks: detail
            .tracks
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
    })
}

/// Reads an album and its tracks from the selected provider.
pub(crate) async fn album(id: &str) -> Result<AlbumDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let detail = api
        .album(id)
        .await
        .context("cannot read the provider's album")?;
    Ok(AlbumDto {
        album: crate::dto::AlbumSummaryDto::from_album(&detail.album),
        tracks: detail
            .tracks
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
    })
}

/// Reads an artist page from the selected provider.
pub(crate) async fn artist(id: &str) -> Result<ArtistDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let artist = api
        .artist(id)
        .await
        .context("cannot read the provider's artist page")?;
    Ok(ArtistDto::from_artist(id.to_owned(), &artist))
}

/// Resolves a track to a playable source for the selected provider.
pub(crate) async fn stream_source(track_id: &str) -> Result<StreamSourceDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let (scope, resolver) = crate::runtime::source()?;
    resolver
        .resolve(track_id, scope)
        .await
        .context("cannot resolve the selected provider's stream source")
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
