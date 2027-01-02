## Experimental

- Improved: Rust station-tag filtering rejects mismatched prefixes before scanning trailing whitespace, with exhaustive trimmed-tag parity tests.

- Improved: Rust station-directory projection uses its known-field bitmask to detect repeated fields, avoiding redundant key comparisons while keeping unknown-field validation.

- Improved: Latest verified manual-only updater and full Rust measurement-ledger NetworkCore preserve live radio buffering and recovery, without obsolete updater JNI.

- Improved: Rust audio gain selects the PCM format once per block, preserving bit-exact output and bypass behavior.

- Improved: Rust validates station directory records and returns fixed scalar field offsets and integer values directly.
- Changed: Station selection no longer reconstructs and reparses JSON objects on the supported native path.
- Added: Regression tests for escaped text, missing fields, integer limits and noncanonical fallback.

## Stable
- Improved: Live radio reconnection and native audio processing.
- Improved: Playlist and station import validation.
- Improved: On-device listening recommendations and station filtering.
- Changed: The dashboard and settings use grouped cards, neutral dark surfaces and adaptive system-accent controls, readable selected stations and widgets.
- Improved: Live radio checks whether to catch up after a temporary audio interruption ends.
