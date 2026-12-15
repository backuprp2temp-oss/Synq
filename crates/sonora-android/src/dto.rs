use std::collections::BTreeMap;

use music::{
    Album, Artist, CapabilityDescriptor, GenreItem, HomeFeed, ItemId, Playlist, ReleaseType, Track,
};
use serde::{Deserialize, Serialize};

/// The value returned after the native client has been initialized.
#[derive(Debug, Serialize)]
pub(crate) struct InitializeDto {
    pub ready: bool,
    pub session: Option<SessionDto>,
}

/// The provider and account that own the active session's provider-native ids.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct ProviderScopeDto {
    pub provider: String,
    pub account: String,
    pub profile: String,
}

/// The listener profile reported by the active provider.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct ProfileDto {
    pub id: String,
    pub display_name: String,
    pub avatar: Option<String>,
}

/// The provider session currently selected in the native runtime.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct SessionDto {
    pub scope: ProviderScopeDto,
    pub profile: ProfileDto,
    pub authenticated: bool,
    pub shape: String,
    #[serde(flatten)]
    pub capabilities: CapabilityDescriptor,
}

/// One YouTube profile available in a browser cookie session.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct YouTubeAccountDto {
    pub id: String,
    pub name: String,
    pub detail: Option<String>,
    pub authuser: usize,
    pub page_id: Option<String>,
}

impl From<&youtube::YouTubeAccount> for YouTubeAccountDto {
    fn from(account: &youtube::YouTubeAccount) -> Self {
        let choice = account.choice();
        Self {
            id: choice.id,
            name: choice.name,
            detail: choice.detail,
            authuser: account.index,
            page_id: account.page_id().map(str::to_owned),
        }
    }
}

/// The YouTube profiles available in one browser cookie session.
#[derive(Debug, Serialize)]
pub(crate) struct YouTubeAccountsDto {
    pub accounts: Vec<YouTubeAccountDto>,
}

/// The signed-in YouTube session and the profile selected for it.
#[derive(Debug, Serialize)]
pub(crate) struct YouTubeSignInDto {
    pub session: SessionDto,
    pub account: YouTubeAccountDto,
}

/// Every kind of result found by a search.
#[derive(Debug, Serialize)]
pub(crate) struct SearchDto {
    pub tracks: Vec<TrackDto>,
    pub albums: Vec<AlbumSummaryDto>,
    pub artists: Vec<ArtistSummaryDto>,
    pub playlists: Vec<PlaylistSummaryDto>,
}

/// The guest session's home page.
#[derive(Debug, Serialize)]
pub(crate) struct HomeDto {
    pub listen_again: Vec<HomeItemDto>,
    pub quick_picks: Vec<TrackDto>,
    pub sections: Vec<HomeSectionDto>,
}

/// A playlist and its tracks.
#[derive(Debug, Serialize)]
pub(crate) struct PlaylistDto {
    pub playlist: PlaylistSummaryDto,
    pub tracks: Vec<TrackDto>,
}

/// The order the listener chose for one playlist's songs.
///
/// `seen` holds every song the playlist held before the move, in order, and `wanted` the
/// same songs in the order the listener left them. A provider whose playlist changed since
/// it was seen refuses the move rather than land a song somewhere else.
#[derive(Debug, Deserialize)]
pub(crate) struct PlaylistOrderRequest {
    pub playlist_id: String,
    #[serde(default)]
    pub seen: Vec<String>,
    #[serde(default)]
    pub wanted: Vec<String>,
}

/// The selected provider's saved library.
#[derive(Debug, Serialize)]
pub(crate) struct LibraryDto {
    pub tracks: Vec<TrackDto>,
    pub albums: Vec<AlbumSummaryDto>,
    pub artists: Vec<ArtistSummaryDto>,
    pub playlists: Vec<PlaylistSummaryDto>,
}

/// One browse category.
#[derive(Debug, Serialize)]
pub(crate) struct GenreDto {
    pub id: String,
    pub name: String,
    pub cover: Option<String>,
}

/// A browse category and the shelves it holds.
#[derive(Debug, Serialize)]
pub(crate) struct GenreDetailDto {
    pub id: String,
    pub name: String,
    pub cover: Option<String>,
    pub featured: Vec<HomeItemDto>,
    pub sections: Vec<HomeSectionDto>,
}

/// An album and its tracks.
#[derive(Debug, Serialize)]
pub(crate) struct AlbumDto {
    pub album: AlbumSummaryDto,
    pub tracks: Vec<TrackDto>,
}

/// An artist page.
#[derive(Debug, Serialize)]
pub(crate) struct ArtistDto {
    pub id: String,
    pub name: String,
    pub cover_large: Option<String>,
    pub banner: Option<String>,
    pub biography: Option<String>,
    pub top_tracks: Vec<TrackDto>,
    pub albums: Vec<AlbumSummaryDto>,
}

/// A playable source for the Android media player.
///
/// The tag lets the Android side select a source adapter without adding
/// provider-specific fields to the bridge. The source id is an opaque live
/// handle; Android binds it to its local session epoch after validation.
/// Signed URLs and headers never become durable identifiers.
#[derive(Debug, Serialize)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub(crate) enum StreamSourceDto {
    /// A direct HTTP media resource.
    Http {
        scope: ProviderScopeDto,
        source_id: String,
        track_id: String,
        url: String,
        headers: BTreeMap<String, String>,
        duration_ms: Option<u64>,
        mime_type: Option<String>,
        codec: String,
        bitrate: u32,
    },
}

/// A song as the Android app sees it.
#[derive(Debug, Serialize)]
pub(crate) struct TrackDto {
    pub id: Option<String>,
    pub title: String,
    pub artists: Vec<String>,
    pub artist_refs: Vec<ArtistRefDto>,
    pub album: String,
    pub album_id: Option<String>,
    pub artwork: Option<String>,
    pub duration_ms: u64,
    pub playable: bool,
}

/// A credited artist and the page that identifies them.
#[derive(Debug, Serialize)]
pub(crate) struct ArtistRefDto {
    pub id: Option<String>,
    pub name: String,
    pub is_channel: bool,
}

/// A release as the Android app sees it.
#[derive(Debug, Serialize)]
pub(crate) struct AlbumSummaryDto {
    pub id: String,
    pub title: String,
    pub artists: Vec<String>,
    pub artist_refs: Vec<ArtistRefDto>,
    pub artwork: Option<String>,
    pub artwork_large: Option<String>,
    pub release_year: i32,
    pub release_type: String,
    pub track_count: u32,
}

/// A playlist as the Android app sees it.
#[derive(Debug, Serialize)]
pub(crate) struct PlaylistSummaryDto {
    pub id: String,
    pub title: String,
    pub owner: String,
    pub owner_id: String,
    pub artwork: Option<String>,
    pub track_count: u32,
    pub owned: bool,
    pub collaborative: bool,
    pub is_public: bool,
}

/// An artist as one item in a home shelf.
#[derive(Debug, Serialize)]
pub(crate) struct ArtistSummaryDto {
    pub id: String,
    pub title: String,
    pub artwork: Option<String>,
}

/// One item in a home shelf, which may be a song, release, playlist or artist.
#[derive(Debug, Serialize)]
#[serde(tag = "kind", rename_all = "lowercase")]
pub(crate) enum HomeItemDto {
    Track { track: TrackDto },
    Album { album: AlbumSummaryDto },
    Playlist { playlist: PlaylistSummaryDto },
    Artist { artist: ArtistSummaryDto },
    Genre { id: String, title: String },
}

/// A titled shelf on the home page.
#[derive(Debug, Serialize)]
pub(crate) struct HomeSectionDto {
    pub title: String,
    pub items: Vec<HomeItemDto>,
}

impl TrackDto {
    /// Converts a provider track without exposing any of the provider's Rust model.
    pub(crate) fn from_track(track: &Track) -> Self {
        let artists = if track.artist_refs.is_empty() {
            (!track.artists.is_empty())
                .then(|| track.artists.to_string())
                .into_iter()
                .collect()
        } else {
            track
                .artist_refs
                .iter()
                .map(|artist| artist.name.clone())
                .collect()
        };
        Self {
            id: track.id.as_ref().map(ToString::to_string),
            title: track.name.clone(),
            artists,
            artist_refs: track
                .artist_refs
                .iter()
                .map(ArtistRefDto::from_ref)
                .collect(),
            album: track.album.to_string(),
            album_id: track.album_id.as_ref().map(item_id),
            artwork: track.cover.as_ref().map(ToString::to_string),
            duration_ms: duration_ms(track.duration),
            playable: track.playable,
        }
    }
}

impl ArtistRefDto {
    /// Converts an artist credit while preserving its domain id.
    fn from_ref(artist: &music::ArtistRef) -> Self {
        Self {
            id: artist.id.as_ref().map(item_id),
            name: artist.name.clone(),
            is_channel: artist.channel,
        }
    }
}

impl AlbumSummaryDto {
    /// Converts an album while preserving its domain id.
    pub(crate) fn from_album(album: &Album) -> Self {
        Self {
            id: item_id(&album.id),
            title: album.name.clone(),
            artists: album
                .artist_refs
                .iter()
                .map(|artist| artist.name.clone())
                .collect(),
            artist_refs: album
                .artist_refs
                .iter()
                .map(ArtistRefDto::from_ref)
                .collect(),
            artwork: album.cover.clone(),
            artwork_large: album.cover_large.clone(),
            release_year: album.year,
            release_type: release_type(album.release_type).to_owned(),
            track_count: album.track_count,
        }
    }
}

impl PlaylistSummaryDto {
    /// Converts a playlist while preserving its domain id.
    pub(crate) fn from_playlist(playlist: &Playlist) -> Self {
        Self {
            id: item_id(&playlist.id),
            title: playlist.name.clone(),
            owner: playlist.owner.clone(),
            owner_id: playlist.owner_id.clone(),
            artwork: playlist.cover.clone(),
            track_count: playlist.track_count,
            owned: playlist.owned,
            collaborative: playlist.collaborative,
            is_public: playlist.public,
        }
    }
}

impl ArtistSummaryDto {
    /// Converts an artist saved by the guest session.
    pub(crate) fn from_saved(artist: &music::SavedArtist) -> Self {
        Self {
            id: item_id(&artist.id),
            title: artist.name.clone(),
            artwork: artist.cover.clone(),
        }
    }
}

impl HomeItemDto {
    /// Converts one mixed item from a home shelf.
    pub(crate) fn from_item(item: &GenreItem) -> Self {
        match item {
            GenreItem::Playlist(playlist) => Self::Playlist {
                playlist: PlaylistSummaryDto::from_playlist(playlist),
            },
            GenreItem::Album(album) => Self::Album {
                album: AlbumSummaryDto::from_album(album),
            },
            GenreItem::Genre(genre) => Self::Genre {
                id: item_id(&genre.id),
                title: genre.name.clone(),
            },
            GenreItem::Track(track) => Self::Track {
                track: TrackDto::from_track(track),
            },
            GenreItem::Artist(artist) => Self::Artist {
                artist: ArtistSummaryDto::from_saved(artist),
            },
        }
    }
}

impl HomeDto {
    /// Converts the guest home feed into its stable Android shape.
    pub(crate) fn from_home(home: &HomeFeed) -> Self {
        Self {
            listen_again: home
                .listen_again
                .iter()
                .map(HomeItemDto::from_item)
                .collect(),
            quick_picks: home
                .quick_picks
                .iter()
                .flatten()
                .map(TrackDto::from_track)
                .collect(),
            sections: home
                .sections
                .iter()
                .map(|section| HomeSectionDto {
                    title: section.title.clone(),
                    items: section.items.iter().map(HomeItemDto::from_item).collect(),
                })
                .collect(),
        }
    }
}

impl GenreDto {
    /// Converts one browse category.
    pub(crate) fn from_genre(genre: &music::Genre) -> Self {
        Self {
            id: item_id(&genre.id),
            name: genre.name.clone(),
            cover: genre.cover.clone(),
        }
    }
}

impl GenreDetailDto {
    /// Converts one browse category page while keeping the id that named it.
    pub(crate) fn from_genre(id: String, detail: &music::GenreDetail) -> Self {
        Self {
            id,
            name: detail.name.clone(),
            cover: detail.cover(),
            featured: detail
                .featured
                .iter()
                .map(|featured| HomeItemDto::from_item(&featured.item))
                .collect(),
            sections: detail
                .sections
                .iter()
                .map(|section| HomeSectionDto {
                    title: section.title.clone(),
                    items: section.items.iter().map(HomeItemDto::from_item).collect(),
                })
                .collect(),
        }
    }
}

impl ArtistDto {
    /// Converts an artist page, keeping the id that named it.
    pub(crate) fn from_artist(id: String, artist: &Artist) -> Self {
        Self {
            id,
            name: artist.name.clone(),
            cover_large: artist.cover_large.clone(),
            banner: artist.banner.clone(),
            biography: artist.biography.clone(),
            top_tracks: artist.top_tracks.iter().map(TrackDto::from_track).collect(),
            albums: artist
                .albums
                .iter()
                .map(AlbumSummaryDto::from_album)
                .collect(),
        }
    }
}

fn item_id(id: &ItemId) -> String {
    id.as_str().to_owned()
}

fn duration_ms(duration: std::time::Duration) -> u64 {
    duration.as_millis().min(u64::MAX as u128) as u64
}

fn release_type(release_type: ReleaseType) -> &'static str {
    match release_type {
        ReleaseType::Album => "album",
        ReleaseType::Single => "single",
        ReleaseType::Compilation => "compilation",
        ReleaseType::Ep => "ep",
        ReleaseType::Audiobook => "audiobook",
        ReleaseType::Podcast => "podcast",
    }
}
