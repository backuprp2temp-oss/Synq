//! The JNI bridge between the native Android app and the YouTube Music provider.
//!
//! Expected failures cross the boundary as a small JSON envelope. No provider error or panic
//! is turned into a Java exception, so the Kotlin side always receives a value it can decode.

mod core;
mod dto;

use std::panic::{AssertUnwindSafe, catch_unwind};

use anyhow::Result;
use jni::errors::ThrowRuntimeExAndDefault;
use jni::objects::{JClass, JObject, JString};
use jni::sys::jstring;
use jni::{Env, EnvUnowned};
use serde::Serialize;

/// The successful JSON envelope returned by every JSON-valued native method.
#[derive(Debug, Serialize)]
struct SuccessEnvelope<T> {
    ok: bool,
    value: T,
}

/// The failed JSON envelope returned by every JSON-valued native method.
#[derive(Debug, Serialize)]
struct ErrorEnvelope {
    ok: bool,
    error: String,
}

/// Initializes the YouTube guest client below the Android app's cache directory.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeInitialize<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    cache_dir: JString<'local>,
    context: JObject<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            initialize_tls(env, context)?;
            let cache_dir = read_java_string(env, &cache_dir)?;
            core::initialize(&cache_dir)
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

/// Resolves a track to a playable HTTP audio stream.
#[unsafe(no_mangle)]
pub extern "system" fn Java_org_sonora_app_core_SonoraCore_nativeStreamSource<'local>(
    env: EnvUnowned<'local>,
    _class: JClass<'local>,
    track_id: JString<'local>,
) -> jstring {
    with_jni_env(env, |env| {
        let body = json_operation(|| {
            let track_id = read_java_string(env, &track_id)?;
            core::block_on(core::stream_source(&track_id))
        });
        java_string(env, body)
    })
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
fn guarded<T>(operation: impl FnOnce() -> Result<T>) -> Result<T> {
    catch_unwind(AssertUnwindSafe(operation))
        .map_err(|_| anyhow::anyhow!("native operation panicked"))?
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

/// Encodes the successful JSON envelope.
fn success<T: Serialize>(value: T) -> String {
    serde_json::to_string(&SuccessEnvelope { ok: true, value })
        .unwrap_or_else(|error| failure(&anyhow::Error::new(error)))
}

/// Encodes the failed JSON envelope.
fn failure(error: &anyhow::Error) -> String {
    serde_json::to_string(&ErrorEnvelope {
        ok: false,
        error: format!("{error:#}"),
    })
    .unwrap_or_else(|_| r#"{"ok":false,"error":"cannot encode the native result"}"#.to_owned())
}

/// Gives a Rust string to Java, or null when the JNI runtime cannot allocate one.
fn java_string(env: &mut Env<'_>, value: String) -> jstring {
    match env.new_string(value) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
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
    use std::sync::Arc;

    use music::{ArtistRef, ItemId, Track, TrackId};

    use super::*;
    use crate::dto::TrackDto;

    #[test]
    fn successful_envelope_keeps_the_stable_shape() {
        let body = success(serde_json::json!({ "ready": true }));
        let value: serde_json::Value = serde_json::from_str(&body).unwrap();

        assert_eq!(value["ok"], true);
        assert_eq!(value["value"]["ready"], true);
        assert!(value.get("error").is_none());
    }

    #[test]
    fn failed_envelope_keeps_the_error_as_text() {
        let body = failure(&anyhow::anyhow!("cannot read the catalog"));
        let value: serde_json::Value = serde_json::from_str(&body).unwrap();

        assert_eq!(value["ok"], false);
        assert_eq!(value["error"], "cannot read the catalog");
        assert!(value.get("value").is_none());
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
