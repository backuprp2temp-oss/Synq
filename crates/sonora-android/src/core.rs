use std::collections::BTreeMap;
use std::sync::{Arc, OnceLock};
use std::time::Duration;

use anyhow::{Context as _, Result};
use music::RadioSeed;
use tokio::runtime::Runtime;

use crate::dto::{
    AlbumCatalogueDto, AlbumDto, ArtistCatalogueDto, ArtistDto, CommentDto, CommentsDto,
    GenreDetailDto, GenreDto, HistoryDto, HomeDto, InitializeDto, LibraryDto, LocalLibraryDto,
    LyricsDto, LyricsHitDto, LyricsRequest, OutlineEntryDto, PinOutcomeDto, PinTargetDto,
    PlayedTrackRequest, PlaylistAppearanceDto, PlaylistDto, PlaylistOrderRequest, RadioDto,
    RadioRequest, RadioStationDto, RuleOperatorDto, RuleVocabularyDto, SearchDto, SearchHistoryDto,
    SearchHitDto, SearchSuggestionsDto, SessionDto, SkipSegmentDto, SmartPlaylistDto,
    SmartPlaylistUpdateDto, SmartRulesDto, StationDraftDto, StreamSourceDto, TrackDetailDto,
    TrackDto, YouTubeAccountsDto, YouTubeSignInDto,
};

static RUNTIME: OnceLock<Runtime> = OnceLock::new();

/// How long Android waits for the whole home page before showing a network failure.
///
/// The whole page is read before it is shown, so this covers every lot of the feed rather
/// than the first one, and it has to hold the provider's own pace.
const HOME_TIMEOUT: Duration = Duration::from_secs(60);

/// How many plays the history shows at once.
const HISTORY_LIMIT: usize = 500;

/// How many pages of comments one read asks for.
const COMMENT_PAGES: usize = 3;

/// How many listings may point at further listings before a station is given up on.
const STATION_HOPS: usize = 3;

/// How long a station has to answer before tuning in fails.
const STATION_TIMEOUT: Duration = Duration::from_secs(30);

/// The most of a station's listing that is read for the stream it names.
const STATION_LISTING_LIMIT: usize = 64 * 1024;

/// The media types a station's answer carries when it is a listing of streams.
const STATION_LISTING_TYPES: [&str; 6] = [
    "audio/x-scpls",
    "audio/scpls",
    "audio/x-mpegurl",
    "audio/mpegurl",
    "application/vnd.apple.mpegurl",
    "application/x-mpegurl",
];

/// The endings of an address that name a listing of streams rather than a stream itself.
const STATION_LISTING_PATHS: [&str; 3] = [".pls", ".m3u", ".m3u8"];

/// Whether an address names a listing of streams rather than a stream itself.
fn names_a_listing(path: &str) -> bool {
    STATION_LISTING_PATHS
        .iter()
        .any(|ending| path.ends_with(ending))
}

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

/// Every provider and account the app knows about.
pub(crate) fn providers() -> Result<crate::dto::ProvidersDto> {
    crate::runtime::providers()
}

/// Validates one provider account without changing the active provider session.
///
/// The payload is the provider's own credential, as the app kept it encrypted.
pub(crate) async fn prepare_account_session(provider: &str, payload: &str) -> Result<SessionDto> {
    crate::runtime::prepare_account_session(provider, payload).await
}

/// Starts a Plex sign-in and answers with the pin and the address it is approved at.
pub(crate) async fn start_plex_sign_in(device: &str) -> Result<crate::dto::PlexLinkDto> {
    crate::runtime::start_plex_sign_in(device).await
}

/// Where the Plex sign-in stands.
pub(crate) async fn plex_sign_in_status() -> Result<crate::dto::PlexSignInDto> {
    crate::runtime::plex_sign_in_status().await
}

/// The listener chose the server the Plex account is read from.
pub(crate) async fn choose_plex_server(id: &str) -> Result<crate::dto::PlexSignInDto> {
    crate::runtime::choose_plex_server(id).await
}

/// The listener chose the music library the Plex account shows.
pub(crate) async fn choose_plex_section(key: &str) -> Result<crate::dto::PlexSignInDto> {
    crate::runtime::choose_plex_section(key).await
}

/// Makes the prepared account active after Android persists its credential.
pub(crate) async fn commit_prepared_account_session(provider: &str) -> Result<SessionDto> {
    crate::runtime::commit_prepared_account_session(provider).await
}

/// Drops a prepared account session without changing the active provider session.
pub(crate) async fn discard_prepared_account_session(provider: &str) -> Result<()> {
    crate::runtime::discard_prepared_account_session(provider).await
}

/// Signs out of one provider account and returns to the YouTube guest session.
pub(crate) async fn sign_out_account(provider: &str) -> Result<SessionDto> {
    crate::runtime::sign_out_account(provider).await
}

/// Starts a Tidal sign-in and answers with the code and the address it is approved at.
pub(crate) async fn start_tidal_sign_in() -> Result<crate::dto::TidalLinkDto> {
    crate::runtime::start_tidal_sign_in().await
}

/// Where the Tidal sign-in stands.
pub(crate) async fn tidal_sign_in_status() -> Result<crate::dto::TidalSignInDto> {
    crate::runtime::tidal_sign_in_status().await
}

/// Leaves the Tidal sign-in, which lets the code the listener never approved expire.
pub(crate) async fn discard_tidal_sign_in() -> Result<()> {
    crate::runtime::discard_tidal_sign_in().await
}

/// The credential one provider's session holds now.
pub(crate) fn account_credential(provider: &str) -> Result<crate::dto::AccountCredentialDto> {
    crate::runtime::account_credential(provider)
}

/// Searches the selected provider for every kind of result matching `query`.
///
/// The files on the device are searched beside the provider's own answers, so one search
/// holds both.
pub(crate) async fn search(query: &str) -> Result<SearchDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let found = api.search_all(query).await;
    if let Some(reason) = crate::search::failure(&found) {
        return Err(reason);
    }
    let mut catalog = crate::search::catalog(found);
    let local = crate::runtime::local_catalogue();
    catalog
        .tracks
        .extend(local.search_tracks(query).into_iter().cloned());
    catalog
        .albums
        .extend(local.search_albums(query).into_iter().cloned());
    catalog
        .artists
        .extend(local.search_artists(query).into_iter().cloned());
    let hits = crate::search::rank(&catalog, query);
    Ok(SearchDto {
        tracks: catalog
            .tracks
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
        albums: catalog
            .albums
            .iter()
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
        artists: catalog
            .artists
            .iter()
            .map(crate::dto::ArtistSummaryDto::from_saved)
            .collect(),
        playlists: catalog
            .playlists
            .iter()
            .map(crate::dto::PlaylistSummaryDto::from_playlist)
            .collect(),
        best: hits.first().map(crate::dto::SearchHitDto::from_hit),
    })
}

/// Asks the selected provider what it suggests for `query`, ranked as the desktop app ranks it.
pub(crate) async fn suggest(query: &str) -> Result<SearchSuggestionsDto> {
    crate::search::suggest(query).await
}

/// Reads the hits the listener chose out of earlier searches.
pub(crate) async fn search_history() -> Result<SearchHistoryDto> {
    crate::search::history()
}

/// Files a chosen search hit at the top of the search history.
pub(crate) async fn remember_search_hit(hit: &SearchHitDto) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    crate::search::remember(&hit.to_hit()?)
}

/// Drops a search hit from the history, and says whether the history held it.
pub(crate) async fn forget_search_hit(key: &str) -> Result<bool> {
    let _session = crate::runtime::provider_read_guard().await?;
    crate::search::forget(key)
}

/// Reads the selected provider's home page.
///
/// The feed arrives a lot at a time and every lot is the whole feed so far, so the last lot
/// is the whole page. A provider that fills its page only once the feed ends — YouTube's guest
/// session does, since the shelves it opens with belong to a signed-in listener — leaves its
/// first lot empty, so the feed is read to its end rather than to its first lot.
pub(crate) async fn home() -> Result<HomeDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let home = tokio::time::timeout(HOME_TIMEOUT, async {
        let mut feed = api.home_paged().await?;
        settled_home(&mut feed).await
    })
    .await
    .context("the provider's home page took too long")?
    .context("cannot read the provider's home page")?;
    Ok(HomeDto::from_home(&home))
}

/// Reads a home feed to its end, keeping the last lot that carried a page.
///
/// A lot that broke ends the feed, and what came before it still stands.
async fn settled_home(feed: &mut music::Feed) -> Result<music::HomeFeed> {
    let mut whole = None;
    while let Some(lot) = feed.recv().await {
        match lot {
            Ok(found) => whole = Some(found),
            Err(error) => {
                if whole.is_none() {
                    return Err(error);
                }
                log::warn!("home: the feed broke after it settled: {error:#}");
                break;
            }
        }
    }
    whole.context("the provider ended its home feed before sending a page")
}

/// Reads the selected provider's library.
///
/// A provider with a saved library answers the songs, albums and artists the listener kept,
/// while one with a fixed catalogue answers everything it serves. The files on the device
/// are held beside them, so one library holds both.
pub(crate) async fn library() -> Result<LibraryDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let api = Arc::clone(&active.catalog.api);
    let shape = active.catalog.shape;
    let local = crate::runtime::local_catalogue();
    // An unauthenticated saved-library provider (such as YouTube Music guest) has no account
    // library to read, so keep only the device's own music instead of failing the tab.
    let rows = if !active.catalog.authenticated && matches!(shape, music::Shape::Saved) {
        LibraryRows {
            tracks: Vec::new(),
            albums: Vec::new(),
            artists: Vec::new(),
            playlists: Vec::new(),
        }
    } else {
        // The files on the device are the listener's own music, so they are shown even when the
        // provider's own library cannot be read.
        match read_library(&api, shape).await {
            Ok(rows) => rows,
            Err(reason) => {
                if local.tracks().is_empty() && local.albums().is_empty() {
                    return Err(reason);
                }
                log::warn!("library: cannot read the provider's library: {reason:#}");
                LibraryRows {
                    tracks: Vec::new(),
                    albums: Vec::new(),
                    artists: Vec::new(),
                    playlists: Vec::new(),
                }
            }
        }
    };
    // The search ranks its answers against the library, so the app keeps what it read.
    crate::runtime::remember_library(
        rows.tracks
            .iter()
            .chain(local.tracks().iter())
            .cloned()
            .collect(),
        rows.albums
            .iter()
            .chain(local.albums().iter())
            .cloned()
            .collect(),
        rows.playlists.clone(),
    );
    Ok(LibraryDto {
        tracks: rows
            .tracks
            .iter()
            .chain(local.tracks().iter())
            .map(crate::dto::TrackDto::from_track)
            .collect(),
        albums: rows
            .albums
            .iter()
            .chain(local.albums().iter())
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
        artists: rows
            .artists
            .iter()
            .chain(local.artists().iter())
            .map(crate::dto::ArtistSummaryDto::from_saved)
            .collect(),
        playlists: rows
            .playlists
            .iter()
            .map(crate::dto::PlaylistSummaryDto::from_playlist)
            .collect(),
    })
}

/// Takes the listener's own music from the platform's media index.
///
/// The songs are shaped into Sonora tracks, releases and artists, and kept beside the
/// provider session, so the library, the search and the player all read the same rows.
pub(crate) fn set_local_library(songs: Vec<crate::dto::LocalSongDto>) -> Result<LocalLibraryDto> {
    let catalogue = crate::local::build(&songs);
    let counts = LocalLibraryDto {
        songs: catalogue.tracks().len() as u32,
        albums: catalogue.albums().len() as u32,
        artists: catalogue.artists().len() as u32,
    };
    crate::runtime::set_local_catalogue(Arc::clone(&catalogue))?;
    Ok(counts)
}

/// The rows one library read answers.
struct LibraryRows {
    tracks: Vec<music::Track>,
    albums: Vec<music::Album>,
    artists: Vec<music::SavedArtist>,
    playlists: Vec<music::Playlist>,
}

/// Reads the library of one provider in the way its shape asks for.
///
/// The shape is the provider's own answer to what its library holds: a saved library holds the
/// songs the listener kept, while a catalogue holds everything the provider serves. The songs,
/// albums and artists therefore come from different calls, and a provider that serves a fixed
/// catalogue never answers with the songs the listener happened to keep.
async fn read_library(api: &Arc<dyn music::MusicApi>, shape: music::Shape) -> Result<LibraryRows> {
    let (tracks, albums, artists, playlists) = match shape {
        music::Shape::Saved => tokio::join!(
            api.saved_tracks(),
            api.saved_albums(),
            api.saved_artists(),
            api.playlists(),
        ),
        music::Shape::Catalog(_) => tokio::join!(
            api.all_tracks(),
            api.all_albums(),
            api.all_artists(),
            api.playlists(),
        ),
    };
    Ok(LibraryRows {
        tracks: tracks.context("cannot read the provider's songs")?,
        albums: albums.context("cannot read the provider's albums")?,
        artists: artists.context("cannot read the provider's artists")?,
        playlists: playlists.context("cannot read the provider's playlists")?,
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

/// Reads the comments listeners left on one song.
///
/// The comments come from the provider's own capability, so a provider that keeps none answers
/// with an empty list rather than the bridge naming one.
pub(crate) async fn song_comments(track_id: &str) -> Result<CommentsDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    read_comments(&active.catalog.features, &active.catalog.api, track_id).await
}

/// Reads the comments one provider keeps on one song.
///
/// A provider that keeps no comments answers with an empty list, so the song page has nothing
/// to show.
async fn read_comments(
    features: &music::Features,
    api: &Arc<dyn music::MusicApi>,
    track_id: &str,
) -> Result<CommentsDto> {
    let Some(comments) = features.get::<dyn music::features::Comments>() else {
        return Ok(CommentsDto::default());
    };
    let track = api
        .track(track_id)
        .await
        .context("cannot read the song the comments belong to")?;
    let mut pages = comments.comments(&track).await?;
    let mut all: Vec<CommentDto> = Vec::new();
    let mut total: Option<u64> = None;
    for _ in 0..COMMENT_PAGES {
        let Some(page) = pages.recv().await else {
            break;
        };
        let page = page.context("cannot read the provider's comments")?;
        if total.is_none() {
            total = page.total.map(|count| count as u64);
        }
        all.extend(page.items.iter().map(CommentDto::from));
        if page.items.is_empty() {
            break;
        }
    }
    Ok(CommentsDto {
        comments: all,
        total,
        supported: true,
    })
}

/// Likes a comment on one song, or takes the like back.
///
/// The comments come from the provider's own capability, so a provider that keeps none of
/// them cannot be asked to like one.
pub(crate) async fn set_comment_liked(track_id: &str, comment_id: &str, liked: bool) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    like_comment(&active.catalog.features, track_id, comment_id, liked).await
}

/// Likes a comment with the provider that keeps the comments.
async fn like_comment(
    features: &music::Features,
    track_id: &str,
    comment_id: &str,
    liked: bool,
) -> Result<()> {
    let likes = features
        .get::<dyn music::features::CommentLikes>()
        .context("the provider cannot like comments")?;
    likes
        .set_comment_liked(&provider_id(track_id)?, comment_id, liked)
        .await
        .context("cannot change the comment's like")
}

/// Writes a comment on one song, or answers another one.
///
/// The comment comes back as the song now lists it, so the app puts it where it belongs
/// without reading the listing again.
pub(crate) async fn post_comment(
    track_id: &str,
    post: &crate::dto::CommentPostDto,
) -> Result<crate::dto::CommentDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    write_comment(&active.catalog.features, track_id, post).await
}

/// Writes a comment with the provider that takes comments.
async fn write_comment(
    features: &music::Features,
    track_id: &str,
    post: &crate::dto::CommentPostDto,
) -> Result<crate::dto::CommentDto> {
    let writing = features
        .get::<dyn music::features::CommentWriting>()
        .context("the provider cannot take comments")?;
    let body = post.body.trim();
    if body.is_empty() {
        anyhow::bail!("a comment needs something to say");
    }
    let at = std::time::Duration::from_millis(post.at_ms.unwrap_or_default());
    let parent = post.parent.as_ref().map(music::Comment::from);
    let comment = writing
        .post_comment(&provider_id(track_id)?, body, at, parent.as_ref())
        .await
        .context("cannot write the comment")?;
    Ok(crate::dto::CommentDto::from(&comment))
}

/// Deletes a comment the listener wrote on one song.
pub(crate) async fn delete_comment(track_id: &str, comment_id: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    remove_comment(&active.catalog.features, track_id, comment_id).await
}

/// Deletes a comment with the provider that takes comments.
async fn remove_comment(
    features: &music::Features,
    track_id: &str,
    comment_id: &str,
) -> Result<()> {
    let writing = features
        .get::<dyn music::features::CommentWriting>()
        .context("the provider cannot take comments")?;
    writing
        .delete_comment(&provider_id(track_id)?, comment_id)
        .await
        .context("cannot delete the comment")
}

/// The provider's own id of a song, which is what a provider's own calls take.
///
/// A file of the listener's own music and a station are no provider's song, so they are
/// refused here rather than asked about.
fn provider_id(track_id: &str) -> Result<String> {
    music::TrackId::from(track_id)
        .require_provider()
        .map(str::to_owned)
        .context("the song is no provider's song")
}

/// Looks up a public cover for one song by name.
///
/// The public catalogues are asked in the desktop's own order, so a song with a cover in
/// Deezer, iTunes or MusicBrainz is found the same way on both apps. A song no catalogue
/// has a cover for answers with nothing rather than with an error, since a miss is not a
/// failure.
pub(crate) async fn find_public_cover(
    query: &crate::dto::CoverQueryDto,
) -> Result<crate::dto::PublicCoverDto> {
    let track = query.to_track();
    let Some(query) = artwork::ArtworkQuery::for_track(&track) else {
        return Ok(crate::dto::PublicCoverDto::default());
    };
    let search = artwork::ArtworkSearch::new();
    let url = search
        .find(&query)
        .await
        .context("cannot look up a cover")?;
    Ok(crate::dto::PublicCoverDto { url })
}

/// Uploads a picture to the cover server and answers the public address it is kept at.
///
/// The picture is a file of the app's own, since Android reads a picked picture into the
/// app's private directory before the core sees it. An empty server is Sonora's own.
pub(crate) async fn upload_public_cover(path: &str, server: &str) -> Result<String> {
    let source = match path.strip_prefix("file://") {
        Some(_) => path.to_owned(),
        None => format!("file://{path}"),
    };
    let search = artwork::ArtworkSearch::new();
    search
        .upload(&source, server)
        .await
        .context("cannot upload the cover")
}

/// Reads the sections of one track that are not music, such as a sponsor read.
///
/// The sections come from the provider's own capability, so a provider that knows none leaves
/// the list empty rather than the bridge naming one.
pub(crate) async fn skip_segments(track_id: &str) -> Result<Vec<SkipSegmentDto>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    read_skip_segments(&active.catalog.features, track_id).await
}

/// Reads the sections one provider marks on one track.
///
/// A provider that does not mark sections answers with an empty list, so the player has nothing
/// to seek over.
async fn read_skip_segments(
    features: &music::Features,
    track_id: &str,
) -> Result<Vec<SkipSegmentDto>> {
    let Some(segments) = features.get::<dyn music::features::SkipSegments>() else {
        return Ok(Vec::new());
    };
    let segments = segments
        .skip_segments(track_id)
        .await
        .context("cannot read the provider's skip segments")?;
    Ok(segments.iter().map(SkipSegmentDto::from).collect())
}

/// Reads which of the given songs the provider marks as made by AI.
///
/// The marks come from the provider's own capability, so a provider that marks none answers
/// with an empty list rather than the bridge naming one.
pub(crate) async fn ai_marked_tracks(tracks: Vec<TrackDto>) -> Result<Vec<String>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let Some(marks) = active
        .catalog
        .features
        .get::<dyn music::features::AiMarks>()
    else {
        return Ok(Vec::new());
    };
    let tracks: Vec<music::Track> = tracks.iter().map(TrackDto::to_track).collect();
    let marked = marks
        .made_by_ai(&tracks)
        .await
        .context("cannot read the provider's marks")?;
    Ok(marked.into_iter().map(|id| id.to_string()).collect())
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

/// Reads one shelf of the provider's home feed in full.
///
/// The shelf comes from the provider's own capability, so a provider that shows no shelf in
/// full refuses the page rather than the bridge naming one.
pub(crate) async fn shelf(name: &str) -> Result<GenreDetailDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let Some(shelves) = active
        .catalog
        .features
        .get::<dyn music::features::ShelfPages>()
    else {
        anyhow::bail!("the provider has no shelves of its own");
    };
    let detail = shelves
        .shelf_page(name)
        .await
        .context("cannot read the provider's shelf")?;
    Ok(crate::dto::GenreDetailDto::from_genre(
        name.to_owned(),
        &detail,
    ))
}

/// Reads the page of what the provider's editors picked as new.
///
/// The page comes from the provider's own capability, so a provider that keeps no such page
/// refuses it rather than the bridge naming one.
pub(crate) async fn editors_picks() -> Result<GenreDetailDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let Some(picks) = active
        .catalog
        .features
        .get::<dyn music::features::EditorsPicks>()
    else {
        anyhow::bail!("the provider has no editors' picks");
    };
    let detail = picks
        .editors_picks()
        .await
        .context("cannot read the provider's editors' picks")?;
    Ok(crate::dto::GenreDetailDto::from_genre(
        String::new(),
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
///
/// A release of the listener's own music is read from the files on the device instead.
pub(crate) async fn album(id: &str) -> Result<AlbumDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let local = crate::runtime::local_catalogue();
    if let Some((album, tracks)) = local.album(id) {
        return Ok(AlbumDto {
            album: crate::dto::AlbumSummaryDto::from_album(&album),
            tracks: tracks
                .iter()
                .map(crate::dto::TrackDto::from_track)
                .collect(),
            label: album.label_name().map(str::to_owned),
            copyrights: album
                .copyright_lines()
                .into_iter()
                .map(str::to_owned)
                .collect(),
            release_date: album.release_date.map(|date| date.to_string()),
            release_at: None,
        });
    }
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
        label: detail.album.label_name().map(str::to_owned),
        copyrights: detail
            .album
            .copyright_lines()
            .into_iter()
            .map(str::to_owned)
            .collect(),
        release_date: detail.album.release_date.map(|date| date.to_string()),
        release_at: detail.release_at,
    })
}

/// Reads the releases a page lists as related, and the artists similar to the one on it.
pub(crate) async fn album_catalogue(
    id: &str,
    artist_id: Option<&str>,
) -> Result<AlbumCatalogueDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let catalogue = api
        .album_catalogue(id, artist_id)
        .await
        .context("cannot read the provider's related releases")?;
    Ok(AlbumCatalogueDto {
        also_like: catalogue
            .also_like
            .iter()
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
        similar: catalogue
            .similar
            .iter()
            .map(crate::dto::ArtistSummaryDto::from_saved)
            .collect(),
    })
}

/// Reads an artist page from the selected provider.
///
/// An artist of the listener's own music is read from the files on the device instead.
pub(crate) async fn artist(id: &str) -> Result<ArtistDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let local = crate::runtime::local_catalogue();
    if let Some(artist) = local.artist(id) {
        return Ok(ArtistDto::from_artist(id.to_owned(), true, &artist));
    }
    let api = crate::runtime::api()?;
    let artist = api
        .artist(id)
        .await
        .context("cannot read the provider's artist page")?;
    crate::runtime::remember_artist_top_tracks(id, artist.top_tracks.clone());
    Ok(ArtistDto::from_artist(id.to_owned(), false, &artist))
}

/// Reads the rest of an artist page: releases, songs, appearances and playlists.
pub(crate) async fn artist_catalogue(id: &str) -> Result<ArtistCatalogueDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let known = crate::runtime::artist_top_tracks(id);
    let catalogue = api
        .artist_catalogue(id, &known)
        .await
        .context("cannot read the provider's artist catalogue")?;
    Ok(ArtistCatalogueDto {
        albums: catalogue
            .albums
            .iter()
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
        top_tracks: catalogue
            .top_tracks
            .iter()
            .map(crate::dto::TrackDto::from_track)
            .collect(),
        appears_on: catalogue
            .appears_on
            .iter()
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
        playlists: catalogue
            .playlists
            .iter()
            .map(crate::dto::PlaylistSummaryDto::from_playlist)
            .collect(),
    })
}

/// Reads one song's page from the selected provider.
///
/// A song of the listener's own music is read from the files on the device instead: it has a
/// release beside it, and no counts, no description and no credits.
pub(crate) async fn track(id: &str) -> Result<TrackDetailDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let local = crate::runtime::local_catalogue();
    if let Some(track) = local.track(id) {
        let album = track
            .album_id
            .as_ref()
            .and_then(|album_id| local.album(album_id.as_str()))
            .map(|(album, _)| album);
        return Ok(TrackDetailDto {
            track: crate::dto::TrackDto::from_track(track),
            album: album.as_ref().map(crate::dto::AlbumSummaryDto::from_album),
            description: None,
            label: None,
            playcount: None,
            engagement: crate::dto::EngagementDto::from_engagement(&music::Engagement::default()),
            credits: Vec::new(),
        });
    }
    let api = crate::runtime::api()?;
    let active = crate::runtime::active_session()?;
    let track = match active
        .catalog
        .features
        .get::<dyn music::features::SongPages>()
    {
        Some(pages) => pages
            .song_track(id)
            .await
            .context("cannot read the provider's song page")?,
        None => api
            .track(id)
            .await
            .context("cannot read the provider's song")?,
    };
    let (notes, credits) = tokio::join!(api.track_notes(id), api.credits(id));
    let notes = notes.context("cannot read the provider's song notes")?;
    let mut credits = credits.context("cannot read the provider's song credits")?;
    credits.sort_by_key(music::Credit::section);
    let album = match track.album_id.as_ref() {
        Some(album_id) => api.song_album(album_id.as_str()).await.ok().flatten(),
        None => None,
    };
    // A song that comes without a count of its own takes the one the release gives it, but
    // only for a provider that counts plays at all, so the others are asked for nothing.
    let playcount = match track.meta.playcount {
        Some(count) => Some(count),
        None => {
            let counted = active.catalog.features.has::<music::features::Playcounts>();
            match (counted, track.album_id.as_ref()) {
                (true, Some(album_id)) => {
                    let tracks = api
                        .album_tracks(album_id.as_str())
                        .await
                        .unwrap_or_default();
                    tracks
                        .iter()
                        .find(|album_track| album_track.id == track.id)
                        .and_then(|album_track| album_track.meta.playcount)
                }
                _ => None,
            }
        }
    };
    Ok(TrackDetailDto {
        track: crate::dto::TrackDto::from_track(&track),
        album: album.as_ref().map(crate::dto::AlbumSummaryDto::from_album),
        description: notes.description,
        label: notes.label,
        playcount,
        engagement: crate::dto::EngagementDto::from_engagement(&notes.engagement),
        credits: credits
            .iter()
            .map(crate::dto::CreditDto::from_credit)
            .collect(),
    })
}

/// Reads the lyrics of one song from every source that answers.
pub(crate) async fn lyrics(id: &str, request: &LyricsRequest) -> Result<LyricsDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let provider = crate::runtime::provider_slug()?;
    let track = api
        .track(id)
        .await
        .context("cannot read the provider's song")?;
    let settings = crate::lyrics::LyricsSettings::from_request(request);
    let hits = crate::lyrics::lookup(&track, provider, id, &settings).await;
    Ok(LyricsDto {
        hits: hits.iter().map(LyricsHitDto::from_hit).collect(),
    })
}

/// Saves or unsaves one song in the selected provider's library.
pub(crate) async fn set_track_saved(track_id: &str, saved: bool) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    api.set_track_saved(track_id, saved)
        .await
        .context("cannot change the song's saved state")
}

/// Saves or unsaves one release in the selected provider's library.
pub(crate) async fn set_album_saved(album_id: &str, saved: bool) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    api.set_album_saved(album_id, saved)
        .await
        .context("cannot change the release's saved state")
}

/// Saves or unsaves one artist in the selected provider's library.
pub(crate) async fn set_artist_saved(artist_id: &str, saved: bool) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    api.set_artist_saved(artist_id, saved)
        .await
        .context("cannot change the artist's saved state")
}

/// Creates a playlist in the selected provider's library and answers its id.
pub(crate) async fn create_playlist(name: &str) -> Result<String> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let id = api
        .create_playlist(name)
        .await
        .context("cannot create the playlist")?;
    Ok(id)
}

/// Renames a playlist in the selected provider's library.
pub(crate) async fn rename_playlist(playlist_id: &str, name: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    api.rename_playlist(playlist_id, name)
        .await
        .context("cannot rename the playlist")
}

/// Deletes a playlist from the selected provider's library.
pub(crate) async fn delete_playlist(playlist_id: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    api.delete_playlist(playlist_id)
        .await
        .context("cannot delete the playlist")
}

/// Saves or unsaves a playlist in the selected provider's library.
pub(crate) async fn set_playlist_saved(playlist_id: &str, saved: bool) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    if saved {
        api.add_playlist_to_library(playlist_id)
            .await
            .context("cannot save the playlist")
    } else {
        api.remove_playlist_from_library(playlist_id)
            .await
            .context("cannot remove the playlist from the library")
    }
}

/// Adds one song to a playlist in the selected provider's library.
pub(crate) async fn add_track_to_playlist(playlist_id: &str, track_id: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    api.add_track_to_playlist(playlist_id, track_id)
        .await
        .context("cannot add the song to the playlist")
}

/// Removes one song from a playlist in the selected provider's library.
pub(crate) async fn remove_track_from_playlist(playlist_id: &str, track_id: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    api.remove_track_from_playlist(playlist_id, track_id)
        .await
        .context("cannot remove the song from the playlist")
}

/// Puts a playlist's songs in the order the listener chose.
pub(crate) async fn reorder_playlist(request: &PlaylistOrderRequest) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let order = active
        .catalog
        .features
        .get::<dyn music::features::PlaylistOrder>()
        .context("the provider cannot reorder playlists")?;
    order
        .reorder_playlist(&request.playlist_id, &request.seen, &request.wanted)
        .await
        .context("cannot reorder the playlist")
}

/// Makes a playlist public or private.
pub(crate) async fn set_playlist_public(playlist_id: &str, public: bool) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let visibility = active
        .catalog
        .features
        .get::<dyn music::features::PlaylistVisibility>()
        .context("the provider cannot change a playlist's visibility")?;
    visibility
        .set_playlist_public(playlist_id, public)
        .await
        .context("cannot change the playlist's visibility")
}

/// Changes the cover of a playlist, and renames it when a name is given.
///
/// The change comes from the provider's own capability, so a provider that cannot change a
/// playlist's cover refuses it rather than the bridge naming one. The picture is the bytes of
/// a file in any format the provider reads; no picture puts the provider's own cover back.
pub(crate) async fn edit_playlist_appearance(
    playlist_id: &str,
    name: Option<&str>,
    image: Option<&[u8]>,
) -> Result<PlaylistAppearanceDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let covers = active
        .catalog
        .features
        .get::<dyn music::features::PlaylistCovers>()
        .context("the provider cannot change a playlist's cover")?;
    let cover = covers
        .edit_playlist_appearance(playlist_id, name, image)
        .await
        .context("cannot change the playlist's cover")?;
    Ok(PlaylistAppearanceDto { cover })
}

/// Reads the folders the listener files playlists into, and the playlists in them.
///
/// The outline comes from the provider's own capability, so a provider that keeps no folders
/// refuses it rather than the bridge naming one.
pub(crate) async fn playlist_outline() -> Result<Vec<OutlineEntryDto>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let folders = active
        .catalog
        .features
        .get::<dyn music::features::PlaylistFolders>()
        .context("the provider cannot file playlists into folders")?;
    let entries = folders
        .playlist_outline()
        .await
        .context("cannot read the playlist folders")?;
    Ok(entries
        .into_iter()
        .map(OutlineEntryDto::from_entry)
        .collect())
}

/// Makes an empty playlist folder, and answers its id.
///
/// The folder goes inside `parent`, or at the top level when there is no parent.
pub(crate) async fn create_playlist_folder(name: &str, parent: Option<&str>) -> Result<String> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let edits = active
        .catalog
        .features
        .get::<dyn music::features::FolderEdits>()
        .context("the provider cannot make playlist folders")?;
    let parent = parent.map(music::ItemId::provider);
    let id = edits
        .create_folder(name, parent.as_ref())
        .await
        .context("cannot make the playlist folder")?;
    Ok(id.as_str().to_owned())
}

/// Renames a playlist folder.
pub(crate) async fn rename_playlist_folder(folder: &str, name: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let edits = active
        .catalog
        .features
        .get::<dyn music::features::FolderEdits>()
        .context("the provider cannot change playlist folders")?;
    edits
        .rename_folder(&music::ItemId::provider(folder), name)
        .await
        .context("cannot rename the playlist folder")
}

/// Deletes a playlist folder.
pub(crate) async fn delete_playlist_folder(folder: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let edits = active
        .catalog
        .features
        .get::<dyn music::features::FolderEdits>()
        .context("the provider cannot change playlist folders")?;
    edits
        .delete_folder(&music::ItemId::provider(folder))
        .await
        .context("cannot delete the playlist folder")
}

/// Moves a playlist or a folder into a folder, or back to the top level.
///
/// The kind says what moves, since a playlist and a folder are told apart by the provider.
pub(crate) async fn move_to_folder(kind: &str, entry: &str, folder: Option<&str>) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let filed = filed_entry(kind, entry)?;
    let active = crate::runtime::active_session()?;
    let edits = active
        .catalog
        .features
        .get::<dyn music::features::FolderEdits>()
        .context("the provider cannot file playlists into folders")?;
    let folder = folder.map(music::ItemId::provider);
    edits
        .move_to_folder(&filed, folder.as_ref())
        .await
        .context("cannot move it into the folder")
}

/// The thing that moves into a folder, by the kind the app names it with.
///
/// The kind says what moves, since a playlist and a folder are told apart by the provider.
fn filed_entry(kind: &str, entry: &str) -> Result<music::Filed> {
    let id = music::ItemId::provider(entry);
    match kind {
        "playlist" => Ok(music::Filed::Playlist(id)),
        "folder" => Ok(music::Filed::Folder(id)),
        other => anyhow::bail!("{other} is not something that sits in a playlist folder"),
    }
}

/// Reads the rows the provider keeps pins of its own for.
///
/// The rows come from the provider's own capability, so a provider that keeps no pins
/// refuses the read rather than the bridge naming one.
pub(crate) async fn pin_targets() -> Result<Vec<PinTargetDto>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let pins = active
        .catalog
        .features
        .get::<dyn music::features::Pins>()
        .context("the provider keeps no pins of its own")?;
    let targets = pins
        .pin_targets()
        .await
        .context("cannot read the provider's pins")?;
    Ok(targets.iter().map(PinTargetDto::from_target).collect())
}

/// Changes one pin in the provider's own list.
///
/// The kind says what is pinned, since a playlist and an album are told apart by the
/// provider. A provider that turned the change away for holding too many already, or for
/// the row sitting outside its library, answers that, and Sonora keeps the pin itself.
pub(crate) async fn set_pinned(kind: &str, id: &str, pinned: bool) -> Result<PinOutcomeDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let kind = pin_kind(kind)?;
    let active = crate::runtime::active_session()?;
    let pins = active
        .catalog
        .features
        .get::<dyn music::features::Pins>()
        .context("the provider keeps no pins of its own")?;
    let outcome = pins
        .set_pinned(kind, id, pinned)
        .await
        .context("cannot change the provider's pin")?;
    Ok(PinOutcomeDto::from_outcome(outcome))
}

/// The kind of row a provider pins, by the name the app uses.
///
/// The kind is read before the provider is asked, so a kind that names nothing is told
/// as such rather than as a provider that cannot pin.
fn pin_kind(kind: &str) -> Result<music::PinTargetKind> {
    match kind {
        "playlist" => Ok(music::PinTargetKind::Playlist),
        "album" => Ok(music::PinTargetKind::Album),
        "artist" => Ok(music::PinTargetKind::Artist),
        "liked_songs" => Ok(music::PinTargetKind::LikedSongs),
        "audiobook" => Ok(music::PinTargetKind::Audiobook),
        "show" => Ok(music::PinTargetKind::Show),
        "folder" => Ok(music::PinTargetKind::Folder),
        other => anyhow::bail!("{other} is not something a provider pins"),
    }
}

/// Reads the radio of one song from the selected provider.
pub(crate) async fn track_radio(track_id: &str, request: &RadioRequest) -> Result<RadioDto> {
    crate::radio::track_radio(track_id, request).await
}

/// Reads the radio of one collection from the selected provider.
pub(crate) async fn collection_radio(
    seed: RadioSeed,
    id: &str,
    request: &RadioRequest,
) -> Result<RadioDto> {
    crate::radio::collection_radio(seed, id, request).await
}

/// Reads the songs the listener played recently.
pub(crate) async fn recently_played() -> Result<Vec<TrackDto>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let tracks = api
        .recently_played()
        .await
        .context("cannot read the provider's play history")?;
    Ok(tracks
        .iter()
        .map(crate::dto::TrackDto::from_track)
        .collect())
}

/// Reads the listening history: the plays made here and the provider's own plays.
pub(crate) async fn history() -> Result<HistoryDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let recent = api.recently_played_page(None).await;
    crate::runtime::play_log()?.history(recent, HISTORY_LIMIT)
}

/// Records a play made on this device, and tells the provider about it.
///
/// The provider is told in the background, so a slow network never holds up the record of the
/// play or the thread that asked for it.
pub(crate) async fn record_play(request: &PlayedTrackRequest) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let track = request.to_track();
    crate::runtime::play_log()?.record(&track)?;
    let Some(track_id) = track
        .id
        .as_ref()
        .and_then(|id| id.provider().map(str::to_owned))
    else {
        return Ok(());
    };
    runtime()?.spawn(async move {
        let api = match crate::runtime::api() {
            Ok(api) => api,
            Err(error) => {
                log::warn!("history: cannot report the play to the provider: {error:#}");
                return;
            }
        };
        if let Err(error) = api.report_play(&track_id, None).await {
            log::warn!("history: cannot report the play to the provider: {error:#}");
        }
    });
    Ok(())
}

/// Removes one play from the history, and answers the name its undo goes by.
pub(crate) async fn remove_play(track_id: &str, played_at: i64) -> Result<Option<String>> {
    let _session = crate::runtime::provider_read_guard().await?;
    crate::runtime::play_log()?.remove(track_id, played_at)
}

/// Puts a removed play back into the history.
pub(crate) async fn restore_play(token: &str) -> Result<bool> {
    let _session = crate::runtime::provider_read_guard().await?;
    crate::runtime::play_log()?.restore(token)
}

/// Deletes every play of the account.
pub(crate) async fn clear_history() -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    crate::runtime::play_log()?.clear()
}

/// Every scrobbling service the app offers, with the account it holds.
pub(crate) fn scrobble_services() -> Result<Vec<crate::dto::ScrobbleServiceDto>> {
    crate::runtime::scrobbling()?.services()
}

/// Links one scrobbling service with what the listener typed, and answers with the account
/// the app keeps encrypted.
pub(crate) async fn connect_scrobble(service: &str, secret: &str) -> Result<String> {
    let secret = read_scrobble_secret(secret)?;
    crate::runtime::scrobbling()?.connect(service, secret).await
}

/// Starts the approval a browser-based scrobbling link needs, and answers with the address
/// the listener has to open.
pub(crate) async fn begin_scrobble_link(
    service: &str,
    secret: &str,
) -> Result<crate::dto::ScrobbleLinkDto> {
    let secret = read_scrobble_secret(secret)?;
    crate::runtime::scrobbling()?
        .begin_link(service, secret)
        .await
}

/// Answers where a browser-based scrobbling link stands, and hands over the account once it
/// is ready.
pub(crate) fn scrobble_link_status(service: &str) -> Result<crate::dto::ScrobbleLinkStateDto> {
    crate::runtime::scrobbling()?.link_status(service)
}

/// Gives up a browser-based scrobbling link, so the port the callback came back to is freed.
pub(crate) fn cancel_scrobble_link(service: &str) -> Result<()> {
    crate::runtime::scrobbling()?.cancel_link(service)
}

/// Takes an account the app kept and starts serving the service with it.
pub(crate) fn set_scrobble_account(service: &str, account: &str) -> Result<()> {
    crate::runtime::scrobbling()?.set_account(service, account)
}

/// Forgets one scrobbling service's account and the listens still waiting for it.
pub(crate) fn forget_scrobble_account(service: &str) -> Result<()> {
    crate::runtime::scrobbling()?.forget(service)
}

/// Turns submissions to one scrobbling service on or off.
pub(crate) fn set_scrobbling_enabled(service: &str, enabled: bool) -> Result<()> {
    crate::runtime::scrobbling()?.set_enabled(service, enabled)
}

/// Chooses how much of a song has to play before it counts as a listen.
pub(crate) fn set_scrobble_threshold(percent: i64, full_play: bool) -> Result<()> {
    crate::runtime::scrobbling()?.set_threshold(percent, full_play)
}

/// Applies what the player says about the song in hand.
pub(crate) fn scrobble_event(event: &str) -> Result<()> {
    let event: crate::dto::ScrobbleEventDto =
        serde_json::from_str(event).context("cannot read the scrobbling event")?;
    crate::runtime::scrobbling()?.event(event)
}

/// Reads what the listener typed to link a scrobbling service.
fn read_scrobble_secret(body: &str) -> Result<crate::dto::ScrobbleSecretDto> {
    serde_json::from_str(body).context("cannot read the scrobbling link")
}

/// Resolves a track to a playable source for the selected provider.
///
/// The source is the one the provider serves at `quality`, or the nearest level it has. A
/// song of the listener's own music plays from where the platform keeps it instead, and an
/// internet radio station plays from the address it names.
pub(crate) async fn stream_source(
    track_id: &str,
    quality: music::Quality,
) -> Result<StreamSourceDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let (scope, resolver) = crate::runtime::source()?;
    if let Some(address) = music::TrackId::from(track_id).station() {
        return station_source(scope, track_id, address).await;
    }
    let local = crate::runtime::local_catalogue();
    if let Some(source) = crate::local::resolve(&local, track_id, scope.clone()) {
        return Ok(source);
    }
    resolver
        .resolve(track_id, scope, quality)
        .await
        .context("cannot resolve the selected provider's stream source")
}

/// The gain a track of this loudness plays at.
///
/// The rule is the one the desktop engine follows, so a song plays at the same loudness in
/// either. A track whose loudness is unknown plays as it is, and so does every track while
/// normalisation is off. A peak that is not a positive number means the source did not say how
/// loud the track peaks.
pub(crate) fn loudness_gain(lufs: f64, peak: f64, normalise: bool) -> f64 {
    if !normalise {
        return 1.0;
    }
    let loudness = music::Loudness {
        lufs: lufs as f32,
        peak: (peak > 0.0).then_some(peak as f32),
    };
    f64::from(loudness.gain_towards(music::NORMALISATION_TARGET_LUFS))
}

/// Builds the source an internet radio station plays from.
///
/// A station may name a playlist rather than the stream itself, and a playlist naming one
/// stream is followed, as the desktop does. A media playlist is handed to the player as it
/// is, since the player reads those itself.
async fn station_source(
    scope: crate::dto::ProviderScopeDto,
    track_id: &str,
    address: &str,
) -> Result<StreamSourceDto> {
    let mut address = address.trim().to_owned();
    for _ in 0..=STATION_HOPS {
        let Some(listing) = listing_at(&address).await? else {
            return Ok(stream_source_of(scope, track_id, address));
        };
        // A media playlist is played by the player itself, which follows its segments.
        if listing.contains("#EXT-X-") {
            return Ok(playlist_source_of(scope, track_id, address));
        }
        let Some(next) = music::stations::first_stream(&listing, &address) else {
            anyhow::bail!("the station's playlist names no stream");
        };
        address = next;
    }
    anyhow::bail!("the station's playlists point at each other")
}

/// The source a station plays from when its address names the stream itself.
fn stream_source_of(
    scope: crate::dto::ProviderScopeDto,
    track_id: &str,
    address: String,
) -> StreamSourceDto {
    StreamSourceDto::Http {
        scope,
        source_id: crate::runtime::next_source_id(),
        track_id: track_id.to_owned(),
        url: address,
        headers: BTreeMap::new(),
        duration_ms: None,
        mime_type: None,
        codec: String::new(),
        bitrate: 0,
        // A station says nothing about how loud it plays.
        loudness: None,
    }
}

/// The source a station plays from when its address names a media playlist.
fn playlist_source_of(
    scope: crate::dto::ProviderScopeDto,
    track_id: &str,
    address: String,
) -> StreamSourceDto {
    StreamSourceDto::Hls {
        scope,
        source_id: crate::runtime::next_source_id(),
        track_id: track_id.to_owned(),
        url: address,
        headers: BTreeMap::new(),
        duration_ms: None,
        mime_type: None,
        codec: String::new(),
        bitrate: 0,
        // A station says nothing about how loud it plays.
        loudness: None,
    }
}

/// The listing a station's address answered with, or nothing when it answered with audio.
///
/// A station is somebody else's server, so it is sent no credentials and no cookies. A
/// failure leaves the address out of the error, since it can carry a listener's token.
async fn listing_at(address: &str) -> Result<Option<String>> {
    let mut response = music::tls::client()
        .get(address)
        .timeout(STATION_TIMEOUT)
        .send()
        .await
        .context("cannot reach the radio station")?
        .error_for_status()
        .context("the radio station refused the stream")?;
    let kind = response
        .headers()
        .get("content-type")
        .and_then(|kind| kind.to_str().ok())
        .map(|kind| {
            kind.split(';')
                .next()
                .unwrap_or_default()
                .trim()
                .to_ascii_lowercase()
        })
        .unwrap_or_default();
    let path = address
        .split('?')
        .next()
        .unwrap_or(address)
        .to_ascii_lowercase();
    let listing = STATION_LISTING_TYPES.contains(&kind.as_str())
        || (!kind.starts_with("audio/") && names_a_listing(&path));
    if !listing {
        return Ok(None);
    }
    let mut body = Vec::new();
    while body.len() < STATION_LISTING_LIMIT
        && let Some(chunk) = response
            .chunk()
            .await
            .context("cannot read the radio station's playlist")?
    {
        let room = STATION_LISTING_LIMIT - body.len();
        body.extend_from_slice(&chunk[..chunk.len().min(room)]);
    }
    Ok(Some(String::from_utf8_lossy(&body).into_owned()))
}

/// Reads the internet radio stations the provider keeps.
///
/// The stations come from the provider's own capability, so a provider that keeps none
/// answers with an empty list rather than the bridge naming one.
pub(crate) async fn radio_stations() -> Result<Vec<RadioStationDto>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let Some(stations) = active
        .catalog
        .features
        .get::<dyn music::features::RadioStations>()
    else {
        return Ok(Vec::new());
    };
    let stations = stations
        .radio_stations()
        .await
        .context("cannot read the provider's radio stations")?;
    Ok(stations.iter().map(RadioStationDto::from_station).collect())
}

/// Adds a station to the provider's own list.
pub(crate) async fn add_radio_station(draft: StationDraftDto) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let Some(stations) = active
        .catalog
        .features
        .get::<dyn music::features::RadioStations>()
    else {
        anyhow::bail!("this provider keeps no radio stations");
    };
    stations
        .add_radio_station(&draft.to_draft())
        .await
        .context("cannot add the radio station")
}

/// Changes a station the provider keeps.
pub(crate) async fn edit_radio_station(id: &str, draft: StationDraftDto) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let Some(stations) = active
        .catalog
        .features
        .get::<dyn music::features::RadioStations>()
    else {
        anyhow::bail!("this provider keeps no radio stations");
    };
    stations
        .edit_radio_station(id, &draft.to_draft())
        .await
        .context("cannot change the radio station")
}

/// Takes a station out of the provider's own list.
pub(crate) async fn remove_radio_station(id: &str) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let Some(stations) = active
        .catalog
        .features
        .get::<dyn music::features::RadioStations>()
    else {
        anyhow::bail!("this provider keeps no radio stations");
    };
    stations
        .remove_radio_station(id)
        .await
        .context("cannot remove the radio station")
}

/// Reads the stations of a list another player wrote.
///
/// The list is an `.m3u` or a `.pls` file, and the parser is the one the desktop reads those
/// with, so a list written for another player lists the same stations here.
pub(crate) fn station_list(text: &str) -> Result<Vec<StationDraftDto>> {
    Ok(music::stations::read_list(text)
        .into_iter()
        .map(|draft| StationDraftDto {
            name: draft.name,
            address: draft.address,
            homepage: draft.homepage,
            cover: draft.cover,
        })
        .collect())
}

/// Reads one playlist's smart rules.
///
/// The rules come from the provider's own capability, so a provider that keeps no smart
/// playlists is never asked for them.
pub(crate) async fn smart_playlist(playlist_id: &str) -> Result<SmartPlaylistDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let smart = smart_playlists()?;
    let playlist = smart
        .smart_playlist(playlist_id)
        .await
        .context("cannot read the playlist's rules")?;
    Ok(smart_playlist_to_dto(playlist))
}

/// Creates a smart playlist from the rules the app wrote.
pub(crate) async fn create_smart_playlist(name: &str, edit: SmartRulesDto) -> Result<String> {
    let _session = crate::runtime::provider_read_guard().await?;
    let smart = smart_playlists()?;
    let rules = rules_from_dto(&edit)?;
    smart
        .create_smart_playlist(name, &rules)
        .await
        .context("cannot create the smart playlist")
}

/// Saves the fields of an owned smart playlist.
///
/// The rules are written onto the ones the provider has now, so a part of the tree the app
/// cannot show is kept rather than lost.
pub(crate) async fn update_smart_playlist(
    playlist_id: &str,
    update: SmartPlaylistUpdateDto,
) -> Result<SmartPlaylistDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let smart = smart_playlists()?;
    let mut fields = music::SmartPlaylistUpdate {
        name: update.name,
        comment: update.comment,
        public: update.public,
        ..Default::default()
    };
    if let Some(edit) = update.rules {
        let current = smart
            .smart_playlist(playlist_id)
            .await
            .context("cannot read the playlist's rules")?;
        let base = current
            .rules
            .unwrap_or_else(|| music::SmartRules::new(music::RuleGroup::All(Vec::new())));
        fields.rules = Some(merge_rules(&base, &edit)?);
    }
    let saved = smart
        .update_smart_playlist(playlist_id, fields)
        .await
        .context("cannot save the smart playlist")?;
    Ok(smart_playlist_to_dto(saved))
}

/// The fields and operators the provider's smart playlists take.
pub(crate) async fn smart_vocabulary() -> Result<RuleVocabularyDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let smart = smart_playlists()?;
    let vocabulary = smart.vocabulary();
    let fields = vocabulary
        .fields
        .iter()
        .map(|field| (*field).to_owned())
        .collect::<Vec<_>>();
    let operators = fields
        .iter()
        .map(|field| {
            let offered = (vocabulary.operators)(field)
                .iter()
                .map(|operator| RuleOperatorDto {
                    wire_name: operator.wire_name().to_owned(),
                    shape: operand_shape(operator.operand_shape()).to_owned(),
                })
                .collect();
            (field.clone(), offered)
        })
        .collect();
    let field_kinds = fields
        .iter()
        .map(|field| {
            (
                field.clone(),
                field_kind_name(music::field_kind(field)).to_owned(),
            )
        })
        .collect();
    let default_operators = if vocabulary.custom_fields {
        let offered = (vocabulary.operators)("");
        let offered = if offered.is_empty() {
            music::Operator::ALL
        } else {
            offered
        };
        offered
            .iter()
            .map(|operator| RuleOperatorDto {
                wire_name: operator.wire_name().to_owned(),
                shape: operand_shape(operator.operand_shape()).to_owned(),
            })
            .collect()
    } else {
        Vec::new()
    };
    Ok(RuleVocabularyDto {
        fields,
        operators,
        default_operators,
        field_kinds,
        converts: vocabulary.converts,
        custom_fields: vocabulary.custom_fields,
    })
}

/// The provider's smart playlists, when it keeps any.
fn smart_playlists() -> Result<Arc<dyn music::features::SmartPlaylists>> {
    let active = crate::runtime::active_session()?;
    let Some(smart) = active
        .catalog
        .features
        .get::<dyn music::features::SmartPlaylists>()
    else {
        anyhow::bail!("this provider keeps no smart playlists");
    };
    Ok(smart)
}

/// A playlist's rules and bookkeeping, without the provider's own model.
fn smart_playlist_to_dto(playlist: music::SmartPlaylist) -> SmartPlaylistDto {
    SmartPlaylistDto {
        id: playlist.id.clone(),
        name: playlist.name.clone(),
        comment: playlist.comment.clone(),
        public: playlist.public,
        owner: playlist.owner.clone(),
        owned: playlist.owned,
        synced: playlist.synced,
        track_count: playlist.track_count,
        rules: playlist.rules.as_ref().map(rules_to_dto),
    }
}

/// The rules of a playlist as the app edits them.
///
/// The conditions of the top group are the ones the app edits; the groups inside it are
/// kept as the provider has them.
fn rules_to_dto(rules: &music::SmartRules) -> SmartRulesDto {
    let wire = rules.to_wire();
    let object = wire.as_object().cloned().unwrap_or_default();
    let (mode, entries) = match object.get("all") {
        Some(serde_json::Value::Array(entries)) => ("all", entries.clone()),
        _ => match object.get("any") {
            Some(serde_json::Value::Array(entries)) => ("any", entries.clone()),
            _ => ("all", Vec::new()),
        },
    };
    let conditions = entries
        .iter()
        .filter(|rule| is_condition(rule))
        .cloned()
        .collect();
    SmartRulesDto {
        mode: mode.to_owned(),
        conditions,
        sort: rules.sort.clone(),
        order: rules.order.clone(),
        limit: rules.limit,
        limit_percent: rules.limit_percent,
        offset: rules.offset,
        refresh_delay: rules.refresh_delay.clone(),
    }
}

/// The rules the app wrote, as the provider reads them.
fn rules_from_dto(edit: &SmartRulesDto) -> Result<music::SmartRules> {
    let mut object = serde_json::Map::new();
    object.insert(group_key(&edit.mode), group_value(edit));
    apply_fields(&mut object, edit);
    music::SmartRules::from_wire(&serde_json::Value::Object(object))
        .map_err(|error| anyhow::anyhow!("the rules are not ready to save: {error}"))
}

/// The rules the app's edit makes of the rules the provider has now.
///
/// The conditions of the top group are the ones the app edits. The groups inside it and the
/// rules the app does not know are kept as the provider has them, so an edit never loses a
/// part of the tree the app cannot show.
fn merge_rules(current: &music::SmartRules, edit: &SmartRulesDto) -> Result<music::SmartRules> {
    let wire = current.to_wire();
    let mut object = wire.as_object().cloned().unwrap_or_default();
    let entries = match object.get("all").or_else(|| object.get("any")) {
        Some(serde_json::Value::Array(entries)) => entries.clone(),
        _ => Vec::new(),
    };
    let mut kept = Vec::new();
    for rule in entries {
        if !is_condition(&rule) {
            kept.push(rule);
        }
    }
    kept.extend(edit.conditions.iter().cloned());
    object.remove("all");
    object.remove("any");
    object.insert(group_key(&edit.mode), serde_json::Value::Array(kept));
    apply_fields(&mut object, edit);
    music::SmartRules::from_wire(&serde_json::Value::Object(object))
        .map_err(|error| anyhow::anyhow!("the rules are not ready to save: {error}"))
}

/// The key the group of a ruleset is written under.
fn group_key(mode: &str) -> String {
    match mode {
        "any" => "any".to_owned(),
        _ => "all".to_owned(),
    }
}

/// The group of a ruleset, as the provider reads it.
fn group_value(edit: &SmartRulesDto) -> serde_json::Value {
    serde_json::Value::Array(edit.conditions.clone())
}

/// The fields of a ruleset the app edits, as the provider reads them.
fn apply_fields(object: &mut serde_json::Map<String, serde_json::Value>, edit: &SmartRulesDto) {
    set_optional(
        object,
        "sort",
        edit.sort
            .as_ref()
            .map(|sort| serde_json::Value::String(sort.clone())),
    );
    set_optional(
        object,
        "order",
        edit.order
            .as_ref()
            .map(|order| serde_json::Value::String(order.clone())),
    );
    set_optional(
        object,
        "limit",
        edit.limit
            .map(|limit| serde_json::Value::Number(limit.into())),
    );
    set_optional(
        object,
        "limitPercent",
        edit.limit_percent
            .map(|share| serde_json::Value::Number(share.into())),
    );
    set_optional(
        object,
        "offset",
        edit.offset
            .map(|offset| serde_json::Value::Number(offset.into())),
    );
    set_optional(
        object,
        "refreshDelay",
        edit.refresh_delay
            .as_ref()
            .map(|delay| serde_json::Value::String(delay.clone())),
    );
}

/// Puts a value in the rules, or takes it out when there is none.
fn set_optional(
    object: &mut serde_json::Map<String, serde_json::Value>,
    key: &str,
    value: Option<serde_json::Value>,
) {
    match value {
        Some(value) => {
            object.insert(key.to_owned(), value);
        }
        None => {
            object.remove(key);
        }
    }
}

/// Whether a rule is a condition on one field, which the app edits.
fn is_condition(rule: &serde_json::Value) -> bool {
    let Some(object) = rule.as_object() else {
        return false;
    };
    if object.len() != 1 {
        return false;
    }
    let (operator, value) = object.iter().next().expect("one entry checked");
    if operator == "all" || operator == "any" {
        return false;
    }
    if !operator_names().contains(&operator.as_str()) {
        return false;
    }
    value.as_object().is_some_and(|fields| fields.len() == 1)
}

/// The operator names the providers write, the ones a condition can hold.
fn operator_names() -> &'static [&'static str] {
    static NAMES: OnceLock<Vec<&'static str>> = OnceLock::new();
    NAMES.get_or_init(|| {
        music::Operator::ALL
            .iter()
            .map(|operator| operator.wire_name())
            .collect()
    })
}

/// The name the app knows the shape of a value by.
fn operand_shape(shape: music::OperandShape) -> &'static str {
    match shape {
        music::OperandShape::Compared => "compared",
        music::OperandShape::Range => "range",
        music::OperandShape::Days => "days",
        music::OperandShape::Playlist => "playlist",
        music::OperandShape::Truth => "truth",
    }
}

/// The name the app knows how a field's value reads by.
fn field_kind_name(kind: music::FieldKind) -> &'static str {
    match kind {
        music::FieldKind::Text => "text",
        music::FieldKind::Number => "number",
        music::FieldKind::Boolean => "boolean",
    }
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

/// Every track the listener reposted on the active provider.
pub(crate) async fn reposted_tracks() -> Result<Vec<String>> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let reposts = active
        .catalog
        .features
        .get::<dyn music::features::Reposts>()
        .context("the provider does not support reposts")?;
    reposts
        .reposted_tracks()
        .await
        .context("cannot read reposted tracks")
}

/// Reposts `track_id` to the listener's followers, or takes the repost back.
pub(crate) async fn set_reposted(track_id: &str, reposted: bool) -> Result<()> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let reposts = active
        .catalog
        .features
        .get::<dyn music::features::Reposts>()
        .context("the provider does not support reposts")?;
    reposts
        .set_reposted(&provider_id(track_id)?, reposted)
        .await
        .context("cannot change the repost")
}

/// Finds every song on the active provider carrying `isrc`.
pub(crate) async fn tracks_by_isrc(isrc: &str) -> Result<Vec<TrackDto>> {
    let code = music::Isrc::read(isrc).context("invalid ISRC code")?;
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let lookup = active
        .catalog
        .features
        .get::<dyn music::features::IsrcLookup>()
        .context("the provider does not support ISRC lookup")?;
    let tracks = lookup
        .by_isrc(&code)
        .await
        .context("cannot look up tracks by ISRC")?;
    Ok(tracks.iter().map(TrackDto::from_track).collect())
}

/// Reads a user's public profile and playlists from the active provider.
pub(crate) async fn user_profile(user_id: &str) -> Result<crate::dto::UserDetailDto> {
    let id = user_id.trim();
    anyhow::ensure!(!id.is_empty(), "user id cannot be empty");
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let detail = active
        .catalog
        .api
        .user(id)
        .await
        .context("cannot read the user profile")?;
    Ok(crate::dto::UserDetailDto::from(&detail))
}

/// Reads recent releases from the listener's followed artists over the last `days` days.
pub(crate) async fn new_releases(
    days: i64,
    appearances: bool,
) -> Result<crate::dto::NewReleasesDto> {
    let days = days.clamp(1, 365);
    let now_days = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|elapsed| elapsed.as_secs() as i64 / 86_400)
        .unwrap_or(0);
    let since =
        date_from_unix_days(now_days - days).context("cannot compute the release cutoff date")?;
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let feature = active
        .catalog
        .features
        .get::<dyn music::features::NewReleases>()
        .context("the provider does not list new releases")?;
    let artist_ids: Vec<String> = active
        .catalog
        .api
        .saved_artists()
        .await
        .context("cannot read followed artists")?
        .into_iter()
        .filter(|artist| !artist.id.is_local() && !artist.id.is_empty())
        .map(|artist| artist.id.as_str().to_owned())
        .collect();
    let answers = feature
        .releases_since(&artist_ids, since, appearances)
        .await
        .context("cannot read new releases")?;
    let mut seen = std::collections::HashSet::new();
    let mut albums = Vec::new();
    for answer in answers {
        let Ok((catalogue, _)) = answer else {
            continue;
        };
        let iter = catalogue.albums.into_iter().chain(
            appearances
                .then_some(catalogue.appears_on)
                .into_iter()
                .flatten(),
        );
        for album in iter {
            let key = album.id.to_string();
            if seen.insert(key) {
                albums.push(album);
            }
        }
    }
    albums.sort_by(|left, right| {
        right
            .release_date
            .cmp(&left.release_date)
            .then_with(|| right.year.cmp(&left.year))
    });
    Ok(crate::dto::NewReleasesDto {
        since: since.to_string(),
        albums: albums
            .iter()
            .map(crate::dto::AlbumSummaryDto::from_album)
            .collect(),
    })
}

fn date_from_unix_days(days: i64) -> Result<jiff::civil::Date> {
    // Howard Hinnant's civil-from-days algorithm in UTC.
    let z = days + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365;
    let mut year = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let day = doy - (153 * mp + 2) / 5 + 1;
    let month = if mp < 10 { mp + 3 } else { mp - 9 };
    if month <= 2 {
        year += 1;
    }
    jiff::civil::Date::new(year as i16, month as i8, day as i8).context("date out of range")
}

/// Parses a shared or deep link from any Android-enabled provider, following one HTTPS short link.
pub(crate) async fn resolve_link(raw: &str) -> Result<Option<crate::dto::ResolvedLinkDto>> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Ok(None);
    }
    if let Some((provider, linked)) = parse_provider_link(trimmed) {
        if linked != music::link::Linked::Short {
            return Ok(Some(link_dto(provider, linked)));
        }
        if let Some(followed) = music::link::follow(trimmed).await {
            if let Some((owner, resolved)) = parse_provider_link(&followed.address)
                && resolved != music::link::Linked::Short
            {
                return Ok(Some(link_dto(owner, resolved)));
            }
            for candidate in music::link::addresses(&followed.page) {
                if let Some((owner, resolved)) = parse_provider_link(candidate)
                    && owner == provider
                    && resolved != music::link::Linked::Short
                {
                    return Ok(Some(link_dto(owner, resolved)));
                }
            }
        }
        return Ok(None);
    }
    Ok(None)
}

fn parse_provider_link(text: &str) -> Option<(&'static str, music::link::Linked)> {
    youtube::read_link(text)
        .map(|linked| ("youtube", linked))
        .or_else(|| tidal::read_link(text).map(|linked| ("tidal", linked)))
        .or_else(|| soundcloud::read_link(text).map(|linked| ("soundcloud", linked)))
        .or_else(|| deezer::read_link(text).map(|linked| ("deezer", linked)))
        .or_else(|| apple::read_link(text).map(|linked| ("apple", linked)))
        .or_else(|| spotify::read_link(text).map(|linked| ("spotify", linked)))
}

fn link_dto(provider: &str, linked: music::link::Linked) -> crate::dto::ResolvedLinkDto {
    let (kind, id) = match linked {
        music::link::Linked::Track(id) => ("track", Some(id)),
        music::link::Linked::Album(id) => ("album", Some(id)),
        music::link::Linked::Artist(id) => ("artist", Some(id)),
        music::link::Linked::Playlist(id) => ("playlist", Some(id)),
        music::link::Linked::User(id) => ("user", Some(id)),
        music::link::Linked::Jam(id) => ("jam", Some(id)),
        music::link::Linked::Short => ("unknown", None),
    };
    crate::dto::ResolvedLinkDto {
        provider: provider.to_owned(),
        kind: kind.to_owned(),
        id,
    }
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

/// The handle of the native Tokio runtime, for the work that runs in the background.
pub(crate) fn handle() -> Result<tokio::runtime::Handle> {
    Ok(runtime()?.handle().clone())
}

#[cfg(test)]
mod tests {
    use std::collections::HashMap;

    use anyhow::Result;
    use async_trait::async_trait;
    use music::{
        Album, AlbumDetail, Artist, ArtistProfile, Credit, MediaKind, Playlist, PlaylistDetail,
        SavedArtist, Track, UserProfile,
    };

    use super::*;
    use crate::dto::{pin_kind_name, pin_outcome_name};

    /// A provider whose saved library and whose whole catalogue answer differently, so the test
    /// can tell which one the library read asked for.
    struct TwoLibraries;

    /// One song named after the call that answered it.
    fn named(name: &str) -> Track {
        Track {
            name: name.to_owned(),
            playable: true,
            ..Track::default()
        }
    }

    #[async_trait]
    impl music::MusicApi for TwoLibraries {
        fn share_url(&self, _kind: MediaKind, _id: &str) -> Option<String> {
            None
        }

        async fn profile(&self) -> Result<UserProfile> {
            Ok(UserProfile::default())
        }

        async fn artist(&self, _artist_id: &str) -> Result<Artist> {
            Ok(Artist::default())
        }

        async fn artist_profile(&self, _artist_id: &str) -> Result<ArtistProfile> {
            Ok(ArtistProfile::default())
        }

        async fn artist_images(&self, _ids: Vec<String>) -> Result<HashMap<String, String>> {
            Ok(HashMap::new())
        }

        async fn saved_tracks(&self) -> Result<Vec<Track>> {
            Ok(vec![named("kept")])
        }

        async fn all_tracks(&self) -> Result<Vec<Track>> {
            Ok(vec![named("whole")])
        }

        async fn set_track_saved(&self, _track_id: &str, _saved: bool) -> Result<()> {
            Ok(())
        }

        async fn track(&self, _track_id: &str) -> Result<Track> {
            Ok(Track::default())
        }

        async fn credits(&self, _track_id: &str) -> Result<Vec<Credit>> {
            Ok(Vec::new())
        }

        async fn playlists(&self) -> Result<Vec<Playlist>> {
            Ok(vec![Playlist {
                name: "lists".to_owned(),
                ..Playlist::default()
            }])
        }

        async fn create_playlist(&self, _name: &str) -> Result<String> {
            Ok(String::new())
        }

        async fn rename_playlist(&self, _playlist_id: &str, _name: &str) -> Result<()> {
            Ok(())
        }

        async fn delete_playlist(&self, _playlist_id: &str) -> Result<()> {
            Ok(())
        }

        async fn remove_playlist_from_library(&self, _playlist_id: &str) -> Result<()> {
            Ok(())
        }

        async fn add_playlist_to_library(&self, _playlist_id: &str) -> Result<()> {
            Ok(())
        }

        async fn add_track_to_playlist(&self, _playlist_id: &str, _track_id: &str) -> Result<()> {
            Ok(())
        }

        async fn remove_track_from_playlist(
            &self,
            _playlist_id: &str,
            _track_id: &str,
        ) -> Result<()> {
            Ok(())
        }

        async fn saved_albums(&self) -> Result<Vec<Album>> {
            Ok(vec![Album {
                name: "kept releases".to_owned(),
                ..Album::default()
            }])
        }

        async fn all_albums(&self) -> Result<Vec<Album>> {
            Ok(vec![Album {
                name: "every release".to_owned(),
                ..Album::default()
            }])
        }

        async fn set_album_saved(&self, _album_id: &str, _saved: bool) -> Result<()> {
            Ok(())
        }

        async fn saved_artists(&self) -> Result<Vec<SavedArtist>> {
            Ok(vec![SavedArtist {
                name: "kept artists".to_owned(),
                ..SavedArtist::default()
            }])
        }

        async fn all_artists(&self) -> Result<Vec<SavedArtist>> {
            Ok(vec![SavedArtist {
                name: "every artist".to_owned(),
                ..SavedArtist::default()
            }])
        }

        async fn set_artist_saved(&self, _artist_id: &str, _saved: bool) -> Result<()> {
            Ok(())
        }

        async fn album(&self, _album_id: &str) -> Result<AlbumDetail> {
            Ok(AlbumDetail::default())
        }

        async fn album_tracks(&self, _album_id: &str) -> Result<Vec<Track>> {
            Ok(Vec::new())
        }

        async fn playlist(&self, _playlist_id: &str) -> Result<PlaylistDetail> {
            Ok(PlaylistDetail::default())
        }

        async fn playlist_tracks(&self, _playlist_id: &str) -> Result<Vec<Track>> {
            Ok(Vec::new())
        }

        async fn playlist_covers(&self, _playlist_id: &str, _wanted: usize) -> Result<Vec<String>> {
            Ok(Vec::new())
        }

        async fn search(&self, _query: &str) -> Result<Vec<Track>> {
            Ok(Vec::new())
        }
    }

    #[tokio::test]
    async fn a_saved_library_answers_the_songs_the_listener_kept() {
        let api: Arc<dyn music::MusicApi> = Arc::new(TwoLibraries);

        let rows = read_library(&api, music::Shape::Saved).await.unwrap();

        assert_eq!(rows.tracks[0].name, "kept");
        assert_eq!(rows.albums[0].name, "kept releases");
        assert_eq!(rows.artists[0].name, "kept artists");
        assert_eq!(rows.playlists[0].name, "lists");
    }

    #[tokio::test]
    async fn a_fixed_catalogue_answers_everything_the_provider_serves() {
        let api: Arc<dyn music::MusicApi> = Arc::new(TwoLibraries);

        let rows = read_library(&api, music::Shape::Catalog(music::Catalog::Fixed))
            .await
            .unwrap();

        assert_eq!(rows.tracks[0].name, "whole");
        assert_eq!(rows.albums[0].name, "every release");
        assert_eq!(rows.artists[0].name, "every artist");
    }

    #[tokio::test]
    async fn an_editable_catalogue_answers_everything_the_provider_serves() {
        let api: Arc<dyn music::MusicApi> = Arc::new(TwoLibraries);

        let rows = read_library(&api, music::Shape::Catalog(music::Catalog::Editable))
            .await
            .unwrap();

        assert_eq!(rows.tracks[0].name, "whole");
    }

    /// A provider that marks the sections of a song that are not music.
    struct MarksSections;

    #[async_trait]
    impl music::features::SkipSegments for MarksSections {
        async fn skip_segments(&self, _track_id: &str) -> Result<Vec<music::SkipSegment>> {
            Ok(vec![music::SkipSegment {
                start: std::time::Duration::from_millis(1_500),
                end: std::time::Duration::from_millis(4_000),
                recording: std::time::Duration::from_millis(180_000),
            }])
        }
    }

    #[tokio::test]
    async fn a_provider_that_marks_no_sections_answers_with_an_empty_list() {
        let features = music::Features::default();

        let segments = read_skip_segments(&features, "track-1").await.unwrap();

        assert!(segments.is_empty());
    }

    #[tokio::test]
    async fn the_sections_of_a_song_are_given_in_milliseconds() {
        let features = music::Features::default()
            .with::<dyn music::features::SkipSegments>(Arc::new(MarksSections));

        let segments = read_skip_segments(&features, "track-1").await.unwrap();

        assert_eq!(segments.len(), 1);
        assert_eq!(segments[0].start_ms, 1_500);
        assert_eq!(segments[0].end_ms, 4_000);
        assert_eq!(segments[0].recording_ms, 180_000);
    }

    /// A provider that keeps the comments listeners left on a song.
    struct KeepsComments;

    #[async_trait]
    impl music::features::Comments for KeepsComments {
        async fn comments(&self, _track: &Track) -> Result<music::Pages<music::Comment>> {
            Ok(music::whole(vec![music::Comment {
                id: "comment-1".to_owned(),
                author: music::Contributor {
                    id: "listener-1".to_owned(),
                    name: "A Listener".to_owned(),
                    avatar: None,
                },
                body: "The chorus gets me every time".to_owned(),
                at: Some(std::time::Duration::from_secs(42)),
                likes: Some(3),
                ..music::Comment::default()
            }]))
        }
    }

    #[tokio::test]
    async fn a_provider_that_keeps_no_comments_answers_with_an_empty_list() {
        let api: Arc<dyn music::MusicApi> = Arc::new(TwoLibraries);
        let features = music::Features::default();

        let comments = read_comments(&features, &api, "track-1").await.unwrap();

        assert!(comments.comments.is_empty());
        assert!(!comments.supported);
    }

    #[tokio::test]
    async fn the_comments_of_a_song_come_with_who_wrote_them_and_where() {
        let api: Arc<dyn music::MusicApi> = Arc::new(TwoLibraries);
        let features = music::Features::default()
            .with::<dyn music::features::Comments>(Arc::new(KeepsComments));

        let comments = read_comments(&features, &api, "track-1").await.unwrap();

        assert!(comments.supported);
        assert_eq!(comments.comments.len(), 1);
        let comment = &comments.comments[0];
        assert_eq!(comment.author_name, "A Listener");
        assert_eq!(comment.author_id.as_deref(), Some("listener-1"));
        assert_eq!(comment.body, "The chorus gets me every time");
        assert_eq!(comment.at_ms, Some(42_000));
        assert_eq!(comment.likes, Some(3));
    }

    /// A provider that lets the listener like a comment.
    struct LikesComments {
        /// The comment the listener liked last, with what the listener asked for.
        liked: std::sync::Mutex<Option<(String, bool)>>,
    }

    #[async_trait]
    impl music::features::CommentLikes for LikesComments {
        async fn set_comment_liked(
            &self,
            _track_id: &str,
            comment_id: &str,
            liked: bool,
        ) -> Result<()> {
            if let Ok(mut held) = self.liked.lock() {
                *held = Some((comment_id.to_owned(), liked));
            }
            Ok(())
        }
    }

    /// A provider that lets the listener write and delete comments.
    struct WritesComments {
        /// The comment the listener wrote last.
        written: std::sync::Mutex<Option<music::Comment>>,
        /// The comment the listener deleted last.
        deleted: std::sync::Mutex<Option<String>>,
    }

    #[async_trait]
    impl music::features::CommentWriting for WritesComments {
        async fn post_comment(
            &self,
            track_id: &str,
            body: &str,
            at: std::time::Duration,
            reply_to: Option<&music::Comment>,
        ) -> Result<music::Comment> {
            let comment = music::Comment {
                id: "comment-new".to_owned(),
                body: body.to_owned(),
                at: Some(at),
                parent: reply_to
                    .map(|parent| parent.parent.clone().unwrap_or_else(|| parent.id.clone())),
                ..music::Comment::default()
            };
            if let Ok(mut held) = self.written.lock() {
                *held = Some(comment.clone());
            }
            let _ = track_id;
            Ok(comment)
        }

        async fn delete_comment(&self, _track_id: &str, comment_id: &str) -> Result<()> {
            if let Ok(mut held) = self.deleted.lock() {
                *held = Some(comment_id.to_owned());
            }
            Ok(())
        }
    }

    #[tokio::test]
    async fn a_provider_that_keeps_no_comments_cannot_be_asked_to_like_one() {
        let features = music::Features::default();

        let error = like_comment(&features, "track-1", "comment-1", true)
            .await
            .unwrap_err();

        assert_eq!(error.to_string(), "the provider cannot like comments");
    }

    #[tokio::test]
    async fn liking_a_comment_asks_the_provider_for_that_comment() {
        let likes = Arc::new(LikesComments {
            liked: std::sync::Mutex::new(None),
        });
        let features =
            music::Features::default().with::<dyn music::features::CommentLikes>(likes.clone());

        like_comment(&features, "track-1", "comment-1", true)
            .await
            .unwrap();

        let held = likes.liked.lock().unwrap().clone();
        assert_eq!(held, Some(("comment-1".to_owned(), true)));
    }

    #[tokio::test]
    async fn a_file_of_the_listener_s_own_music_is_no_provider_s_song() {
        let features = music::Features::default().with::<dyn music::features::CommentLikes>(
            Arc::new(LikesComments {
                liked: std::sync::Mutex::new(None),
            }),
        );

        let error = like_comment(&features, "local:content://song/1", "comment-1", true)
            .await
            .unwrap_err();

        assert_eq!(error.to_string(), "the song is no provider's song");
    }

    #[tokio::test]
    async fn a_written_comment_comes_back_as_the_song_now_lists_it() {
        let writes = Arc::new(WritesComments {
            written: std::sync::Mutex::new(None),
            deleted: std::sync::Mutex::new(None),
        });
        let features =
            music::Features::default().with::<dyn music::features::CommentWriting>(writes.clone());
        let post = crate::dto::CommentPostDto {
            body: "  What a song  ".to_owned(),
            at_ms: Some(42_000),
            parent: None,
        };

        let comment = write_comment(&features, "track-1", &post).await.unwrap();

        assert_eq!(comment.id, "comment-new");
        assert_eq!(comment.body, "What a song");
        assert_eq!(comment.at_ms, Some(42_000));
        let held = writes.written.lock().unwrap().clone().unwrap();
        assert_eq!(held.at, Some(std::time::Duration::from_secs(42)));
    }

    #[tokio::test]
    async fn an_answer_carries_the_comment_it_answers() {
        let writes = Arc::new(WritesComments {
            written: std::sync::Mutex::new(None),
            deleted: std::sync::Mutex::new(None),
        });
        let features =
            music::Features::default().with::<dyn music::features::CommentWriting>(writes.clone());
        let post = crate::dto::CommentPostDto {
            body: "I agree".to_owned(),
            at_ms: None,
            parent: Some(crate::dto::CommentParentDto {
                id: "comment-1".to_owned(),
                at_ms: Some(42_000),
                parent: None,
                mention: Some("@listener".to_owned()),
            }),
        };

        let comment = write_comment(&features, "track-1", &post).await.unwrap();

        assert_eq!(comment.parent.as_deref(), Some("comment-1"));
    }

    #[tokio::test]
    async fn a_comment_with_nothing_to_say_is_refused() {
        let features = music::Features::default().with::<dyn music::features::CommentWriting>(
            Arc::new(WritesComments {
                written: std::sync::Mutex::new(None),
                deleted: std::sync::Mutex::new(None),
            }),
        );
        let post = crate::dto::CommentPostDto {
            body: "   ".to_owned(),
            at_ms: None,
            parent: None,
        };

        let error = write_comment(&features, "track-1", &post)
            .await
            .unwrap_err();

        assert_eq!(error.to_string(), "a comment needs something to say");
    }

    #[tokio::test]
    async fn deleting_a_comment_asks_the_provider_for_that_comment() {
        let writes = Arc::new(WritesComments {
            written: std::sync::Mutex::new(None),
            deleted: std::sync::Mutex::new(None),
        });
        let features =
            music::Features::default().with::<dyn music::features::CommentWriting>(writes.clone());

        remove_comment(&features, "track-1", "comment-1")
            .await
            .unwrap();

        let held = writes.deleted.lock().unwrap().clone();
        assert_eq!(held, Some("comment-1".to_owned()));
    }

    /// A playlist and a folder are told apart by the kind the app names them with.
    #[test]
    fn the_kind_says_whether_a_playlist_or_a_folder_moves() {
        let playlist = filed_entry("playlist", "playlist-1").unwrap();
        let folder = filed_entry("folder", "folder-1").unwrap();

        assert_eq!(playlist.id().as_str(), "playlist-1");
        assert_eq!(folder.id().as_str(), "folder-1");
    }

    /// Something that does not sit in a playlist folder is refused by name.
    #[test]
    fn something_that_does_not_sit_in_a_folder_is_refused_by_name() {
        let error = filed_entry("song", "track-1").unwrap_err();

        assert_eq!(
            error.to_string(),
            "song is not something that sits in a playlist folder"
        );
    }

    /// The kind says what a provider is asked to pin.
    #[test]
    fn the_kind_says_what_a_provider_is_asked_to_pin() {
        assert_eq!(
            pin_kind("playlist").unwrap(),
            music::PinTargetKind::Playlist
        );
        assert_eq!(pin_kind("album").unwrap(), music::PinTargetKind::Album);
        assert_eq!(pin_kind("artist").unwrap(), music::PinTargetKind::Artist);
        assert_eq!(
            pin_kind("liked_songs").unwrap(),
            music::PinTargetKind::LikedSongs
        );
    }

    /// Something a provider cannot pin is refused by name.
    #[test]
    fn something_a_provider_cannot_pin_is_refused_by_name() {
        let error = pin_kind("song").unwrap_err();

        assert_eq!(error.to_string(), "song is not something a provider pins");
    }

    /// Every answer a provider gives to a pin change has a name the app knows.
    #[test]
    fn every_answer_to_a_pin_change_has_a_name() {
        assert_eq!(pin_outcome_name(music::PinOutcome::Updated), "updated");
        assert_eq!(pin_outcome_name(music::PinOutcome::Accepted), "accepted");
        assert_eq!(
            pin_outcome_name(music::PinOutcome::LimitReached),
            "limit_reached"
        );
        assert_eq!(pin_outcome_name(music::PinOutcome::Outside), "outside");
    }

    /// Every kind a provider pins has a name the app knows.
    #[test]
    fn every_kind_a_provider_pins_has_a_name() {
        assert_eq!(pin_kind_name(music::PinTargetKind::Playlist), "playlist");
        assert_eq!(pin_kind_name(music::PinTargetKind::Album), "album");
        assert_eq!(pin_kind_name(music::PinTargetKind::Artist), "artist");
        assert_eq!(
            pin_kind_name(music::PinTargetKind::LikedSongs),
            "liked_songs"
        );
        assert_eq!(pin_kind_name(music::PinTargetKind::Audiobook), "audiobook");
        assert_eq!(pin_kind_name(music::PinTargetKind::Show), "show");
        assert_eq!(pin_kind_name(music::PinTargetKind::Folder), "folder");
    }

    /// A feed that carries an empty page first and the whole page last, as YouTube's guest
    /// session does.
    fn feed_with_a_lot_after_the_empty_one(lots: Vec<music::HomeFeed>) -> music::Feed {
        let (sink, feed) = tokio::sync::mpsc::channel(lots.len().max(1));
        for lot in lots {
            sink.try_send(Ok(lot)).unwrap();
        }
        feed
    }

    /// A page with one shelf in it, so the test can tell which lot was kept.
    fn page_with_a_shelf() -> music::HomeFeed {
        music::HomeFeed {
            sections: vec![music::GenreSection {
                title: "Shelf".to_owned(),
                items: vec![music::GenreItem::Track(named("song"))],
                more: None,
            }],
            ..music::HomeFeed::default()
        }
    }

    /// The home page is the last lot of the feed, not the first.
    ///
    /// A provider that opens its page with the shelves a signed-in listener has leaves the
    /// first lot of a guest's feed empty and fills the page only at the end, so a reader that
    /// stopped at the first lot would show nothing at all.
    #[tokio::test]
    async fn the_home_page_is_the_last_lot_of_the_feed() {
        let mut feed = feed_with_a_lot_after_the_empty_one(vec![
            music::HomeFeed::default(),
            page_with_a_shelf(),
        ]);

        let home = settled_home(&mut feed).await.unwrap();

        assert_eq!(home.sections.len(), 1);
        assert_eq!(home.sections[0].title, "Shelf");
    }

    /// A feed that ends without a page is refused by name.
    #[tokio::test]
    async fn a_home_feed_that_ends_without_a_page_is_refused_by_name() {
        let mut feed = feed_with_a_lot_after_the_empty_one(vec![]);

        let error = settled_home(&mut feed).await.unwrap_err();

        assert_eq!(
            error.to_string(),
            "the provider ended its home feed before sending a page"
        );
    }

    /// A station plays from the address it names, so the player needs no provider to answer.
    #[test]
    fn a_station_plays_from_the_address_it_names() {
        let scope = crate::dto::ProviderScopeDto {
            provider: "youtube".to_owned(),
            account: "guest".to_owned(),
            profile: String::new(),
        };

        let source = stream_source_of(
            scope,
            "station:https://example.com/stream.mp3",
            "https://example.com/stream.mp3".to_owned(),
        );

        match source {
            StreamSourceDto::Http {
                url,
                track_id,
                duration_ms,
                ..
            } => {
                assert_eq!(url, "https://example.com/stream.mp3");
                assert_eq!(track_id, "station:https://example.com/stream.mp3");
                assert_eq!(duration_ms, None);
            }
            other => panic!("a station plays over http, not over {other:?}"),
        }
    }

    /// A station that names a media playlist is handed to the player as it is, since the player
    /// reads those itself.
    #[test]
    fn a_station_that_names_a_media_playlist_is_handed_over_as_it_is() {
        let scope = crate::dto::ProviderScopeDto {
            provider: "youtube".to_owned(),
            account: "guest".to_owned(),
            profile: String::new(),
        };

        let source = playlist_source_of(
            scope,
            "station:https://example.com/stream.m3u8",
            "https://example.com/stream.m3u8".to_owned(),
        );

        match source {
            StreamSourceDto::Hls { url, .. } => {
                assert_eq!(url, "https://example.com/stream.m3u8");
            }
            other => panic!("a media playlist is played as hls, not as {other:?}"),
        }
    }

    /// A list another player wrote names the stations it holds, and the desktop reads the same
    /// list the same way.
    #[test]
    fn a_list_another_player_wrote_names_the_stations_it_holds() {
        let list = "[playlist]\nFile1=https://example.com/stream.mp3\nTitle1=Example\n";

        let stations = station_list(list).unwrap();

        assert_eq!(stations.len(), 1);
        assert_eq!(stations[0].name, "Example");
        assert_eq!(stations[0].address, "https://example.com/stream.mp3");
    }

    /// A list that holds no station names none, so the app says so rather than adding nothing.
    #[test]
    fn a_list_that_holds_no_station_names_none() {
        assert!(station_list("").unwrap().is_empty());
        assert!(station_list("not a list of stations").unwrap().is_empty());
    }

    /// An address that names a listing is read as one, whatever the station calls it.
    #[test]
    fn an_address_naming_a_listing_is_read_as_one() {
        assert!(names_a_listing("/radio/list.pls"));
        assert!(names_a_listing("/radio/list.m3u"));
        assert!(names_a_listing("/radio/list.m3u8"));
        assert!(!names_a_listing("/radio/stream.mp3"));
    }

    /// The conditions of the top group are the ones the app edits, and the groups inside it
    /// are not.
    #[test]
    fn the_conditions_of_the_top_group_are_the_ones_the_app_edits() {
        let rules = music::SmartRules::from_wire(&serde_json::json!({
            "all": [
                { "contains": { "title": "love" } },
                { "any": [{ "gt": { "year": 2000 } }] }
            ],
            "sort": "title"
        }))
        .unwrap();

        let edit = rules_to_dto(&rules);

        assert_eq!(edit.mode, "all");
        assert_eq!(edit.conditions.len(), 1);
        assert_eq!(edit.conditions[0]["contains"]["title"], "love");
        assert_eq!(edit.sort.as_deref(), Some("title"));
    }

    /// A save keeps the groups the app cannot show, so an edit never loses part of the tree.
    #[test]
    fn a_save_keeps_the_groups_the_app_cannot_show() {
        let current = music::SmartRules::from_wire(&serde_json::json!({
            "all": [
                { "contains": { "title": "old" } },
                { "any": [{ "gt": { "year": 2000 } }] }
            ]
        }))
        .unwrap();
        let edit = SmartRulesDto {
            mode: "any".to_owned(),
            conditions: vec![serde_json::json!({ "contains": { "title": "new" } })],
            ..SmartRulesDto::default()
        };

        let merged = merge_rules(&current, &edit).unwrap();
        let wire = merged.to_wire();

        assert_eq!(wire["any"].as_array().unwrap().len(), 2);
        assert_eq!(wire["any"][0]["any"][0]["gt"]["year"], 2000);
        assert_eq!(wire["any"][1]["contains"]["title"], "new");
    }

    /// A rule the app does not know is kept as it came, rather than dropped by a save.
    #[test]
    fn a_rule_the_app_does_not_know_is_kept() {
        let current = music::SmartRules::from_wire(&serde_json::json!({
            "all": [{ "singsAbout": { "artist": "birds" } }]
        }))
        .unwrap();
        let edit = SmartRulesDto {
            mode: "all".to_owned(),
            conditions: vec![serde_json::json!({ "contains": { "title": "new" } })],
            ..SmartRulesDto::default()
        };

        let merged = merge_rules(&current, &edit).unwrap();
        let wire = merged.to_wire();

        assert_eq!(wire["all"][0]["singsAbout"]["artist"], "birds");
        assert_eq!(wire["all"][1]["contains"]["title"], "new");
    }

    /// The rules the app wrote are the rules the provider reads, in either group.
    #[test]
    fn the_rules_the_app_wrote_are_the_rules_the_provider_reads() {
        let edit = SmartRulesDto {
            mode: "any".to_owned(),
            conditions: vec![serde_json::json!({ "is": { "title": "love" } })],
            sort: Some("title".to_owned()),
            limit: Some(10),
            ..SmartRulesDto::default()
        };

        let rules = rules_from_dto(&edit).unwrap();
        let wire = rules.to_wire();

        assert_eq!(wire["any"][0]["is"]["title"], "love");
        assert_eq!(wire["sort"], "title");
        assert_eq!(wire["limit"], 10);
    }

    /// A song with no artist has nothing to look a cover up by.
    #[test]
    fn a_song_with_nothing_to_search_by_has_no_cover() {
        let query = crate::dto::CoverQueryDto {
            artists: Vec::new(),
            album: "Abbey Road".to_owned(),
            title: "Come Together".to_owned(),
        };

        let cover = block_on(find_public_cover(&query)).unwrap();

        assert_eq!(cover.url, None);
    }

    /// A picture the app cannot read is refused rather than uploaded.
    #[test]
    fn a_picture_that_is_not_there_is_not_uploaded() {
        let missing = std::env::temp_dir().join("sonora-android-no-such-cover.jpg");
        let path = missing.to_string_lossy().into_owned();

        let error = block_on(upload_public_cover(&path, "")).unwrap_err();

        assert!(
            error.to_string().contains("cover"),
            "the failure names the cover: {error:#}"
        );
    }

    #[test]
    fn provider_links_resolve_without_network() {
        let yt = parse_provider_link("https://music.youtube.com/watch?v=dQw4w9WgXcQ").unwrap();
        assert_eq!(yt.0, "youtube");
        assert_eq!(yt.1, music::link::Linked::Track("dQw4w9WgXcQ".to_owned()));

        let tidal = parse_provider_link("https://tidal.com/browse/album/12345").unwrap();
        assert_eq!(tidal.0, "tidal");
        assert_eq!(tidal.1, music::link::Linked::Album("12345".to_owned()));

        let deezer = parse_provider_link("https://www.deezer.com/en/track/987654").unwrap();
        assert_eq!(deezer.0, "deezer");
        assert_eq!(deezer.1, music::link::Linked::Track("987654".to_owned()));

        assert!(parse_provider_link("https://example.test/nothing").is_none());
    }

    #[test]
    fn invalid_isrc_is_refused() {
        let error = block_on(tracks_by_isrc("not-an-isrc")).unwrap_err();
        assert!(error.to_string().contains("ISRC"));
    }
}
