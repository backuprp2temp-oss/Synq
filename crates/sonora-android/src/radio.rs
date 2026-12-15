//! The radio stations Android serves.
//!
//! A station comes from the provider's own radio capability. A collection the provider
//! cannot build a radio from is blended by the shared `logic` rules, so the desktop and the
//! Android app rank the same songs. The bridge never names a provider: it asks the active
//! session for the capability it registered.

use std::collections::HashSet;
use std::sync::Arc;

use anyhow::{Context as _, Result};
use logic::station::{self, Next};
use music::features::{CollectionRadio, Radio};
use music::{RadioSeed, Track, TrackId};

use crate::dto::{RadioBlendDto, RadioContinuationDto, RadioDto, RadioRequest, TrackDto};

/// The radio of one song, from its start or from the continuation the request carries.
///
/// The provider's own continuation is the only one a song radio has, since a song radio is
/// never blended.
pub(crate) async fn track_radio(track_id: &str, request: &RadioRequest) -> Result<RadioDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let radio = active
        .catalog
        .features
        .get::<dyn Radio>()
        .context("the provider cannot start a radio")?;
    let from = request
        .continuation
        .as_ref()
        .and_then(continuation_from)
        .and_then(|next| match next {
            Next::Provider(token) => Some(token),
            Next::Blend { .. } => None,
        });
    let (tracks, next) = radio
        .track_radio(track_id, from.as_deref())
        .await
        .context("cannot read the provider's radio")?;
    Ok(stretch(
        tracks,
        next.map(|token| RadioContinuationDto {
            provider: Some(token),
            blend: None,
        }),
        request,
    ))
}

/// The radio of one collection, from its start or from the continuation the request carries.
///
/// The shared rules ask the provider first and blend the collection's own songs when it
/// cannot, so the station keeps going even for a provider with no radio of its own.
pub(crate) async fn collection_radio(
    seed: RadioSeed,
    id: &str,
    request: &RadioRequest,
) -> Result<RadioDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let active = crate::runtime::active_session()?;
    let api = crate::runtime::api()?;
    let radio = active
        .catalog
        .features
        .get::<dyn Radio>()
        .context("the provider cannot start a radio")?;
    let native: Option<Arc<dyn CollectionRadio>> =
        active.catalog.features.get::<dyn CollectionRadio>();
    let from = request.continuation.as_ref().and_then(continuation_from);
    let (tracks, next) = station::collection_radio(
        api.as_ref(),
        radio.as_ref(),
        native.as_ref().map(|native| native.as_ref()),
        seed,
        id,
        from.as_ref(),
    )
    .await
    .context("cannot read the provider's radio")?;
    Ok(stretch(tracks, next.map(continuation_dto), request))
}

/// One stretch of a station, with the songs the queue has already heard left out.
///
/// The shared rules count a stretch that brought nothing new, and end a station that keeps
/// bringing nothing, so the desktop and the Android app give up on it at the same point.
fn stretch(
    mut tracks: Vec<Track>,
    next: Option<RadioContinuationDto>,
    request: &RadioRequest,
) -> RadioDto {
    station::unheard(&mut tracks, &heard(request));
    let dry = station::dry_after(request.dry, tracks.len());
    let next = next.filter(|_| !station::ran_dry(dry));
    RadioDto {
        tracks: tracks.iter().map(TrackDto::from_track).collect(),
        next,
        lookahead: station::LOOKAHEAD,
        dry,
    }
}

/// The songs the queue already holds, which the next stretch leaves out.
fn heard(request: &RadioRequest) -> HashSet<TrackId> {
    request
        .heard
        .iter()
        .map(|id| TrackId::from(id.as_str()))
        .collect()
}

/// The wire shape of where a station goes on from.
fn continuation_dto(next: Next) -> RadioContinuationDto {
    match next {
        Next::Provider(token) => RadioContinuationDto {
            provider: Some(token),
            blend: None,
        },
        Next::Blend { seeds, at } => RadioContinuationDto {
            provider: None,
            blend: Some(RadioBlendDto {
                seeds: seeds.iter().cloned().collect(),
                at,
            }),
        },
    }
}

/// Reads the wire shape of where a station goes on from.
///
/// A continuation that names neither a provider token nor a blend carries nothing, so the
/// station starts again from the beginning rather than from a place nobody can resume.
pub(crate) fn continuation_from(dto: &RadioContinuationDto) -> Option<Next> {
    if let Some(token) = dto.provider.as_ref().filter(|token| !token.is_empty()) {
        return Some(Next::Provider(token.clone()));
    }
    dto.blend.as_ref().map(|blend| Next::Blend {
        seeds: blend.seeds.iter().cloned().collect(),
        at: blend.at,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A song with an id, for the tests that read one.
    fn track(id: &str) -> Track {
        Track {
            id: Some(TrackId::Provider(id.to_owned())),
            name: id.to_owned(),
            playable: true,
            ..Track::default()
        }
    }

    /// The continuation of a provider's own station.
    fn provider_next() -> Option<RadioContinuationDto> {
        Some(RadioContinuationDto {
            provider: Some("token-1".to_owned()),
            blend: None,
        })
    }

    #[test]
    fn a_stretch_leaves_out_the_songs_the_queue_has_heard() {
        let request = RadioRequest {
            continuation: provider_next(),
            dry: 0,
            heard: vec!["track-1".to_owned()],
        };

        let stretch = super::stretch(
            vec![track("track-1"), track("track-2")],
            provider_next(),
            &request,
        );

        assert_eq!(stretch.tracks.len(), 1);
        assert_eq!(stretch.tracks[0].id.as_deref(), Some("track-2"));
    }

    #[test]
    fn a_stretch_that_brings_nothing_new_counts_as_dry() {
        let request = RadioRequest {
            continuation: provider_next(),
            dry: 0,
            heard: vec!["track-1".to_owned()],
        };

        let stretch = super::stretch(vec![track("track-1")], provider_next(), &request);

        assert!(stretch.tracks.is_empty());
        assert_eq!(stretch.dry, 1);
        assert!(stretch.next.is_some());
    }

    #[test]
    fn a_station_that_keeps_coming_back_empty_is_dropped() {
        let request = RadioRequest {
            continuation: provider_next(),
            dry: logic::station::DRY_LIMIT - 1,
            heard: vec!["track-1".to_owned()],
        };

        let stretch = super::stretch(vec![track("track-1")], provider_next(), &request);

        assert_eq!(stretch.dry, logic::station::DRY_LIMIT);
        assert!(stretch.next.is_none());
    }

    #[test]
    fn a_stretch_with_new_songs_clears_the_dry_count() {
        let request = RadioRequest {
            continuation: provider_next(),
            dry: 2,
            heard: vec![],
        };

        let stretch = super::stretch(vec![track("track-1")], provider_next(), &request);

        assert_eq!(stretch.dry, 0);
        assert!(stretch.next.is_some());
    }
}
