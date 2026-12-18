//! The play in hand, and how long it has really played.
//!
//! The rule is the same on every app: a song counts as played once half of it has
//! been heard, or four minutes of it have, and a song shorter than thirty seconds
//! never counts. Seeks add nothing, so skipping ahead never earns a listen, and a
//! pause closes the stretch that was playing.

use std::time::{Duration, Instant, SystemTime};

use music::{Track, TrackId};

use super::{Play, Source, Threshold};

/// The play in hand, and how long it has really played.
///
/// A song that plays again after a pause keeps the time it first began, so the
/// listen is timed from when it really began.
pub struct Tracker {
    /// The listen the song in hand makes, once it has one.
    play: Option<Play>,
    /// The id of the song in hand.
    current: Option<TrackId>,
    /// When the play began.
    started: SystemTime,
    /// How long the play has played in the stretches that already ended.
    listened: Duration,
    /// When the stretch playing right now began, `None` while paused or loading.
    since: Option<Instant>,
    /// Where the play stands.
    position: Duration,
    /// How long the song is.
    length: Duration,
}

impl Default for Tracker {
    fn default() -> Self {
        Self {
            play: None,
            current: None,
            started: SystemTime::now(),
            listened: Duration::ZERO,
            since: None,
            position: Duration::ZERO,
            length: Duration::ZERO,
        }
    }
}

impl Tracker {
    /// A tracker with no play in hand.
    pub fn new() -> Self {
        Self::default()
    }

    /// Starts a play of `track`, or resumes the one in hand.
    ///
    /// The listen is made from the song's own names, so a song with no artist or no
    /// title makes none. The answer says whether the play was resumed rather than
    /// begun, so a caller knows whether the song changed.
    pub fn begin(&mut self, track: &Track, at: SystemTime, source: Option<Source>) -> bool {
        let id = track.id.clone();
        let resumed = id.is_some() && self.current.as_ref() == id.as_ref();
        if !resumed {
            self.current = id;
            self.started = at;
            self.listened = Duration::ZERO;
            self.since = None;
            self.length = track.duration;
        }
        self.play = super::played(track, self.started, source);
        self.listening(true);
        resumed
    }

    /// Whether the song in hand is `id`.
    pub fn is_current(&self, id: &TrackId) -> bool {
        self.current.as_ref() == Some(id)
    }

    /// The listen the song in hand makes.
    pub fn play(&self) -> Option<&Play> {
        self.play.as_ref()
    }

    /// The id of the song in hand.
    pub fn current(&self) -> Option<&TrackId> {
        self.current.as_ref()
    }

    /// Whether the song in hand is a radio station, which no service hears of.
    pub fn is_station(&self) -> bool {
        self.current.as_ref().is_some_and(|id| id.is_station())
    }

    /// When the play began.
    pub fn started(&self) -> SystemTime {
        self.started
    }

    /// Where the play stands.
    pub fn position(&self) -> Duration {
        self.position
    }

    /// How long the song in hand is.
    pub fn length(&self) -> Duration {
        self.length
    }

    /// Opens or closes the stretch of listening, as the player says.
    pub fn listening(&mut self, playing: bool) {
        match (playing, self.since) {
            (true, None) => self.since = Some(Instant::now()),
            (false, Some(since)) => {
                self.listened += since.elapsed();
                self.since = None;
            }
            _ => {}
        }
    }

    /// Moves the play to where it is, and opens or closes the stretch of listening.
    pub fn moved(&mut self, playing: bool, position: Duration) {
        self.position = position;
        self.listening(playing);
    }

    /// How long the play has really played, the running stretch included.
    pub fn listened(&self) -> Duration {
        self.listened + self.since.map_or(Duration::ZERO, |since| since.elapsed())
    }

    /// Whether the listen has earned its submission under `threshold`.
    pub fn earned(&self, threshold: Threshold) -> bool {
        self.play
            .as_ref()
            .is_some_and(|play| play.earned(self.listened(), threshold))
    }

    /// Ends the play and answers with the listen it made.
    pub fn end(&mut self) -> Option<Play> {
        let play = self.play.take();
        self.current = None;
        self.listened = Duration::ZERO;
        self.since = None;
        play
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use music::{ArtistRef, TrackId};

    /// A song as a provider lists it.
    fn song(id: &str, seconds: u64) -> Track {
        Track {
            id: Some(TrackId::from(id)),
            name: "A song".to_owned(),
            artists: "An artist".into(),
            artist_refs: vec![ArtistRef {
                name: "An artist".to_owned(),
                id: None,
                channel: false,
            }]
            .into(),
            duration: Duration::from_secs(seconds),
            ..Track::default()
        }
    }

    #[test]
    fn a_song_that_plays_again_keeps_the_time_it_began() {
        let mut tracker = Tracker::new();
        let at = SystemTime::now();

        assert!(!tracker.begin(&song("track:1", 200), at, None));
        assert!(tracker.begin(&song("track:1", 200), at, None));
    }

    #[test]
    fn another_song_starts_a_new_play() {
        let mut tracker = Tracker::new();
        let at = SystemTime::now();

        tracker.begin(&song("track:1", 200), at, None);
        assert!(!tracker.begin(&song("track:2", 200), at, None));
        assert_eq!(
            tracker.current().map(|id| id.to_string()),
            Some("track:2".to_owned())
        );
    }

    #[test]
    fn a_seek_adds_nothing_to_the_listening() {
        let mut tracker = Tracker::new();
        tracker.begin(&song("track:1", 200), SystemTime::now(), None);
        tracker.moved(true, Duration::from_secs(0));
        tracker.moved(true, Duration::from_secs(150));

        // The stretch is still running, so the listen is only what has been heard.
        assert!(tracker.listened() < Duration::from_secs(2));
        assert!(!tracker.earned(Threshold::default()));
    }

    #[test]
    fn a_song_with_no_artist_makes_no_listen() {
        let mut tracker = Tracker::new();
        let mut bare = song("track:1", 200);
        bare.artist_refs = Vec::new().into();
        bare.artists = "".into();

        tracker.begin(&bare, SystemTime::now(), None);

        assert!(tracker.play().is_none());
        assert!(!tracker.earned(Threshold::default()));
    }
}
