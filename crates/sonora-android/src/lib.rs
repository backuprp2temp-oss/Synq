//! The JNI bridge between the native Android app and Sonora's portable provider runtime.
//!
//! Expected failures cross the boundary as a small JSON envelope. No provider error or panic
//! is turned into a Java exception, so the Kotlin side always receives a value it can decode.

mod account;
mod apple;
mod core;
mod deezer;
mod dto;
mod history;
mod jellyfin;
mod local;
mod lyrics;
mod plex;
mod radio;
mod remote;
mod runtime;
mod scrobble;
mod search;
mod sessions;
mod soundcloud;
mod spotify;
mod subsonic;
mod tidal;

use std::panic::{AssertUnwindSafe, catch_unwind};

use anyhow::{Context as _, Result};
use jni::errors::ThrowRuntimeExAndDefault;
use jni::objects::{JByteArray, JClass, JObject, JString};
use jni::refs::Reference as _;
use jni::sys::{jboolean, jdouble, jint, jlong, jstring};
use jni::{Env, EnvUnowned};
use serde::Serialize;

/// The version of the JSON contract shared by the Kotlin and Rust sides.
const PROTOCOL_VERSION: u32 = 2;

/// The successful JSON envelope returned by every JSON-valued native method.
#[derive(Debug, Serialize)]
struct SuccessEnvelope<T> {
    ok: bool,
    version: u32,
    value: T,
}

/// The failed JSON envelope returned by every JSON-valued native method.
#[derive(Debug, Serialize)]
struct ErrorEnvelope {
    ok: bool,
    version: u32,
    error: String,
    code: &'static str,
    retryable: bool,
}

/// Initializes the YouTube guest client below the Android app's cache directory.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeInitialize<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    cache_dir: JString<'local>,
    data_dir: JString<'local>,
    context: JObject<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            initialize_tls(env, context)?;
            let cache_dir = read_java_string(env, &cache_dir)?;
            let data_dir = read_java_string(env, &data_dir)?;
            core::initialize(&cache_dir, &data_dir)
        });
        java_string(env, body)
    })
}

/// Finds the YouTube profiles available in one browser cookie session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeDiscoverYouTubeAccounts<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    cookie_header: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let cookie_header = read_java_string(env, &cookie_header)?;
            core::block_on(core::discover_youtube_accounts(&cookie_header))
        });
        java_string(env, body)
    })
}

/// Validates one selected YouTube profile without changing the active provider session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePrepareYouTubeSession<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    cookie_header: JString<'local>,
    account_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let cookie_header = read_java_string(env, &cookie_header)?;
            let account_id = read_java_string(env, &account_id)?;
            core::block_on(core::prepare_youtube_session(&cookie_header, &account_id))
        });
        java_string(env, body)
    })
}

/// Makes the prepared YouTube profile active after Android persists its credential.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCommitYouTubeSession<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    account_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let account_id = read_java_string(env, &account_id)?;
            anyhow::ensure!(
                !account_id.is_empty(),
                "the YouTube account id cannot be empty"
            );
            core::block_on(core::commit_prepared_youtube_session(&account_id))
        });
        java_string(env, body)
    })
}

/// Drops a prepared YouTube session without changing the active provider session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeDiscardPreparedYouTubeSession<
    'local,
>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::discard_prepared_youtube_session()));
        java_string(env, body)
    })
}

/// Returns the active provider session for Android's reconciliation path.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCurrentSession<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::current_session()));
        java_string(env, body)
    })
}

/// Signs out of YouTube and returns to the guest session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSignOutYouTube<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::sign_out_youtube()));
        java_string(env, body)
    })
}

/// Returns every provider and account the app knows about.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeProviders<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(core::providers);
        java_string(env, body)
    })
}

/// Validates one provider account without changing the active provider session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePrepareAccountSession<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    provider: JString<'local>,
    payload: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let provider = read_java_string(env, &provider)?;
            let payload = read_java_string(env, &payload)?;
            core::block_on(core::prepare_account_session(&provider, &payload))
        });
        java_string(env, body)
    })
}

/// Starts a Plex sign-in and answers with the pin and the address it is approved at.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeStartPlexSignIn<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    device: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let device = read_java_string(env, &device)?;
            core::block_on(core::start_plex_sign_in(&device))
        });
        java_string(env, body)
    })
}

/// Where the Plex sign-in stands.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePlexSignInStatus<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::plex_sign_in_status()));
        java_string(env, body)
    })
}

/// The listener chose the server the Plex account is read from.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeChoosePlexServer<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::choose_plex_server(&id))
        });
        java_string(env, body)
    })
}

/// The listener chose the music library the Plex account shows.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeChoosePlexSection<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let key = read_java_string(env, &key)?;
            core::block_on(core::choose_plex_section(&key))
        });
        java_string(env, body)
    })
}

/// Starts a Tidal sign-in and answers with the code and the address it is approved at.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeStartTidalSignIn<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::start_tidal_sign_in()));
        java_string(env, body)
    })
}

/// Where the Tidal sign-in stands.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeTidalSignInStatus<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::tidal_sign_in_status()));
        java_string(env, body)
    })
}

/// Leaves the Tidal sign-in, which lets the code the listener never approved expire.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeDiscardTidalSignIn<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::discard_tidal_sign_in()));
        java_string(env, body)
    })
}

/// The credential one provider's session holds now.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeAccountCredential<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    provider: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let provider = read_java_string(env, &provider)?;
            core::account_credential(&provider)
        });
        java_string(env, body)
    })
}

/// Makes the prepared account active after Android persists its credential.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCommitAccountSession<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    provider: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let provider = read_java_string(env, &provider)?;
            core::block_on(core::commit_prepared_account_session(&provider))
        });
        java_string(env, body)
    })
}

/// Drops a prepared account session without changing the active provider session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeDiscardPreparedAccountSession<
    'local,
>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    provider: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let provider = read_java_string(env, &provider)?;
            core::block_on(core::discard_prepared_account_session(&provider))
        });
        java_string(env, body)
    })
}

/// Signs out of a provider account and returns to the guest session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSignOutAccount<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    provider: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let provider = read_java_string(env, &provider)?;
            core::block_on(core::sign_out_account(&provider))
        });
        java_string(env, body)
    })
}

/// Searches YouTube Music for songs.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSearch<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    query: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let query = read_java_string(env, &query)?;
            core::block_on(core::search(&query))
        });
        java_string(env, body)
    })
}

/// Reads the sections of one track that are not music, such as a sponsor read.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSkipSegments<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            core::block_on(core::skip_segments(&track_id))
        });
        java_string(env, body)
    })
}

/// Reads which of the given songs the provider marks as made by AI.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeAiMarkedTracks<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    tracks: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let tracks = read_java_string(env, &tracks)?;
            let tracks: Vec<crate::dto::TrackDto> = serde_json::from_str(&tracks)
                .context("cannot read the songs the provider is asked about")?;
            core::block_on(core::ai_marked_tracks(tracks))
        });
        java_string(env, body)
    })
}

/// Asks the selected provider what it suggests for a typed query.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSuggest<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    query: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let query = read_java_string(env, &query)?;
            core::block_on(core::suggest(&query))
        });
        java_string(env, body)
    })
}

/// Reads the hits the listener chose out of earlier searches.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSearchHistory<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::search_history()));
        java_string(env, body)
    })
}

/// Files a chosen search hit at the top of the search history.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRememberSearchHit<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    hit: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let hit = read_java_string(env, &hit)?;
            let hit: crate::dto::SearchHitDto =
                serde_json::from_str(&hit).context("cannot read the chosen search hit")?;
            core::block_on(core::remember_search_hit(&hit))
        });
        java_string(env, body)
    })
}

/// Drops a search hit from the history.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeForgetSearchHit<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let key = read_java_string(env, &key)?;
            core::block_on(core::forget_search_hit(&key))
        });
        java_string(env, body)
    })
}

/// Reads the guest session's home page.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeHome<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::home()));
        java_string(env, body)
    })
}

/// Reads the selected provider's saved library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeLibrary<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::library()));
        java_string(env, body)
    })
}

/// Takes the listener's own music from the platform's media index.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetLocalLibrary<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    songs: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let songs = read_java_string(env, &songs)?;
            let songs: Vec<crate::dto::LocalSongDto> =
                serde_json::from_str(&songs).context("cannot read the songs of the device")?;
            core::set_local_library(songs)
        });
        java_string(env, body)
    })
}

/// Reads the guest catalog's browse categories.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeGenres<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::genres()));
        java_string(env, body)
    })
}

/// Reads one browse category and its shelves.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeGenre<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::genre(&id))
        });
        java_string(env, body)
    })
}

/// Reads one shelf of the provider's home feed in full.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeShelf<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    name: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let name = read_java_string(env, &name)?;
            core::block_on(core::shelf(&name))
        });
        java_string(env, body)
    })
}

/// Reads the page of what the provider's editors picked as new.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeEditorsPicks<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::editors_picks()));
        java_string(env, body)
    })
}

/// Reads a playlist and its tracks.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::playlist(&id))
        });
        java_string(env, body)
    })
}

/// Reads an album and its tracks.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeAlbum<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::album(&id))
        });
        java_string(env, body)
    })
}

/// Reads the releases a page lists as related, and the artists similar to the one on it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeAlbumCatalogue<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
    artist_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            let artist_id = read_java_string(env, &artist_id)?;
            let artist_id = (!artist_id.is_empty()).then_some(artist_id);
            core::block_on(core::album_catalogue(&id, artist_id.as_deref()))
        });
        java_string(env, body)
    })
}

/// Reads an artist page.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeArtist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::artist(&id))
        });
        java_string(env, body)
    })
}

/// Reads the rest of an artist page: releases, songs, appearances and playlists.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeArtistCatalogue<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::artist_catalogue(&id))
        });
        java_string(env, body)
    })
}

/// Reads one song's page.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeTrack<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::track(&id))
        });
        java_string(env, body)
    })
}

/// Reads the comments listeners left on one song.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSongComments<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::song_comments(&id))
        });
        java_string(env, body)
    })
}

/// Likes a comment on one song, or takes the like back.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetCommentLiked<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    comment_id: JString<'local>,
    liked: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            let comment_id = read_java_string(env, &comment_id)?;
            core::block_on(core::set_comment_liked(&track_id, &comment_id, liked))
        });
        java_string(env, body)
    })
}

/// Writes a comment on one song, or answers another one.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePostComment<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    post: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            let post = read_java_string(env, &post)?;
            let post: crate::dto::CommentPostDto =
                serde_json::from_str(&post).context("cannot read the comment")?;
            core::block_on(core::post_comment(&track_id, &post))
        });
        java_string(env, body)
    })
}

/// Deletes a comment the listener wrote on one song.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeDeleteComment<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    comment_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            let comment_id = read_java_string(env, &comment_id)?;
            core::block_on(core::delete_comment(&track_id, &comment_id))
        });
        java_string(env, body)
    })
}

/// Looks up a public cover for one song by name.
///
/// The names of the song cross the boundary, since a song of the listener's own files is no
/// provider's song and the core cannot ask one about it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeFindPublicCover<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    query: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let query = read_java_string(env, &query)?;
            let query: crate::dto::CoverQueryDto =
                serde_json::from_str(&query).context("cannot read the cover query")?;
            core::block_on(core::find_public_cover(&query))
        });
        java_string(env, body)
    })
}

/// Uploads a picture to the cover server and answers the public address it is kept at.
///
/// The picture is a file of the app's own, since Android reads a picked picture into the
/// app's private directory before the core sees it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeUploadPublicCover<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    path: JString<'local>,
    server: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let path = read_java_string(env, &path)?;
            let server = read_java_string(env, &server)?;
            core::block_on(core::upload_public_cover(&path, &server))
        });
        java_string(env, body)
    })
}

/// Reads the lyrics of one song from every source that answers.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeLyrics<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
    request: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            let request = read_lyrics_request(env, &request)?;
            core::block_on(core::lyrics(&id, &request))
        });
        java_string(env, body)
    })
}

/// Reads the radio of one song from the selected provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeTrackRadio<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    request: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            let request = read_radio_request(env, &request)?;
            core::block_on(core::track_radio(&track_id, &request))
        });
        java_string(env, body)
    })
}

/// Reads the radio of one collection from the selected provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCollectionRadio<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    seed: JString<'local>,
    id: JString<'local>,
    request: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let seed = read_java_string(env, &seed)?;
            let seed: music::RadioSeed = serde_json::from_value(serde_json::Value::String(seed))
                .context("cannot read the radio's seed")?;
            let id = read_java_string(env, &id)?;
            let request = read_radio_request(env, &request)?;
            core::block_on(core::collection_radio(seed, &id, &request))
        });
        java_string(env, body)
    })
}

/// Saves or unsaves one song in the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetTrackSaved<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    saved: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            core::block_on(core::set_track_saved(&track_id, saved))
        });
        java_string(env, body)
    })
}

/// Saves or unsaves one release in the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetAlbumSaved<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    album_id: JString<'local>,
    saved: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let album_id = read_java_string(env, &album_id)?;
            core::block_on(core::set_album_saved(&album_id, saved))
        });
        java_string(env, body)
    })
}

/// Saves or unsaves one artist in the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetArtistSaved<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    artist_id: JString<'local>,
    saved: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let artist_id = read_java_string(env, &artist_id)?;
            core::block_on(core::set_artist_saved(&artist_id, saved))
        });
        java_string(env, body)
    })
}

/// Creates a playlist in the selected provider's library and answers its id.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCreatePlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    name: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let name = read_java_string(env, &name)?;
            core::block_on(core::create_playlist(&name))
        });
        java_string(env, body)
    })
}

/// Renames a playlist in the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRenamePlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
    name: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            let name = read_java_string(env, &name)?;
            core::block_on(core::rename_playlist(&playlist_id, &name))
        });
        java_string(env, body)
    })
}

/// Deletes a playlist from the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeDeletePlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            core::block_on(core::delete_playlist(&playlist_id))
        });
        java_string(env, body)
    })
}

/// Saves or unsaves a playlist in the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetPlaylistSaved<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
    saved: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            core::block_on(core::set_playlist_saved(&playlist_id, saved))
        });
        java_string(env, body)
    })
}

/// Adds one song to a playlist in the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeAddTrackToPlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
    track_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            let track_id = read_java_string(env, &track_id)?;
            core::block_on(core::add_track_to_playlist(&playlist_id, &track_id))
        });
        java_string(env, body)
    })
}

/// Removes one song from a playlist in the selected provider's library.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoveTrackFromPlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
    track_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            let track_id = read_java_string(env, &track_id)?;
            core::block_on(core::remove_track_from_playlist(&playlist_id, &track_id))
        });
        java_string(env, body)
    })
}

/// Puts a playlist's songs in the order the listener chose.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeReorderPlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    request: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let request = read_java_string(env, &request)?;
            let request: crate::dto::PlaylistOrderRequest =
                serde_json::from_str(&request).context("cannot read the playlist order")?;
            core::block_on(core::reorder_playlist(&request))
        });
        java_string(env, body)
    })
}

/// Makes a playlist public or private.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetPlaylistPublic<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
    public: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            core::block_on(core::set_playlist_public(&playlist_id, public))
        });
        java_string(env, body)
    })
}

/// Changes the cover of a playlist, and renames it when a name is given.
///
/// The picture crosses the boundary as bytes, since a cover is a picture and not a word. A
/// missing picture asks the provider to put its own cover back.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeEditPlaylistAppearance<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
    name: JString<'local>,
    image: JByteArray<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            let name = read_optional_java_string(env, &name)?;
            let image = read_java_bytes(env, &image)?;
            core::block_on(core::edit_playlist_appearance(
                &playlist_id,
                name.as_deref(),
                image.as_deref(),
            ))
        });
        java_string(env, body)
    })
}

/// Reads the folders the listener files playlists into, and the playlists in them.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePlaylistOutline<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::playlist_outline()));
        java_string(env, body)
    })
}

/// Makes an empty playlist folder, and answers its id.
///
/// The folder goes inside the parent the app names, or at the top level when there is none.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCreatePlaylistFolder<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    name: JString<'local>,
    parent: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let name = read_java_string(env, &name)?;
            let parent = read_optional_java_string(env, &parent)?;
            core::block_on(core::create_playlist_folder(&name, parent.as_deref()))
        });
        java_string(env, body)
    })
}

/// Renames a playlist folder.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRenamePlaylistFolder<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    folder: JString<'local>,
    name: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let folder = read_java_string(env, &folder)?;
            let name = read_java_string(env, &name)?;
            core::block_on(core::rename_playlist_folder(&folder, &name))
        });
        java_string(env, body)
    })
}

/// Deletes a playlist folder.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeDeletePlaylistFolder<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    folder: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let folder = read_java_string(env, &folder)?;
            core::block_on(core::delete_playlist_folder(&folder))
        });
        java_string(env, body)
    })
}

/// Moves a playlist or a folder into a folder, or back to the top level.
///
/// The kind says what moves, since a playlist and a folder are told apart by the provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeMoveToFolder<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    kind: JString<'local>,
    entry: JString<'local>,
    folder: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let kind = read_java_string(env, &kind)?;
            let entry = read_java_string(env, &entry)?;
            let folder = read_optional_java_string(env, &folder)?;
            core::block_on(core::move_to_folder(&kind, &entry, folder.as_deref()))
        });
        java_string(env, body)
    })
}

/// Reads the rows the provider keeps pins of its own for.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePinTargets<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::pin_targets()));
        java_string(env, body)
    })
}

/// Changes one pin in the provider's own list.
///
/// The kind says what is pinned, since a playlist and an album are told apart by the
/// provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetPinned<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    kind: JString<'local>,
    id: JString<'local>,
    pinned: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let kind = read_java_string(env, &kind)?;
            let id = read_java_string(env, &id)?;
            core::block_on(core::set_pinned(&kind, &id, pinned))
        });
        java_string(env, body)
    })
}

/// Reads the internet radio stations the provider keeps.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRadioStations<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::radio_stations()));
        java_string(env, body)
    })
}

/// Adds a station to the provider's own list.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeAddRadioStation<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    draft: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let draft = read_java_string(env, &draft)?;
            let draft: crate::dto::StationDraftDto =
                serde_json::from_str(&draft).context("cannot read the station")?;
            core::block_on(core::add_radio_station(draft))
        });
        java_string(env, body)
    })
}

/// Changes a station the provider keeps.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeEditRadioStation<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
    draft: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            let draft = read_java_string(env, &draft)?;
            let draft: crate::dto::StationDraftDto =
                serde_json::from_str(&draft).context("cannot read the station")?;
            core::block_on(core::edit_radio_station(&id, draft))
        });
        java_string(env, body)
    })
}

/// Takes a station out of the provider's own list.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoveRadioStation<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let id = read_java_string(env, &id)?;
            core::block_on(core::remove_radio_station(&id))
        });
        java_string(env, body)
    })
}

/// Reads the stations of a list another player wrote.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeStationList<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    text: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let text = read_java_string(env, &text)?;
            core::station_list(&text)
        });
        java_string(env, body)
    })
}

/// Reads one playlist's smart rules.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSmartPlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            core::block_on(core::smart_playlist(&playlist_id))
        });
        java_string(env, body)
    })
}

/// Creates a smart playlist from the rules the app wrote.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCreateSmartPlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    name: JString<'local>,
    rules: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let name = read_java_string(env, &name)?;
            let rules = read_java_string(env, &rules)?;
            let rules: crate::dto::SmartRulesDto =
                serde_json::from_str(&rules).context("cannot read the rules")?;
            core::block_on(core::create_smart_playlist(&name, rules))
        });
        java_string(env, body)
    })
}

/// Saves the fields of an owned smart playlist.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeUpdateSmartPlaylist<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    playlist_id: JString<'local>,
    update: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let playlist_id = read_java_string(env, &playlist_id)?;
            let update = read_java_string(env, &update)?;
            let update: crate::dto::SmartPlaylistUpdateDto =
                serde_json::from_str(&update).context("cannot read the edit")?;
            core::block_on(core::update_smart_playlist(&playlist_id, update))
        });
        java_string(env, body)
    })
}

/// The fields and operators the provider's smart playlists take.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSmartVocabulary<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::smart_vocabulary()));
        java_string(env, body)
    })
}

/// Reads the songs the listener played recently.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRecentlyPlayed<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::recently_played()));
        java_string(env, body)
    })
}

/// Reads the listening history: the plays made here and the provider's own plays.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeHistory<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::history()));
        java_string(env, body)
    })
}

/// Records a play made on this device.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRecordPlay<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track = read_java_string(env, &track)?;
            let request: crate::dto::PlayedTrackRequest =
                serde_json::from_str(&track).context("cannot read the played song")?;
            core::block_on(core::record_play(&request))
        });
        java_string(env, body)
    })
}

/// Removes one play from the listening history.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemovePlay<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    played_at: jlong,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            core::block_on(core::remove_play(&track_id, played_at))
        });
        java_string(env, body)
    })
}

/// Puts a removed play back into the listening history.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRestorePlay<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    token: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let token = read_java_string(env, &token)?;
            core::block_on(core::restore_play(&token))
        });
        java_string(env, body)
    })
}

/// Deletes every play of the account.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeClearHistory<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::clear_history()));
        java_string(env, body)
    })
}

/// Every scrobbling service the app offers, with the account it holds.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeScrobbleServices<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(core::scrobble_services);
        java_string(env, body)
    })
}

/// Links one scrobbling service with what the listener typed.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeConnectScrobble<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    service: JString<'local>,
    secret: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let service = read_java_string(env, &service)?;
            let secret = read_java_string(env, &secret)?;
            core::block_on(core::connect_scrobble(&service, &secret))
        });
        java_string(env, body)
    })
}

/// Starts the approval a browser-based scrobbling link needs.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeBeginScrobbleLink<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    service: JString<'local>,
    secret: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let service = read_java_string(env, &service)?;
            let secret = read_java_string(env, &secret)?;
            core::block_on(core::begin_scrobble_link(&service, &secret))
        });
        java_string(env, body)
    })
}

/// Answers where a browser-based scrobbling link stands.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeScrobbleLinkStatus<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    service: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let service = read_java_string(env, &service)?;
            core::scrobble_link_status(&service)
        });
        java_string(env, body)
    })
}

/// Gives up a browser-based scrobbling link.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeCancelScrobbleLink<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    service: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let service = read_java_string(env, &service)?;
            core::cancel_scrobble_link(&service)
        });
        java_string(env, body)
    })
}

/// Takes an account the app kept and starts serving the service with it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetScrobbleAccount<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    service: JString<'local>,
    account: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let service = read_java_string(env, &service)?;
            let account = read_java_string(env, &account)?;
            core::set_scrobble_account(&service, &account)
        });
        java_string(env, body)
    })
}

/// Forgets one scrobbling service's account and the listens still waiting for it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeForgetScrobbleAccount<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    service: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let service = read_java_string(env, &service)?;
            core::forget_scrobble_account(&service)
        });
        java_string(env, body)
    })
}

/// Turns submissions to one scrobbling service on or off.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetScrobblingEnabled<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    service: JString<'local>,
    enabled: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let service = read_java_string(env, &service)?;
            core::set_scrobbling_enabled(&service, enabled)
        });
        java_string(env, body)
    })
}

/// Chooses how much of a song has to play before it counts as a listen.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetScrobbleThreshold<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    percent: jint,
    full_play: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::set_scrobble_threshold(i64::from(percent), full_play));
        java_string(env, body)
    })
}

/// Applies what the player says about the song in hand.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeScrobbleEvent<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    event: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let event = read_java_string(env, &event)?;
            core::scrobble_event(&event)
        });
        java_string(env, body)
    })
}

/// Resolves a track to a playable HTTP audio stream.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeStreamSource<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    quality: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            let quality = read_java_string(env, &quality)?;
            core::block_on(core::stream_source(&track_id, quality_id(&quality)))
        });
        java_string(env, body)
    })
}

/// The stream level named by `id`, or the best one when the name is unknown.
fn quality_id(id: &str) -> music::Quality {
    music::Quality::from_id(id).unwrap_or_default()
}

/// The gain a track of this loudness plays at.
///
/// A peak that is not a positive number means the source did not say how loud the track peaks.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeLoudnessGain<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    lufs: jdouble,
    peak: jdouble,
    normalise: jboolean,
) -> jdouble {
    with_jni_env(env, |_env| core::loudness_gain(lufs, peak, normalise))
}

/// Takes the proof-of-origin binding the YouTube client is waiting on.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeTakePoTokenRequest<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let request = guarded(|| Ok(core::take_potoken_request()));
        match request {
            Ok(Some(binding)) => java_string(env, binding),
            Ok(None) | Err(_) => std::ptr::null_mut(),
        }
    })
}

/// Gives a freshly minted proof-of-origin token to the YouTube client.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeGivePoToken<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    binding: JString<'local>,
    token: JString<'local>,
) {
    with_jni_env(env, |env| {
        let _ = guarded(|| -> Result<()> {
            let binding = read_java_string(env, &binding)?;
            let token = read_java_string(env, &token)?;
            core::give_potoken(&binding, &token);
            Ok(())
        });
    });
}

/// Records that minting a proof-of-origin token failed.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativePoTokenFailed<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) {
    with_jni_env(env, |_env| {
        let _ = guarded(|| -> Result<()> {
            core::potoken_failed();
            Ok(())
        });
    });
}

/// Reports whether a fresh proof-of-origin token exists for a binding.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeHasPoToken<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    binding: JString<'local>,
) -> bool {
    with_jni_env(env, |env| {
        guarded(|| -> Result<bool> {
            let binding = read_java_string(env, &binding)?;
            Ok(core::has_potoken(&binding))
        })
        .unwrap_or(false)
    })
}

/// Runs an operation and turns both its error and any panic into the failed JSON envelope.
fn json_operation<T: Serialize>(operation: impl FnOnce() -> Result<T>) -> String {
    match guarded(operation) {
        Ok(value) => success(value),
        Err(error) => failure(&error),
    }
}

/// Runs an operation without letting a panic cross the JNI boundary.
///
/// The panic's own message is kept, so a failure Android has to report names the place it
/// happened rather than only saying that something went wrong.
fn guarded<T>(operation: impl FnOnce() -> Result<T>) -> Result<T> {
    catch_unwind(AssertUnwindSafe(operation)).map_err(|panic| {
        let detail = panic
            .downcast_ref::<&str>()
            .map(|text| (*text).to_owned())
            .or_else(|| panic.downcast_ref::<String>().cloned())
            .unwrap_or_else(|| "the reason was not given".to_owned());
        anyhow::anyhow!("native operation panicked: {detail}")
    })?
}

/// Gives Android's certificate verifier the application context it needs.
#[cfg(target_os = "android")]
fn initialize_tls(env: &mut Env<'_>, context: JObject<'_>) -> Result<()> {
    if let Err(error) = rustls_platform_verifier::android::init_with_env(env, context) {
        if env.exception_check() {
            env.exception_clear();
        }
        return Err(
            anyhow::Error::new(error).context("cannot initialize Android certificate verification")
        );
    }
    Ok(())
}

/// Leaves host builds without an Android certificate verifier to initialize.
#[cfg(not(target_os = "android"))]
fn initialize_tls(_env: &mut Env<'_>, _context: JObject<'_>) -> Result<()> {
    Ok(())
}

/// Reads a Java string without raising a Java exception for an ordinary conversion failure.
fn read_java_string(env: &mut Env<'_>, value: &JString<'_>) -> Result<String> {
    match value.try_to_string(env) {
        Ok(value) => Ok(value),
        Err(error) => {
            env.exception_clear();
            Err(anyhow::Error::new(error).context("cannot read the Java string"))
        }
    }
}

/// Reads a Java string that the app may leave out.
///
/// A missing string means the app did not choose one, rather than that something went wrong.
fn read_optional_java_string(env: &mut Env<'_>, value: &JString<'_>) -> Result<Option<String>> {
    if value.is_null() {
        return Ok(None);
    }
    read_java_string(env, value).map(Some)
}

/// Reads the bytes of a Java byte array that the app may leave out.
///
/// A missing array means the app sent no picture, rather than that something went wrong.
fn read_java_bytes(env: &mut Env<'_>, value: &JByteArray<'_>) -> Result<Option<Vec<u8>>> {
    if value.is_null() {
        return Ok(None);
    }
    env.convert_byte_array(value)
        .map(Some)
        .map_err(|error| anyhow::Error::new(error).context("cannot read the Java byte array"))
}

/// Reads what the app knows of the station it is following.
///
/// A blank request means the station starts from the beginning.
fn read_radio_request(env: &mut Env<'_>, value: &JString<'_>) -> Result<crate::dto::RadioRequest> {
    let body = read_java_string(env, value)?;
    parse_radio_request(&body)
}

/// Reads the request the app sends when it asks for the next stretch of a station.
///
/// A blank request means the station starts from the beginning.
fn parse_radio_request(body: &str) -> Result<crate::dto::RadioRequest> {
    if body.trim().is_empty() {
        return Ok(crate::dto::RadioRequest::default());
    }
    serde_json::from_str(body).context("cannot read the radio's request")
}

/// Reads the lyrics settings the app sends with the question.
///
/// A blank request means the app did not choose any, so the default settings are used.
fn read_lyrics_request(
    env: &mut Env<'_>,
    value: &JString<'_>,
) -> Result<crate::dto::LyricsRequest> {
    let body = read_java_string(env, value)?;
    parse_lyrics_request(&body)
}

/// Reads the lyrics settings the app sent with the question.
///
/// A blank request means the app did not choose any, so the default settings are used.
fn parse_lyrics_request(body: &str) -> Result<crate::dto::LyricsRequest> {
    if body.trim().is_empty() {
        return Ok(crate::dto::LyricsRequest::default());
    }
    serde_json::from_str(body).context("cannot read the lyrics settings")
}

/// Encodes the successful JSON envelope.
fn success<T: Serialize>(value: T) -> String {
    serde_json::to_string(&SuccessEnvelope {
        ok: true,
        version: PROTOCOL_VERSION,
        value,
    })
    .unwrap_or_else(|error| failure(&anyhow::Error::new(error)))
}

/// Encodes the failed JSON envelope.
fn failure(error: &anyhow::Error) -> String {
    let (code, retryable) = classify_error(error);
    serde_json::to_string(&ErrorEnvelope {
        ok: false,
        version: PROTOCOL_VERSION,
        error: format!("{error:#}"),
        code,
        retryable,
    })
    .unwrap_or_else(|_| {
        r#"{"ok":false,"version":2,"error":"cannot encode the native result","code":"provider","retryable":false}"#
            .to_owned()
    })
}

/// Classifies a provider failure into a stable code the Android UI can act on.
fn classify_error(error: &anyhow::Error) -> (&'static str, bool) {
    let reason = format!("{error:#}");
    if let Some(failure) = error
        .chain()
        .find_map(|cause| cause.downcast_ref::<music::SignInFailure>())
    {
        return match failure.0 {
            music::SignInProblem::Credentials
            | music::SignInProblem::Password
            | music::SignInProblem::Refused => ("authentication", false),
            music::SignInProblem::Premium | music::SignInProblem::Subscription => {
                ("subscription_required", false)
            }
            music::SignInProblem::Network => ("network", true),
            music::SignInProblem::Blocked => ("network_blocked", false),
            music::SignInProblem::Region | music::SignInProblem::Cancelled => ("provider", false),
        };
    }
    if error
        .chain()
        .any(|cause| cause.downcast_ref::<music::Unsubscribed>().is_some())
    {
        return ("subscription_required", false);
    }
    if music::trouble::blocked(&reason) {
        return ("network_blocked", false);
    }
    if music::trouble::busy(&reason) {
        return ("rate_limited", true);
    }
    if music::trouble::offline(&reason) || music::trouble::timed_out(&reason) {
        return ("network", true);
    }
    ("provider", false)
}

/// Gives a Rust string to Java, or null when the JNI runtime cannot allocate one.
fn java_string(env: &mut Env<'_>, value: String) -> jstring {
    match env.new_string(value) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

/// Returns every track id the listener reposted on the active provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRepostedTracks<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::reposted_tracks()));
        java_string(env, body)
    })
}

/// Reposts a track to the listener's followers, or takes the repost back.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSetReposted<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
    reposted: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            core::block_on(core::set_reposted(&track_id, reposted))
        });
        java_string(env, body)
    })
}

/// Finds every song on the active provider matching an ISRC code.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeTracksByIsrc<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    isrc: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let isrc = read_java_string(env, &isrc)?;
            core::block_on(core::tracks_by_isrc(&isrc))
        });
        java_string(env, body)
    })
}

/// Reads a user's public profile and playlists from the active provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeUserProfile<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    user_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let user_id = read_java_string(env, &user_id)?;
            core::block_on(core::user_profile(&user_id))
        });
        java_string(env, body)
    })
}

/// Reads recent releases from followed artists on the active provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeNewReleases<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    days: jlong,
    appearances: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| core::block_on(core::new_releases(days, appearances)));
        java_string(env, body)
    })
}

/// Resolves a shared or deep link to a provider destination.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeResolveLink<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    link: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let link = read_java_string(env, &link)?;
            core::block_on(core::resolve_link(&link))
        });
        java_string(env, body)
    })
}

/// Returns the active Sonora Session snapshot.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSessionStatus<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| Ok(sessions::status()));
        java_string(env, body)
    })
}

/// Opens a new Sonora Session as host.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSessionCreate<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    server: JString<'local>,
    name: JString<'local>,
    provider: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let server = read_java_string(env, &server)?;
            let name = read_java_string(env, &name)?;
            let provider = read_java_string(env, &provider)?;
            core::block_on(sessions::create(&server, &name, &provider, None))
        });
        java_string(env, body)
    })
}

/// Joins an existing Sonora Session by room code.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSessionJoin<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    server: JString<'local>,
    code: JString<'local>,
    name: JString<'local>,
    provider: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let server = read_java_string(env, &server)?;
            let code = read_java_string(env, &code)?;
            let name = read_java_string(env, &name)?;
            let provider = read_java_string(env, &provider)?;
            core::block_on(sessions::join(&server, &code, &name, &provider, None))
        });
        java_string(env, body)
    })
}

/// Leaves the active Sonora Session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSessionLeave<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| Ok(sessions::leave()));
        java_string(env, body)
    })
}

/// Removes a member from the hosted Sonora Session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSessionKick<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    member_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let member_id = read_java_string(env, &member_id)?;
            sessions::kick(&member_id)
        });
        java_string(env, body)
    })
}

/// Publishes playback state and upcoming queue to the active Sonora Session.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeSessionPublish<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    state_json: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let state_json = read_java_string(env, &state_json)?;
            let state: sessions::SessionPlaybackDto =
                serde_json::from_str(&state_json).context("invalid session playback payload")?;
            sessions::publish_state(state)
        });
        java_string(env, body)
    })
}

/// Returns remote-control status and discovered devices for the active provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteStatus<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| Ok(remote::status()));
        java_string(env, body)
    })
}

/// Enables or disables remote-control discovery on the active provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteSetEnabled<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    enabled: jboolean,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| remote::set_enabled(enabled));
        java_string(env, body)
    })
}

/// Transfers playback to another controllable device on the active provider.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteTransfer<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    device_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let device_id = read_java_string(env, &device_id)?;
            remote::transfer(&device_id)
        });
        java_string(env, body)
    })
}

/// Sends a transport control command to another controllable device.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteControl<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    device_id: JString<'local>,
    action: JString<'local>,
    value: jdouble,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let device_id = read_java_string(env, &device_id)?;
            let action = read_java_string(env, &action)?;
            let value = if value.is_nan() { None } else { Some(value) };
            remote::control(&device_id, &action, value)
        });
        java_string(env, body)
    })
}

/// Starts a provider-native Jam (e.g. Spotify Jam).
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteStartJam<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(remote::start_jam);
        java_string(env, body)
    })
}

/// Joins a provider-native Jam by invite link.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteJoinJam<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    link: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let link = read_java_string(env, &link)?;
            remote::join_jam(&link)
        });
        java_string(env, body)
    })
}

/// Leaves or ends the active provider-native Jam.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteLeaveJam<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(remote::leave_jam);
        java_string(env, body)
    })
}

/// Removes a member from a hosted provider-native Jam.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeRemoteKickJam<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    member_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let member_id = read_java_string(env, &member_id)?;
            remote::kick_jam(&member_id)
        });
        java_string(env, body)
    })
}

/// Runs a bridge operation with the JNI environment for the current native call.
fn with_jni_env<'local, T>(
    mut env: EnvUnowned<'local>,
    operation: impl FnOnce(&mut Env<'local>) -> T,
) -> T
where
    T: Default,
{
    env.with_env(|env| Ok::<T, jni::errors::Error>(operation(env)))
        .resolve::<ThrowRuntimeExAndDefault>()
}

#[cfg(test)]
mod tests {
    use std::collections::BTreeMap;
    use std::sync::Arc;
    use std::time::Duration;

    use music::{ArtistRef, ItemId, Track, TrackId};

    use super::*;
    use crate::dto::TrackDto;

    #[test]
    fn a_named_stream_level_is_read_as_itself() {
        assert_eq!(music::Quality::High, quality_id("high"));
        assert_eq!(music::Quality::Normal, quality_id("normal"));
        assert_eq!(music::Quality::Low, quality_id("low"));
    }

    #[test]
    fn an_unknown_stream_level_asks_for_the_best_one() {
        assert_eq!(music::Quality::default(), quality_id(""));
        assert_eq!(music::Quality::default(), quality_id("perfect"));
    }

    #[test]
    fn the_gain_of_a_track_follows_the_shared_rule() {
        // A loud track is turned down.
        let gain = core::loudness_gain(-8.0, 0.0, true);
        assert!(gain < 1.0 && gain > 0.5, "gain {gain}");
        // A quiet track with a peak is raised as far as its peak allows.
        let gain = core::loudness_gain(-26.0, 0.5, true);
        assert!((gain - 2.0).abs() < 0.0001, "gain {gain}");
    }

    #[test]
    fn every_track_plays_as_it_is_while_normalisation_is_off() {
        assert_eq!(core::loudness_gain(-8.0, 0.0, false), 1.0);
        assert_eq!(core::loudness_gain(-26.0, 0.5, false), 1.0);
    }

    /// A shelf that has a page of its own names it on the wire, so the app can open it.
    #[test]
    fn a_shelf_names_the_page_its_heading_opens() {
        let detail = music::GenreDetail {
            name: "Pop".to_owned(),
            sections: vec![music::GenreSection {
                title: "Fresh".to_owned(),
                items: Vec::new(),
                more: Some(music::SectionLink::Shelf("shelf-1".to_owned())),
            }],
            ..Default::default()
        };

        let value = serde_json::to_value(crate::dto::GenreDetailDto::from_genre(
            "pop".to_owned(),
            &detail,
        ))
        .unwrap();

        assert_eq!(value["sections"][0]["more"]["kind"], "shelf");
        assert_eq!(value["sections"][0]["more"]["id"], "shelf-1");
    }

    /// A shelf without a page of its own names none, so the app draws it as it is.
    #[test]
    fn a_shelf_without_a_page_of_its_own_names_none() {
        let detail = music::GenreDetail {
            name: "Pop".to_owned(),
            sections: vec![music::GenreSection {
                title: "Fresh".to_owned(),
                items: Vec::new(),
                more: None,
            }],
            ..Default::default()
        };

        let value = serde_json::to_value(crate::dto::GenreDetailDto::from_genre(
            "pop".to_owned(),
            &detail,
        ))
        .unwrap();

        assert!(value["sections"][0]["more"].is_null());
    }

    /// A changed playlist cover names the cover the provider showed afterwards.
    #[test]
    fn a_changed_playlist_cover_names_the_cover_it_shows() {
        let value = serde_json::to_value(crate::dto::PlaylistAppearanceDto {
            cover: Some("https://example.test/cover.jpg".to_owned()),
        })
        .unwrap();

        assert_eq!(value["cover"], "https://example.test/cover.jpg");
    }

    /// A removed playlist cover names none, so the app shows the provider's own.
    #[test]
    fn a_removed_playlist_cover_names_none() {
        let value =
            serde_json::to_value(crate::dto::PlaylistAppearanceDto { cover: None }).unwrap();

        assert!(value["cover"].is_null());
    }

    /// A playlist outline names a playlist by its id alone.
    #[test]
    fn a_playlist_outline_names_a_playlist_by_its_id() {
        let entry = crate::dto::OutlineEntryDto::from_entry(music::OutlineEntry::Playlist(
            music::ItemId::provider("playlist-1"),
        ));

        let value = serde_json::to_value(entry).unwrap();

        assert_eq!(value["kind"], "playlist");
        assert_eq!(value["id"], "playlist-1");
    }

    /// A folder in an outline names what sits inside it.
    #[test]
    fn a_playlist_outline_names_what_sits_inside_a_folder() {
        let entry = crate::dto::OutlineEntryDto::from_entry(music::OutlineEntry::Folder(
            music::PlaylistFolder {
                id: music::ItemId::provider("folder-1"),
                name: "Favourites".to_owned(),
                entries: vec![music::OutlineEntry::Playlist(music::ItemId::provider(
                    "playlist-1",
                ))],
            },
        ));

        let value = serde_json::to_value(entry).unwrap();

        assert_eq!(value["kind"], "folder");
        assert_eq!(value["id"], "folder-1");
        assert_eq!(value["name"], "Favourites");
        assert_eq!(value["entries"][0]["kind"], "playlist");
        assert_eq!(value["entries"][0]["id"], "playlist-1");
    }

    #[test]
    fn a_blank_lyrics_request_leaves_the_settings_at_their_defaults() {
        let request = parse_lyrics_request("  ").unwrap();
        let settings = crate::lyrics::LyricsSettings::from_request(&request);

        assert!(settings.enabled);
        assert!(settings.word_synced_first);
        assert!(!settings.romanized);
        assert_eq!(settings.sources, crate::lyrics::priority());
    }

    #[test]
    fn every_source_the_desktop_asks_is_asked_by_android_too() {
        // The sources are asked in the order the listener chose, not in the order they are
        // named here, so the two lists are compared as sets.
        let mut asked: Vec<String> = crate::lyrics::providers()
            .iter()
            .map(|source| source.name().to_owned())
            .collect();
        asked.sort();
        let mut wanted = crate::lyrics::priority();
        wanted.sort();

        assert_eq!(asked, wanted);
    }

    #[test]
    fn a_listener_who_turned_every_source_off_asks_for_none() {
        let request = parse_lyrics_request(r#"{"sources":[]}"#).unwrap();
        let settings = crate::lyrics::LyricsSettings::from_request(&request);

        assert!(settings.sources.is_empty());
    }

    #[test]
    fn the_lyrics_settings_are_read_from_the_request() {
        let request = parse_lyrics_request(
            r#"{"enabled":false,"word_synced_first":true,"romanized":true,"scripts":["korean"],"sources":["LrcLib","Unison"]}"#,
        )
        .unwrap();
        let settings = crate::lyrics::LyricsSettings::from_request(&request);

        assert!(!settings.enabled);
        assert!(settings.romanized);
        assert_eq!(
            settings.sources,
            vec!["LrcLib".to_owned(), "Unison".to_owned()]
        );
        assert!(settings.scripts.contains(music::WritingSystem::Korean));
        assert!(!settings.scripts.contains(music::WritingSystem::Japanese));
    }

    #[test]
    fn a_writing_system_the_core_does_not_know_is_left_out() {
        let request =
            parse_lyrics_request(r#"{"scripts":["japanese","klingon"],"sources":[]}"#).unwrap();
        let known = parse_lyrics_request(r#"{"scripts":["japanese"],"sources":[]}"#).unwrap();
        let settings = crate::lyrics::LyricsSettings::from_request(&request);
        let only_known = crate::lyrics::LyricsSettings::from_request(&known);

        assert!(settings.scripts.contains(music::WritingSystem::Japanese));
        assert!(settings.scripts.covers(only_known.scripts));
        assert!(only_known.scripts.covers(settings.scripts));
    }

    #[test]
    fn successful_envelope_keeps_the_stable_shape() {
        let body = success(serde_json::json!({ "ready": true }));
        let value: serde_json::Value = serde_json::from_str(&body).unwrap();

        assert_eq!(value["ok"], true);
        assert_eq!(value["version"], PROTOCOL_VERSION);
        assert_eq!(value["value"]["ready"], true);
        assert!(value.get("error").is_none());
    }

    #[test]
    fn failed_envelope_keeps_the_error_as_text() {
        let body = failure(&anyhow::anyhow!("cannot read the catalog"));
        let value: serde_json::Value = serde_json::from_str(&body).unwrap();

        assert_eq!(value["ok"], false);
        assert_eq!(value["version"], PROTOCOL_VERSION);
        assert_eq!(value["error"], "cannot read the catalog");
        assert_eq!(value["code"], "provider");
        assert_eq!(value["retryable"], false);
        assert!(value.get("value").is_none());
    }

    #[test]
    fn a_discarded_youtube_session_uses_the_standard_success_envelope() {
        let body = success(());
        let value: serde_json::Value = serde_json::from_str(&body).unwrap();

        assert_eq!(value["ok"], true);
        assert_eq!(value["version"], PROTOCOL_VERSION);
        assert!(value["value"].is_null());
    }

    #[test]
    fn a_network_failure_is_marked_retryable() {
        let error = anyhow::anyhow!("error sending request").context("cannot reach the provider");
        let value: serde_json::Value = serde_json::from_str(&failure(&error)).unwrap();

        assert_eq!(value["code"], "network");
        assert_eq!(value["retryable"], true);
    }

    #[test]
    fn an_explicit_credential_rejection_is_authentication() {
        let error = anyhow::Error::new(music::SignInFailure(music::SignInProblem::Credentials));
        let value: serde_json::Value = serde_json::from_str(&failure(&error)).unwrap();

        assert_eq!(value["code"], "authentication");
        assert_eq!(value["retryable"], false);
    }

    #[test]
    fn a_missing_selected_profile_is_not_an_authentication_failure() {
        let error = anyhow::anyhow!("that YouTube account is no longer signed in");
        let value: serde_json::Value = serde_json::from_str(&failure(&error)).unwrap();

        assert_eq!(value["code"], "provider");
        assert_eq!(value["retryable"], false);
    }

    #[test]
    fn search_dto_keeps_every_result_category() {
        let value = serde_json::to_value(crate::dto::SearchDto {
            tracks: Vec::new(),
            albums: Vec::new(),
            artists: Vec::new(),
            playlists: Vec::new(),
            best: None,
        })
        .unwrap();

        assert_eq!(value["tracks"], serde_json::json!([]));
        assert_eq!(value["albums"], serde_json::json!([]));
        assert_eq!(value["artists"], serde_json::json!([]));
        assert_eq!(value["playlists"], serde_json::json!([]));
    }

    #[test]
    fn a_search_hit_keeps_its_kind_and_its_song() {
        let hit = crate::dto::SearchHitDto::from_hit(&logic::search::Hit::Song(Box::new(track())));

        assert_eq!(hit.kind, "song");
        assert_eq!(hit.key, "song:track-1");
        assert_eq!(hit.id.as_deref(), Some("track-1"));
        assert_eq!(hit.title, "A Song");
        assert_eq!(
            hit.track.as_ref().map(|track| track.id.as_deref()),
            Some(Some("track-1"))
        );
    }

    #[test]
    fn a_search_hit_survives_the_trip_back_to_the_history() {
        let hit = crate::dto::SearchHitDto::from_hit(&logic::search::Hit::Song(Box::new(track())));

        let kept = hit.to_hit().unwrap();

        assert!(kept.same(&logic::search::Hit::Song(Box::new(track()))));
    }

    #[test]
    fn a_search_hit_of_an_unknown_kind_is_refused() {
        let hit = crate::dto::SearchHitDto {
            kind: "station".to_owned(),
            key: "station:one".to_owned(),
            id: None,
            title: "A Station".to_owned(),
            detail: None,
            artwork: None,
            track: None,
        };

        assert!(hit.to_hit().is_err());
    }

    /// The Plex sign-in answers with the state it stands in, which the app reads by name.
    #[test]
    fn a_plex_sign_in_says_which_state_it_stands_in() {
        let pending = serde_json::to_value(crate::dto::PlexSignInDto::Pending {
            code: "ABCD".to_owned(),
        })
        .unwrap();
        assert_eq!(pending["state"], serde_json::json!("pending"));
        assert_eq!(pending["code"], serde_json::json!("ABCD"));

        let choose = serde_json::to_value(crate::dto::PlexSignInDto::ChooseServer {
            servers: vec![crate::dto::PlexServerDto {
                id: "machine-1".to_owned(),
                name: "Living Room".to_owned(),
                detail: None,
            }],
        })
        .unwrap();
        assert_eq!(choose["state"], serde_json::json!("choose_server"));
        assert_eq!(choose["servers"][0]["id"], serde_json::json!("machine-1"));

        let ready = serde_json::to_value(crate::dto::PlexSignInDto::Ready(Box::new(
            crate::dto::PlexReadyDto {
                credential: "{\"token\":\"plex-token\"}".to_owned(),
                server: "Living Room".to_owned(),
                account: "listener".to_owned(),
            },
        )))
        .unwrap();
        assert_eq!(ready["state"], serde_json::json!("ready"));
        assert_eq!(
            ready["credential"],
            serde_json::json!("{\"token\":\"plex-token\"}")
        );
        assert_eq!(ready["server"], serde_json::json!("Living Room"));
        assert_eq!(ready["account"], serde_json::json!("listener"));
    }

    /// The Tidal sign-in answers with the state it stands in, which the app reads by name.
    #[test]
    fn a_tidal_sign_in_says_which_state_it_stands_in() {
        let idle = serde_json::to_value(crate::dto::TidalSignInDto::Idle).unwrap();
        assert_eq!(idle["state"], serde_json::json!("idle"));

        let pending = serde_json::to_value(crate::dto::TidalSignInDto::Pending {
            code: "ABCD".to_owned(),
            url: "https://link.tidal.com/ABCD".to_owned(),
        })
        .unwrap();
        assert_eq!(pending["state"], serde_json::json!("pending"));
        assert_eq!(pending["code"], serde_json::json!("ABCD"));
        assert_eq!(
            pending["url"],
            serde_json::json!("https://link.tidal.com/ABCD")
        );

        let ready = serde_json::to_value(crate::dto::TidalSignInDto::Ready(Box::new(
            crate::dto::TidalReadyDto {
                credential: "{\"refresh_token\":\"refresh\"}".to_owned(),
                account: "listener".to_owned(),
            },
        )))
        .unwrap();
        assert_eq!(ready["state"], serde_json::json!("ready"));
        assert_eq!(
            ready["credential"],
            serde_json::json!("{\"refresh_token\":\"refresh\"}")
        );
        assert_eq!(ready["account"], serde_json::json!("listener"));
    }

    /// The code a Tidal sign-in waits for is the one the app shows the listener.
    #[test]
    fn a_tidal_sign_in_carries_the_code_and_the_address() {
        let link = serde_json::to_value(crate::dto::TidalLinkDto {
            code: "ABCD".to_owned(),
            url: "https://link.tidal.com/ABCD".to_owned(),
        })
        .unwrap();

        assert_eq!(link["code"], serde_json::json!("ABCD"));
        assert_eq!(
            link["url"],
            serde_json::json!("https://link.tidal.com/ABCD")
        );
    }

    #[test]
    fn library_dto_keeps_every_library_tab() {
        let value = serde_json::to_value(crate::dto::LibraryDto {
            tracks: Vec::new(),
            albums: Vec::new(),
            artists: Vec::new(),
            playlists: Vec::new(),
        })
        .unwrap();

        assert_eq!(value["tracks"], serde_json::json!([]));
        assert_eq!(value["albums"], serde_json::json!([]));
        assert_eq!(value["artists"], serde_json::json!([]));
        assert_eq!(value["playlists"], serde_json::json!([]));
    }

    #[test]
    fn a_playlist_summary_keeps_ownership_and_visibility() {
        let value = serde_json::to_value(crate::dto::PlaylistSummaryDto {
            id: "playlist-3".to_owned(),
            title: "A Playlist".to_owned(),
            owner: "A Listener".to_owned(),
            owner_id: "owner-1".to_owned(),
            artwork: None,
            track_count: 4,
            owned: true,
            collaborative: false,
            is_public: true,
            read_only: false,
        })
        .unwrap();

        assert_eq!(value["owned"], true);
        assert_eq!(value["collaborative"], false);
        assert_eq!(value["is_public"], true);
        assert_eq!(value["track_count"], 4);
    }

    #[test]
    fn a_playlist_order_request_reads_the_order_the_listener_chose() {
        let request: crate::dto::PlaylistOrderRequest = serde_json::from_str(
            r#"{"playlist_id":"playlist-3","seen":["a","b","c"],"wanted":["c","a","b"]}"#,
        )
        .unwrap();

        assert_eq!(request.playlist_id, "playlist-3");
        assert_eq!(request.seen, ["a", "b", "c"]);
        assert_eq!(request.wanted, ["c", "a", "b"]);
    }

    #[test]
    fn a_playlist_order_request_without_an_order_is_empty() {
        let request: crate::dto::PlaylistOrderRequest =
            serde_json::from_str(r#"{"playlist_id":"playlist-3"}"#).unwrap();

        assert!(request.seen.is_empty());
        assert!(request.wanted.is_empty());
    }

    #[test]
    fn a_password_credential_reads_the_account_and_the_device() {
        let credential: crate::dto::PasswordCredential = serde_json::from_str(
            r#"{"server":"https://media.example.test","username":"listener",
                "password":"secret","device_id":"device-1","device":"phone"}"#,
        )
        .unwrap();

        assert_eq!(credential.server, "https://media.example.test");
        assert_eq!(credential.username, "listener");
        assert_eq!(credential.password, "secret");
        assert_eq!(credential.device_id, "device-1");
        assert_eq!(credential.device, "phone");

        let payload = serde_json::to_string(&credential).unwrap();
        let read = crate::account::AccountCredential::password(&payload).unwrap();
        let crate::account::AccountCredential::Password {
            server,
            username,
            password,
            device_id,
            device,
        } = read
        else {
            panic!("a jellyfin credential is a password");
        };
        assert_eq!(server, "https://media.example.test");
        assert_eq!(username, "listener");
        assert_eq!(password, "secret");
        assert_eq!(device_id, "device-1");
        assert_eq!(device, "phone");
    }

    #[test]
    fn a_password_credential_without_a_device_still_reads() {
        let credential: crate::dto::PasswordCredential = serde_json::from_str(
            r#"{"server":"https://music.example.test","username":"listener","password":"secret"}"#,
        )
        .unwrap();

        assert!(credential.device_id.is_empty());
        assert!(credential.device.is_empty());
    }

    /// A song with an id, for the tests that read one.
    fn track() -> Track {
        Track {
            id: Some(TrackId::Provider("track-1".to_owned())),
            name: "A Song".to_owned(),
            playable: true,
            artists: Arc::from("An Artist"),
            album: Arc::from("An Album"),
            ..Track::default()
        }
    }

    #[test]
    fn a_song_carries_the_plays_the_provider_counted() {
        let mut track = track();
        track.meta.edit(|meta| meta.playcount = Some(4321));

        let value = serde_json::to_value(TrackDto::from_track(&track)).unwrap();

        assert_eq!(value["playcount"], 4321);
    }

    #[test]
    fn a_song_carries_the_mark_of_ai() {
        let mut track = track();
        track.meta.edit(|meta| meta.ai = true);

        let dto = TrackDto::from_track(&track);
        assert!(dto.ai);

        let read = dto.to_track();
        assert!(read.meta.ai);
    }

    #[test]
    fn the_songs_the_provider_is_asked_about_keep_what_it_marks_them_by() {
        let asked: Vec<TrackDto> = serde_json::from_str(
            r#"[{"id":"track-1","title":"A Song","artists":["An Artist"],
                "artist_refs":[{"id":"artist-1","name":"A Channel","is_channel":true}],
                "album_id":"album-1","ai":true}]"#,
        )
        .unwrap();

        let track = asked[0].to_track();

        assert_eq!(track.id.as_ref().unwrap().provider(), Some("track-1"));
        assert_eq!(track.album_id.as_ref().unwrap().as_str(), "album-1");
        assert!(track.artist_refs[0].channel);
        assert!(track.meta.ai);
    }

    #[test]
    fn a_song_page_keeps_its_counts_and_credits() {
        let value = serde_json::to_value(crate::dto::TrackDetailDto {
            track: TrackDto::from_track(&track()),
            album: None,
            description: Some("A quiet song.".to_owned()),
            label: Some("A Label".to_owned()),
            playcount: Some(4321),
            engagement: crate::dto::EngagementDto {
                likes: Some(12),
                reposts: None,
                comments: Some(3),
                closed: true,
            },
            credits: vec![crate::dto::CreditDto {
                id: None,
                name: "A Writer".to_owned(),
                role: "Composer".to_owned(),
                section: "writing".to_owned(),
            }],
        })
        .unwrap();

        assert_eq!(value["track"]["id"], "track-1");
        assert_eq!(value["description"], "A quiet song.");
        assert_eq!(value["label"], "A Label");
        assert_eq!(value["playcount"], 4321);
        assert_eq!(value["engagement"]["likes"], 12);
        assert_eq!(value["engagement"]["comments"], 3);
        assert_eq!(value["engagement"]["closed"], true);
        assert_eq!(value["credits"][0]["name"], "A Writer");
        assert_eq!(value["credits"][0]["section"], "writing");
    }

    #[test]
    fn a_credit_without_a_section_takes_the_group_its_role_names() {
        let credit = music::Credit {
            name: "A Writer".to_owned(),
            role: "lyricist".to_owned(),
            ..music::Credit::default()
        };

        let value = serde_json::to_value(crate::dto::CreditDto::from_credit(&credit)).unwrap();

        assert_eq!(value["role"], "Lyricist");
        assert_eq!(value["section"], "writing");
    }

    #[test]
    fn a_related_rail_keeps_both_of_its_lists() {
        let value = serde_json::to_value(crate::dto::AlbumCatalogueDto {
            also_like: Vec::new(),
            similar: Vec::new(),
        })
        .unwrap();

        assert_eq!(value["also_like"], serde_json::json!([]));
        assert_eq!(value["similar"], serde_json::json!([]));
    }

    #[test]
    fn an_artist_catalogue_keeps_every_list() {
        let value = serde_json::to_value(crate::dto::ArtistCatalogueDto {
            albums: Vec::new(),
            top_tracks: Vec::new(),
            appears_on: Vec::new(),
            playlists: Vec::new(),
        })
        .unwrap();

        assert_eq!(value["albums"], serde_json::json!([]));
        assert_eq!(value["top_tracks"], serde_json::json!([]));
        assert_eq!(value["appears_on"], serde_json::json!([]));
        assert_eq!(value["playlists"], serde_json::json!([]));
    }

    #[test]
    fn a_lyrics_sheet_keeps_its_timing_and_its_credit() {
        let hit = music::LyricsHit {
            source: "Unison",
            trust: 0,
            lyrics: music::Lyrics::Synced {
                lines: vec![music::LyricsLine {
                    start: Duration::from_millis(1_500),
                    end: Some(Duration::from_millis(3_000)),
                    text: "A line".to_owned(),
                    romanized: None,
                    words: Some(vec![music::LyricsWord {
                        start: Duration::from_millis(1_500),
                        end: Duration::from_millis(2_000),
                        text: "A".to_owned(),
                    }]),
                    ..music::LyricsLine::default()
                }]
                .into(),
            },
            instrumental: false,
            title: "A Song".to_owned(),
            artist: "An Artist".to_owned(),
            album: None,
            duration: None,
            writers: vec!["A Writer".to_owned()],
            attribution: None,
        };

        let value = serde_json::to_value(crate::dto::LyricsHitDto::from_hit(&hit)).unwrap();

        assert_eq!(value["source"], "Unison");
        assert_eq!(value["synced"], true);
        assert_eq!(value["writers"][0], "A Writer");
        assert_eq!(value["credit"]["name"], "Unison");
        assert_eq!(value["credit"]["url"], "https://unison.betterlyrics.org");
        assert_eq!(value["lines"][0]["start_ms"], 1_500);
        assert_eq!(value["lines"][0]["end_ms"], 3_000);
        assert_eq!(value["lines"][0]["words"][0]["text"], "A");
    }

    #[test]
    fn a_plain_lyrics_sheet_keeps_its_words() {
        let hit = music::LyricsHit {
            source: "YouTube Music",
            lyrics: music::Lyrics::Plain {
                text: "First line\nSecond line".to_owned(),
                romanized: None,
            },
            ..music::LyricsHit::default()
        };

        let value = serde_json::to_value(crate::dto::LyricsHitDto::from_hit(&hit)).unwrap();

        assert_eq!(value["synced"], false);
        assert_eq!(value["text"], "First line\nSecond line");
        assert_eq!(value["lines"], serde_json::json!([]));
    }

    #[test]
    fn a_radio_stretch_keeps_its_tracks_and_its_continuation() {
        let value = serde_json::to_value(crate::dto::RadioDto {
            tracks: vec![TrackDto::from_track(&track())],
            next: Some(crate::dto::RadioContinuationDto {
                provider: Some("token-1".to_owned()),
                blend: None,
            }),
            lookahead: 10,
            dry: 0,
        })
        .unwrap();

        assert_eq!(value["tracks"][0]["id"], "track-1");
        assert_eq!(value["next"]["provider"], "token-1");
        assert_eq!(value["lookahead"], 10);
        assert_eq!(value["dry"], 0);
    }

    #[test]
    fn a_provider_continuation_resumes_the_station() {
        let continuation: crate::dto::RadioContinuationDto =
            serde_json::from_str(r#"{"provider":"token-1","blend":null}"#).unwrap();

        let next = crate::radio::continuation_from(&continuation);

        assert_eq!(
            next,
            Some(logic::station::Next::Provider("token-1".to_owned()))
        );
    }

    #[test]
    fn a_blend_continuation_carries_its_seeds_and_its_cursor() {
        let continuation: crate::dto::RadioContinuationDto =
            serde_json::from_str(r#"{"provider":null,"blend":{"seeds":["a","b"],"at":1}}"#)
                .unwrap();

        let next = crate::radio::continuation_from(&continuation);

        assert_eq!(
            next,
            Some(logic::station::Next::Blend {
                seeds: Arc::from(["a".to_owned(), "b".to_owned()]),
                at: 1,
            })
        );
    }

    #[test]
    fn a_continuation_without_a_place_starts_the_station_again() {
        let continuation: crate::dto::RadioContinuationDto =
            serde_json::from_str(r#"{"provider":null,"blend":null}"#).unwrap();

        assert_eq!(crate::radio::continuation_from(&continuation), None);
    }

    #[test]
    fn a_blank_request_starts_the_station_again() {
        assert!(parse_radio_request("").unwrap().continuation.is_none());
        assert!(parse_radio_request("   ").unwrap().continuation.is_none());
    }

    #[test]
    fn a_request_carries_the_station_the_queue_follows() {
        let request = parse_radio_request(
            r#"{"continuation":{"provider":"token-1","blend":null},"dry":2,"heard":["a","b"]}"#,
        )
        .unwrap();

        assert_eq!(
            request
                .continuation
                .and_then(|continuation| crate::radio::continuation_from(&continuation)),
            Some(logic::station::Next::Provider("token-1".to_owned()))
        );
        assert_eq!(request.dry, 2);
        assert_eq!(request.heard, vec!["a".to_owned(), "b".to_owned()]);
    }

    #[test]
    fn a_history_keeps_its_plays_and_the_time_they_were_made() {
        let value = serde_json::to_value(crate::dto::HistoryDto {
            plays: vec![crate::dto::HistoryPlayDto {
                track: TrackDto::from_track(&track()),
                played_at: Some(1_700_000_000),
            }],
        })
        .unwrap();

        assert_eq!(value["plays"][0]["track"]["id"], "track-1");
        assert_eq!(value["plays"][0]["played_at"], 1_700_000_000);
    }

    #[test]
    fn a_played_song_keeps_what_the_log_stores() {
        let request: crate::dto::PlayedTrackRequest = serde_json::from_str(
            r#"{"id":"track-1","name":"Yesterday","playable":true,"artists":["The Beatles"],
                "artist_refs":[{"id":"artist-1","name":"The Beatles","channel":false}],
                "album":"Help!","album_id":"album-1","cover":"https://example.test/cover.jpg",
                "duration_ms":185000,"explicit":false}"#,
        )
        .unwrap();

        let track = request.to_track();

        assert_eq!(
            track.id.as_ref().and_then(|id| id.provider()),
            Some("track-1")
        );
        assert_eq!(track.name, "Yesterday");
        assert_eq!(&*track.artists, "The Beatles");
        assert_eq!(
            track
                .artist_refs
                .first()
                .and_then(|artist| artist.id.as_ref()),
            Some(&ItemId::read("artist-1"))
        );
        assert_eq!(&*track.album, "Help!");
        assert_eq!(track.album_id.as_ref(), Some(&ItemId::read("album-1")));
        assert_eq!(track.duration, Duration::from_millis(185_000));
        assert!(track.playable);
    }

    #[test]
    fn a_song_without_an_id_is_never_recorded() {
        let request: crate::dto::PlayedTrackRequest =
            serde_json::from_str(r#"{"id":null,"name":"Yesterday"}"#).unwrap();

        assert!(request.to_track().id.is_none());
    }

    #[test]
    fn initialize_matches_the_shared_session_fixture() {
        let cache = tempfile::tempdir().unwrap();
        let guest = Arc::new(youtube::GuestClient::new(cache.path()).unwrap());
        let catalog = crate::runtime::guest_catalog(&guest);
        let capabilities = catalog.capabilities();
        let body = success(crate::dto::InitializeDto {
            ready: true,
            session: Some(crate::dto::SessionDto {
                scope: crate::dto::ProviderScopeDto {
                    provider: "youtube".to_owned(),
                    account: "youtube-guest".to_owned(),
                    profile: catalog.profile.id.clone(),
                },
                profile: crate::dto::ProfileDto {
                    id: catalog.profile.id.clone(),
                    display_name: catalog.profile.display_name.clone(),
                    avatar: catalog.profile.avatar.clone(),
                },
                authenticated: catalog.authenticated,
                shape: "saved".to_owned(),
                capabilities,
            }),
        });
        let expected: serde_json::Value =
            serde_json::from_str(include_str!("../protocol/v2/session.json")).unwrap();

        assert_eq!(
            serde_json::from_str::<serde_json::Value>(&body).unwrap(),
            expected
        );
    }

    #[test]
    fn stream_source_matches_the_shared_source_fixture() {
        let value = serde_json::to_value(crate::dto::StreamSourceDto::Http {
            scope: crate::dto::ProviderScopeDto {
                provider: "youtube".to_owned(),
                account: "youtube-guest".to_owned(),
                profile: "guest".to_owned(),
            },
            source_id: "source-7".to_owned(),
            track_id: "track-9".to_owned(),
            url: "https://example.test/audio".to_owned(),
            headers: BTreeMap::from([("Authorization".to_owned(), "Bearer secret".to_owned())]),
            duration_ms: Some(1234),
            mime_type: Some("audio/mp4".to_owned()),
            codec: "opus".to_owned(),
            bitrate: 96_000,
            loudness: Some(crate::dto::LoudnessDto {
                lufs: -12.5,
                peak: Some(0.75),
            }),
        })
        .unwrap();
        let expected: serde_json::Value =
            serde_json::from_str(include_str!("../protocol/v2/source.json")).unwrap();

        assert_eq!(value, expected["value"]);
    }

    #[test]
    fn a_media_playlist_source_names_its_shape_on_the_wire() {
        let value = serde_json::to_value(crate::dto::StreamSourceDto::Hls {
            scope: crate::dto::ProviderScopeDto {
                provider: "soundcloud".to_owned(),
                account: "soundcloud".to_owned(),
                profile: "42".to_owned(),
            },
            source_id: "source-8".to_owned(),
            track_id: "track-10".to_owned(),
            url: "https://example.test/playlist.m3u8".to_owned(),
            headers: BTreeMap::new(),
            duration_ms: Some(4321),
            mime_type: None,
            codec: "aac 160k".to_owned(),
            bitrate: 160,
            loudness: None,
        })
        .unwrap();

        assert_eq!(value["kind"], "hls");
        assert_eq!(value["url"], "https://example.test/playlist.m3u8");
        assert_eq!(value["scope"]["provider"], "soundcloud");
        assert_eq!(value["duration_ms"], 4321);
        assert_eq!(value["codec"], "aac 160k");
    }

    #[test]
    fn an_encrypted_source_names_the_cipher_it_is_read_with() {
        let value = serde_json::to_value(crate::dto::StreamSourceDto::Encrypted {
            scope: crate::dto::ProviderScopeDto {
                provider: "deezer".to_owned(),
                account: "deezer".to_owned(),
                profile: "42".to_owned(),
            },
            source_id: "source-9".to_owned(),
            track_id: "track-11".to_owned(),
            url: "https://example.test/stream.mp3".to_owned(),
            headers: BTreeMap::new(),
            cipher: "bf_cbc_stripe".to_owned(),
            key: "30313233343536373839616263646566".to_owned(),
            duration_ms: Some(4321),
            mime_type: Some("audio/mpeg".to_owned()),
            codec: "mp3 320k".to_owned(),
            bitrate: 320,
            loudness: None,
        })
        .unwrap();

        assert_eq!(value["kind"], "encrypted");
        assert_eq!(value["cipher"], "bf_cbc_stripe");
        assert_eq!(value["key"], "30313233343536373839616263646566");
        assert_eq!(value["scope"]["provider"], "deezer");
        assert_eq!(value["mime_type"], "audio/mpeg");
    }

    #[test]
    fn track_dto_preserves_ids_artwork_and_playability() {
        let track = Track {
            id: Some(TrackId::Provider("track-7".to_owned())),
            name: "A Song".to_owned(),
            playable: true,
            artists: Arc::from("An Artist"),
            artist_refs: Arc::from([ArtistRef {
                name: "An Artist".to_owned(),
                id: Some(ItemId::provider("artist-3")),
                channel: false,
            }]),
            album: Arc::from("An Album"),
            album_id: Some(ItemId::provider("album-9")),
            cover: Some(Arc::from("https://example.test/cover.jpg")),
            duration: std::time::Duration::from_millis(1234),
            ..Track::default()
        };

        let value = serde_json::to_value(TrackDto::from_track(&track)).unwrap();

        assert_eq!(value["id"], "track-7");
        assert_eq!(value["artists"][0], "An Artist");
        assert_eq!(value["artist_refs"][0]["id"], "artist-3");
        assert_eq!(value["album_id"], "album-9");
        assert_eq!(value["artwork"], "https://example.test/cover.jpg");
        assert_eq!(value["duration_ms"], 1234);
        assert_eq!(value["playable"], true);
    }
}
