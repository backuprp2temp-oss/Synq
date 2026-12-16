//! The stream levels YouTube Music serves, and the bit rate ceiling each one asks for.
//!
//! Both the desktop player and the Android app ask the same levels of the same service, so the
//! levels and their ceilings live here rather than in either player.

use music::{Encoding, Offer, Quality};

/// The levels YouTube Music streams at, best first. High is the best AAC stream there is, 256 kbps
/// for a Premium account and 128 kbps otherwise, normal is the 128 kbps one and low the 48 kbps
/// HE-AAC one.
pub const QUALITIES: &[Offer] = &[
    Offer {
        quality: Quality::High,
        encoding: Encoding::Aac { kbps: 256 },
        up_to: true,
    },
    Offer {
        quality: Quality::Normal,
        encoding: Encoding::Aac { kbps: 128 },
        up_to: false,
    },
    Offer {
        quality: Quality::Low,
        encoding: Encoding::Aac { kbps: 48 },
        up_to: false,
    },
];

/// The bitrate ceiling a level stands for, in bits per second. Each sits between two streams,
/// since the bitrate YouTube reports runs a little above the nominal one. The best levels have no
/// ceiling, so the service serves its own best stream.
pub fn ceiling(quality: Quality) -> Option<u32> {
    match quality.within(QUALITIES) {
        Quality::HiRes | Quality::Lossless | Quality::High => None,
        Quality::Normal => Some(160_000),
        Quality::Low => Some(64_000),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_best_level_asks_for_the_best_stream() {
        assert_eq!(None, ceiling(Quality::High));
    }

    #[test]
    fn a_level_the_service_lacks_falls_to_the_nearest_one() {
        // YouTube Music has no lossless level, so a lossless choice plays its best one.
        assert_eq!(None, ceiling(Quality::HiRes));
        assert_eq!(None, ceiling(Quality::Lossless));
    }

    #[test]
    fn a_lower_level_asks_for_its_own_ceiling() {
        assert_eq!(Some(160_000), ceiling(Quality::Normal));
        assert_eq!(Some(64_000), ceiling(Quality::Low));
    }

    #[test]
    fn the_levels_are_offered_best_first() {
        let levels: Vec<Quality> = QUALITIES.iter().map(|offer| offer.quality).collect();

        assert_eq!(vec![Quality::High, Quality::Normal, Quality::Low], levels);
    }
}
