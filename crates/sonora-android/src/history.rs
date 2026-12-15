//! The listening history the Android app keeps: the local play log, the provider's own plays,
//! and the edits the listener makes to them.
//!
//! The rules that hold the log are the shared ones in `logic::history`, so the Android app and
//! the desktop app hold their play log the same way, and a play the listener removes stays
//! out of the provider's own history as well.

use std::sync::Mutex;

use anyhow::{Context as _, Result};
use logic::history::{self, Row};
use music::{ArtistRef, ItemId, Plays, Track, TrackId};
use rusqlite::Connection;
use storage::Database;

use crate::dto::{
    HistoryDto, HistoryPlayDto, PlayedArtistRefRequest, PlayedTrackRequest, TrackDto,
};

/// How many removed plays the app can put back at once.
const REMOVAL_LIMIT: usize = 64;

/// One play that was removed and can be put back.
struct Removal {
    /// The name Android knows the removal by.
    token: String,
    /// The rows the play was stored in.
    rows: Vec<Row>,
}

/// The play log of the Android app, below its private data directory.
pub(crate) struct PlayLog {
    database: Database,
    /// The plays that were removed and may still be put back.
    removals: Mutex<Vec<Removal>>,
}

impl PlayLog {
    /// Opens the play log of one app installation.
    pub(crate) fn at(path: std::path::PathBuf) -> Self {
        Self {
            database: Database::play_log_at(path),
            removals: Mutex::new(Vec::new()),
        }
    }

    /// Reads the history: the local log first, then the provider's own plays.
    ///
    /// The plays a provider dates are kept in the log, so they outlive the provider's own
    /// history, and the plays it does not date are shown beside the log.
    pub(crate) fn history(&self, recent: Result<Plays>, limit: usize) -> Result<HistoryDto> {
        let scope = self.scope()?;
        let provider = self.provider()?;
        let mut connection = self.open()?;
        let recent = match recent {
            Ok(mut plays) => {
                history::remember(&mut connection, &scope, Some(&provider), &mut plays);
                plays.tracks
            }
            Err(error) => {
                log::warn!("history: cannot load the provider's recently played: {error:#}");
                Vec::new()
            }
        };
        let local = history::load(&connection, &scope)?;
        let plays = history::merge_recent(Ok(recent), local, limit);
        Ok(HistoryDto {
            plays: plays
                .iter()
                .map(|track| HistoryPlayDto {
                    track: TrackDto::from_track(track),
                    played_at: track.added_at,
                })
                .collect(),
        })
    }

    /// Records a play made here, so it outlives the app.
    pub(crate) fn record(&self, track: &Track) -> Result<()> {
        let scope = self.scope()?;
        let provider = self.provider()?;
        let played_at = history::now();
        history::save(&mut self.open()?, &scope, &provider, track, played_at)
    }

    /// Removes one play and remembers its rows, so the listener can put it back.
    ///
    /// Answers the name of the removal, or nothing when the log held no such play.
    pub(crate) fn remove(&self, track_id: &str, played_at: i64) -> Result<Option<String>> {
        let scope = self.scope()?;
        let track = Track {
            id: Some(TrackId::from(track_id)),
            added_at: Some(played_at),
            ..Default::default()
        };
        let rows = history::remove(&mut self.open()?, &scope, &track)?;
        if rows.is_empty() {
            return Ok(None);
        }
        let token = format!("{track_id}:{played_at}");
        let mut removals = self
            .removals
            .lock()
            .map_err(|_| anyhow::anyhow!("the play log lock is poisoned"))?;
        removals.retain(|removal| removal.token != token);
        removals.push(Removal {
            token: token.clone(),
            rows,
        });
        while removals.len() > REMOVAL_LIMIT {
            removals.remove(0);
        }
        Ok(Some(token))
    }

    /// Puts a removed play back, when the app still remembers it.
    pub(crate) fn restore(&self, token: &str) -> Result<bool> {
        let rows = {
            let mut removals = self
                .removals
                .lock()
                .map_err(|_| anyhow::anyhow!("the play log lock is poisoned"))?;
            let index = removals
                .iter()
                .position(|removal| removal.token == token)
                .context("the removed play is not remembered")?;
            removals.remove(index).rows
        };
        history::restore(&mut self.open()?, &rows)?;
        Ok(true)
    }

    /// Deletes every play of the account.
    pub(crate) fn clear(&self) -> Result<()> {
        let scope = self.scope()?;
        history::wipe(&mut self.open()?, &scope)
    }

    /// The account the log belongs to.
    fn scope(&self) -> Result<String> {
        let active = crate::runtime::active_session()?;
        Ok(format!(
            "{}:{}:{}",
            active.account.provider.as_str(),
            active.account.slot.as_str(),
            active.catalog.profile.id
        ))
    }

    /// The provider that owns the plays in the log.
    fn provider(&self) -> Result<String> {
        Ok(crate::runtime::active_session()?
            .account
            .provider
            .as_str()
            .to_owned())
    }

    /// A connection to the play log.
    fn open(&self) -> Result<Connection> {
        self.database
            .open()
            .context("cannot open the listening history")
    }
}

impl PlayedTrackRequest {
    /// The song as the play log keeps it.
    pub(crate) fn to_track(&self) -> Track {
        let artist_refs: Vec<ArtistRef> = self.artist_refs.iter().map(ArtistRef::from).collect();
        let artists = if artist_refs.is_empty() {
            self.artists.join(", ")
        } else {
            artist_refs
                .iter()
                .map(|artist| artist.name.as_str())
                .collect::<Vec<_>>()
                .join(", ")
        };
        Track {
            id: self.id.as_deref().map(TrackId::from),
            name: self.name.clone(),
            playable: self.playable,
            artists: artists.into(),
            artist_refs: artist_refs.into(),
            album: self.album.clone().into(),
            album_id: self.album_id.as_deref().map(ItemId::read),
            cover: self.cover.clone().map(Into::into),
            duration: std::time::Duration::from_millis(self.duration_ms),
            explicit: self.explicit,
            ..Default::default()
        }
    }
}

/// The credits of a song Android played, as the play log keeps them.
impl From<&PlayedArtistRefRequest> for ArtistRef {
    fn from(artist: &PlayedArtistRefRequest) -> Self {
        Self {
            name: artist.name.clone(),
            id: artist.id.as_deref().map(ItemId::read),
            channel: artist.channel,
        }
    }
}
