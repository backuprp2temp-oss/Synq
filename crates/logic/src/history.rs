//! The listening history both apps keep: the log of plays, the rules that hold it, and the way
//! the provider's own plays fold into it.
//!
//! The desktop app wraps this in an entity that draws the list and offers an undo; the Android
//! app calls it through its native library. Neither keeps its own copy of the rules, so both
//! apps hold their play log the same way.

use std::collections::HashSet;
use std::sync::Arc;
use std::time::{SystemTime, UNIX_EPOCH};

use anyhow::{Context as _, Result};
use music::{ArtistRef, ItemId, Plays, Track, TrackId};
use rusqlite::types::Value;
use rusqlite::{Connection, OptionalExtension as _, TransactionBehavior, params, params_from_iter};

/// How many plays of one account the history keeps, on disk and in the list.
pub const LOCAL_LIMIT: usize = 5000;

/// Every column of `plays`, in the order a [`Row`] holds them.
const COLUMNS: &str = "scope, provider, track_id, played_at, name, playable, artists, \
                       artist_refs, album, album_id, cover, duration_ms, explicit";

/// How many columns a play row holds.
const COLUMN_COUNT: usize = 13;

/// How far apart two plays of one track may lie and still be one play, in milliseconds. A
/// provider times a play made here by when it heard of it, a moment after the log did.
pub const SAME_PLAY_MS: i64 = 5 * 60 * 1_000;

/// One `plays` row as stored, column by column, so a removed play goes back exactly as it was.
pub type Row = Vec<Value>;

/// Writes one play into the log and trims the account's log to its newest plays.
pub fn save(
    connection: &mut Connection,
    scope: &str,
    provider: &str,
    track: &Track,
    played_at: i64,
) -> Result<()> {
    insert(connection, scope, provider, track, played_at)?;
    prune(connection, scope)
}

/// Writes the plays a provider reported with their times into the log, so they outlive the
/// provider's own history, and returns the ones it did not hold yet. A play the log holds
/// within [`SAME_PLAY_MS`], such as the provider's copy of one made here, a play removed from
/// the history and one from before it was cleared stay out.
pub fn keep(
    connection: &mut Connection,
    scope: &str,
    provider: &str,
    plays: &[Track],
) -> Result<Vec<Track>> {
    // It reads before it writes, so it takes the write lock up front rather than find its
    // snapshot stale once a removal or a clear lands in between.
    let transaction = connection
        .transaction_with_behavior(TransactionBehavior::Immediate)
        .context("cannot start keeping plays")?;
    let cleared: i64 = transaction
        .query_row(
            "SELECT cleared_at FROM play_horizons WHERE scope = ?",
            params![scope],
            |row| row.get(0),
        )
        .optional()
        .context("cannot read when the history was cleared")?
        .unwrap_or(i64::MIN);
    let mut kept = Vec::new();
    for track in plays {
        let (Some(track_id), Some(at)) =
            (track.id.as_ref().map(TrackId::to_string), track.added_at)
        else {
            continue;
        };
        let played_at = at.saturating_mul(1_000);
        if played_at <= cleared || known(&transaction, scope, provider, &track_id, played_at)? {
            continue;
        }
        if insert(&transaction, scope, provider, track, played_at)? {
            kept.push(track.clone());
        }
    }
    transaction.commit().context("cannot keep plays")?;
    if !kept.is_empty() {
        prune(connection, scope)?;
    }
    Ok(kept)
}

/// Trims the account's log, and its removed plays, to the newest [`LOCAL_LIMIT`].
pub fn prune(connection: &mut Connection, scope: &str) -> Result<()> {
    connection
        .execute(
            "DELETE FROM plays
             WHERE scope = ?1
               AND rowid NOT IN (
                   SELECT rowid FROM plays
                   WHERE scope = ?1
                   ORDER BY played_at DESC
                   LIMIT ?2
               )",
            params![scope, LOCAL_LIMIT as i64],
        )
        .context("cannot trim listening history")?;
    connection
        .execute(
            "DELETE FROM forgotten_plays
             WHERE scope = ?1
               AND rowid NOT IN (
                   SELECT rowid FROM forgotten_plays
                   WHERE scope = ?1
                   ORDER BY played_at DESC
                   LIMIT ?2
               )",
            params![scope, LOCAL_LIMIT as i64],
        )
        .context("cannot trim removed plays")?;
    Ok(())
}

/// Deletes the plays of `track` in the second the list shows for it, and returns the rows it
/// deleted. They are remembered as removed, so a provider still reporting them cannot bring
/// them back.
pub fn remove(connection: &mut Connection, scope: &str, track: &Track) -> Result<Vec<Row>> {
    let (Some(track_id), Some(played_at)) =
        (track.id.as_ref().map(TrackId::to_string), track.added_at)
    else {
        return Ok(Vec::new());
    };
    let played_at = played_at.saturating_mul(1_000);
    let window = params![scope, track_id, played_at, played_at.saturating_add(1_000)];
    let transaction = connection
        .transaction()
        .context("cannot start removing a play")?;
    let rows = {
        let mut query = transaction
            .prepare(&format!(
                "SELECT {COLUMNS} FROM plays
                 WHERE scope = ? AND track_id = ? AND played_at >= ? AND played_at < ?"
            ))
            .context("cannot prepare a play read")?;
        query
            .query_map(window, |row| {
                (0..COLUMN_COUNT)
                    .map(|column| row.get::<_, Value>(column))
                    .collect::<rusqlite::Result<Row>>()
            })
            .context("cannot read a play")?
            .collect::<rusqlite::Result<Vec<_>>>()
            .context("cannot decode a play")?
    };
    transaction
        .execute(
            "INSERT OR IGNORE INTO forgotten_plays (scope, provider, track_id, played_at)
             SELECT scope, provider, track_id, played_at FROM plays
             WHERE scope = ? AND track_id = ? AND played_at >= ? AND played_at < ?",
            window,
        )
        .context("cannot remember a removed play")?;
    transaction
        .execute(
            "DELETE FROM plays
             WHERE scope = ? AND track_id = ? AND played_at >= ? AND played_at < ?",
            window,
        )
        .context("cannot remove a play")?;
    transaction.commit().context("cannot remove a play")?;
    Ok(rows)
}

/// Writes back rows that [`remove`] returned. A row already there is kept as it is.
pub fn restore(connection: &mut Connection, rows: &[Row]) -> Result<()> {
    let transaction = connection
        .transaction()
        .context("cannot start restoring plays")?;
    let insert = format!(
        "INSERT OR IGNORE INTO plays ({COLUMNS}) VALUES ({})",
        vec!["?"; COLUMN_COUNT].join(", ")
    );
    for row in rows {
        transaction
            .execute(&insert, params_from_iter(row))
            .context("cannot restore a play")?;
        transaction
            .execute(
                "DELETE FROM forgotten_plays
                 WHERE scope = ? AND provider = ? AND track_id = ? AND played_at = ?",
                params_from_iter(&row[..4]),
            )
            .context("cannot restore a play")?;
    }
    transaction.commit().context("cannot restore plays")?;
    Ok(())
}

/// Deletes every play of the account and notes when, so a provider still reporting older plays
/// cannot bring them back.
pub fn wipe(connection: &mut Connection, scope: &str) -> Result<()> {
    let transaction = connection
        .transaction()
        .context("cannot start clearing listening history")?;
    transaction
        .execute("DELETE FROM plays WHERE scope = ?", params![scope])
        .context("cannot clear listening history")?;
    transaction
        .execute(
            "DELETE FROM forgotten_plays WHERE scope = ?",
            params![scope],
        )
        .context("cannot clear removed plays")?;
    transaction
        .execute(
            "INSERT INTO play_horizons (scope, cleared_at) VALUES (?1, ?2)
             ON CONFLICT (scope) DO UPDATE SET cleared_at = excluded.cleared_at",
            params![scope, now()],
        )
        .context("cannot note when the history was cleared")?;
    transaction
        .commit()
        .context("cannot clear listening history")
}

/// Reads the plays of the account, newest first.
pub fn load(connection: &Connection, scope: &str) -> Result<Vec<Track>> {
    let mut query = connection
        .prepare(
            "SELECT track_id, played_at, name, playable, artists, artist_refs, album,
                    album_id, cover, duration_ms, explicit
             FROM plays
             WHERE scope = ?
             ORDER BY played_at DESC
             LIMIT ?",
        )
        .context("cannot prepare listening history read")?;
    let rows = query
        .query_map(params![scope, LOCAL_LIMIT as i64], |row| {
            let refs = row.get_ref(5)?.as_str()?;
            let artist_refs: Arc<[ArtistRef]> = serde_json::from_str(refs).unwrap_or_default();
            let played_at: i64 = row.get(1)?;
            let duration: i64 = row.get(9)?;
            Ok(Track {
                id: Some(TrackId::from(row.get::<_, String>(0)?)),
                name: row.get(2)?,
                playable: row.get(3)?,
                artists: row.get(4)?,
                artist_refs,
                album: row.get(6)?,
                album_id: row.get::<_, Option<String>>(7)?.map(|id| ItemId::read(&id)),
                cover: row.get(8)?,
                duration: std::time::Duration::from_millis(duration.max(0) as u64),
                added_at: Some(played_at / 1_000),
                explicit: row.get(10)?,
                ..Default::default()
            })
        })
        .context("cannot read listening history")?;
    rows.collect::<rusqlite::Result<Vec<_>>>()
        .context("cannot decode listening history")
}

/// Keeps the plays of a provider that dates them in the log, which the list reads, and takes
/// them out of `plays`. Returns the plays the log did not hold yet. A log that cannot be written
/// leaves `plays` whole, to be shown as the provider's.
pub fn remember(
    connection: &mut Connection,
    scope: &str,
    provider: Option<&str>,
    plays: &mut Plays,
) -> Vec<Track> {
    let Some(provider) = provider.filter(|_| plays.dated) else {
        return Vec::new();
    };
    match keep(connection, scope, provider, &plays.tracks) {
        Ok(kept) => {
            plays.tracks.clear();
            kept
        }
        Err(error) => {
            log::warn!("history: cannot keep the provider's plays: {error:#}");
            Vec::new()
        }
    }
}

/// Folds the provider's cross-device recently played into the local play log. The timestamped
/// local log leads, so whatever just played here stays on top. Played-elsewhere tracks fold in
/// after, deduped, in the provider's newest-first order. A failed fetch folds in nothing, and
/// no more than `limit` plays come back.
pub fn merge_recent(recent: Result<Vec<Track>>, mut local: Vec<Track>, limit: usize) -> Vec<Track> {
    let mut recent = recent.unwrap_or_else(|error| {
        log::warn!("history: cannot load the provider's recently played: {error:#}");
        Vec::new()
    });
    local.truncate(limit);
    let fresh: Vec<bool> = {
        let mut seen: HashSet<&TrackId> =
            local.iter().filter_map(|track| track.id.as_ref()).collect();
        recent
            .iter()
            .map(|track| track.id.as_ref().is_some_and(|id| seen.insert(id)))
            .collect()
    };
    let mut fresh = fresh.into_iter();
    recent.retain(|_| fresh.next().unwrap_or(false));
    recent.truncate(limit - local.len());
    local.reserve_exact(recent.len());
    local.extend(recent);
    local
}

/// Drops every play after the first of the same track at the same time, keeping the order.
pub fn dedupe(plays: &mut Vec<Track>) {
    let first: Vec<bool> = {
        let mut seen = HashSet::new();
        plays
            .iter()
            .map(|track| seen.insert((track.id.as_ref(), track.added_at)))
            .collect()
    };
    let mut first = first.into_iter();
    plays.retain(|_| first.next().unwrap_or(true));
}

/// The time a play was made, in milliseconds since the epoch.
pub fn now() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_millis()
        .min(i64::MAX as u128) as i64
}

/// Writes one play into the log, unless it holds that play already, and says whether it did.
fn insert(
    connection: &Connection,
    scope: &str,
    provider: &str,
    track: &Track,
    played_at: i64,
) -> Result<bool> {
    let Some(track_id) = track.id.as_ref().map(TrackId::to_string) else {
        return Ok(false);
    };
    let artist_refs = serde_json::to_string(&track.artist_refs)
        .context("cannot encode listening history artists")?;
    let added = connection
        .prepare_cached(
            "INSERT OR IGNORE INTO plays (
                scope, provider, track_id, played_at, name, playable, artists,
                artist_refs, album, album_id, cover, duration_ms, explicit
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        )
        .and_then(|mut statement| {
            statement.execute(params![
                scope,
                provider,
                track_id,
                played_at,
                track.name,
                track.playable,
                track.artists,
                artist_refs,
                track.album,
                track.album_id.as_ref().map(ItemId::as_str),
                track.cover,
                track.duration.as_millis().min(i64::MAX as u128) as i64,
                track.explicit,
            ])
        })
        .context("cannot save listening history")?;
    Ok(added > 0)
}

/// Whether the log holds a play of the track within [`SAME_PLAY_MS`] of `played_at`, or held
/// one there that was removed.
fn known(
    connection: &Connection,
    scope: &str,
    provider: &str,
    track_id: &str,
    played_at: i64,
) -> Result<bool> {
    let near = params![
        scope,
        provider,
        track_id,
        played_at.saturating_sub(SAME_PLAY_MS),
        played_at.saturating_add(SAME_PLAY_MS),
    ];
    connection
        .prepare_cached(
            "SELECT EXISTS (
                 SELECT 1 FROM plays
                 WHERE scope = ?1 AND provider = ?2 AND track_id = ?3
                   AND played_at BETWEEN ?4 AND ?5
             ) OR EXISTS (
                 SELECT 1 FROM forgotten_plays
                 WHERE scope = ?1 AND provider = ?2 AND track_id = ?3
                   AND played_at BETWEEN ?4 AND ?5
             )",
        )
        .and_then(|mut statement| statement.query_row(near, |row| row.get(0)))
        .context("cannot look for a play in the history")
}

#[cfg(test)]
mod tests {
    use super::*;
    use music::TrackId;

    /// A play log of its own, in a temporary file, with the tables the app keeps.
    fn log() -> (tempfile::TempDir, Connection) {
        let directory = tempfile::tempdir().expect("cannot make a temporary directory");
        let database = storage::Database::play_log_at(directory.path().join("plays.sqlite"));
        let connection = database.open().expect("cannot open the play log");
        (directory, connection)
    }

    /// A song as a provider lists it.
    fn track(id: &str, name: &str) -> Track {
        Track {
            id: Some(TrackId::from(id)),
            name: name.to_owned(),
            playable: true,
            artists: "The Beatles".into(),
            album: "Abbey Road".into(),
            duration: std::time::Duration::from_secs(185),
            ..Default::default()
        }
    }

    #[test]
    fn a_saved_play_keeps_its_fields_and_its_time() {
        let (_directory, mut connection) = log();
        let song = track("one", "Yesterday");
        save(
            &mut connection,
            "youtube:guest",
            "youtube",
            &song,
            1_700_000_000_000,
        )
        .unwrap();

        let plays = load(&connection, "youtube:guest").unwrap();
        assert_eq!(plays.len(), 1);
        assert_eq!(plays[0].id.as_ref().unwrap(), "one");
        assert_eq!(plays[0].name, "Yesterday");
        assert_eq!(&*plays[0].artists, "The Beatles");
        assert_eq!(&*plays[0].album, "Abbey Road");
        assert_eq!(plays[0].added_at, Some(1_700_000_000));
    }

    #[test]
    fn the_provider_s_own_plays_are_kept_once() {
        let (_directory, mut connection) = log();
        let song = track("one", "Yesterday");
        let mut plays = Plays {
            tracks: vec![song.clone()],
            dated: true,
            ..Default::default()
        };
        plays.tracks[0].added_at = Some(1_700_000_000);

        let kept = remember(
            &mut connection,
            "youtube:guest",
            Some("youtube"),
            &mut plays,
        );
        assert_eq!(kept.len(), 1);
        assert!(plays.tracks.is_empty());

        let mut again = Plays {
            tracks: vec![song],
            dated: true,
            ..Default::default()
        };
        again.tracks[0].added_at = Some(1_700_000_000);
        let kept = remember(
            &mut connection,
            "youtube:guest",
            Some("youtube"),
            &mut again,
        );
        assert!(kept.is_empty());
        assert_eq!(load(&connection, "youtube:guest").unwrap().len(), 1);
    }

    #[test]
    fn a_removed_play_does_not_come_back_and_an_undo_puts_it_back() {
        let (_directory, mut connection) = log();
        let song = track("one", "Yesterday");
        save(
            &mut connection,
            "youtube:guest",
            "youtube",
            &song,
            1_700_000_000_000,
        )
        .unwrap();

        let mut played = song.clone();
        played.added_at = Some(1_700_000_000);
        let rows = remove(&mut connection, "youtube:guest", &played).unwrap();
        assert_eq!(rows.len(), 1);
        assert!(load(&connection, "youtube:guest").unwrap().is_empty());

        let mut plays = Plays {
            tracks: vec![played.clone()],
            dated: true,
            ..Default::default()
        };
        let kept = remember(
            &mut connection,
            "youtube:guest",
            Some("youtube"),
            &mut plays,
        );
        assert!(kept.is_empty());

        restore(&mut connection, &rows).unwrap();
        assert_eq!(load(&connection, "youtube:guest").unwrap().len(), 1);
    }

    #[test]
    fn a_cleared_history_stays_cleared() {
        let (_directory, mut connection) = log();
        let song = track("one", "Yesterday");
        save(
            &mut connection,
            "youtube:guest",
            "youtube",
            &song,
            1_700_000_000_000,
        )
        .unwrap();

        wipe(&mut connection, "youtube:guest").unwrap();
        assert!(load(&connection, "youtube:guest").unwrap().is_empty());

        let mut plays = Plays {
            tracks: vec![song],
            dated: true,
            ..Default::default()
        };
        plays.tracks[0].added_at = Some(1_700_000_000);
        let kept = remember(
            &mut connection,
            "youtube:guest",
            Some("youtube"),
            &mut plays,
        );
        assert!(kept.is_empty());
        assert!(load(&connection, "youtube:guest").unwrap().is_empty());
    }

    #[test]
    fn the_provider_s_plays_fold_in_after_the_local_log() {
        let mut local = vec![track("one", "Yesterday")];
        local[0].added_at = Some(1_700_000_000);
        let recent = vec![track("one", "Yesterday"), track("two", "Come Together")];

        let plays = merge_recent(Ok(recent), local, 10);
        assert_eq!(plays.len(), 2);
        assert_eq!(plays[0].id.as_ref().unwrap(), "one");
        assert_eq!(plays[1].id.as_ref().unwrap(), "two");
    }
}
