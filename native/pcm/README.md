# Native linked PCM normalization

Original no_std Rust audio gain math, preserving the existing Kotlin RMS, linked stereo guard, silence gate and wet/dry ramp. One checked direct buffer call handles complete mono/stereo 16-bit/float frames; partial frames, format, stream resets, settings and the Media3 lifecycle remain managed. The original engine is the fallback for heap buffers, absent ABI, invalid boundaries and unsupported byte order. Nine finite scalar floats maintain the same state in both engines, with no native handles or pointers retained. No audio is captured, stored, downloaded, or transferred by this engine.

Pin Rust 1.101.0 and NDK 28.2.13676358. Gradle generates all four ABI libraries; CI verifies native and ZIP 16 KiB alignment and actual PCM execution in the existing signed minified local-radio fixture. Local host parity covers direct, split and heap buffers, rate, mono/stereo, float/s16, malformed floats, toggling and fallback. Timings are synthetic host comparisons, not a physical battery or audio quality claim.

Build: install rustup, pinned toolchain and targets, exact NDK and Python. Run cargo test --locked --manifest-path native/pcm/Cargo.toml, and use native/pcm/build.py --host for Kotlin/JNI checks.

The same static library also scans local M3U playlist structure with a 200,000 UTF-16-unit input cap and at most 501 offset records. It skips comments and limits name lengths without creating strings for each line. The existing Kotlin URI host/credential checks, deduplication and atomic transaction stay authoritative; a missing or invalid JNI result falls back to the original line scanner. Signed release SAF tests require actual native scan on valid import in addition to rejection and ordered persistence tests. No URLs, contents or identifiers are written to diagnostic logs by the scanner.

### Station record metadata
The original Rust UTF-16 record scanner validates complete bounded JSON arrays
before indexing objects. Stored station records and detail results retain every
field; normal scalar directory results only project the existing ten fields
used by the station merge/scoring model. Android JSONObject still interprets
all selected values. Complex, duplicate/escaped-key, overly deep, noncanonical
or unsupported input uses the original complete JSONArray parser; local records
also retain all fields. No URL acquisition, playback or network policy changes.
Host comparison (JDK 21, Rust 1.101.0, warmed and alternating 40 runs, 300
synthetic records with a total 1.28M characters and deliberately large
irrelevant fields): median station parsing 15.77 ms managed / 1.42 ms projected,
Java thread allocations 5,244,656 / 1,406,520 bytes. This demonstrates reducing
unused field decoding in that particular dataset, not Pixel battery or general
performance. Host parity includes 600 generated record arrays and malformed
fallbacks. Signed release smoke requires actual persistent record decoding
after the existing SAF import, and native readiness checks the projection.
