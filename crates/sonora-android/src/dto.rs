use std::collections::BTreeMap;

use anyhow::Context as _;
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

/// One provider family the app can sign in to.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct ProviderDescriptorDto {
    /// The stable provider id, such as `youtube` or `subsonic`.
    pub id: String,
    /// The name the provider is shown by.
    pub name: String,
    /// The ways this provider can be signed in to.
    pub sign_in_methods: Vec<String>,
    /// Whether the provider keeps more than one account.
    pub keeps_several_accounts: bool,
    /// Whether the provider's catalogue needs a widevine licence.
    pub protected: bool,
    /// Whether the provider's artwork may be shown outside its own app.
    pub public_artwork: bool,
}

/// One account slot of a provider.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct AccountDescriptorDto {
    /// The provider family that owns the account.
    pub provider: String,
    /// The local slot of the account within that provider.
    pub slot: String,
    /// The name the account is shown by.
    pub name: Option<String>,
    /// The line under the name, such as the server's address.
    pub detail: Option<String>,
    /// Where the account lives, such as the server's address.
    pub location: Option<String>,
    /// Whether the account has a sign-in kept.
    pub stored: bool,
    /// Whether the account is anonymous rather than signed in.
    pub guest: bool,
}

/// Every provider and account the app knows about.
#[derive(Debug, Serialize)]
pub(crate) struct ProvidersDto {
    pub providers: Vec<ProviderDescriptorDto>,
    pub accounts: Vec<AccountDescriptorDto>,
}

/// One section of a track that is not music, such as a sponsor read.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct SkipSegmentDto {
    /// Where the section starts, in milliseconds from the start of the track.
    pub start_ms: u64,
    /// Where the section ends, in milliseconds from the start of the track.
    pub end_ms: u64,
    /// The length of the recording the section was marked on, in milliseconds.
    ///
    /// The section is only played over when the song playing is that recording, so a section
    /// marked on another take never cuts the music short.
    pub recording_ms: u64,
}

impl From<&music::SkipSegment> for SkipSegmentDto {
    fn from(segment: &music::SkipSegment) -> Self {
        Self {
            start_ms: segment.start.as_millis() as u64,
            end_ms: segment.end.as_millis() as u64,
            recording_ms: segment.recording.as_millis() as u64,
        }
    }
}

/// One comment a listener left on a song.
#[derive(Clone, Debug, Default, Serialize)]
pub(crate) struct CommentDto {
    /// The comment's own id, which the provider knows it by.
    pub id: String,
    /// Who wrote it.
    pub author_name: String,
    /// The page of whoever wrote it, when the provider has one.
    pub author_id: Option<String>,
    /// What it says.
    pub body: String,
    /// The moment of the song it was left at, in milliseconds.
    pub at_ms: Option<u64>,
    /// When it was written, in seconds since the Unix epoch.
    pub posted: Option<i64>,
    /// How many listeners liked it, on a provider that counts likes on comments.
    pub likes: Option<u64>,
    /// Whether the listener liked it.
    pub liked: bool,
    /// The song's own artist, when they liked it.
    pub artist_liked_name: Option<String>,
    /// Whether the song's own artist wrote it.
    pub by_artist: bool,
    /// The comment it answers, for a reply listed among the comments.
    pub parent: Option<String>,
    /// How many replies it has.
    pub reply_count: usize,
    /// What a reply to it starts with, naming whoever wrote it.
    ///
    /// A provider whose replies carry the name needs it, so the app sends it back when the
    /// listener answers this comment.
    pub mention: Option<String>,
}

impl From<&music::Comment> for CommentDto {
    fn from(comment: &music::Comment) -> Self {
        Self {
            id: comment.id.clone(),
            author_name: comment.author.name.clone(),
            author_id: Some(comment.author.id.clone()).filter(|id| !id.is_empty()),
            body: comment.body.clone(),
            at_ms: comment.at.map(|at| at.as_millis() as u64),
            posted: comment.posted,
            likes: comment.likes,
            liked: comment.liked,
            artist_liked_name: comment
                .artist_liked
                .as_ref()
                .map(|artist| artist.name.clone()),
            by_artist: comment.by_artist,
            parent: comment.parent.clone(),
            reply_count: comment.reply_count,
            mention: comment.mention.clone(),
        }
    }
}

/// A comment the listener writes on a song.
///
/// The words, the moment of the song it is left at, and the comment it answers when it is a
/// reply. The comment it answers is sent back as the app read it, because a provider needs
/// the parts of it that a reply is made of.
#[derive(Clone, Debug, Default, Deserialize)]
pub(crate) struct CommentPostDto {
    /// What the listener says.
    pub body: String,
    /// The moment of the song the comment is left at, in milliseconds.
    #[serde(default)]
    pub at_ms: Option<u64>,
    /// The comment it answers, when it is a reply.
    #[serde(default)]
    pub parent: Option<CommentParentDto>,
}

/// The comment a reply answers, in the parts a provider writes the reply with.
#[derive(Clone, Debug, Default, Deserialize)]
pub(crate) struct CommentParentDto {
    /// The comment's own id.
    pub id: String,
    /// The moment of the song the comment was left at, in milliseconds.
    #[serde(default)]
    pub at_ms: Option<u64>,
    /// The comment it answers itself, when it is a reply.
    #[serde(default)]
    pub parent: Option<String>,
    /// What a reply to it starts with, naming whoever wrote it.
    #[serde(default)]
    pub mention: Option<String>,
}

impl From<&CommentParentDto> for music::Comment {
    fn from(parent: &CommentParentDto) -> Self {
        Self {
            id: parent.id.clone(),
            at: parent.at_ms.map(std::time::Duration::from_millis),
            parent: parent.parent.clone(),
            mention: parent.mention.clone(),
            ..music::Comment::default()
        }
    }
}

/// The comments of one song.
#[derive(Clone, Debug, Default, Serialize)]
pub(crate) struct CommentsDto {
    /// The comments themselves, in the order the provider ranks them.
    pub comments: Vec<CommentDto>,
    /// How many comments the song has in all, when the provider counted them.
    pub total: Option<u64>,
    /// Whether the provider keeps comments at all.
    ///
    /// A provider that keeps none answers with an empty list, and the app tells that apart
    /// from a song nobody has commented on.
    pub supported: bool,
}

/// Every kind of result found by a search.
#[derive(Debug, Serialize)]
pub(crate) struct SearchDto {
    pub tracks: Vec<TrackDto>,
    pub albums: Vec<AlbumSummaryDto>,
    pub artists: Vec<ArtistSummaryDto>,
    pub playlists: Vec<PlaylistSummaryDto>,
    /// The hit that fits the query best, which the app shows above the results.
    pub best: Option<SearchHitDto>,
}

/// The hits a search suggests while a query is typed.
#[derive(Debug, Serialize)]
pub(crate) struct SearchSuggestionsDto {
    pub hits: Vec<SearchHitDto>,
}

/// The hits the listener chose out of earlier searches, newest first.
#[derive(Debug, Serialize)]
pub(crate) struct SearchHistoryDto {
    pub hits: Vec<SearchHitDto>,
}

/// One result of a search, in the shape both apps show.
///
/// The hit names its own kind, so the app opens or plays it the way the desktop app does, and
/// keeps the song whole, so a song chosen out of the history still plays.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub(crate) struct SearchHitDto {
    /// The kind of the hit: `song`, `artist`, `album` or `playlist`.
    pub kind: String,
    /// The key the search history files the hit under.
    pub key: String,
    /// The provider's own id of what the hit opens, when it has one.
    #[serde(default)]
    pub id: Option<String>,
    /// The name of the hit.
    pub title: String,
    /// The line under the name: the artists of a song or a release, the owner of a playlist.
    #[serde(default)]
    pub detail: Option<String>,
    /// The picture of the hit.
    #[serde(default)]
    pub artwork: Option<String>,
    /// The song itself, when the hit is one.
    #[serde(default)]
    pub track: Option<TrackDto>,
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

/// The credential an account that has a password is opened with.
///
/// The app keeps it encrypted and sends it here, so the native runtime never writes one itself.
/// The provider is named beside it, since one shape serves every server that has a password.
#[derive(Clone, Debug, Default, Deserialize, Serialize)]
pub(crate) struct PasswordCredential {
    /// The server's address.
    pub server: String,
    /// The account's name on that server.
    pub username: String,
    /// The account's password.
    pub password: String,
    /// The id this installation signs in under, for a server that keeps one device per id.
    #[serde(default)]
    pub device_id: String,
    /// The name this installation goes by on the server's device list.
    #[serde(default)]
    pub device: String,
}

/// The pin a Plex sign-in waits for.
#[derive(Debug, Serialize)]
pub(crate) struct PlexLinkDto {
    /// The code the listener approves.
    pub code: String,
    /// The address the listener approves the code at.
    pub url: String,
}

/// One server a Plex account can use.
#[derive(Debug, Serialize)]
pub(crate) struct PlexServerDto {
    /// The server's machine identifier.
    pub id: String,
    /// The name the server is shown by.
    pub name: String,
    /// Who shares the server with the account, when it is not the account's own.
    pub detail: Option<String>,
}

/// One music library of a Plex server.
#[derive(Debug, Serialize)]
pub(crate) struct PlexSectionDto {
    /// The library's key.
    pub key: String,
    /// The library's title.
    pub title: String,
}

/// Where a Plex sign-in stands.
#[derive(Debug, Serialize)]
#[serde(tag = "state", rename_all = "snake_case")]
pub(crate) enum PlexSignInDto {
    /// The listener has not approved the pin yet.
    Pending {
        /// The code the listener approves.
        code: String,
    },
    /// The account has several servers, and the listener has to pick one.
    ChooseServer {
        /// The servers the account can use.
        servers: Vec<PlexServerDto>,
    },
    /// The server has several music libraries, and the listener has to pick one.
    ChooseSection {
        /// The libraries the server serves.
        sections: Vec<PlexSectionDto>,
    },
    /// The account is open, and the credential is ready to keep.
    Ready(Box<PlexReadyDto>),
}

/// The Plex account a sign-in opened.
#[derive(Debug, Serialize)]
pub(crate) struct PlexReadyDto {
    /// The credential the app keeps encrypted, as Plex wrote it.
    pub credential: String,
    /// The name of the server the account reads.
    pub server: String,
    /// The name of the account on plex.tv.
    pub account: String,
}

/// The code a Tidal sign-in waits for.
#[derive(Debug, Serialize)]
pub(crate) struct TidalLinkDto {
    /// The code the listener approves.
    pub code: String,
    /// The address the listener approves the code at.
    pub url: String,
}

/// Where a Tidal sign-in stands.
#[derive(Debug, Serialize)]
#[serde(tag = "state", rename_all = "snake_case")]
pub(crate) enum TidalSignInDto {
    /// No sign-in is running.
    Idle,
    /// The listener has not approved the code yet.
    Pending {
        /// The code the listener approves.
        code: String,
        /// The address the listener approves the code at.
        url: String,
    },
    /// The account is open, and the credential is ready to keep.
    Ready(Box<TidalReadyDto>),
}

/// The Tidal account a sign-in opened.
#[derive(Debug, Serialize)]
pub(crate) struct TidalReadyDto {
    /// The credential the app keeps encrypted, as Tidal wrote it.
    pub credential: String,
    /// The name of the account on Tidal.
    pub account: String,
}

/// The credential one provider's session holds now.
#[derive(Debug, Serialize)]
pub(crate) struct AccountCredentialDto {
    /// The credential, as the provider wrote it.
    pub credential: String,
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

/// One stretch of a radio station.
#[derive(Debug, Default, Serialize)]
pub(crate) struct RadioDto {
    /// The songs this stretch of the station holds.
    pub tracks: Vec<TrackDto>,
    /// Where the station goes on from, when it has more to give.
    pub next: Option<RadioContinuationDto>,
    /// How few songs may be left before the next stretch of the station is asked for.
    ///
    /// The shared rules decide this, so Android asks for more at the same point the
    /// desktop app does.
    pub lookahead: usize,
    /// How many stretches in a row have come back without a song the queue has not heard.
    pub dry: u8,
}

/// What the app knows of the station it is following when it asks for the next stretch.
#[derive(Clone, Debug, Default, Deserialize)]
pub(crate) struct RadioRequest {
    /// Where the station goes on from, when it has more to give.
    #[serde(default)]
    pub continuation: Option<RadioContinuationDto>,
    /// How many stretches in a row have come back without a song the queue has not heard.
    #[serde(default)]
    pub dry: u8,
    /// The songs the queue already holds, which the next stretch leaves out.
    #[serde(default)]
    pub heard: Vec<String>,
}

/// Where a radio station goes on from.
///
/// A provider that builds the station itself hands back its own continuation. A station
/// Sonora blends from a collection carries the songs it was seeded from and how far it has
/// got through them.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
pub(crate) struct RadioContinuationDto {
    /// The provider's own continuation token.
    #[serde(default)]
    pub provider: Option<String>,
    /// The blend seeds and cursor, when Sonora blends the station itself.
    #[serde(default)]
    pub blend: Option<RadioBlendDto>,
}

/// The songs a blended radio was seeded from and where it has got to.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
pub(crate) struct RadioBlendDto {
    /// The songs the station grew from, in order.
    #[serde(default)]
    pub seeds: Vec<String>,
    /// How many of the seeds the station has already dealt out.
    #[serde(default)]
    pub at: usize,
}

/// The selected provider's saved library.
#[derive(Debug, Serialize)]
pub(crate) struct LibraryDto {
    pub tracks: Vec<TrackDto>,
    pub albums: Vec<AlbumSummaryDto>,
    pub artists: Vec<ArtistSummaryDto>,
    pub playlists: Vec<PlaylistSummaryDto>,
}

/// The listening history, newest play first.
#[derive(Debug, Default, Serialize)]
pub(crate) struct HistoryDto {
    /// The plays the log and the provider hold.
    pub plays: Vec<HistoryPlayDto>,
}

/// One play in the listening history.
#[derive(Debug, Serialize)]
pub(crate) struct HistoryPlayDto {
    /// The song that was played.
    pub track: TrackDto,
    /// When it was played, in seconds since the epoch, when the play was made here.
    pub played_at: Option<i64>,
}

/// The song Android played, as the native core records it.
#[derive(Debug, Default, Deserialize)]
pub(crate) struct PlayedTrackRequest {
    /// The provider's own id of the song.
    #[serde(default)]
    pub id: Option<String>,
    /// The title of the song.
    #[serde(default)]
    pub name: String,
    /// Whether the song can be played at all.
    #[serde(default = "playable_by_default")]
    pub playable: bool,
    /// The credited artists, in display order.
    #[serde(default)]
    pub artists: Vec<String>,
    /// The credited artists and the pages that identify them.
    #[serde(default)]
    pub artist_refs: Vec<PlayedArtistRefRequest>,
    /// The release the song belongs to.
    #[serde(default)]
    pub album: String,
    /// The page of the release the song belongs to.
    #[serde(default)]
    pub album_id: Option<String>,
    /// The cover of the song.
    #[serde(default)]
    pub cover: Option<String>,
    /// How long the song runs, in milliseconds.
    #[serde(default)]
    pub duration_ms: u64,
    /// Whether the release marks the song as explicit.
    #[serde(default)]
    pub explicit: bool,
}

/// One credited artist of a song Android played.
#[derive(Debug, Default, Deserialize)]
pub(crate) struct PlayedArtistRefRequest {
    /// The page that identifies the artist.
    #[serde(default)]
    pub id: Option<String>,
    /// The name of the artist.
    #[serde(default)]
    pub name: String,
    /// Whether the credit names the account that uploaded the song.
    #[serde(default)]
    pub channel: bool,
}

/// Whether a song Android played can be played, when it says nothing.
fn playable_by_default() -> bool {
    true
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
    /// The record label that put the release out, when the provider names one.
    pub label: Option<String>,
    /// The copyright lines the provider printed on the release.
    pub copyrights: Vec<String>,
    /// The date the release came out, with the precision the provider gave it.
    pub release_date: Option<String>,
    /// The countdown target, in Unix seconds, while the release has not come out yet.
    pub release_at: Option<i64>,
}

/// An artist page.
#[derive(Debug, Serialize)]
pub(crate) struct ArtistDto {
    pub id: String,
    pub name: String,
    pub cover_large: Option<String>,
    pub banner: Option<String>,
    pub biography: Option<String>,
    /// Whether the artist is one of the listener's own files rather than a provider's artist.
    pub local: bool,
    /// How many listeners the provider counts playing the artist each month.
    pub monthly_listeners: Option<u64>,
    /// How many accounts follow the artist, when the provider counts followers apart.
    pub followers: Option<u64>,
    pub top_tracks: Vec<TrackDto>,
    pub albums: Vec<AlbumSummaryDto>,
}

/// A song page: the song, its release, what listeners took to it and who is credited.
#[derive(Debug, Serialize)]
pub(crate) struct TrackDetailDto {
    pub track: TrackDto,
    /// The release the song sits on, when the provider names one the app can open.
    pub album: Option<AlbumSummaryDto>,
    /// What the uploader wrote about the song.
    pub description: Option<String>,
    /// The record label the song names for itself, apart from the release's own.
    pub label: Option<String>,
    /// How many times the provider says the song has been played.
    pub playcount: Option<u64>,
    pub engagement: EngagementDto,
    pub credits: Vec<CreditDto>,
}

/// How listeners took to a song.
#[derive(Debug, Serialize)]
pub(crate) struct EngagementDto {
    pub likes: Option<u64>,
    pub reposts: Option<u64>,
    pub comments: Option<u64>,
    /// Whether the uploader turned the comments off, so nobody can leave one.
    pub closed: bool,
}

/// Someone credited on a song.
#[derive(Debug, Serialize)]
pub(crate) struct CreditDto {
    pub id: Option<String>,
    pub name: String,
    /// What they did, in the provider's own words.
    pub role: String,
    /// The group the song page lists the credit under.
    pub section: String,
}

/// The releases a page lists as related, and the artists similar to the one on it.
#[derive(Debug, Serialize)]
pub(crate) struct AlbumCatalogueDto {
    pub also_like: Vec<AlbumSummaryDto>,
    pub similar: Vec<ArtistSummaryDto>,
}

/// The rest of an artist page: releases, songs, appearances and playlists.
#[derive(Debug, Serialize)]
pub(crate) struct ArtistCatalogueDto {
    pub albums: Vec<AlbumSummaryDto>,
    pub top_tracks: Vec<TrackDto>,
    /// The releases the artist guests on, from the provider's appears-on listing.
    pub appears_on: Vec<AlbumSummaryDto>,
    /// The playlists the artist put together, apart from their releases.
    pub playlists: Vec<PlaylistSummaryDto>,
}

/// The sheets every lyrics source answered with, best first.
#[derive(Debug, Serialize)]
pub(crate) struct LyricsDto {
    pub hits: Vec<LyricsHitDto>,
}

/// The lyrics settings the listener chose, carried in with the question.
///
/// The settings belong to the listener rather than to the core, so the app sends them with
/// every lookup. A missing field means the default, so an older app that sends less still
/// gets the settings the core expects.
#[derive(Clone, Debug, Deserialize)]
pub(crate) struct LyricsRequest {
    /// Whether lyrics are looked up at all.
    #[serde(default = "yes")]
    pub enabled: bool,
    /// Whether a sheet timed word by word wins over one timed line by line.
    #[serde(default = "yes")]
    pub word_synced_first: bool,
    /// Whether the sheets are given a romanization.
    #[serde(default)]
    pub romanized: bool,
    /// The writing systems whose lyrics are given a romanization.
    #[serde(default)]
    pub scripts: Vec<String>,
    /// The sources to ask, in the order the listener prefers them.
    ///
    /// A missing list means the app did not choose any, so every source is asked in the
    /// default order. An empty list means the listener turned every source off, so none is
    /// asked.
    #[serde(default)]
    pub sources: Option<Vec<String>>,
}

impl Default for LyricsRequest {
    fn default() -> Self {
        Self {
            enabled: true,
            word_synced_first: true,
            romanized: false,
            scripts: Vec::new(),
            sources: None,
        }
    }
}

/// The value a setting takes when the app leaves it out.
fn yes() -> bool {
    true
}

/// One sheet of lyrics, with the source it came from.
#[derive(Debug, Serialize)]
pub(crate) struct LyricsHitDto {
    /// The name of the source that answered.
    pub source: String,
    /// The service the sheet has to be credited with, when its source asks for one.
    pub credit: Option<LyricsCreditDto>,
    /// The page and submitter a community source asks to be credited with for this one sheet.
    pub attribution: Option<LyricsAttributionDto>,
    /// The writers the source names for the song.
    pub writers: Vec<String>,
    /// The title the source matched the sheet under.
    pub title: String,
    /// The artist the source matched the sheet under.
    pub artist: String,
    /// Whether the source says the song has no words.
    pub instrumental: bool,
    /// Whether the sheet is timed line by line.
    pub synced: bool,
    /// The words of a sheet that is not timed.
    pub text: String,
    /// The timed lines of a sheet that is.
    pub lines: Vec<LyricsLineDto>,
}

/// The service a source's sheets come through, which has to be named with a link back.
#[derive(Debug, Serialize)]
pub(crate) struct LyricsCreditDto {
    pub name: String,
    pub url: String,
}

/// The page and submitter a community source asks every app to credit.
#[derive(Debug, Serialize)]
pub(crate) struct LyricsAttributionDto {
    pub page: String,
    pub submitter: Option<LyricsSubmitterDto>,
}

/// The person who submitted a sheet, with their profile at the source.
#[derive(Debug, Serialize)]
pub(crate) struct LyricsSubmitterDto {
    pub name: String,
    pub page: String,
}

/// One timed line of a sheet.
#[derive(Debug, Serialize)]
pub(crate) struct LyricsLineDto {
    /// When the line is sung, in milliseconds from the start of the song.
    pub start_ms: u64,
    /// When the line ends, when the source says so.
    pub end_ms: Option<u64>,
    pub text: String,
    /// The same line written in another script, when the sheet was romanized.
    pub romanized: Option<RomanizedTextDto>,
    /// The words of the line, each with its own timing, when the sheet is worded.
    pub words: Vec<LyricsWordDto>,
}

/// One word of a worded line, with the moment it is sung.
#[derive(Debug, Serialize)]
pub(crate) struct LyricsWordDto {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
}

/// A line written in another script, and which script it is.
#[derive(Debug, Serialize)]
pub(crate) struct RomanizedTextDto {
    pub text: String,
    pub writing_system: String,
}

impl LyricsHitDto {
    /// Builds the Android view of one sheet.
    pub(crate) fn from_hit(hit: &music::LyricsHit) -> Self {
        let (text, lines) = match &hit.lyrics {
            music::Lyrics::Plain { text, .. } => (text.clone(), Vec::new()),
            music::Lyrics::Synced { lines } => (
                String::new(),
                lines.iter().map(LyricsLineDto::from_line).collect(),
            ),
        };
        Self {
            source: hit.source.to_owned(),
            credit: lyrics::credit(hit.source).map(|credit| LyricsCreditDto {
                name: credit.name.to_owned(),
                url: credit.url.to_owned(),
            }),
            attribution: hit
                .attribution
                .as_ref()
                .map(|attribution| LyricsAttributionDto {
                    page: attribution.page.clone(),
                    submitter: attribution
                        .submitter
                        .as_ref()
                        .map(|submitter| LyricsSubmitterDto {
                            name: submitter.name.clone(),
                            page: submitter.page.clone(),
                        }),
                }),
            writers: hit.writers.clone(),
            title: hit.title.clone(),
            artist: hit.artist.clone(),
            instrumental: hit.instrumental,
            synced: hit.lyrics.synced(),
            text,
            lines,
        }
    }
}

impl LyricsLineDto {
    /// Builds the Android view of one timed line.
    fn from_line(line: &music::LyricsLine) -> Self {
        Self {
            start_ms: line.start.as_millis() as u64,
            end_ms: line.end.map(|end| end.as_millis() as u64),
            text: line.text.clone(),
            romanized: line.romanized.as_ref().map(|romanized| RomanizedTextDto {
                text: romanized.text.clone(),
                writing_system: writing_system_name(romanized.writing_system).to_owned(),
            }),
            words: line
                .words
                .iter()
                .flatten()
                .map(|word| LyricsWordDto {
                    start_ms: word.start.as_millis() as u64,
                    end_ms: word.end.as_millis() as u64,
                    text: word.text.clone(),
                })
                .collect(),
        }
    }
}

/// The name of a writing system, as the Android side shows it.
fn writing_system_name(system: music::WritingSystem) -> &'static str {
    match system {
        music::WritingSystem::Japanese => "japanese",
        music::WritingSystem::Chinese => "chinese",
        music::WritingSystem::Korean => "korean",
        music::WritingSystem::Cyrillic => "cyrillic",
        music::WritingSystem::Greek => "greek",
        music::WritingSystem::Arabic => "arabic",
        music::WritingSystem::Other => "other",
    }
}

/// An internet radio station as the Android app sees it.
///
/// A station is a name and the address of a stream that never ends. The id is the app's own
/// for a station it keeps and the provider's for one the provider lists.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct RadioStationDto {
    pub id: String,
    pub name: String,
    /// Where the stream plays from.
    pub address: String,
    /// The station's own website.
    pub homepage: Option<String>,
    /// A picture of the station's logo.
    pub cover: Option<String>,
}

/// What the listener typed for a station they add or change.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct StationDraftDto {
    pub name: String,
    /// Where the stream plays from.
    pub address: String,
    /// The station's own website.
    pub homepage: Option<String>,
    /// A picture of the station's logo.
    pub cover: Option<String>,
}

impl RadioStationDto {
    /// Converts a provider's station without exposing any of the provider's Rust model.
    pub(crate) fn from_station(station: &music::RadioStation) -> Self {
        Self {
            id: station.id.clone(),
            name: station.name.clone(),
            address: station.address.clone(),
            homepage: station.homepage.clone(),
            cover: station.cover.clone(),
        }
    }
}

impl StationDraftDto {
    /// The station the listener described.
    pub(crate) fn to_draft(&self) -> music::StationDraft {
        music::StationDraft {
            name: self.name.clone(),
            address: self.address.clone(),
            homepage: self.homepage.clone(),
            cover: self.cover.clone(),
        }
    }
}

/// A smart playlist as the Android app edits it.
///
/// A playlist the provider fills from rules is a smart one, and an ordinary playlist is one
/// whose rules are empty until the listener writes some.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct SmartPlaylistDto {
    pub id: String,
    pub name: String,
    /// What the provider says about the playlist.
    pub comment: String,
    /// Whether anyone may see the playlist.
    pub public: bool,
    /// Who the provider says the playlist belongs to.
    pub owner: String,
    /// Whether the signed-in account owns the playlist, so the provider takes its edits.
    pub owned: bool,
    /// Whether the playlist is filled from an imported file, so the provider's next scan
    /// overwrites an edit made here.
    pub synced: bool,
    pub track_count: u32,
    /// The rules, or nothing for an ordinary playlist.
    pub rules: Option<SmartRulesDto>,
}

/// The editable shape of a smart playlist's rules.
///
/// The rules of a provider are a tree. The app edits the conditions of the top group, and
/// the groups inside it are kept as the provider has them.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct SmartRulesDto {
    /// `all` or `any`: whether every condition has to hold or one of them does.
    pub mode: String,
    /// The conditions of the top group, each as the provider reads it.
    pub conditions: Vec<serde_json::Value>,
    /// The field the matches sort by.
    pub sort: Option<String>,
    /// `asc` or `desc`.
    pub order: Option<String>,
    /// The most tracks the playlist holds.
    pub limit: Option<u32>,
    /// The share of the whole library the playlist holds.
    pub limit_percent: Option<u8>,
    /// How many of the first matches the playlist skips.
    pub offset: Option<u32>,
    /// How often the provider looks at the rules again.
    pub refresh_delay: Option<String>,
}

/// The fields a smart playlist's rules may test, and the operators each of them takes.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct RuleVocabularyDto {
    /// The fields a rule may pick from, in the order the app lists them.
    pub fields: Vec<String>,
    /// The operators each field may use.
    pub operators: BTreeMap<String, Vec<RuleOperatorDto>>,
    /// The operators a rule on a field the provider does not list may use.
    pub default_operators: Vec<RuleOperatorDto>,
    /// How each field's value reads: `text`, `number` or `boolean`.
    pub field_kinds: BTreeMap<String, String>,
    /// Whether an ordinary playlist can be turned into a smart one.
    pub converts: bool,
    /// Whether a rule may name a field the provider does not list.
    pub custom_fields: bool,
}

/// One operator of a rule, with the shape of the value it takes.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct RuleOperatorDto {
    /// The key the provider writes for the operator.
    pub wire_name: String,
    /// The shape of the value: `compared`, `range`, `days`, `playlist` or `truth`.
    pub shape: String,
}

/// The fields of a smart playlist a save changes.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct SmartPlaylistUpdateDto {
    /// The playlist's new name.
    pub name: Option<String>,
    /// What the provider says about the playlist.
    pub comment: Option<String>,
    /// Whether anyone may see the playlist.
    pub public: Option<bool>,
    /// The rules, as the app edited them.
    pub rules: Option<SmartRulesDto>,
}

/// How loud a track is, as its source measured it.
///
/// The numbers are the provider's own, so the player decides what gain they take.
#[derive(Clone, Copy, Debug, Serialize)]
pub(crate) struct LoudnessDto {
    /// The integrated loudness in LUFS.
    pub lufs: f32,
    /// The peak as a fraction of full scale, when the source says one.
    pub peak: Option<f32>,
}

impl From<music::Loudness> for LoudnessDto {
    fn from(loudness: music::Loudness) -> Self {
        Self {
            lufs: loudness.lufs,
            peak: loudness.peak,
        }
    }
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
        /// How loud the track is, when the source says how loud it plays.
        loudness: Option<LoudnessDto>,
    },
    /// A file of the listener's own music, played from where the platform keeps it.
    Local {
        scope: ProviderScopeDto,
        source_id: String,
        track_id: String,
        uri: String,
        duration_ms: Option<u64>,
        mime_type: Option<String>,
        /// How loud the track is, when the source says how loud it plays.
        loudness: Option<LoudnessDto>,
    },
    /// A media playlist the Android player reads itself.
    Hls {
        scope: ProviderScopeDto,
        source_id: String,
        track_id: String,
        url: String,
        headers: BTreeMap<String, String>,
        duration_ms: Option<u64>,
        mime_type: Option<String>,
        codec: String,
        bitrate: u32,
        /// How loud the track is, when the source says how loud it plays.
        loudness: Option<LoudnessDto>,
    },
    /// A DRM-protected stream played via Android `MediaDrm` (e.g. Widevine CENC).
    Protected {
        scope: ProviderScopeDto,
        source_id: String,
        track_id: String,
        url: String,
        headers: BTreeMap<String, String>,
        license_url: String,
        license_headers: BTreeMap<String, String>,
        /// DRM scheme identifier (`widevine`).
        drm_scheme: String,
        duration_ms: Option<u64>,
        mime_type: Option<String>,
        codec: String,
        bitrate: u32,
        loudness: Option<LoudnessDto>,
    },
    /// A direct HTTP media resource whose body arrives encrypted.
    ///
    /// The cipher names the scheme the body is encrypted in, so the Android side picks the
    /// source adapter that opens it. The key is what decrypts it, and it lives as long as the
    /// source does.
    Encrypted {
        scope: ProviderScopeDto,
        source_id: String,
        track_id: String,
        url: String,
        headers: BTreeMap<String, String>,
        /// The name of the cipher the body is encrypted in.
        cipher: String,
        /// The key the body is decrypted with, as hex.
        key: String,
        duration_ms: Option<u64>,
        mime_type: Option<String>,
        codec: String,
        bitrate: u32,
        /// How loud the track is, when the source says how loud it plays.
        loudness: Option<LoudnessDto>,
    },
}

/// One song of the listener's own music, as the platform's media index knows it.
///
/// The uri is where the file plays from, and it is also the song's id, so a source can be
/// resolved without a second lookup.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct LocalSongDto {
    /// The platform's own id for the song.
    pub id: String,
    /// The song's title.
    pub title: String,
    /// The artist the song names.
    pub artist: String,
    /// The artist the release is credited to, when the platform says one.
    pub album_artist: Option<String>,
    /// The release the song belongs to.
    pub album: String,
    /// The platform's own id for the release, when it keeps one.
    pub album_key: Option<String>,
    /// The platform's own id for the artist, when it keeps one.
    pub artist_key: Option<String>,
    /// How long the song runs.
    pub duration_ms: u64,
    /// Where the file plays from.
    pub uri: String,
    /// The file's media type, when the platform reports one.
    pub mime: Option<String>,
    /// The year the release came out.
    pub year: Option<i32>,
    /// The song's place on the release.
    pub number: Option<u32>,
    /// The disc the song is on.
    pub disc: Option<u32>,
    /// The cover of the release, when the platform has one.
    pub artwork: Option<String>,
}

impl LocalSongDto {
    /// The song as the local provider shapes it.
    pub(crate) fn to_song(&self) -> local::catalogue::LocalSong {
        local::catalogue::LocalSong {
            id: self.id.clone(),
            title: self.title.clone(),
            artist: self.artist.clone(),
            album_artist: self.album_artist.clone(),
            album: self.album.clone(),
            album_key: self.album_key.clone(),
            artist_key: self.artist_key.clone(),
            duration: std::time::Duration::from_millis(self.duration_ms),
            uri: self.uri.clone(),
            mime: self.mime.clone(),
            year: self.year,
            number: self.number,
            disc: self.disc,
            artwork: self.artwork.clone(),
        }
    }
}

/// The listener's own music, as the native core now holds it.
#[derive(Debug, Default, Serialize)]
pub(crate) struct LocalLibraryDto {
    /// How many songs the device holds.
    pub songs: u32,
    /// How many releases those songs make.
    pub albums: u32,
    /// How many artists those songs credit.
    pub artists: u32,
}

/// A song as the Android app sees it.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct TrackDto {
    pub id: Option<String>,
    #[serde(alias = "name")]
    pub title: String,
    pub artists: Vec<String>,
    #[serde(alias = "artistRefs")]
    pub artist_refs: Vec<ArtistRefDto>,
    pub album: String,
    #[serde(alias = "albumId")]
    pub album_id: Option<String>,
    #[serde(alias = "cover")]
    pub artwork: Option<String>,
    #[serde(alias = "durationMs", deserialize_with = "deserialize_null_u64")]
    pub duration_ms: u64,
    pub playable: bool,
    /// Whether the song is a file of the listener's own music.
    pub local: bool,
    /// How many times the provider says the song has been played.
    #[serde(alias = "playCount")]
    pub playcount: Option<u64>,
    /// Whether the provider marks the song as made by AI.
    pub ai: bool,
    /// The recording's ISRC code, when the provider knows it.
    pub isrc: Option<String>,
}

/// A credited artist and the page that identifies them.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct ArtistRefDto {
    pub id: Option<String>,
    pub name: String,
    #[serde(alias = "channel")]
    pub is_channel: bool,
}

/// Reads an optional or nullable integer as `0` so Kotlin nullables round-trip cleanly.
fn deserialize_null_u64<'de, D>(deserializer: D) -> Result<u64, D::Error>
where
    D: serde::Deserializer<'de>,
{
    Ok(Option::<u64>::deserialize(deserializer)?.unwrap_or(0))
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
    /// Whether the release is one of the listener's own files.
    pub local: bool,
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
    /// Whether the provider chooses the songs itself, so the playlist is a smart one.
    pub read_only: bool,
}

/// The cover a playlist shows after its appearance changed.
#[derive(Debug, Serialize)]
pub(crate) struct PlaylistAppearanceDto {
    /// The cover the playlist shows now, when the provider named one.
    pub cover: Option<String>,
}

/// One row of a library's playlist outline: a playlist by id, or a folder with what is inside it.
#[derive(Debug, Serialize)]
#[serde(tag = "kind", rename_all = "lowercase")]
pub(crate) enum OutlineEntryDto {
    /// A playlist by the id the provider knows it by.
    Playlist {
        /// The id the provider knows the playlist by.
        id: String,
    },
    /// A folder with the rows inside it.
    Folder {
        /// The id the provider knows the folder by.
        id: String,
        /// The name the listener gave the folder.
        name: String,
        /// What sits directly inside, in the provider's order.
        entries: Vec<OutlineEntryDto>,
    },
}

impl OutlineEntryDto {
    /// Reads one row of a provider's outline as the app sees it.
    pub(crate) fn from_entry(entry: music::OutlineEntry) -> Self {
        match entry {
            music::OutlineEntry::Playlist(id) => Self::Playlist {
                id: id.as_str().to_owned(),
            },
            music::OutlineEntry::Folder(folder) => Self::Folder {
                id: folder.id.as_str().to_owned(),
                name: folder.name,
                entries: folder.entries.into_iter().map(Self::from_entry).collect(),
            },
        }
    }
}

/// Something the provider keeps a pin for, with whether it is pinned now.
#[derive(Debug, Serialize)]
pub(crate) struct PinTargetDto {
    /// The id the provider knows the row by.
    pub id: String,
    /// The name the provider gives the row.
    pub name: String,
    /// What else the provider knows about the row.
    pub subtitle: String,
    /// The picture the row shows.
    pub cover: Option<String>,
    /// The kind of row it is, as the app names it.
    pub kind: String,
    /// Whether the provider holds the pin now.
    pub pinned: bool,
}

impl PinTargetDto {
    /// Reads one row the provider can pin as the app sees it.
    pub(crate) fn from_target(target: &music::PinTarget) -> Self {
        Self {
            id: target.id.as_str().to_owned(),
            name: target.name.clone(),
            subtitle: target.subtitle.clone(),
            cover: target.cover.clone(),
            kind: pin_kind_name(target.kind).to_owned(),
            pinned: target.pinned,
        }
    }
}

/// How the provider answered a pin change.
#[derive(Debug, Serialize)]
pub(crate) struct PinOutcomeDto {
    /// The answer, as the app names it.
    pub outcome: String,
}

impl PinOutcomeDto {
    /// Reads the provider's answer as the app sees it.
    pub(crate) fn from_outcome(outcome: music::PinOutcome) -> Self {
        Self {
            outcome: pin_outcome_name(outcome).to_owned(),
        }
    }
}

/// The name the app knows a kind of pinnable row by.
pub(crate) fn pin_kind_name(kind: music::PinTargetKind) -> &'static str {
    match kind {
        music::PinTargetKind::Playlist => "playlist",
        music::PinTargetKind::Album => "album",
        music::PinTargetKind::Artist => "artist",
        music::PinTargetKind::LikedSongs => "liked_songs",
        music::PinTargetKind::Audiobook => "audiobook",
        music::PinTargetKind::Show => "show",
        music::PinTargetKind::Folder => "folder",
    }
}

/// The name the app knows the answer to a pin change by.
pub(crate) fn pin_outcome_name(outcome: music::PinOutcome) -> &'static str {
    match outcome {
        music::PinOutcome::Updated => "updated",
        music::PinOutcome::Accepted => "accepted",
        music::PinOutcome::LimitReached => "limit_reached",
        music::PinOutcome::Outside => "outside",
    }
}

/// An artist as one item in a home shelf.
#[derive(Debug, Serialize)]
pub(crate) struct ArtistSummaryDto {
    pub id: String,
    pub title: String,
    pub artwork: Option<String>,
    /// Whether the artist is one of the listener's own files.
    pub local: bool,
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
    /// The page that shows more of this shelf, when the provider has one.
    pub more: Option<SectionLinkDto>,
}

/// The page a shelf's heading opens, when the provider has one.
#[derive(Debug, Serialize)]
#[serde(tag = "kind", rename_all = "lowercase")]
pub(crate) enum SectionLinkDto {
    /// The new releases of the artists the listener follows.
    Releases,
    /// The page of what the provider's editors picked as new.
    Picks,
    /// The shelf itself in full, under the provider's own id of it.
    Shelf { id: String },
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
            local: track.id.as_ref().is_some_and(|id| id.is_local()),
            playcount: track.meta.playcount,
            ai: track.meta.ai,
            isrc: track.meta.isrc.clone(),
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

impl TrackDto {
    /// The song as the search history keeps it.
    pub(crate) fn to_track(&self) -> Track {
        let artist_refs: Vec<music::ArtistRef> = self
            .artist_refs
            .iter()
            .map(|artist| music::ArtistRef {
                name: artist.name.clone(),
                id: artist.id.as_deref().map(ItemId::read),
                channel: artist.is_channel,
            })
            .collect();
        let artists = if artist_refs.is_empty() {
            self.artists.join(", ")
        } else {
            artist_refs
                .iter()
                .map(|artist| artist.name.as_str())
                .collect::<Vec<_>>()
                .join(", ")
        };
        let mut track = Track {
            id: self.id.as_deref().map(music::TrackId::from),
            name: self.title.clone(),
            playable: self.playable,
            artists: artists.into(),
            artist_refs: artist_refs.into(),
            album: self.album.clone().into(),
            album_id: self.album_id.as_deref().map(ItemId::read),
            cover: self.artwork.clone().map(Into::into),
            duration: std::time::Duration::from_millis(self.duration_ms),
            ..Default::default()
        };
        if self.ai {
            track.meta.edit(|meta| meta.ai = true);
        }
        if let Some(isrc) = self.isrc.as_deref().filter(|value| !value.is_empty()) {
            track.meta.edit(|meta| meta.isrc = Some(isrc.to_owned()));
        }
        track
    }
}

/// What a cover lookup searches for: the song's artist, its album, and its title.
///
/// The names come from the app, since a song of the listener's own files is no provider's
/// song and the core cannot ask one about it.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct CoverQueryDto {
    /// The artists credited on the song, in the order the app names them.
    pub artists: Vec<String>,
    /// The album the song is on, when it is on one.
    pub album: String,
    /// The title of the song.
    pub title: String,
}

impl CoverQueryDto {
    /// The song as the cover lookup reads it.
    ///
    /// The lookup asks by album when the song names one and by title when it does not, so
    /// the album and the title are both kept.
    pub(crate) fn to_track(&self) -> Track {
        Track {
            name: self.title.clone(),
            artists: self.artists.join(", ").into(),
            album: self.album.clone().into(),
            ..Default::default()
        }
    }
}

/// The public address of a cover, when one was found.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub(crate) struct PublicCoverDto {
    /// The address anyone can fetch the cover from.
    pub url: Option<String>,
}

impl SearchHitDto {
    /// Builds the Android view of one search hit.
    pub(crate) fn from_hit(hit: &logic::search::Hit) -> Self {
        use logic::search::Hit;
        let (kind, id, title, detail, artwork, track) = match hit {
            Hit::Song(track) => (
                "song",
                track.id.as_ref().map(ToString::to_string),
                track.name.clone(),
                Some(track.artists.to_string()),
                track.cover.as_ref().map(ToString::to_string),
                Some(TrackDto::from_track(track)),
            ),
            Hit::Artist(artist) => (
                "artist",
                artist.id.as_ref().map(|id| id.as_str().to_owned()),
                artist.name.clone(),
                None,
                artist.cover.clone(),
                None,
            ),
            Hit::Album(album) => (
                "album",
                Some(album.id.as_str().to_owned()),
                album.name.clone(),
                Some(album.artists.clone()),
                album.cover.clone(),
                None,
            ),
            Hit::Playlist(list) => (
                "playlist",
                Some(list.id.as_str().to_owned()),
                list.name.clone(),
                Some(list.owner.clone()).filter(|owner| !owner.is_empty()),
                list.cover.clone(),
                None,
            ),
            Hit::Station(station) => (
                "station",
                None,
                station.name.clone(),
                None,
                station.cover.clone(),
                None,
            ),
        };
        Self {
            kind: kind.to_owned(),
            key: hit.key(),
            id,
            title,
            detail,
            artwork,
            track,
        }
    }

    /// The hit as the search history keeps it.
    ///
    /// A hit of a kind the app does not know is refused rather than filed under another one.
    pub(crate) fn to_hit(&self) -> anyhow::Result<logic::search::Hit> {
        use logic::search::{AlbumHit, ArtistHit, Hit, PlaylistHit};
        match self.kind.as_str() {
            "song" => {
                let track = self
                    .track
                    .as_ref()
                    .context("the chosen search hit has no song")?;
                Ok(Hit::Song(Box::new(track.to_track())))
            }
            "artist" => Ok(Hit::Artist(ArtistHit {
                name: self.title.clone(),
                id: self.id.as_deref().map(ItemId::read),
                cover: self.artwork.clone(),
                saved: 0,
            })),
            "album" => Ok(Hit::Album(AlbumHit {
                id: ItemId::read(
                    self.id
                        .as_deref()
                        .context("the chosen search hit has no release id")?,
                ),
                name: self.title.clone(),
                artists: self.detail.clone().unwrap_or_default(),
                artist_refs: Vec::new(),
                cover: self.artwork.clone(),
                year: 0,
            })),
            "playlist" => Ok(Hit::Playlist(PlaylistHit {
                id: ItemId::read(
                    self.id
                        .as_deref()
                        .context("the chosen search hit has no playlist id")?,
                ),
                name: self.title.clone(),
                owner: self.detail.clone().unwrap_or_default(),
                cover: self.artwork.clone(),
            })),
            other => anyhow::bail!("the search hit is of an unknown kind: {other}"),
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
            local: album.id.is_local(),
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
            read_only: playlist.read_only,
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
            local: artist.id.is_local(),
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

impl HomeSectionDto {
    /// Converts one shelf of a home feed or a browse page.
    fn from_section(section: &music::GenreSection) -> Self {
        Self {
            title: section.title.clone(),
            items: section.items.iter().map(HomeItemDto::from_item).collect(),
            more: section.more.as_ref().map(SectionLinkDto::from_link),
        }
    }
}

impl SectionLinkDto {
    /// Converts the page a shelf's heading opens.
    fn from_link(link: &music::SectionLink) -> Self {
        match link {
            music::SectionLink::Releases => Self::Releases,
            music::SectionLink::Picks => Self::Picks,
            music::SectionLink::Shelf(id) => Self::Shelf { id: id.clone() },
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
                .map(HomeSectionDto::from_section)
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
                .map(HomeSectionDto::from_section)
                .collect(),
        }
    }
}

impl ArtistDto {
    /// Converts an artist page, keeping the id that named it.
    pub(crate) fn from_artist(id: String, local: bool, artist: &Artist) -> Self {
        Self {
            id,
            name: artist.name.clone(),
            cover_large: artist.cover_large.clone(),
            banner: artist.banner.clone(),
            biography: artist.biography.clone(),
            local,
            monthly_listeners: artist.monthly_listeners,
            followers: artist.followers,
            top_tracks: artist.top_tracks.iter().map(TrackDto::from_track).collect(),
            albums: artist
                .albums
                .iter()
                .map(AlbumSummaryDto::from_album)
                .collect(),
        }
    }
}

impl CreditDto {
    /// Converts one credit while keeping the group the song page lists it under.
    pub(crate) fn from_credit(credit: &music::Credit) -> Self {
        Self {
            id: credit.id.as_ref().map(item_id),
            name: credit.name.clone(),
            role: music::Credit::role_name(&credit.role),
            section: credit_section(credit.section()).to_owned(),
        }
    }
}

impl EngagementDto {
    /// Converts the counts a provider keeps of a song.
    pub(crate) fn from_engagement(engagement: &music::Engagement) -> Self {
        Self {
            likes: engagement.likes,
            reposts: engagement.reposts,
            comments: engagement.comments,
            closed: engagement.closed,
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

/// The group the song page lists a credit under.
fn credit_section(section: music::CreditSection) -> &'static str {
    match section {
        music::CreditSection::Performance => "performance",
        music::CreditSection::Writing => "writing",
        music::CreditSection::Production => "production",
        music::CreditSection::Source => "source",
    }
}

/// One scrobbling service, as the settings screen sees it.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct ScrobbleServiceDto {
    /// The service's slug, which keys its account and its row.
    pub id: String,
    /// How the service is linked: `browser`, `keys`, `token`, `server` or `password`.
    pub link: String,
    /// Where the listener goes to create the credentials the link asks for.
    pub signup: Option<String>,
    /// Whether an account is linked to the service.
    pub linked: bool,
    /// The name of the linked account, when the service knows one.
    pub account: Option<String>,
    /// Whether listens go to this service.
    pub enabled: bool,
    /// Whether the service refused the stored key.
    pub refused: bool,
}

/// The address one browser-based scrobbling link is approved at.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct ScrobbleLinkDto {
    /// The address the listener has to open.
    pub url: String,
}

/// Where a browser-based scrobbling link stands.
#[derive(Clone, Debug, Serialize)]
pub(crate) struct ScrobbleLinkStateDto {
    /// Where the link stands: `idle`, `waiting`, `ready` or `failed`.
    pub state: String,
    /// The address the listener has to open, while the link waits.
    pub url: Option<String>,
    /// The linked account, once the link is ready.
    pub account: Option<String>,
    /// What went wrong, when the link failed.
    pub error: Option<String>,
}

impl ScrobbleLinkStateDto {
    /// A link that is not running.
    pub(crate) fn idle() -> Self {
        Self {
            state: "idle".to_owned(),
            url: None,
            account: None,
            error: None,
        }
    }

    /// A link the listener still has to approve in a browser.
    pub(crate) fn waiting(url: String) -> Self {
        Self {
            state: "waiting".to_owned(),
            url: Some(url),
            account: None,
            error: None,
        }
    }

    /// A link that came back with an account.
    pub(crate) fn ready(account: String) -> Self {
        Self {
            state: "ready".to_owned(),
            url: None,
            account: Some(account),
            error: None,
        }
    }

    /// A link that failed.
    pub(crate) fn failed(error: String) -> Self {
        Self {
            state: "failed".to_owned(),
            url: None,
            account: None,
            error: Some(error),
        }
    }
}

/// What the listener typed to link a scrobbling service.
#[derive(Clone, Debug, Default, Deserialize)]
#[serde(tag = "kind", rename_all = "lowercase")]
pub(crate) enum ScrobbleSecretDto {
    /// Nothing to type: the browser approves the link.
    #[default]
    None,
    /// An API key and the secret that signs with it.
    Keys { key: String, secret: String },
    /// A user token and the server it belongs to.
    Token { token: String, server: String },
    /// A server address and one of that server's API keys.
    Server { url: String, key: String },
    /// An ATProto handle and an app password for that account.
    Password {
        identifier: String,
        password: String,
    },
}

/// What the player says about the song in hand.
#[derive(Clone, Debug, Deserialize)]
#[serde(tag = "kind", rename_all = "camelCase")]
pub(crate) enum ScrobbleEventDto {
    /// A song started playing.
    Begin {
        /// The song in hand.
        track: Box<TrackDto>,
        /// Whether the queue was in random order when the song began.
        shuffle: bool,
        /// Whether the provider that served the song already scrobbles it on its own.
        muted: bool,
        /// Where the play stands, in milliseconds.
        position_ms: i64,
    },
    /// The play moved, or paused.
    Moved {
        /// Whether the song is playing.
        playing: bool,
        /// Where the play stands, in milliseconds.
        position_ms: i64,
    },
    /// The clock moved while the song plays.
    Tick {
        /// Where the play stands, in milliseconds.
        position_ms: i64,
    },
    /// The song ended or was left.
    End {
        /// Whether the listener moved on to another song rather than letting this one run out.
        skipped: bool,
    },
}

/// A listener's public profile page and the playlists they share.
#[derive(Debug, Serialize)]
pub(crate) struct UserDetailDto {
    pub id: String,
    pub name: String,
    pub avatar: Option<String>,
    pub followers: Option<u64>,
    pub following: Option<u64>,
    pub playlists: Vec<PlaylistSummaryDto>,
}

impl From<&music::UserDetail> for UserDetailDto {
    fn from(user: &music::UserDetail) -> Self {
        Self {
            id: user.id.clone(),
            name: user.name.clone(),
            avatar: user.avatar.clone(),
            followers: user.followers,
            following: user.following,
            playlists: user
                .playlists
                .iter()
                .map(PlaylistSummaryDto::from_playlist)
                .collect(),
        }
    }
}

/// Releases from one followed artist since a requested date.
#[derive(Debug, Serialize)]
pub(crate) struct NewReleasesDto {
    pub since: String,
    pub albums: Vec<AlbumSummaryDto>,
}

/// What a shared or deep link points at within a provider.
#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
pub(crate) struct ResolvedLinkDto {
    /// The provider that owns the link (`youtube`, `tidal`, `soundcloud`, `deezer`).
    pub provider: String,
    /// What kind of destination the link names: `track`, `album`, `artist`, `playlist`, `user`, `jam`, or `unknown`.
    pub kind: String,
    /// The provider-native id (or full invite link for `jam`), when resolved.
    pub id: Option<String>,
}

#[cfg(test)]
mod tests {
    use std::time::Duration;

    use super::*;

    #[test]
    fn a_section_is_given_in_milliseconds() {
        let segment = music::SkipSegment {
            start: Duration::from_millis(1_500),
            end: Duration::from_secs(4),
            recording: Duration::from_secs(180),
        };

        let dto = SkipSegmentDto::from(&segment);

        assert_eq!(dto.start_ms, 1_500);
        assert_eq!(dto.end_ms, 4_000);
        assert_eq!(dto.recording_ms, 180_000);
    }
}
