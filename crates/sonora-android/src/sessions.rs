//! Portable Sonora Sessions WebSocket client speaking the same protocol v1 wire format
//! as `crates/state/src/listening/wire.rs`.

use std::sync::{Arc, Mutex, OnceLock, PoisonError};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use anyhow::{Context as _, Result};
use futures::{SinkExt as _, StreamExt as _};
use serde::{Deserialize, Serialize};
use tokio::sync::mpsc::{self, UnboundedSender};
use tokio::task::JoinHandle;
use tokio_tungstenite::tungstenite::Message;

use crate::dto::TrackDto;

/// The official Sonora Sessions relay endpoint.
pub(crate) const OFFICIAL_SERVER: &str = "wss://sessions.sonorahq.org/ws";

/// The wire protocol version shared with the desktop app and server.
const VERSION: u32 = 1;

/// How often the client pings the server to keep the session alive.
const HEARTBEAT: Duration = Duration::from_secs(20);

/// A member present in the active listening session.
#[derive(Clone, Debug, Deserialize, Serialize, PartialEq, Eq)]
pub(crate) struct SessionMemberDto {
    pub id: String,
    pub name: String,
    #[serde(default)]
    pub image: Option<String>,
    pub host: bool,
    #[serde(default)]
    pub provider: Option<String>,
    #[serde(default)]
    pub features: Vec<String>,
}

/// Playback shared inside a listening session, including who queued it.
#[derive(Clone, Debug, Deserialize, Serialize)]
pub(crate) struct SessionPlaybackDto {
    pub track: Option<SessionTrackDto>,
    #[serde(default)]
    pub upcoming: Vec<SessionTrackDto>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub queued: Vec<usize>,
    pub playing: bool,
    pub position: u64,
    #[serde(default)]
    pub at: u64,
    #[serde(default)]
    pub by: Option<String>,
}

/// A track carried across session members with its source provider slug.
#[derive(Clone, Debug, Deserialize, Serialize)]
pub(crate) struct SessionTrackDto {
    #[serde(flatten)]
    pub track: TrackDto,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub provider: Option<String>,
}

/// Current snapshot of the Android client's Sonora Session.
#[derive(Clone, Debug, Default, Serialize)]
pub(crate) struct ListeningSessionDto {
    pub connected: bool,
    pub connecting: bool,
    pub server: String,
    pub code: Option<String>,
    pub provider: Option<String>,
    pub self_id: Option<String>,
    pub is_host: bool,
    pub members: Vec<SessionMemberDto>,
    pub needs: Vec<String>,
    pub playback: Option<SessionPlaybackDto>,
    pub last_error: Option<String>,
}

#[derive(Clone, Debug, Serialize)]
#[serde(tag = "type", rename_all = "snake_case")]
enum WireRequest {
    Create {
        version: u32,
        name: String,
        image: Option<String>,
        provider: String,
        features: Vec<String>,
    },
    Join {
        version: u32,
        code: String,
        name: String,
        image: Option<String>,
        providers: Vec<String>,
        provider: Option<String>,
        features: Vec<String>,
    },
    State {
        state: Box<SessionPlaybackDto>,
        seq: u64,
    },
    Leave,
    Kick {
        member: String,
    },
    Ping {
        t: u64,
    },
}

#[derive(Clone, Debug, Deserialize)]
#[serde(tag = "type", rename_all = "snake_case")]
enum WireReply {
    Joined {
        code: String,
        provider: String,
        #[serde(default)]
        needs: Vec<String>,
        you: String,
        members: Vec<SessionMemberDto>,
        state: Option<SessionPlaybackDto>,
    },
    Members {
        members: Vec<SessionMemberDto>,
        #[serde(default)]
        needs: Vec<String>,
    },
    State {
        state: SessionPlaybackDto,
        by: String,
        #[allow(dead_code)]
        seq: u64,
    },
    Pong {
        #[allow(dead_code)]
        t: u64,
        #[allow(dead_code)]
        now: u64,
    },
    Ended,
    Kicked,
    Error {
        reason: String,
        #[serde(default)]
        provider: Option<String>,
    },
}

struct SessionRuntime {
    snapshot: Mutex<ListeningSessionDto>,
    outbound: Mutex<Option<UnboundedSender<WireRequest>>>,
    task: Mutex<Option<JoinHandle<()>>>,
    seq: Mutex<u64>,
    generation: std::sync::atomic::AtomicU64,
}

impl Default for SessionRuntime {
    fn default() -> Self {
        Self {
            snapshot: Mutex::new(ListeningSessionDto {
                server: OFFICIAL_SERVER.to_owned(),
                ..ListeningSessionDto::default()
            }),
            outbound: Mutex::new(None),
            task: Mutex::new(None),
            seq: Mutex::new(0),
            generation: std::sync::atomic::AtomicU64::new(0),
        }
    }
}

fn runtime() -> &'static SessionRuntime {
    static INSTANCE: OnceLock<SessionRuntime> = OnceLock::new();
    INSTANCE.get_or_init(SessionRuntime::default)
}

/// Normalizes a user-supplied session server address into a `ws://` or `wss://` endpoint.
pub(crate) fn normalize_server(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return OFFICIAL_SERVER.to_owned();
    }
    if let Some(rest) = trimmed.strip_prefix("https://") {
        format!("wss://{rest}")
    } else if let Some(rest) = trimmed.strip_prefix("http://") {
        format!("ws://{rest}")
    } else if trimmed.starts_with("wss://") || trimmed.starts_with("ws://") {
        trimmed.to_owned()
    } else {
        format!("wss://{trimmed}")
    }
}

/// Returns the current listening-session snapshot.
pub(crate) fn status() -> ListeningSessionDto {
    runtime()
        .snapshot
        .lock()
        .unwrap_or_else(PoisonError::into_inner)
        .clone()
}

/// Opens a new listening session as host on `server` (defaults to the official server).
pub(crate) async fn create(
    server: &str,
    name: &str,
    provider: &str,
    image: Option<String>,
) -> Result<ListeningSessionDto> {
    let url = normalize_server(server);
    let initial = WireRequest::Create {
        version: VERSION,
        name: name.trim().to_owned(),
        image,
        provider: provider.trim().to_owned(),
        features: vec!["cross-provider".to_owned()],
    };
    connect(url, initial)
}

/// Joins an existing listening session by its room `code`.
pub(crate) async fn join(
    server: &str,
    code: &str,
    name: &str,
    provider: &str,
    image: Option<String>,
) -> Result<ListeningSessionDto> {
    let trimmed_code = code.trim().to_uppercase();
    anyhow::ensure!(!trimmed_code.is_empty(), "session code cannot be empty");
    let url = normalize_server(server);
    let provider = provider.trim().to_owned();
    let initial = WireRequest::Join {
        version: VERSION,
        code: trimmed_code,
        name: name.trim().to_owned(),
        image,
        providers: vec![provider.clone()],
        provider: Some(provider),
        features: vec!["cross-provider".to_owned()],
    };
    connect(url, initial)
}

/// Publishes the active playback state and upcoming queue to the room.
pub(crate) fn publish_state(mut state: SessionPlaybackDto) -> Result<()> {
    let rt = runtime();
    let sender = rt
        .outbound
        .lock()
        .unwrap_or_else(PoisonError::into_inner)
        .clone()
        .context("not connected to a listening session")?;
    let mut seq = rt.seq.lock().unwrap_or_else(PoisonError::into_inner);
    *seq += 1;
    let next_seq = *seq;
    state.at = now_millis();
    sender
        .send(WireRequest::State {
            state: Box::new(state),
            seq: next_seq,
        })
        .context("the listening session connection closed")
}

/// Removes a member from the session (host only).
pub(crate) fn kick(member_id: &str) -> Result<()> {
    let sender = runtime()
        .outbound
        .lock()
        .unwrap_or_else(PoisonError::into_inner)
        .clone()
        .context("not connected to a listening session")?;
    sender
        .send(WireRequest::Kick {
            member: member_id.trim().to_owned(),
        })
        .context("the listening session connection closed")
}

/// Leaves the active listening session and closes its WebSocket.
pub(crate) fn leave() -> ListeningSessionDto {
    let rt = runtime();
    rt.generation
        .fetch_add(1, std::sync::atomic::Ordering::SeqCst);
    if let Some(sender) = rt
        .outbound
        .lock()
        .unwrap_or_else(PoisonError::into_inner)
        .take()
    {
        sender.send(WireRequest::Leave).ok();
    }
    if let Some(task) = rt
        .task
        .lock()
        .unwrap_or_else(PoisonError::into_inner)
        .take()
    {
        task.abort();
    }
    let mut snapshot = rt.snapshot.lock().unwrap_or_else(PoisonError::into_inner);
    let server = snapshot.server.clone();
    *snapshot = ListeningSessionDto {
        server,
        ..ListeningSessionDto::default()
    };
    snapshot.clone()
}

fn connect(url: String, initial: WireRequest) -> Result<ListeningSessionDto> {
    leave();
    let rt = runtime();
    {
        let mut snapshot = rt.snapshot.lock().unwrap_or_else(PoisonError::into_inner);
        *snapshot = ListeningSessionDto {
            connecting: true,
            server: url.clone(),
            ..ListeningSessionDto::default()
        };
    }
    let generation = rt
        .generation
        .fetch_add(1, std::sync::atomic::Ordering::SeqCst)
        + 1;
    let (tx, mut rx) = mpsc::unbounded_channel::<WireRequest>();
    *rt.outbound.lock().unwrap_or_else(PoisonError::into_inner) = Some(tx);
    let snapshot_out = status();

    let handle = crate::core::handle()?;
    let task = handle.spawn(async move {
        let is_current = || {
            runtime()
                .generation
                .load(std::sync::atomic::Ordering::SeqCst)
                == generation
        };
        let connector = music::tls::client_config()
            .map(|config| tokio_tungstenite::Connector::Rustls(Arc::new(config)));
        let opened =
            tokio_tungstenite::connect_async_tls_with_config(&url, None, false, connector).await;
        let (mut socket, _) = match opened {
            Ok(pair) => pair,
            Err(error) => {
                if is_current() {
                    set_error(format!("cannot reach listening session server: {error}"));
                }
                return;
            }
        };
        if let Ok(text) = serde_json::to_string(&initial)
            && socket.send(Message::text(text)).await.is_err()
        {
            if is_current() {
                set_error("cannot send session handshake".to_owned());
            }
            return;
        }
        let mut beat = tokio::time::interval(HEARTBEAT);
        beat.tick().await;
        loop {
            tokio::select! {
                _ = beat.tick() => {
                    let ping = WireRequest::Ping { t: now_millis() };
                    if let Ok(text) = serde_json::to_string(&ping)
                        && socket.send(Message::text(text)).await.is_err()
                    {
                        if is_current() {
                            set_error("session connection closed".to_owned());
                        }
                        break;
                    }
                }
                outgoing = rx.recv() => {
                    let Some(request) = outgoing else { break; };
                    let leaving = matches!(request, WireRequest::Leave);
                    if let Ok(text) = serde_json::to_string(&request)
                        && socket.send(Message::text(text)).await.is_err()
                    {
                        if is_current() {
                            set_error("session connection closed".to_owned());
                        }
                        break;
                    }
                    if leaving {
                        break;
                    }
                }
                incoming = socket.next() => {
                    let text = match incoming {
                        Some(Ok(Message::Text(text))) => text,
                        Some(Ok(Message::Close(_))) | None => {
                            if is_current() {
                                set_error("session closed".to_owned());
                            }
                            break;
                        }
                        Some(Ok(_)) => continue,
                        Some(Err(error)) => {
                            if is_current() {
                                set_error(format!("session error: {error}"));
                            }
                            break;
                        }
                    };
                    if is_current()
                        && let Ok(reply) = serde_json::from_str::<WireReply>(&text)
                    {
                        apply_reply(reply);
                    }
                }
            }
        }
        if is_current() {
            *runtime()
                .outbound
                .lock()
                .unwrap_or_else(PoisonError::into_inner) = None;
        }
    });
    *rt.task.lock().unwrap_or_else(PoisonError::into_inner) = Some(task);
    Ok(snapshot_out)
}

fn apply_reply(reply: WireReply) {
    let mut snapshot = runtime()
        .snapshot
        .lock()
        .unwrap_or_else(PoisonError::into_inner);
    match reply {
        WireReply::Joined {
            code,
            provider,
            needs,
            you,
            members,
            state,
        } => {
            snapshot.connected = true;
            snapshot.connecting = false;
            snapshot.code = Some(code);
            snapshot.provider = Some(provider);
            snapshot.is_host = members.iter().any(|m| m.id == you && m.host);
            snapshot.self_id = Some(you);
            snapshot.members = members;
            snapshot.needs = needs;
            snapshot.playback = state;
            snapshot.last_error = None;
        }
        WireReply::Members { members, needs } => {
            if let Some(self_id) = snapshot.self_id.as_deref() {
                snapshot.is_host = members.iter().any(|m| m.id == self_id && m.host);
            }
            snapshot.members = members;
            snapshot.needs = needs;
        }
        WireReply::State { state, by, .. } => {
            let mut next = state;
            next.by = Some(by);
            snapshot.playback = Some(next);
        }
        WireReply::Pong { .. } => {}
        WireReply::Ended => {
            let server = snapshot.server.clone();
            *snapshot = ListeningSessionDto {
                server,
                last_error: Some("The host ended the session".to_owned()),
                ..ListeningSessionDto::default()
            };
        }
        WireReply::Kicked => {
            let server = snapshot.server.clone();
            *snapshot = ListeningSessionDto {
                server,
                last_error: Some("You were removed from the session".to_owned()),
                ..ListeningSessionDto::default()
            };
        }
        WireReply::Error { reason, provider } => {
            snapshot.connecting = false;
            snapshot.last_error = Some(match provider {
                Some(name) => format!("{reason} ({name})"),
                None => reason,
            });
        }
    }
}

fn set_error(message: String) {
    let mut snapshot = runtime()
        .snapshot
        .lock()
        .unwrap_or_else(PoisonError::into_inner);
    snapshot.connected = false;
    snapshot.connecting = false;
    snapshot.last_error = Some(message);
}

fn now_millis() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|elapsed| elapsed.as_millis() as u64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn normalizes_session_server_urls() {
        assert_eq!(normalize_server(""), OFFICIAL_SERVER);
        assert_eq!(
            normalize_server("https://example.org/ws"),
            "wss://example.org/ws"
        );
        assert_eq!(
            normalize_server("http://localhost:8080/ws"),
            "ws://localhost:8080/ws"
        );
        assert_eq!(
            normalize_server("sessions.example.org/ws"),
            "wss://sessions.example.org/ws"
        );
    }

    #[test]
    fn parses_joined_and_members_wire_replies() {
        let joined: WireReply = serde_json::from_str(
            r#"{
                "type": "joined",
                "code": "ABCD12",
                "provider": "youtube",
                "needs": ["cross-provider"],
                "you": "m1",
                "members": [
                    {"id":"m1","name":"Alex","host":true,"provider":"youtube","features":["cross-provider"]}
                ],
                "state": null
            }"#,
        )
        .unwrap();
        assert!(matches!(joined, WireReply::Joined { code, .. } if code == "ABCD12"));
    }
}
