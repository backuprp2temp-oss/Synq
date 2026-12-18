use std::sync::Arc;

use music::features::{
    AiMarks, ArtistBios, CollectionRadio, Comments, PlaylistArrival, PlaylistCovers, PlaylistOrder,
    PlaylistVisibility, PublicService, Qualities, Radio, ServiceIds, SkipSegments, SongArrival,
    SongPages,
};
use music::{Arrival, Features};

use crate::YouTubeClient;
use crate::ai;
use crate::quality::QUALITIES;

/// The capabilities every YouTube Music account and guest session offers.
///
/// Desktop-only storage facts are added by the desktop provider.
/// Android uses this registration directly, so its controls are driven by the
/// provider's explicit feature set rather than its name.
pub fn catalog_features(client: &Arc<YouTubeClient>) -> Features {
    Features::default()
        .fact(ArtistBios)
        .with::<dyn Radio>(client.clone())
        .with::<dyn CollectionRadio>(client.clone())
        .with::<dyn SkipSegments>(client.clone())
        .with::<dyn Comments>(client.clone())
        .with::<dyn SongPages>(client.clone())
        .with::<dyn AiMarks>(Arc::new(ai::Marks::default()))
        .fact(SongArrival(Arrival::NewestFirst))
        .fact(Qualities(QUALITIES))
        .fact(PublicService {
            domain: "music.youtube.com",
            ids: ServiceIds::YouTube,
        })
}

/// The capabilities offered by a signed-in YouTube Music account.
///
/// A guest cannot edit its own playlists, so these registrations belong to the
/// authenticated session rather than the provider family.
pub fn authenticated_features(client: &Arc<YouTubeClient>) -> Features {
    catalog_features(client)
        .with::<dyn PlaylistCovers>(client.clone())
        .with::<dyn PlaylistOrder>(client.clone())
        .with::<dyn PlaylistVisibility>(client.clone())
        .fact(PlaylistArrival(Arrival::OldestFirst))
}
