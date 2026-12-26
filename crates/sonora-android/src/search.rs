//! The search the Android app offers: the provider's suggestions while a query is typed, the
//! results of a submitted query, and the history of the hits the listener chose.
//!
//! The rules that rank the answers and file the chosen ones are the shared ones in
//! `logic::search`, so the Android app and the desktop app rank the same answers the same way
//! and keep their history the same way.

use std::sync::Arc;

use anyhow::{Context as _, Result};
use logic::search::Hit;
use storage::Database;

use crate::dto::{SearchHistoryDto, SearchHitDto, SearchSuggestionsDto};

/// How many hits the panel suggests while a query is typed.
pub(crate) const SUGGESTED: usize = 6;

/// How many entries of the search history the panel lists.
pub(crate) const PAST: usize = 8;

/// The search history of the Android app, below its private data directory.
pub(crate) struct SearchHistory {
    database: Database,
}

impl SearchHistory {
    /// Opens the search history of one app installation.
    pub(crate) fn at(path: std::path::PathBuf) -> Self {
        Self {
            database: Database::search_history_at(path),
        }
    }

    /// The hits the listener chose, newest first.
    pub(crate) fn recent(&self) -> Result<Vec<Hit>> {
        let scope = Self::scope()?;
        let connection = self.open()?;
        logic::search::load(&connection, &scope)
    }

    /// Files a hit at the top of the history, dropping an earlier copy of it.
    pub(crate) fn remember(&self, hit: &Hit) -> Result<()> {
        let scope = Self::scope()?;
        let slug = crate::runtime::active_session()?
            .account
            .provider
            .as_str()
            .to_owned();
        let mut connection = self.open()?;
        logic::search::save(&mut connection, &scope, &slug, hit)
    }

    /// Drops the hit with `key` from the history, and says whether the history held it.
    pub(crate) fn forget(&self, key: &str) -> Result<bool> {
        let scope = Self::scope()?;
        let connection = self.open()?;
        logic::search::remove(&connection, &scope, key)
    }

    /// The account the history belongs to.
    fn scope() -> Result<String> {
        let active = crate::runtime::active_session()?;
        Ok(format!(
            "{}:{}:{}",
            active.account.provider.as_str(),
            active.account.slot.as_str(),
            active.catalog.profile.id
        ))
    }

    /// A connection to the search history.
    fn open(&self) -> Result<storage::Pooled> {
        self.database
            .pooled()
            .context("cannot open the search history")
    }
}

/// The hits the provider suggests for `query`, ranked as the desktop app ranks them.
pub(crate) async fn suggest(query: &str) -> Result<SearchSuggestionsDto> {
    let _session = crate::runtime::provider_read_guard().await?;
    let api = crate::runtime::api()?;
    let found = search_provider(&api, query).await;
    if let Some(reason) = failure(&found) {
        return Err(reason);
    }
    let catalog = catalog(found);
    let hits = rank(&catalog, query);
    Ok(SearchSuggestionsDto {
        hits: hits
            .iter()
            .take(SUGGESTED)
            .map(SearchHitDto::from_hit)
            .collect(),
    })
}

/// Returns an error only when every search category failed, so one dropped category
/// still lets the remaining results appear immediately.
pub(crate) fn failure(found: &music::Found) -> Option<anyhow::Error> {
    if found.tracks.is_ok()
        || found.albums.is_ok()
        || found.playlists.is_ok()
        || found.artists.is_ok()
    {
        if let Err(err) = &found.tracks {
            log::warn!("search: tracks failed (showing partial results): {err:#}");
        }
        if let Err(err) = &found.albums {
            log::warn!("search: albums failed (showing partial results): {err:#}");
        }
        if let Err(err) = &found.playlists {
            log::warn!("search: playlists failed (showing partial results): {err:#}");
        }
        if let Err(err) = &found.artists {
            log::warn!("search: artists failed (showing partial results): {err:#}");
        }
        return None;
    }
    let reason = found
        .tracks
        .as_ref()
        .err()
        .or_else(|| found.albums.as_ref().err())
        .or_else(|| found.playlists.as_ref().err())
        .or_else(|| found.artists.as_ref().err())?;
    Some(anyhow::anyhow!("cannot search the provider: {reason:#}"))
}

/// What the provider answered a search with, before it is ranked against the library.
pub(crate) fn catalog(found: music::Found) -> logic::search::Catalog {
    logic::search::Catalog {
        tracks: found.tracks.unwrap_or_default(),
        albums: found.albums.unwrap_or_default(),
        playlists: found.playlists.unwrap_or_default(),
        artists: found.artists.unwrap_or_default(),
        mixed: found.mixed,
    }
}

/// The hits of one search, ranked against the library the app last read.
pub(crate) fn rank(catalog: &logic::search::Catalog, query: &str) -> Vec<Hit> {
    let library = crate::runtime::library();
    let tracks = [library.tracks.as_slice()];
    let albums = [library.albums.as_slice()];
    let playlists = [library.playlists.as_slice()];
    logic::search::rank(
        &tracks,
        &albums,
        &playlists,
        &[],
        catalog,
        &std::collections::HashMap::new(),
        query,
    )
}

/// Asks the provider what it finds for `query`, draining the preview channel so a provider that
/// hands its kinds over as they land is never held up by it.
async fn search_provider(api: &Arc<dyn music::MusicApi>, query: &str) -> music::Found {
    let (preview, mut updates) = tokio::sync::mpsc::channel(4);
    let drained = tokio::spawn(async move { while updates.recv().await.is_some() {} });
    let found = api.suggest(query, preview).await;
    drained.abort();
    found
}

/// The history the listener sees, newest first. The panel lists the newest few, as the desktop
/// app's panel does.
pub(crate) fn history() -> Result<SearchHistoryDto> {
    let hits = crate::runtime::search_history()?.recent()?;
    Ok(SearchHistoryDto {
        hits: hits.iter().take(PAST).map(SearchHitDto::from_hit).collect(),
    })
}

/// Files a chosen hit at the top of the search history.
pub(crate) fn remember(hit: &Hit) -> Result<()> {
    crate::runtime::search_history()?.remember(hit)
}

/// Drops a hit from the search history, and says whether the history held it.
pub(crate) fn forget(key: &str) -> Result<bool> {
    crate::runtime::search_history()?.forget(key)
}
