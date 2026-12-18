//! The listener's own music, as Android sees it.
//!
//! The platform's media index knows the songs on the device; Android reads that index and
//! hands the songs to the native runtime, which shapes them into Sonora tracks, releases and
//! artists. The native side keeps that catalogue, so the library, the search and the source
//! of a local song all read the same rows.

use std::sync::Arc;

use local::catalogue::LocalCatalogue;

use crate::dto::{LocalSongDto, ProviderScopeDto, StreamSourceDto};

/// The device's own music, shaped as Sonora tracks, releases and artists.
pub(crate) type Catalogue = Arc<LocalCatalogue>;

/// Builds the catalogue of the songs the platform's media index listed.
pub(crate) fn build(songs: &[LocalSongDto]) -> Catalogue {
    Arc::new(LocalCatalogue::build(
        songs.iter().map(LocalSongDto::to_song).collect(),
    ))
}

/// Resolves a local song to the source the platform's player opens.
///
/// A song of the listener's own music plays from where the platform keeps it, so the source
/// carries that uri and no signed address.
pub(crate) fn resolve(
    catalogue: &LocalCatalogue,
    track_id: &str,
    scope: ProviderScopeDto,
) -> Option<StreamSourceDto> {
    let uri = uri_of(track_id)?;
    let song = catalogue.song(&uri)?;
    Some(StreamSourceDto::Local {
        scope,
        source_id: crate::runtime::next_source_id(),
        track_id: track_id.to_owned(),
        uri: song.uri.clone(),
        duration_ms: Some(song.duration.as_millis().min(u64::MAX as u128) as u64),
        mime_type: song.mime.clone(),
        // The platform's media index says nothing about how loud a song plays.
        loudness: None,
    })
}

/// The uri a local song plays from, when the id names one.
fn uri_of(track_id: &str) -> Option<String> {
    match music::TrackId::from(track_id) {
        music::TrackId::Local(path) => Some(path.to_string_lossy().into_owned()),
        music::TrackId::Provider(_) | music::TrackId::Station(_) => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// One song of the listener's own music, as the platform's media index knows it.
    fn song(uri: &str) -> LocalSongDto {
        LocalSongDto {
            id: uri.to_owned(),
            title: "Airbag".to_owned(),
            artist: "Radiohead".to_owned(),
            album: "OK Computer".to_owned(),
            duration_ms: 284_000,
            uri: uri.to_owned(),
            ..LocalSongDto::default()
        }
    }

    #[test]
    fn a_local_song_plays_from_where_the_platform_keeps_it() {
        let catalogue = build(&[song("content://media/external/audio/media/42")]);
        let scope = ProviderScopeDto {
            provider: "youtube".to_owned(),
            account: "youtube".to_owned(),
            profile: "guest".to_owned(),
        };

        let source = resolve(
            &catalogue,
            "local:content://media/external/audio/media/42",
            scope,
        )
        .expect("a local song has a source");

        assert!(matches!(source, StreamSourceDto::Local { .. }));
    }

    #[test]
    fn a_provider_song_is_not_a_local_source() {
        let catalogue = build(&[song("content://media/external/audio/media/42")]);
        let scope = ProviderScopeDto {
            provider: "youtube".to_owned(),
            account: "youtube".to_owned(),
            profile: "guest".to_owned(),
        };

        assert!(resolve(&catalogue, "dQw4w9WgXcQ", scope).is_none());
    }
}
