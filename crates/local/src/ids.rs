//! The ids the local provider mints, and the rules that keep the same music under the same id
//! on every platform.
//!
//! A track of the listener's own music is named by where its file lives, a release by the
//! artist and the name beside it, and an artist by their name. The names are folded before
//! they are hashed, so a release keeps its id when its files spell it differently.

use std::collections::hash_map::DefaultHasher;
use std::hash::{Hash, Hasher};

use music::{ArtistRef, ItemId, LOCAL_ALBUM_PREFIX, LOCAL_ARTIST_PREFIX};

/// The artist every release whose songs credit nobody belongs to.
pub const VARIOUS_ARTISTS: &str = "Various Artists";

/// A name folded for the ids that key it.
pub fn normalize(value: &str) -> String {
    value.trim().to_lowercase()
}

/// The id of a release, keyed by the artist and the name of the release.
pub fn album_id(artist: &str, name: &str) -> String {
    let mut hasher = DefaultHasher::new();
    normalize(artist).hash(&mut hasher);
    normalize(name).hash(&mut hasher);
    format!("{LOCAL_ALBUM_PREFIX}{:016x}", hasher.finish())
}

/// The id of an artist, keyed by their name.
pub fn artist_id(name: &str) -> String {
    let mut hasher = DefaultHasher::new();
    normalize(name).hash(&mut hasher);
    format!("{LOCAL_ARTIST_PREFIX}{:016x}", hasher.finish())
}

/// A navigable local artist, keyed without regard to capitalization.
pub fn artist_ref(name: &str) -> ArtistRef {
    ArtistRef {
        id: Some(ItemId::local(artist_id(name))),
        name: name.to_owned(),
        channel: false,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_release_keeps_its_id_when_its_files_spell_it_differently() {
        let first = album_id("Radiohead", "OK Computer");
        let second = album_id(" radiohead ", "ok computer");

        assert_eq!(first, second);
        assert!(first.starts_with(LOCAL_ALBUM_PREFIX));
    }

    #[test]
    fn an_artist_keeps_its_id_when_their_name_is_spelled_differently() {
        let first = artist_id("Radiohead");
        let second = artist_id("RADIOHEAD");

        assert_eq!(first, second);
        assert!(first.starts_with(LOCAL_ARTIST_PREFIX));
    }

    #[test]
    fn a_local_artist_carries_its_own_id() {
        let artist = artist_ref("Radiohead");

        assert_eq!(artist.name, "Radiohead");
        assert!(artist.id.is_some_and(|id| id.is_local()));
    }
}
