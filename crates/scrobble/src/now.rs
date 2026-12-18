//! What a service shows as playing right now.
//!
//! Every service is told what plays on a start, a resume and a seek, and takes it back on
//! a pause, the end of playback or a quit. The calls go one at a time and in the order they
//! were queued, so a late answer can never bring back a status already taken back.

use std::sync::Arc;
use std::time::Duration;

use tokio::runtime::Handle;
use tokio::sync::mpsc;

use super::backlog::Answer;
use super::{Account, Play, Service};

/// What a service should show as playing right now.
pub enum Now {
    /// This play, at this position.
    Playing(Box<Play>, Duration),
    /// Nothing, after a pause or the end of playback.
    Stopped,
}

/// One change of what a service shows as playing, on its way to that service's queue.
pub type Told = (Account, Now);

/// Starts the task that tells one service what plays, one call at a time and in the order they
/// were queued. Changes that pile up behind a slow call collapse into the newest. It ends when
/// the row drops its sender.
pub fn tell(
    handle: &Handle,
    service: Arc<dyn Service>,
    answers: mpsc::UnboundedSender<Answer>,
) -> mpsc::UnboundedSender<Told> {
    let (sender, mut queued) = mpsc::unbounded_channel::<Told>();
    handle.spawn(async move {
        while let Some(mut told) = queued.recv().await {
            while let Ok(newer) = queued.try_recv() {
                told = newer;
            }
            let (account, now) = told;
            let answer = match &now {
                Now::Playing(play, position) => {
                    service.now_playing(&account, play, *position).await
                }
                Now::Stopped => service.stopped(&account).await,
            };
            if let Err(error) = &answer {
                log::warn!(
                    "scrobble: cannot tell {} what is playing: {error:#}",
                    service.id()
                );
            }
            let refused = match &answer {
                Ok(()) => false,
                Err(error) if super::KeyRefused::in_error(error) => true,
                Err(_) => continue,
            };
            answers
                .send(Answer {
                    service: service.id(),
                    session: account.session.clone(),
                    refused,
                })
                .ok();
        }
    });
    sender
}
