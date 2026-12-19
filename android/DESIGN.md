# Sonora — Obsidian Listening Room

Dark-first, OLED-friendly minimalism with crisp monochrome chrome where album artwork provides 100% of the color through soft ambient washes.

Generated in Stitch project: `https://stitch.google.com/projects/13314754248932077181`

## Colors

```yaml
surface: "#0B0B0D"
surface-container: "#141418"
surface-container-high: "#1C1C22"
on-surface: "#F2F2F5"
on-surface-variant: "#9A9AA6"
primary: "#F2F2F5"
on-primary: "#0B0B0D"
primary-container: "#1C1C22"
on-primary-container: "#F2F2F5"
secondary: "#9A9AA6"
on-secondary: "#0B0B0D"
outline: "#3A3A46"
outline-variant: "#26262E"
error: "#F27474"
on-error: "#0B0B0D"
success: "#6EE7B7"
on-success: "#0B0B0D"
```

## Typography

- Bundled **Inter** family (`res/font/inter_*.ttf`) reused directly from `assets/fonts/`.
- Tight negative tracking on display/headings/titles.
- Tabular numerals (`fontFeatureSettings = "tnum"`) on playback timestamps and numeric counters.

## Shapes & Spacing

- Page horizontal margin: `20.dp`
- Section spacing: `28.dp`
- Quick-pick thumbnails: `8.dp`
- Album / playlist artwork: `12.dp`
- Hero cover artwork (Now Playing): `16.dp`
- Artist avatars: circular (`CircleShape`)
- Mini-player pill: `16.dp` rounded floating container with hairline border and `2.dp` bottom progress bar.
- Hairline border: `0.5.dp`–`1.dp` in `#26262E`.
