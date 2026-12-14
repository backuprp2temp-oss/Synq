# Sonora's rquickjs-sys patch

This directory is `rquickjs-sys` 0.12.2 from crates.io with two generated binding files added:

- `src/bindings/aarch64-linux-android.rs`
- `src/bindings/x86_64-linux-android.rs`

Both are copies of the upstream `x86_64-unknown-linux-gnu.rs` binding. Android's 64-bit C ABI is
LP64, so the declarations and layouts are the same for QuickJS. Keeping the bindings in the
repository avoids requiring `libclang` and bindgen merely to cross-compile the Android APK.

The upstream source, including the QuickJS license, is otherwise unchanged. Update this copy only
together with the `rquickjs-sys` version used by the pinned `ytmusic` dependency.
