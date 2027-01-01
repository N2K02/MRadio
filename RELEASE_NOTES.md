## Experimental

- Changed: Live radio buffering and start deadlines are evaluated by the existing Rust engine.
- Changed: The decision to reconnect after a long pause uses Rust while preserving the 30-second threshold and transient interruption rules.
- Added: Native and managed playback-policy parity tests cover synthetic timing and buffer conditions.

## Stable
- Improved: Live radio reconnection and native audio processing.
- Improved: Playlist and station import validation.
- Improved: On-device listening recommendations and station filtering.
- Changed: The dashboard and settings use grouped cards, neutral dark surfaces and adaptive system-accent controls, readable selected stations and widgets.
- Improved: Live radio checks whether to catch up after a temporary audio interruption ends.
