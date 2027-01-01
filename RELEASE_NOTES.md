## Experimental

- Changed: Shared HTTP and HTTPS stream links are scanned by the existing Rust engine.
- Changed: Shared mRadio deep links use the same bounded native text scanner, with existing URL handling unchanged.
- Added: Regression coverage for mixed-case links, punctuation, Unicode fallback and native/managed parity.

## Stable
- Improved: Live radio reconnection and native audio processing.
- Improved: Playlist and station import validation.
- Improved: On-device listening recommendations and station filtering.
- Changed: The dashboard and settings use grouped cards, neutral dark surfaces and adaptive system-accent controls, readable selected stations and widgets.
- Improved: Live radio checks whether to catch up after a temporary audio interruption ends.
