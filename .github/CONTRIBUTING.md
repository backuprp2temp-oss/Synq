# Contributing

Thanks for contributing to Sonora Android. If you are planning a large change, open an issue first so scope and design stay aligned.

## Building & testing

On Windows, use the repository-local toolchain scripts:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\setup.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\build.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\test.ps1
```

See [`docs/ANDROID.md`](../docs/ANDROID.md) for architecture and toolchain details, and [`android/DESIGN.md`](../android/DESIGN.md) for UI tokens and design rules.

Before opening a pull request, make sure these pass:

- `cargo fmt --all --check`
- `cargo clippy --locked --package sonora-android --all-targets -- -D warnings`
- `cargo test --locked --package sonora-android`
- `python3 scripts/android/generate-strings.py --check`
- `android/gradlew --project-dir android testDebugUnitTest lintDebug --no-daemon`

## Translations

Shared strings live in `assets/i18n/` (English in `en-US` is required for every key). Android-only strings live in `android/app/src/main/res/values/app_strings.xml`.

After changing strings or `scripts/android/fluent-map.json`:

```sh
python3 scripts/android/generate-strings.py
python3 scripts/i18n-coverage.py
```

## Pull requests

- Open pull requests against `main`.
- Use [Conventional Commits](https://www.conventionalcommits.org/) (`feat(android): ...`, `fix(android): ...`, `ci: ...`, `docs: ...`), lowercase, imperative, no trailing period.
- Include screenshots (before and after for existing screens) for any noticeable UI change.
- Follow the repository's accessibility rules: meaningful content descriptions, stable keys, and `>= 48.dp` touch targets.

## License

Sonora Android is licensed under the [GPL-3.0-or-later](../COPYING). Contributions are submitted under the same license.
