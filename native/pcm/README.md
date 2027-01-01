# Native linked PCM normalization

Original no_std Rust audio gain math, preserving the existing Kotlin RMS, linked stereo guard, silence gate and wet/dry ramp. One checked direct buffer call handles complete mono/stereo 16-bit/float frames; partial frames, format, stream resets, settings and the Media3 lifecycle remain managed. The original engine is the fallback for heap buffers, absent ABI, invalid boundaries and unsupported byte order. Nine finite scalar floats maintain the same state in both engines, with no native handles or pointers retained. No audio is captured, stored, downloaded, or transferred by this engine.

Pin Rust 1.101.0 and NDK 28.2.13676358. Gradle generates all four ABI libraries; CI verifies native and ZIP 16 KiB alignment and actual PCM execution in the existing signed minified local-radio fixture. Local host parity covers direct, split and heap buffers, rate, mono/stereo, float/s16, malformed floats, toggling and fallback. Timings are synthetic host comparisons, not a physical battery or audio quality claim.

Build: install rustup, pinned toolchain and targets, exact NDK and Python. Run cargo test --locked --manifest-path native/pcm/Cargo.toml, and use native/pcm/build.py --host for Kotlin/JNI checks.
