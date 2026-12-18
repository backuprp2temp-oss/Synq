//! Portable encrypted CDN stream resolver for Spotify on Android.
//!
//! Resolves a Spotify track via `spotifyapis` (`TrackV4` metadata + access point audio key +
//! signed CDN URL) so Android's Media3 `EncryptedDataSource` can decrypt the AES-128-CTR
//! stream on the fly and skip Spotify's `0xa7`-byte Ogg Vorbis header.

use anyhow::{Context as _, Result};
use music::Quality;
use spotifyapis::access_point::AudioKeyError;
use spotifyapis::proto::extended_metadata::{
    ExtensionKind, MetadataPayload, Track as TrackMessage,
};

use crate::auth::sign_in_error;
use crate::session::Session;
use crate::{collection, wire};

/// Where a free account upgrades to the Premium plan Spotify streams to.
const PREMIUM: &str = "https://www.spotify.com/premium/";

/// One resolved AES-128-CTR encrypted Spotify Ogg Vorbis CDN stream.
#[derive(Clone, Debug)]
pub struct EncryptedTrack {
    pub url: String,
    pub key_hex: String,
    pub duration_ms: Option<u64>,
    pub bitrate: u32,
    pub codec: String,
}

/// Resolves `track_id` to a signed CDN URL and its 16-byte AES-128-CTR decryption key (hex).
pub async fn resolve_encrypted(
    session: &Session,
    track_id: &str,
    quality: Quality,
) -> Result<EncryptedTrack> {
    let requested = format!("spotify:track:{track_id}");
    let (track, wire_meta) = metadata(session, &[requested])
        .await?
        .into_iter()
        .next()
        .context("Spotify omitted the track metadata")?;
    let (playable, wire_meta, (format, file)) = match vorbis(&track, quality) {
        Some(file) => (track, wire_meta, file),
        None => {
            let alternatives: Vec<_> = track
                .alternative
                .iter()
                .filter_map(|alt| spotifyapis::id::base62(alt.gid()))
                .map(|id| format!("spotify:track:{id}"))
                .collect();
            metadata(session, &alternatives)
                .await?
                .into_iter()
                .find_map(|(alt, alt_wire)| {
                    let file = vorbis(&alt, quality)?;
                    Some((alt, alt_wire, file))
                })
                .context("Spotify has no playable Vorbis stream for this track")?
        }
    };
    let track_gid = <[u8; 16]>::try_from(playable.gid()).context("invalid Spotify track ID")?;
    let mut file_id = String::with_capacity(file.len() * 2);
    wire::append_hex(&mut file_id, &file);

    let key = session
        .audio_keys()
        .get(track_gid, file)
        .await
        .map_err(|error| {
            let free = error.downcast_ref::<AudioKeyError>() == Some(&AudioKeyError::Premium);
            let error = sign_in_error(error);
            if free {
                error.context(music::Unsubscribed { upgrade: PREMIUM })
            } else {
                error
            }
        })?;
    let mut key_hex = String::with_capacity(key.len() * 2);
    wire::append_hex(&mut key_hex, &key);

    let url = session
        .api()
        .audio_urls(&file_id)
        .await
        .map_err(sign_in_error)?
        .into_iter()
        .next()
        .context("Spotify returned no CDN URL for this track")?;

    let duration_ms = wire_meta
        .decode::<TrackMessage>()
        .ok()
        .and_then(|msg| msg.duration_ms)
        .and_then(|ms| u64::try_from(ms).ok())
        .filter(|ms| *ms > 0);
    let bitrate = match format {
        0 => 96,
        1 => 160,
        _ => 320,
    };
    Ok(EncryptedTrack {
        url,
        key_hex,
        duration_ms,
        bitrate,
        codec: format!("vorbis {bitrate}k"),
    })
}

async fn metadata(
    session: &Session,
    uris: &[String],
) -> Result<Vec<(TrackMessage, MetadataPayload)>> {
    let kind = ExtensionKind::TrackV4;
    let requests: Vec<_> = uris
        .iter()
        .map(|uri| (uri.as_str(), std::slice::from_ref(&kind)))
        .collect();
    let mut known = collection::extended_batch(session, &requests).await?;
    Ok(uris
        .iter()
        .filter_map(|uri| {
            let raw = known.remove(&(kind, uri.clone()))?;
            Some((raw.decode().ok()?, raw))
        })
        .collect())
}

fn vorbis(track: &TrackMessage, quality: Quality) -> Option<(i32, [u8; 20])> {
    let choices = match quality {
        Quality::Normal => [1, 0, 2],
        Quality::Low => [0, 1, 2],
        _ => [2, 1, 0],
    };
    choices.into_iter().find_map(|format| {
        track
            .file
            .iter()
            .filter(|file| file.format == Some(format))
            .find_map(|file| Some((format, file.file_id().try_into().ok()?)))
    })
}
