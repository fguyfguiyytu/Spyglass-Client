use std::time::{SystemTime, UNIX_EPOCH};

/// Returns milliseconds since the Unix epoch, or `0` if the system clock is
/// configured before 1970. Keeping this fallback avoids panics in the UI bridge.
pub fn unix_time_ms() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_millis() as u64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn unix_time_is_after_the_year_2020() {
        // 2020-01-01T00:00:00Z in milliseconds; catches accidental seconds/epoch bugs.
        assert!(unix_time_ms() > 1_577_836_800_000);
    }
}
