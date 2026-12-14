# Native ABI drop

Place `libsonora_android.so` in an ABI directory such as `arm64-v8a` before packaging a runnable
APK. No placeholder binary is checked in so CI never depends on an unavailable local artifact.
