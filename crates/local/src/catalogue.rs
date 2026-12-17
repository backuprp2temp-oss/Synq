//! The listener's own music, shaped as Sonora tracks, releases and artists.
//!
//! The desktop build reads it from a folder scan and the Android build from the platform's
//! media index. Both name a song by where its file lives and group it by the release and the
//! artist beside it, so a library that holds both reads the same on either platform.

use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;

use music::{
    Album, Artist, ArtistRef, ItemId, LOCAL_ALBUM_PREFIX, LOCAL_ARTIST_PREFIX, ReleaseType,
    SavedArtist, Track, TrackId,
};

use crate::ids::{VARIOUS_ARTISTS, album_id, artist_id, artist_ref, normalize};

/// One song of the device's own music, as the platform's media index knows it.
///
/// The uri is where the file plays from: a path on the desktop, a media-store uri on
/// Android. It is also the song's id, so a source can be resolved without a second lookup.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct LocalSong {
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
    pub duration: Duration,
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

impl LocalSong {
    /// The id of the release the song belongs to.
    ///
    /// The platform's own id is kept when it has one, so the release keeps its id when its
    /// files spell its name differently. A platform that keeps none gets the id the name of
    /// the release makes, so the songs of one release stay together even when they credit
    /// different artists.
    pub fn album_id(&self) -> String {
        match self.album_key.as_deref() {
            Some(key) if !key.is_empty() => format!("{LOCAL_ALBUM_PREFIX}{key}"),
            _ => album_id("", &self.album),
        }
    }

    /// The id of the artist the song names.
    pub fn artist_id(&self) -> String {
        match self.artist_key.as_deref() {
            Some(key) if !key.is_empty() => format!("{LOCAL_ARTIST_PREFIX}{key}"),
            _ => artist_id(&self.artist),
        }
    }

    /// The artist the release is credited to, falling back to the song's own artist.
    pub fn album_artist(&self) -> &str {
        match self.album_artist.as_deref() {
            Some(artist) if !artist.trim().is_empty() => artist,
            _ => self.artist.as_str(),
        }
    }

    /// The artist the song names, or the one every uncredited song belongs to.
    pub fn artist_name(&self) -> &str {
        match self.artist.trim() {
            "" => VARIOUS_ARTISTS,
            artist => artist,
        }
    }

    /// The song's artist as a navigable artist, carrying the id the platform gave it.
    pub fn artist_ref(&self) -> ArtistRef {
        ArtistRef {
            id: Some(ItemId::local(self.artist_id())),
            name: self.artist_name().to_owned(),
            channel: false,
        }
    }

    /// The song as a Sonora track.
    pub fn to_track(&self) -> Track {
        let artist = self.artist_name();
        Track {
            id: Some(TrackId::Local(PathBuf::from(&self.uri))),
            name: self.title.clone(),
            playable: true,
            artists: Arc::from(artist),
            artist_refs: Arc::from(vec![self.artist_ref()]),
            album: Arc::from(self.album.as_str()),
            album_id: Some(ItemId::local(self.album_id())),
            cover: self.artwork.clone().map(Arc::from),
            duration: self.duration,
            release_date: self
                .year
                .filter(|year| *year > 0)
                .and_then(|year| music::ReleaseDate::from_parts(year, 0, 0)),
            track_number: self.number.unwrap_or_default(),
            disc_number: self.disc.unwrap_or_default(),
            ..Track::default()
        }
    }
}

/// The device's own music, shaped as Sonora tracks, releases and artists.
#[derive(Clone, Debug, Default)]
pub struct LocalCatalogue {
    tracks: Vec<Track>,
    albums: Vec<Album>,
    artists: Vec<SavedArtist>,
    songs: Vec<LocalSong>,
    /// The songs of each release, by its id.
    album_songs: HashMap<String, Vec<usize>>,
    /// The songs of each artist, by their id.
    artist_songs: HashMap<String, Vec<usize>>,
    /// The releases of each artist, by their id.
    artist_releases: HashMap<String, Vec<String>>,
    /// The song that plays from each uri.
    songs_by_uri: HashMap<String, usize>,
}

impl LocalCatalogue {
    /// Builds the catalogue from the songs the platform's media index listed.
    pub fn build(songs: Vec<LocalSong>) -> Self {
        let mut catalogue = Self {
            songs,
            ..Self::default()
        };
        catalogue.group();
        catalogue
    }

    /// Every song of the library, in the order the platform listed them.
    pub fn tracks(&self) -> &[Track] {
        &self.tracks
    }

    /// Every release of the library.
    pub fn albums(&self) -> &[Album] {
        &self.albums
    }

    /// Every artist of the library.
    pub fn artists(&self) -> &[SavedArtist] {
        &self.artists
    }

    /// The song that plays from `uri`.
    pub fn song(&self, uri: &str) -> Option<&LocalSong> {
        self.songs_by_uri
            .get(uri)
            .and_then(|index| self.songs.get(*index))
    }

    /// The song with `id`, when it is one of the listener's own files.
    pub fn track(&self, id: &str) -> Option<&Track> {
        self.tracks
            .iter()
            .find(|track| track.id.as_ref().is_some_and(|track_id| track_id == id))
    }

    /// The songs that hold `query` in their title, their artist or their release.
    pub fn search_tracks(&self, query: &str) -> Vec<&Track> {
        let query = query.to_lowercase();
        self.tracks
            .iter()
            .filter(|track| {
                [&*track.name, &*track.artists, &*track.album]
                    .into_iter()
                    .any(|text| text.to_lowercase().contains(&query))
            })
            .collect()
    }

    /// The releases that hold `query` in their name or in the artist beside them.
    pub fn search_albums(&self, query: &str) -> Vec<&Album> {
        let query = query.to_lowercase();
        self.albums
            .iter()
            .filter(|album| {
                [&album.name, &album.artists]
                    .into_iter()
                    .any(|text| text.to_lowercase().contains(&query))
            })
            .collect()
    }

    /// The artists whose name holds `query`.
    pub fn search_artists(&self, query: &str) -> Vec<&SavedArtist> {
        let query = query.to_lowercase();
        self.artists
            .iter()
            .filter(|artist| artist.name.to_lowercase().contains(&query))
            .collect()
    }

    /// The release with `id` and the songs on it.
    pub fn album(&self, id: &str) -> Option<(Album, Vec<Track>)> {
        let album = self.albums.iter().find(|album| album.id.as_str() == id)?;
        let tracks = self
            .album_songs
            .get(id)
            .map(|songs| self.tracks_of(songs))
            .unwrap_or_default();
        Some((album.clone(), tracks))
    }

    /// The artist with `id`, their songs and their releases.
    pub fn artist(&self, id: &str) -> Option<Artist> {
        let saved = self
            .artists
            .iter()
            .find(|artist| artist.id.as_str() == id)?;
        let tracks = self
            .artist_songs
            .get(id)
            .map(|songs| self.tracks_of(songs))
            .unwrap_or_default();
        let albums = self
            .artist_releases
            .get(id)
            .map(|ids| {
                ids.iter()
                    .filter_map(|id| {
                        self.albums
                            .iter()
                            .find(|album| album.id.as_str() == id)
                            .cloned()
                    })
                    .collect()
            })
            .unwrap_or_default();
        Some(Artist {
            name: saved.name.clone(),
            cover_large: saved.cover.clone(),
            top_tracks: tracks,
            albums,
            ..Artist::default()
        })
    }

    /// The tracks of the songs at `indices`.
    fn tracks_of(&self, indices: &[usize]) -> Vec<Track> {
        indices
            .iter()
            .filter_map(|index| self.tracks.get(*index).cloned())
            .collect()
    }

    /// Groups the songs into releases and artists, and shapes every track.
    fn group(&mut self) {
        let mut album_songs: HashMap<String, Vec<usize>> = HashMap::new();
        let mut artist_songs: HashMap<String, Vec<usize>> = HashMap::new();
        let mut artist_releases: HashMap<String, Vec<String>> = HashMap::new();
        let mut artist_names: HashMap<String, String> = HashMap::new();

        for (index, song) in self.songs.iter().enumerate() {
            let album = song.album_id();
            let artist = song.artist_id();
            album_songs.entry(album).or_default().push(index);
            artist_songs.entry(artist.clone()).or_default().push(index);
            artist_names
                .entry(artist)
                .or_insert_with(|| song.artist_name().to_owned());
        }

        // The releases come first, so an artist can be credited with the ones they are on.
        let mut albums: Vec<Album> = Vec::new();
        for (id, indices) in &album_songs {
            let songs: Vec<&LocalSong> = indices
                .iter()
                .filter_map(|index| self.songs.get(*index))
                .collect();
            let artist_refs = shared_artists(&songs);
            let artists = artist_refs
                .iter()
                .map(|artist| artist.name.as_str())
                .collect::<Vec<_>>()
                .join(", ");
            let cover = songs.iter().find_map(|song| song.artwork.clone());
            let year = songs
                .iter()
                .find_map(|song| song.year)
                .filter(|year| *year > 0)
                .unwrap_or_default();
            let release_date = match year > 0 {
                true => music::ReleaseDate::from_parts(year, 0, 0),
                false => None,
            };
            albums.push(Album {
                id: ItemId::local(id),
                name: songs
                    .first()
                    .map(|song| song.album.clone())
                    .unwrap_or_default(),
                artists,
                artist_refs,
                cover: cover.clone(),
                cover_large: cover,
                release_type: ReleaseType::Album,
                year,
                track_count: indices.len() as u32,
                release_date,
                ..Album::default()
            });
        }
        albums.sort_by(|left, right| {
            left.name
                .to_lowercase()
                .cmp(&right.name.to_lowercase())
                .then_with(|| left.id.as_str().cmp(right.id.as_str()))
        });

        for (id, indices) in &artist_songs {
            let name = artist_names.get(id).cloned().unwrap_or_default();
            let cover = indices
                .iter()
                .filter_map(|index| self.songs.get(*index))
                .find_map(|song| song.artwork.clone());
            let owned: HashSet<usize> = indices.iter().copied().collect();
            let releases: Vec<String> = album_songs
                .iter()
                .filter(|(_, songs)| songs.iter().any(|index| owned.contains(index)))
                .map(|(album, _)| album.clone())
                .collect();
            artist_releases.insert(id.clone(), releases);
            self.artists.push(SavedArtist {
                id: ItemId::local(id),
                name,
                cover,
                added_at: None,
            });
        }
        self.artists.sort_by(|left, right| {
            left.name
                .to_lowercase()
                .cmp(&right.name.to_lowercase())
                .then_with(|| left.id.as_str().cmp(right.id.as_str()))
        });

        // A release may be credited to an artist no song names, so every artist a release
        // points at gets a page of its own, even an empty one.
        let mut known: HashSet<String> = self
            .artists
            .iter()
            .map(|artist| artist.id.as_str().to_owned())
            .collect();
        for album in &albums {
            for artist in &album.artist_refs {
                let Some(id) = artist.id.as_ref() else {
                    continue;
                };
                if known.insert(id.as_str().to_owned()) {
                    self.artists.push(SavedArtist {
                        id: id.clone(),
                        name: artist.name.clone(),
                        cover: None,
                        added_at: None,
                    });
                }
            }
        }
        self.artists.sort_by(|left, right| {
            left.name
                .to_lowercase()
                .cmp(&right.name.to_lowercase())
                .then_with(|| left.id.as_str().cmp(right.id.as_str()))
        });

        self.tracks = self.songs.iter().map(LocalSong::to_track).collect();
        self.albums = albums;
        self.album_songs = album_songs;
        self.artist_songs = artist_songs;
        self.artist_releases = artist_releases;
        self.songs_by_uri = self
            .songs
            .iter()
            .enumerate()
            .map(|(index, song)| (song.uri.clone(), index))
            .collect();
    }
}

/// The artists every song of a release credits, or the one they all belong to.
///
/// A release whose songs credit different artists belongs to no one of them, so it is
/// credited to the artist every uncredited release belongs to. The release artist the
/// platform reports wins over that fallback, since it names the one the whole release
/// belongs to.
fn shared_artists(songs: &[&LocalSong]) -> Vec<ArtistRef> {
    let Some((first, rest)) = songs.split_first() else {
        return Vec::new();
    };
    let same_artist = rest
        .iter()
        .all(|song| normalize(song.artist_name()) == normalize(first.artist_name()));
    if same_artist {
        return vec![first.artist_ref()];
    }
    let album_artist = first.album_artist();
    let same_album_artist = !album_artist.trim().is_empty()
        && rest
            .iter()
            .all(|song| normalize(song.album_artist()) == normalize(album_artist));
    match same_album_artist {
        true => vec![artist_ref(album_artist)],
        false => vec![artist_ref(VARIOUS_ARTISTS)],
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// One song of the device's own music, as the platform's media index knows it.
    fn song(title: &str, artist: &str, album: &str, uri: &str) -> LocalSong {
        LocalSong {
            id: uri.to_owned(),
            title: title.to_owned(),
            artist: artist.to_owned(),
            album: album.to_owned(),
            duration: Duration::from_secs(180),
            uri: uri.to_owned(),
            ..LocalSong::default()
        }
    }

    #[test]
    fn a_song_is_named_by_where_its_file_lives() {
        let catalogue = LocalCatalogue::build(vec![song(
            "Paranoid Android",
            "Radiohead",
            "OK Computer",
            "content://media/external/audio/media/42",
        )]);

        let track = &catalogue.tracks()[0];
        let id = track.id.as_ref().expect("a local song has an id");
        assert!(id.is_local());
        assert_eq!(
            id.local().map(|path| path.to_string_lossy().to_string()),
            Some("content://media/external/audio/media/42".to_owned())
        );
        assert!(track.playable);
    }

    #[test]
    fn the_songs_of_one_release_make_one_album() {
        let catalogue = LocalCatalogue::build(vec![
            song("Airbag", "Radiohead", "OK Computer", "content://one"),
            song("Karma Police", "Radiohead", "OK Computer", "content://two"),
        ]);

        assert_eq!(catalogue.albums().len(), 1);
        assert_eq!(catalogue.albums()[0].track_count, 2);
        assert_eq!(catalogue.albums()[0].artists, "Radiohead");
    }

    #[test]
    fn a_release_whose_songs_credit_different_artists_belongs_to_various_artists() {
        let catalogue = LocalCatalogue::build(vec![
            song("One", "First", "Compilation", "content://one"),
            song("Two", "Second", "Compilation", "content://two"),
        ]);

        assert_eq!(catalogue.albums()[0].artists, VARIOUS_ARTISTS);
    }

    #[test]
    fn the_songs_of_one_artist_make_one_artist_page() {
        let catalogue = LocalCatalogue::build(vec![
            song("Airbag", "Radiohead", "OK Computer", "content://one"),
            song("Karma Police", "Radiohead", "OK Computer", "content://two"),
            song("Parachutes", "Radiohead", "Parachutes", "content://three"),
        ]);

        assert_eq!(catalogue.artists().len(), 1);
        let artist = catalogue
            .artist(catalogue.artists()[0].id.as_str())
            .expect("the artist has a page");
        assert_eq!(artist.name, "Radiohead");
        assert_eq!(artist.top_tracks.len(), 3);
        assert_eq!(artist.albums.len(), 2);
    }

    #[test]
    fn a_release_keeps_the_id_the_platform_gave_it() {
        let mut first = song("Airbag", "Radiohead", "OK Computer", "content://one");
        first.album_key = Some("17".to_owned());
        let catalogue = LocalCatalogue::build(vec![first]);

        assert_eq!(
            catalogue.albums()[0].id.as_str(),
            format!("{LOCAL_ALBUM_PREFIX}17")
        );
    }

    #[test]
    fn a_song_is_found_by_the_uri_it_plays_from() {
        let catalogue = LocalCatalogue::build(vec![song(
            "Airbag",
            "Radiohead",
            "OK Computer",
            "content://one",
        )]);

        assert!(catalogue.song("content://one").is_some());
        assert!(catalogue.song("content://missing").is_none());
    }

    #[test]
    fn a_song_points_at_the_artist_the_platform_gave_it() {
        let mut first = song("Airbag", "Radiohead", "OK Computer", "content://one");
        first.artist_key = Some("88".to_owned());
        let catalogue = LocalCatalogue::build(vec![first]);

        let track = &catalogue.tracks()[0];
        let artist = &track.artist_refs[0];
        assert_eq!(
            artist.id.as_ref().map(ItemId::as_str),
            Some("local-artist:88")
        );
        assert_eq!(catalogue.artists()[0].id.as_str(), "local-artist:88");
    }

    #[test]
    fn every_artist_a_release_points_at_has_a_page() {
        let catalogue = LocalCatalogue::build(vec![
            song("One", "First", "Compilation", "content://one"),
            song("Two", "Second", "Compilation", "content://two"),
        ]);

        let credited = &catalogue.albums()[0].artist_refs[0];
        let id = credited.id.as_ref().expect("a release names its artist");
        assert!(catalogue.artist(id.as_str()).is_some());
    }
}
