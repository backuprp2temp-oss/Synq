//! Provider-neutral remote-control state backed by a session's `music::connect::Connect` worker
//! (used by Jellyfin remote control today, and ready for any future remote-control provider).

use std::sync::{Arc, Mutex, OnceLock, PoisonError};

use anyhow::{Context as _, Result};
use music::connect::{Command, Connect, Device, DeviceKind, Event, Jam, Mode, Repeat, Request};
use serde::Serialize;

/// A member of a provider-native Jam (e.g. Spotify Jam).
#[derive(Clone, Debug, Serialize, PartialEq, Eq)]
pub(crate) struct RemoteJamMemberDto {
    pub id: String,
    pub name: String,
    pub host: bool,
    pub you: bool,
}

/// Snapshot of an active provider-native Jam.
#[derive(Clone, Debug, Default, Serialize, PartialEq, Eq)]
pub(crate) struct RemoteJamDto {
    pub owner: bool,
    pub link: Option<String>,
    pub members: Vec<RemoteJamMemberDto>,
}

/// Serializable view of a controllable device on the active provider's account.
#[derive(Clone, Debug, Serialize, PartialEq)]
pub(crate) struct RemoteDeviceDto {
    pub id: String,
    pub name: String,
    pub kind: String,
    pub volume: f32,
}

/// Snapshot of remote-control availability and discovered devices.
#[derive(Clone, Debug, Default, Serialize)]
pub(crate) struct RemoteStatusDto {
    pub supported: bool,
    pub enabled: bool,
    pub jams_supported: bool,
    pub devices: Vec<RemoteDeviceDto>,
    pub active_device: Option<RemoteDeviceDto>,
    pub jam: Option<RemoteJamDto>,
}

/// Handle stored in `SessionServices` when a provider supports remote playback control.
///
/// Initialization is deferred until the listener opens remote devices or enables Cast,
/// so cold start never spawns an idle HTTP client or discovery task.
pub(crate) struct RemoteHandle {
    connect: OnceLock<Option<Arc<Connect>>>,
    factory: Box<dyn Fn() -> Option<Arc<Connect>> + Send + Sync>,
}

impl RemoteHandle {
    pub(crate) fn lazy<F>(factory: F) -> Self
    where
        F: Fn() -> Option<Arc<Connect>> + Send + Sync + 'static,
    {
        Self {
            connect: OnceLock::new(),
            factory: Box::new(factory),
        }
    }

    pub(crate) fn get(&self) -> Option<Arc<Connect>> {
        self.connect.get_or_init(|| (self.factory)()).clone()
    }
}

#[derive(Default)]
struct RemoteState {
    bound_instance: usize,
    enabled: bool,
    jams_supported: bool,
    devices: Vec<RemoteDeviceDto>,
    active_device: Option<RemoteDeviceDto>,
    jam: Option<RemoteJamDto>,
    events_started: bool,
}

fn state() -> &'static Mutex<RemoteState> {
    static INSTANCE: OnceLock<Mutex<RemoteState>> = OnceLock::new();
    INSTANCE.get_or_init(|| Mutex::new(RemoteState::default()))
}

fn active_connect() -> Option<Arc<Connect>> {
    let active = crate::runtime::active_session().ok()?;
    let handle = active.services.get::<RemoteHandle>()?;
    handle.get()
}

fn ensure_listener(connect: &Arc<Connect>) {
    let instance = Arc::as_ptr(connect) as usize;
    let mut guard = state().lock().unwrap_or_else(PoisonError::into_inner);
    if guard.bound_instance == instance && guard.events_started {
        return;
    }
    guard.bound_instance = instance;
    guard.enabled = false;
    guard.jams_supported = connect.jams();
    guard.devices.clear();
    guard.active_device = None;
    guard.jam = None;
    guard.events_started = false;

    let Some(mut receiver) = connect.events() else {
        return;
    };
    let Ok(handle) = crate::core::handle() else {
        return;
    };
    guard.events_started = true;
    drop(guard);

    handle.spawn(async move {
        while let Some(event) = receiver.recv().await {
            let mut guard = state().lock().unwrap_or_else(PoisonError::into_inner);
            if guard.bound_instance != instance {
                break;
            }
            match event {
                Event::Roster(roster) => {
                    guard.devices = roster.devices.into_iter().map(device_dto).collect();
                    guard.active_device = roster.elsewhere.map(|other| device_dto(other.device));
                }
                Event::Jam(jam) => {
                    guard.jam = jam.map(jam_dto);
                }
                Event::TransferFailed(id) => {
                    log::warn!("remote: transfer to device {id} failed");
                }
                _ => {}
            }
        }
    });
}

/// Returns the active provider's remote-control status and device roster.
pub(crate) fn status() -> RemoteStatusDto {
    let Some(connect) = active_connect() else {
        return RemoteStatusDto::default();
    };
    ensure_listener(&connect);
    let guard = state().lock().unwrap_or_else(PoisonError::into_inner);
    RemoteStatusDto {
        supported: true,
        enabled: guard.enabled,
        jams_supported: guard.jams_supported,
        devices: guard.devices.clone(),
        active_device: guard.active_device.clone(),
        jam: guard.jam.clone(),
    }
}

/// Enables or disables remote-control discovery and registration on the active provider.
pub(crate) fn set_enabled(enabled: bool) -> Result<RemoteStatusDto> {
    let connect = active_connect().context("the active provider has no remote control")?;
    ensure_listener(&connect);
    let mode = if enabled { Mode::Publish } else { Mode::Off };
    connect.send(Request::Mode(mode));
    {
        let mut guard = state().lock().unwrap_or_else(PoisonError::into_inner);
        guard.enabled = enabled;
        if !enabled {
            guard.devices.clear();
            guard.active_device = None;
        }
    }
    Ok(status())
}

/// Transfers playback to another device on the active provider's account.
pub(crate) fn transfer(device_id: &str) -> Result<()> {
    let connect = active_connect().context("the active provider has no remote control")?;
    let id = device_id.trim();
    anyhow::ensure!(!id.is_empty(), "device id cannot be empty");
    connect.send(Request::Transfer(id.to_owned()));
    Ok(())
}

/// Sends a transport command (`play`, `pause`, `next`, `previous`, `seek`, `volume`, `shuffle`, `repeat`).
pub(crate) fn control(device_id: &str, action: &str, value: Option<f64>) -> Result<()> {
    let connect = active_connect().context("the active provider has no remote control")?;
    let id = device_id.trim();
    anyhow::ensure!(!id.is_empty(), "device id cannot be empty");
    let command = parse_command(action, value)?;
    connect.send(Request::Control(id.to_owned(), command));
    Ok(())
}

fn parse_command(action: &str, value: Option<f64>) -> Result<Command> {
    match action.trim().to_ascii_lowercase().as_str() {
        "play" => Ok(Command::Play),
        "pause" => Ok(Command::Pause),
        "next" => Ok(Command::Next),
        "previous" => Ok(Command::Previous),
        "seek" => Ok(Command::Seek(std::time::Duration::from_millis(
            value.unwrap_or(0.0).max(0.0) as u64,
        ))),
        "volume" => Ok(Command::Volume(
            (value.unwrap_or(1.0) as f32).clamp(0.0, 1.0),
        )),
        "shuffle" => Ok(Command::Shuffle(value.unwrap_or(0.0) > 0.5)),
        "repeat" => Ok(Command::Repeat(match value.unwrap_or(0.0) as i64 {
            1 => Repeat::All,
            2 => Repeat::One,
            _ => Repeat::Off,
        })),
        other => anyhow::bail!("unknown remote command: {other}"),
    }
}

/// Starts a provider-native Jam (e.g. Spotify Jam).
pub(crate) fn start_jam() -> Result<()> {
    let connect = active_connect().context("the active provider has no remote control")?;
    anyhow::ensure!(connect.jams(), "the active provider does not support Jams");
    connect.send(Request::Start);
    Ok(())
}

/// Joins a provider-native Jam by invite link.
pub(crate) fn join_jam(link: &str) -> Result<()> {
    let connect = active_connect().context("the active provider has no remote control")?;
    anyhow::ensure!(connect.jams(), "the active provider does not support Jams");
    let trimmed = link.trim();
    anyhow::ensure!(!trimmed.is_empty(), "jam invite link cannot be empty");
    connect.send(Request::Join(trimmed.to_owned()));
    Ok(())
}

/// Leaves or ends the active provider-native Jam.
pub(crate) fn leave_jam() -> Result<()> {
    let connect = active_connect().context("the active provider has no remote control")?;
    connect.send(Request::Leave);
    Ok(())
}

/// Removes a member from a hosted provider-native Jam.
pub(crate) fn kick_jam(member_id: &str) -> Result<()> {
    let connect = active_connect().context("the active provider has no remote control")?;
    let id = member_id.trim();
    anyhow::ensure!(!id.is_empty(), "member id cannot be empty");
    connect.send(Request::Kick(id.to_owned()));
    Ok(())
}

fn jam_dto(jam: Jam) -> RemoteJamDto {
    RemoteJamDto {
        owner: jam.owner,
        link: jam.link,
        members: jam
            .members
            .into_iter()
            .map(|m| RemoteJamMemberDto {
                id: m.id,
                name: m.name,
                host: m.host,
                you: m.you,
            })
            .collect(),
    }
}

fn device_dto(device: Device) -> RemoteDeviceDto {
    RemoteDeviceDto {
        id: device.id,
        name: device.name,
        kind: match device.kind {
            DeviceKind::Computer => "computer",
            DeviceKind::Phone => "phone",
            DeviceKind::Tablet => "tablet",
            DeviceKind::Speaker => "speaker",
            DeviceKind::Tv => "tv",
            DeviceKind::Console => "console",
            DeviceKind::Car => "car",
            DeviceKind::Other => "other",
        }
        .to_owned(),
        volume: device.volume,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_supported_remote_commands() {
        assert!(matches!(
            parse_command("play", None).unwrap(),
            Command::Play
        ));
        assert!(matches!(
            parse_command("pause", None).unwrap(),
            Command::Pause
        ));
        assert!(matches!(
            parse_command("volume", Some(1.5)).unwrap(),
            Command::Volume(v) if (v - 1.0).abs() < f32::EPSILON
        ));
        assert!(matches!(
            parse_command("repeat", Some(2.0)).unwrap(),
            Command::Repeat(Repeat::One)
        ));
        assert!(parse_command("unknown", None).is_err());
    }
}
