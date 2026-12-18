//! The scrobbling accounts, the play in hand and the backlog of the Android app.
//!
//! The app owns the accounts and keeps them encrypted, and hands them to the core, which
//! holds them for the session, tracks what plays, and submits the listens that earned it.
//! The rules of a listen are the shared ones, so a song is heard at the same moment here as
//! on the desktop.

use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime};

use anyhow::{Context as _, Result, bail};
use music::{Cause, MusicApi, Report, Stream, Track};
use scrobble::{Account, Link, Now, Secret, Service, Threshold};
use tokio::sync::{mpsc, oneshot};

use crate::dto::{
    ScrobbleEventDto, ScrobbleLinkDto, ScrobbleLinkStateDto, ScrobbleSecretDto, ScrobbleServiceDto,
    TrackDto,
};

/// How often the position is repeated to the provider, so its playhead keeps moving between
/// a start, a pause, a seek and a stop.
const BEAT: Duration = Duration::from_secs(10);
/// How close to its end a track has to have been last heard for leaving it to count as having
/// played through, since the position is only read on ticks.
const NEAR_END: Duration = Duration::from_secs(3);

/// One state report on its way to the provider that served the track.
type Reported = (Arc<dyn MusicApi>, String, Report, Duration);

/// One scrobbling service, with the account linked to it and the tasks that serve it.
struct Row {
    /// The service itself.
    service: Arc<dyn Service>,
    /// The account linked to it, blank when it was never linked.
    account: Account,
    /// The account the sender was last handed, so it is only told when it changes.
    handed: Option<Account>,
    /// Whether listens go to this service.
    enabled: bool,
    /// Whether the service refused the stored key.
    refused: bool,
    /// Whether the play in hand has already gone to this service.
    sent: bool,
    /// Whether the service still shows what plays.
    shown: bool,
    /// The tasks that serve the service, once it has an account.
    lines: Option<Lines>,
}

/// The two queues a linked service is served through, each with a task behind it.
struct Lines {
    /// The queue that tells this service what plays.
    now: mpsc::UnboundedSender<scrobble::Told>,
    /// Keeps this service's listens and sends them.
    submit: scrobble::Sender,
}

impl Row {
    /// Whether listens go to this service right now. A linked service the listener switched
    /// off stays linked.
    fn live(&self) -> bool {
        self.account.linked() && self.enabled
    }

    /// Starts the tasks that serve this service once it has an account, so a service that was
    /// never linked costs no task at all.
    fn start(
        &mut self,
        handle: &tokio::runtime::Handle,
        backlog: &scrobble::Backlog,
        answers: &mpsc::UnboundedSender<scrobble::Answer>,
    ) {
        if self.lines.is_some() || !self.account.linked() {
            return;
        }
        self.lines = Some(Lines {
            now: scrobble::tell(handle, Arc::clone(&self.service), answers.clone()),
            submit: scrobble::Sender::new(
                handle,
                Arc::clone(&self.service),
                backlog.clone(),
                answers.clone(),
            ),
        });
    }

    /// Queues what the service should show as playing.
    fn tell(&mut self, now: Now) {
        let Some(lines) = &self.lines else {
            return;
        };
        self.shown = matches!(now, Now::Playing(..));
        lines.now.send((self.account.clone(), now)).ok();
    }

    /// Takes back a status this service still shows.
    fn hide(&mut self) {
        if self.shown {
            self.tell(Now::Stopped);
        }
    }

    /// Hands the sender the account while the service is live, or holds the listens back while
    /// it is not. The sender hears only a change, unless `again` asks it to try what waits now.
    fn hand(&mut self, again: bool) {
        let account = self.live().then(|| self.account.clone());
        if !again && account == self.handed {
            return;
        }
        self.handed = account.clone();
        let submit = match account {
            Some(account) => scrobble::Submit::Account(account),
            None => scrobble::Submit::Hold,
        };
        if let Some(lines) = &self.lines {
            lines.submit.ask(submit);
        }
    }
}

/// The browser approval one service is waiting for.
struct Pending {
    /// The service that is waiting.
    service: &'static str,
    /// The address the listener has to open.
    url: String,
    /// Drops the wait, which frees the port the callback came back to.
    cancel: Option<oneshot::Sender<()>>,
    /// What the wait ended with, once it did.
    answer: Option<Result<Account>>,
}

/// What the scrobbling of the app holds.
struct State {
    /// One row per service, in the order the settings screen lists them.
    rows: Vec<Row>,
    /// The play in hand, and how long it has really played.
    tracker: scrobble::Tracker,
    /// How much of a track has to play before it counts.
    threshold: Threshold,
    /// The browser approval one service is waiting for.
    pending: Option<Pending>,
    /// Whether the provider that served the play already scrobbles it on its own.
    muted: bool,
    /// Whether the queue was in random order when the play began.
    shuffle: bool,
    /// Whether the provider has heard about the play in hand.
    reported: bool,
    /// Why the play began, and why the one before it ended.
    began: Cause,
    left: Cause,
    /// When the provider last heard a report, so the next [`BEAT`] counts from a start, a
    /// pause or a seek.
    told: std::time::Instant,
    /// The queue that sends state reports one at a time, started by the first report.
    reports: Option<mpsc::UnboundedSender<Reported>>,
}

/// The scrobbling of the app: the accounts, the play in hand and the backlog.
pub(crate) struct Scrobbling {
    /// The rows, the play in hand and the threshold.
    state: Mutex<State>,
    /// The listens that have not reached their service yet.
    backlog: scrobble::Backlog,
    /// Where the services' answers about their key come in.
    answers: mpsc::UnboundedSender<scrobble::Answer>,
    /// The runtime the tasks run on.
    handle: tokio::runtime::Handle,
}

impl Scrobbling {
    /// The scrobbling of this app, with a row per service.
    ///
    /// The answers the services send say whether they still take the stored key, so the
    /// settings row can show that one was refused.
    pub(crate) fn new(backlog: scrobble::Backlog, handle: tokio::runtime::Handle) -> Arc<Self> {
        let (answers, mut heard) = mpsc::unbounded_channel::<scrobble::Answer>();
        let scrobbling = Arc::new(Self {
            state: Mutex::new(State {
                rows: scrobble::services()
                    .into_iter()
                    .map(|service| Row {
                        service,
                        account: Account::default(),
                        handed: None,
                        enabled: true,
                        refused: false,
                        sent: false,
                        shown: false,
                        lines: None,
                    })
                    .collect(),
                tracker: scrobble::Tracker::new(),
                threshold: Threshold::default(),
                pending: None,
                muted: false,
                shuffle: false,
                reported: false,
                began: Cause::Listener,
                left: Cause::Listener,
                told: std::time::Instant::now(),
                reports: None,
            }),
            backlog,
            answers,
            handle: handle.clone(),
        });

        let listener = Arc::clone(&scrobbling);
        handle.spawn(async move {
            while let Some(answer) = heard.recv().await {
                let refused = answer.refused;
                let service = answer.service;
                let session = answer.session;
                let applied = listener.state.lock().ok().map(|mut state| {
                    let Some(row) = state
                        .rows
                        .iter_mut()
                        .find(|row| row.service.id() == service)
                    else {
                        return;
                    };
                    if row.account.session == session {
                        row.refused = refused;
                    }
                });
                if applied.is_none() {
                    break;
                }
            }
        });

        scrobbling
    }

    /// Every service the app offers, with the account it holds and where its link stands.
    pub(crate) fn services(&self) -> Result<Vec<ScrobbleServiceDto>> {
        let state = self.lock()?;
        Ok(state
            .rows
            .iter()
            .map(|row| ScrobbleServiceDto {
                id: row.service.id().to_owned(),
                link: link_name(row.service.link()).to_owned(),
                signup: row.service.signup().map(str::to_owned),
                linked: row.account.linked(),
                account: (!row.account.name.is_empty()).then(|| row.account.name.clone()),
                enabled: row.enabled,
                refused: row.refused,
            })
            .collect())
    }

    /// Links one service with what the listener typed, and answers with the account to keep.
    ///
    /// The account is the service's own, so it crosses the boundary as the text the app keeps
    /// encrypted beside its own settings.
    pub(crate) async fn connect(&self, service: &str, secret: ScrobbleSecretDto) -> Result<String> {
        let service = self.service(service)?;
        let account = service
            .connect(Secret::from(&secret))
            .await
            .with_context(|| format!("cannot link the {} scrobbling account", service.id()))?;
        let body = scrobble::encode_account(&account)?;
        self.keep(service.id(), account);
        Ok(body)
    }

    /// Starts the approval a browser-based link needs, and answers with the address to open.
    ///
    /// The app opens the address in its own browser, and the service waits here for the
    /// listener to approve. The wait runs in the background, so the app asks where it stands
    /// rather than standing still until the browser comes back.
    pub(crate) async fn begin_link(
        self: &Arc<Self>,
        service: &str,
        secret: ScrobbleSecretDto,
    ) -> Result<ScrobbleLinkDto> {
        let service = self.service(service)?;
        let Some(approval) = service
            .begin(Secret::from(&secret))
            .await
            .with_context(|| format!("cannot start the {} scrobbling link", service.id()))?
        else {
            bail!(
                "the {} service does not link through a browser",
                service.id()
            );
        };
        let url = approval.url();
        let id = service.id();
        let (cancel, wait) = oneshot::channel::<()>();
        let listener = Arc::clone(self);
        self.handle.spawn(async move {
            let answer = tokio::select! {
                answer = approval.account() => answer,
                // The listener gave the link up, so the port the callback came back to is freed.
                _ = wait => {
                    listener.forget_link(id);
                    return;
                }
            };
            listener.answer_link(id, answer);
        });
        // Only one approval waits at a time, since the callback listener takes one port.
        let mut state = self.lock()?;
        state.pending = Some(Pending {
            service: id,
            url: url.clone(),
            cancel: Some(cancel),
            answer: None,
        });
        Ok(ScrobbleLinkDto { url })
    }

    /// Answers where a browser-based link stands, and hands over the account once it is ready.
    ///
    /// The account is taken out of the wait when it is handed over, so it is read once.
    pub(crate) fn link_status(&self, service: &str) -> Result<ScrobbleLinkStateDto> {
        /// Where the wait stands.
        enum Step {
            /// Nothing is waiting.
            Idle,
            /// The listener still has to approve in a browser.
            Waiting(String),
            /// The wait ended with an account or with a failure.
            Answer(Result<Account>),
        }

        let step = {
            let mut state = self.lock()?;
            match state.pending.take() {
                None => Step::Idle,
                Some(pending) if pending.service != service => {
                    // The link belongs to another service, so it waits for its own listener.
                    state.pending = Some(pending);
                    Step::Idle
                }
                Some(mut pending) => match pending.answer.take() {
                    None => {
                        let url = pending.url.clone();
                        state.pending = Some(pending);
                        Step::Waiting(url)
                    }
                    Some(answer) => Step::Answer(answer),
                },
            }
        };

        match step {
            Step::Idle => Ok(ScrobbleLinkStateDto::idle()),
            Step::Waiting(url) => Ok(ScrobbleLinkStateDto::waiting(url)),
            Step::Answer(Ok(account)) => {
                let body = scrobble::encode_account(&account)?;
                self.keep(service, account);
                Ok(ScrobbleLinkStateDto::ready(body))
            }
            Step::Answer(Err(error)) => Ok(ScrobbleLinkStateDto::failed(error.to_string())),
        }
    }

    /// Gives up a browser-based link, so the port the callback came back to is freed.
    pub(crate) fn cancel_link(&self, service: &str) -> Result<()> {
        let mut state = self.lock()?;
        if let Some(pending) = state.pending.as_mut()
            && pending.service == service
        {
            pending.cancel.take();
        }
        Ok(())
    }

    /// Records what a browser-based link ended with, so the app can read it.
    fn answer_link(&self, service: &'static str, answer: Result<Account>) {
        let Ok(mut state) = self.state.lock() else {
            return;
        };
        let Some(pending) = state.pending.as_mut() else {
            return;
        };
        if pending.service != service {
            return;
        }
        pending.answer = Some(answer);
    }

    /// Drops a browser-based link the listener gave up on.
    fn forget_link(&self, service: &'static str) {
        let Ok(mut state) = self.state.lock() else {
            return;
        };
        if let Some(pending) = state.pending.as_ref()
            && pending.service == service
        {
            state.pending = None;
        }
    }

    /// Takes an account the app kept and starts serving the service with it.
    pub(crate) fn set_account(&self, service: &str, body: &str) -> Result<()> {
        let account = scrobble::parse_account(body)
            .with_context(|| format!("cannot read the {service} account"))?;
        self.keep(service, account);
        Ok(())
    }

    /// Forgets one service's account and the listens still waiting for it.
    pub(crate) fn forget(&self, service: &str) -> Result<()> {
        let mut state = self.lock()?;
        let Some(row) = state
            .rows
            .iter_mut()
            .find(|row| row.service.id() == service)
        else {
            bail!("the app does not offer the {service} scrobbling service");
        };
        row.hide();
        if let Some(lines) = &row.lines {
            lines.submit.ask(scrobble::Submit::Forget);
        }
        row.handed = None;
        row.account = Account::default();
        row.refused = false;
        Ok(())
    }

    /// Turns submissions to one service on or off. The link survives either way.
    pub(crate) fn set_enabled(&self, service: &str, enabled: bool) -> Result<()> {
        let mut state = self.lock()?;
        let Some(row) = state
            .rows
            .iter_mut()
            .find(|row| row.service.id() == service)
        else {
            bail!("the app does not offer the {service} scrobbling service");
        };
        if !enabled {
            row.hide();
        }
        row.enabled = enabled;
        row.hand(false);
        Ok(())
    }

    /// Chooses how much of a song has to play before it counts as a listen.
    ///
    /// The percent is held within the range every service accepts, so a hand-made request
    /// cannot ask for a rule no service follows.
    pub(crate) fn set_threshold(&self, percent: i64, full_play: bool) -> Result<()> {
        let range = scrobble::PERCENT_RANGE;
        let percent = percent.clamp(i64::from(*range.start()), i64::from(*range.end()));
        let mut state = self.lock()?;
        state.threshold = Threshold {
            percent: u8::try_from(percent).unwrap_or_else(|_| *range.start()),
            full_play,
        };
        Ok(())
    }

    /// Applies what the player says about the song in hand.
    pub(crate) fn event(&self, event: ScrobbleEventDto) -> Result<()> {
        match event {
            ScrobbleEventDto::Begin {
                track,
                shuffle,
                muted,
                position_ms,
            } => self.begin(*track, shuffle, muted, position_ms),
            ScrobbleEventDto::Moved {
                playing,
                position_ms,
            } => self.moved(playing, position_ms),
            ScrobbleEventDto::Tick { position_ms } => self.tick(position_ms),
            ScrobbleEventDto::End { skipped } => self.end(skipped),
        }
    }

    /// Starts a play and reports it to every live service.
    fn begin(&self, track: TrackDto, shuffle: bool, muted: bool, position_ms: i64) -> Result<()> {
        let track = track.to_track();
        // A station's song is only what its note says, so no service hears of it, and the song
        // it took over from stops showing as playing.
        if track.id.as_ref().is_some_and(|id| id.is_station()) {
            self.end(true)?;
            return Ok(());
        }
        let source = source_of(&track);
        let mut state = self.lock()?;
        // A song that took over from another one means the listener moved on, so the play that
        // was in hand is handed over as a skip before the new one begins.
        let same = match (track.id.as_ref(), state.tracker.current()) {
            (Some(id), Some(current)) => id == current,
            _ => false,
        };
        if !same && state.tracker.current().is_some() {
            state.left = Cause::Skipped;
            self.stream(&mut state);
        }
        let resumed = state.tracker.begin(&track, SystemTime::now(), source);
        if !resumed {
            state.shuffle = shuffle;
            state.began = state.left;
            state.reported = false;
            state.muted = muted;
            for row in &mut state.rows {
                row.sent = false;
            }
        }
        let position = Duration::from_millis(position_ms.max(0) as u64);
        state.tracker.moved(true, position);
        self.report(&mut state, Report::Playing);
        show(&mut state);
        Ok(())
    }

    /// Tells every live service that the current play is playing from the last position heard.
    fn moved(&self, playing: bool, position_ms: i64) -> Result<()> {
        let mut state = self.lock()?;
        if state.tracker.current().is_none() {
            return Ok(());
        }
        let position = Duration::from_millis(position_ms.max(0) as u64);
        state.tracker.moved(playing, position);
        match playing {
            true => {
                self.report(&mut state, Report::Playing);
                show(&mut state);
            }
            false => {
                self.report(&mut state, Report::Paused);
                for row in &mut state.rows {
                    row.hide();
                }
            }
        }
        Ok(())
    }

    /// Repeats the position to the provider every [`BEAT`] while the track plays, and submits
    /// the play to every service that has not had it yet, once it has played long enough.
    fn tick(&self, position_ms: i64) -> Result<()> {
        let mut state = self.lock()?;
        if state.tracker.play().is_none() {
            return Ok(());
        }
        let position = Duration::from_millis(position_ms.max(0) as u64);
        state.tracker.moved(true, position);
        if state.told.elapsed() >= BEAT {
            self.report(&mut state, Report::Progress);
        }
        let played = state.tracker.listened();
        let threshold = state.threshold;
        let Some(play) = state.tracker.play().cloned() else {
            return Ok(());
        };
        if !state.tracker.earned(threshold) {
            return Ok(());
        }

        // The provider hears about the play too, since it keeps its own count of them.
        if !state.reported
            && let Some((client, id)) = provider_of(&state)
        {
            state.reported = true;
            let at = play.at;
            let client = Arc::clone(&client);
            self.handle.spawn(async move {
                if let Err(error) = client.played(&id, at).await {
                    log::warn!("scrobble: cannot submit the track to its provider: {error:#}");
                }
            });
        }

        // A provider that scrobbles the play on its own keeps it out of the linked services,
        // so every listen is not counted twice.
        let muted = state.muted;
        for row in &mut state.rows {
            if muted || row.sent || !row.live() {
                continue;
            }
            if !row.service.earned(&play, played, threshold) {
                continue;
            }
            row.sent = true;
            if let Some(lines) = &row.lines {
                lines.submit.play(row.account.clone(), play.clone());
            }
        }
        Ok(())
    }

    /// Ends the play and hands it to the provider as one finished stream.
    ///
    /// A play the listener moved on from is a skip, while one that ran out or was stopped is
    /// theirs, and the provider is told which it was.
    fn end(&self, skipped: bool) -> Result<()> {
        let mut state = self.lock()?;
        if state.tracker.current().is_some() {
            if skipped {
                state.left = Cause::Skipped;
            }
            self.stream(&mut state);
        }
        self.report(&mut state, Report::Stopped);
        state.tracker.end();
        state.reported = false;
        for row in &mut state.rows {
            row.sent = false;
            row.hide();
        }
        Ok(())
    }

    /// Sends the provider the current play as one finished stream.
    ///
    /// A play left within [`NEAR_END`] of its end counts as played out, whatever moved
    /// playback on.
    fn stream(&self, state: &mut State) {
        let length = state.tracker.length();
        let finished = !length.is_zero() && state.tracker.position() + NEAR_END >= length;
        state.left = match finished {
            true => Cause::Finished,
            false => state.left,
        };
        let Some((client, track_id)) = provider_of(state) else {
            return;
        };
        let stream = Stream {
            track_id,
            context: None,
            started: state.tracker.started(),
            ended: SystemTime::now(),
            played: state.tracker.listened(),
            began: state.began,
            stopped: state.left,
            shuffle: state.shuffle,
        };
        self.handle.spawn(async move {
            if let Err(error) = client.streamed(stream).await {
                log::warn!("scrobble: cannot hand the stream to its provider: {error:#}");
            }
        });
    }

    /// Sends the provider the current play's state at the last position heard.
    fn report(&self, state: &mut State, report: Report) {
        state.told = std::time::Instant::now();
        let Some((client, id)) = provider_of(state) else {
            return;
        };
        let position = state.tracker.position();
        let sender = state
            .reports
            .get_or_insert_with(|| reports(&self.handle))
            .clone();
        sender.send((client, id, report, position)).ok();
    }

    /// Keeps an account for one service and starts serving it with it.
    fn keep(&self, service: &str, account: Account) {
        let Ok(mut state) = self.state.lock() else {
            return;
        };
        let Some(row) = state
            .rows
            .iter_mut()
            .find(|row| row.service.id() == service)
        else {
            return;
        };
        row.account = account;
        row.refused = false;
        row.sent = false;
        row.start(&self.handle, &self.backlog, &self.answers);
        row.hand(true);
    }

    /// The service with that id, when the app offers one.
    fn service(&self, service: &str) -> Result<Arc<dyn Service>> {
        let state = self.lock()?;
        state
            .rows
            .iter()
            .find(|row| row.service.id() == service)
            .map(|row| Arc::clone(&row.service))
            .ok_or_else(|| {
                anyhow::anyhow!("the app does not offer the {service} scrobbling service")
            })
    }

    /// The state of the scrobbling, or the failure that says it cannot be read.
    fn lock(&self) -> Result<std::sync::MutexGuard<'_, State>> {
        self.state
            .lock()
            .map_err(|_| anyhow::anyhow!("the scrobbling state is poisoned"))
    }
}

/// Tells every live service what plays right now.
fn show(state: &mut State) {
    for row in &mut state.rows {
        match (state.tracker.play(), row.live()) {
            (Some(play), true) => row.tell(Now::Playing(
                Box::new(play.clone()),
                state.tracker.position(),
            )),
            _ => row.hide(),
        }
    }
}

/// The provider that served the track in hand, and the track's id on it.
///
/// A song of the listener's own files belongs to no provider, so none hears of it, and a
/// radio station belongs to none either.
fn provider_of(state: &State) -> Option<(Arc<dyn MusicApi>, String)> {
    let id = state.tracker.current()?;
    if id.is_local() || id.is_station() {
        return None;
    }
    let active = crate::runtime::active_session().ok()?;
    Some((Arc::clone(&active.catalog.api), id.to_string()))
}

/// Where `track` played, when the provider it came from names a public page for it.
///
/// A provider with no public page, such as a server of the listener's own, counts as the
/// listener's own.
fn source_of(track: &Track) -> Option<scrobble::Source> {
    let active = crate::runtime::active_session().ok()?;
    let service = active
        .catalog
        .features
        .get::<music::features::PublicService>()?;
    let id = track.id.as_ref()?.provider()?;
    let url = active.catalog.api.share_url(music::MediaKind::Track, id)?;
    let ids = match service.ids {
        music::features::ServiceIds::Page => scrobble::SourceIds::None,
        music::features::ServiceIds::Spotify => scrobble::SourceIds::Spotify {
            album: track
                .album_id
                .as_ref()
                .filter(|album| !album.is_empty())
                .and_then(|album| {
                    active
                        .catalog
                        .api
                        .share_url(music::MediaKind::Album, album.as_str())
                }),
            artists: track
                .artist_refs
                .iter()
                .filter_map(|artist| artist.id.as_ref())
                .filter_map(|artist| {
                    active
                        .catalog
                        .api
                        .share_url(music::MediaKind::Artist, artist.as_str())
                })
                .collect(),
        },
        music::features::ServiceIds::YouTube => scrobble::SourceIds::YouTube(id.to_owned()),
    };
    let name = crate::runtime::provider_name().unwrap_or_default();
    Some(scrobble::source(service.domain, &name, url, ids))
}

/// Starts the task that sends state reports to the provider in the order they were queued.
///
/// Before each one goes out, a progress report that a newer one already overtook is dropped,
/// so a slow server never holds a pause or a stop behind positions that are out of date.
fn reports(handle: &tokio::runtime::Handle) -> mpsc::UnboundedSender<Reported> {
    let (sender, mut queued) = mpsc::unbounded_channel::<Reported>();
    handle.spawn(async move {
        while let Some((client, id, report, position)) = queued.recv().await {
            if report == Report::Progress {
                // A newer report is already waiting, so this one is out of date.
                let mut newer = None;
                while let Ok(next) = queued.try_recv() {
                    newer = Some(next);
                }
                if let Some(next) = newer
                    && next.2 != Report::Progress
                {
                    send(&client, &id, report, position).await;
                    send(&client, &id, next.2, next.3).await;
                    continue;
                }
            }
            send(&client, &id, report, position).await;
        }
    });
    sender
}

/// Sends one state report to the provider.
async fn send(client: &Arc<dyn MusicApi>, id: &str, report: Report, position: Duration) {
    if let Err(error) = client.report(id, report, position).await {
        log::warn!("scrobble: cannot report the track to its provider: {error:#}");
    }
}

/// The name a way of linking goes by on the wire.
fn link_name(link: Link) -> &'static str {
    match link {
        Link::Browser => "browser",
        Link::Keys => "keys",
        Link::Token => "token",
        Link::Server => "server",
        Link::Password => "password",
    }
}

impl From<&ScrobbleSecretDto> for Secret {
    fn from(secret: &ScrobbleSecretDto) -> Self {
        match secret {
            ScrobbleSecretDto::None => Secret::None,
            ScrobbleSecretDto::Keys { key, secret } => Secret::Keys {
                key: key.clone(),
                secret: secret.clone(),
            },
            ScrobbleSecretDto::Token { token, server } => Secret::Token {
                token: token.clone(),
                server: server.clone(),
            },
            ScrobbleSecretDto::Server { url, key } => Secret::Server {
                url: url.clone(),
                key: key.clone(),
            },
            ScrobbleSecretDto::Password {
                identifier,
                password,
            } => Secret::Password {
                identifier: identifier.clone(),
                password: password.clone(),
            },
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use music::{ArtistRef, TrackId};

    /// A song as a provider lists it.
    fn song(id: &str, seconds: u64) -> TrackDto {
        TrackDto {
            id: Some(id.to_owned()),
            title: "A song".to_owned(),
            artists: vec!["An artist".to_owned()],
            artist_refs: vec![crate::dto::ArtistRefDto {
                name: "An artist".to_owned(),
                id: None,
                is_channel: false,
            }],
            duration_ms: seconds * 1000,
            ..TrackDto::default()
        }
    }

    /// The scrobbling of an app, with a backlog of its own.
    ///
    /// The directory is kept beside the scrobbling, so the backlog's file lives as long as
    /// the app does.
    fn scrobbling() -> (tempfile::TempDir, Arc<Scrobbling>) {
        let directory = tempfile::tempdir().expect("the temporary directory is made");
        let backlog = scrobble::Backlog::new(storage::Database::scrobble_at(
            directory.path().join("scrobble.sqlite"),
        ));
        let handle = tokio::runtime::Handle::current();
        (directory, Scrobbling::new(backlog, handle))
    }

    #[tokio::test]
    async fn every_service_is_listed_in_the_order_the_settings_shows() {
        let (_directory, scrobbling) = scrobbling();
        let services = scrobbling.services().expect("the services are read");
        let ids: Vec<&str> = services.iter().map(|service| service.id.as_str()).collect();

        assert_eq!(
            ids,
            vec!["lastfm", "librefm", "listenbrainz", "maloja", "tealfm"]
        );
        assert_eq!(services[0].link, "keys");
        assert_eq!(services[1].link, "browser");
        assert_eq!(services[2].link, "token");
        assert_eq!(services[3].link, "server");
        assert_eq!(services[4].link, "password");
        assert!(!services[0].linked);
        assert!(services[0].enabled);
    }

    #[tokio::test]
    async fn a_song_that_plays_again_keeps_the_time_it_began() {
        let (_directory, scrobbling) = scrobbling();
        let track = song("track:1", 200);

        scrobbling
            .event(ScrobbleEventDto::Begin {
                track: Box::new(track.clone()),
                shuffle: false,
                muted: false,
                position_ms: 0,
            })
            .expect("the play begins");
        scrobbling
            .event(ScrobbleEventDto::Begin {
                track: Box::new(track),
                shuffle: false,
                muted: false,
                position_ms: 0,
            })
            .expect("the play resumes");

        let state = scrobbling.lock().expect("the state is read");
        assert_eq!(
            state.tracker.current().map(|id| id.to_string()),
            Some("track:1".to_owned())
        );
    }

    #[tokio::test]
    async fn a_station_is_heard_by_nobody() {
        let (_directory, scrobbling) = scrobbling();

        scrobbling
            .event(ScrobbleEventDto::Begin {
                track: Box::new(song("station:test", 200)),
                shuffle: false,
                muted: false,
                position_ms: 0,
            })
            .expect("the station begins");

        let state = scrobbling.lock().expect("the state is read");
        assert!(state.tracker.current().is_none());
    }

    #[tokio::test]
    async fn a_service_that_is_switched_off_keeps_its_link() {
        let (_directory, scrobbling) = scrobbling();

        scrobbling
            .set_enabled("lastfm", false)
            .expect("the service is switched off");

        let services = scrobbling.services().expect("the services are read");
        let lastfm = services
            .iter()
            .find(|service| service.id == "lastfm")
            .expect("the service is listed");
        assert!(!lastfm.enabled);
        assert!(!lastfm.linked);
    }

    #[tokio::test]
    async fn an_unknown_service_is_refused() {
        let (_directory, scrobbling) = scrobbling();

        assert!(
            scrobbling
                .set_enabled("spotify", true)
                .is_err_and(|error| error.to_string().contains("spotify"))
        );
    }

    #[tokio::test]
    async fn a_song_with_no_artist_makes_no_listen() {
        let (_directory, scrobbling) = scrobbling();
        let mut track = song("track:1", 200);
        track.artist_refs = Vec::new();
        track.artists = Vec::new();

        scrobbling
            .event(ScrobbleEventDto::Begin {
                track: Box::new(track),
                shuffle: false,
                muted: false,
                position_ms: 0,
            })
            .expect("the play begins");

        let state = scrobbling.lock().expect("the state is read");
        assert!(state.tracker.play().is_none());
    }

    #[test]
    fn the_artist_of_a_song_is_the_one_it_credits() {
        let track = Track {
            id: Some(TrackId::from("track:1")),
            name: "A song".to_owned(),
            artists: "An artist".into(),
            artist_refs: vec![ArtistRef {
                name: "An artist".to_owned(),
                id: None,
                channel: false,
            }]
            .into(),
            duration: Duration::from_secs(200),
            ..Track::default()
        };

        let play =
            scrobble::played(&track, SystemTime::now(), None).expect("the song makes a listen");
        assert_eq!(play.artist, "An artist");
        assert_eq!(play.title, "A song");
    }

    /// The rule of a listen is held within the shares every service accepts.
    #[tokio::test]
    async fn the_rule_of_a_listen_is_held_within_the_shares_every_service_accepts() {
        let (_directory, scrobbling) = scrobbling();

        scrobbling
            .set_threshold(10, false)
            .expect("the rule is set");

        let state = scrobbling.lock().expect("the state is read");
        assert_eq!(state.threshold.percent, 50);
        assert!(!state.threshold.full_play);
    }

    /// A play that began halfway through knows where it stands.
    #[tokio::test]
    async fn a_play_that_began_halfway_through_knows_where_it_stands() {
        let (_directory, scrobbling) = scrobbling();

        scrobbling
            .event(ScrobbleEventDto::Begin {
                track: Box::new(song("track:1", 200)),
                shuffle: false,
                muted: false,
                position_ms: 42_000,
            })
            .expect("the play begins");

        let state = scrobbling.lock().expect("the state is read");
        assert_eq!(state.tracker.position(), Duration::from_secs(42));
    }

    /// A song that takes over from another one means the listener moved on.
    #[tokio::test]
    async fn a_song_that_takes_over_from_another_one_means_the_listener_moved_on() {
        let (_directory, scrobbling) = scrobbling();

        scrobbling
            .event(ScrobbleEventDto::Begin {
                track: Box::new(song("track:1", 200)),
                shuffle: false,
                muted: false,
                position_ms: 0,
            })
            .expect("the first play begins");
        scrobbling
            .event(ScrobbleEventDto::Begin {
                track: Box::new(song("track:2", 200)),
                shuffle: false,
                muted: false,
                position_ms: 0,
            })
            .expect("the second play begins");

        let state = scrobbling.lock().expect("the state is read");
        assert_eq!(state.left, Cause::Skipped);
        assert_eq!(state.began, Cause::Skipped);
        assert_eq!(
            state.tracker.current().map(|id| id.to_string()),
            Some("track:2".to_owned())
        );
    }

    /// A link that is not running says so, rather than making the app wait for one.
    #[tokio::test]
    async fn a_link_that_is_not_running_says_so() {
        let (_directory, scrobbling) = scrobbling();

        let state = scrobbling.link_status("lastfm").expect("the link is read");

        assert_eq!(state.state, "idle");
        assert!(state.url.is_none());
        assert!(state.account.is_none());
    }
}
