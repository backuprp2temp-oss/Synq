# Sonora — Resonance Design System

Warm carbon OLED minimalism with restrained **Champagne Amber** jewelry accents, unified **Lucide** stroke iconography (`assets/icons/lucide/`), and dual-color radial ambient washes sampled from album artwork.

## Core Principles

- **Tonal elevation over wireframes:** Depth comes from value steps (`canvas` → `surfaceLow` → `surface` → `surfaceHigh`) and subtle radial light washes — never `0.5.dp` borders around every card.
- **Accent is jewelry:** Champagne Amber (`#E8B968` dark / `#9A6D1F` light) marks only active playback, progress, selected tabs, active autoplay/repeat/shuffle states, and hero Play CTAs.
- **Tight editorial typography:** Bundled **Inter** family with tight negative display tracking (`34.sp`, `-1.1.sp`), tracked uppercase `11.sp` micro-eyebrows, and tabular numerals (`tnum`) on all timestamps, counts, and bitrates.
- **State completeness & comfort:** Shimmer skeletons during loads, calm empty states with action CTAs, spring press feedback, animated playing-bar equalizer indicator, and `≥ 48.dp` interactive touch targets.

## Colors

### Dark (Warm Carbon)
```yaml
canvas: "#09090B"
surface-lowest: "#050507"
surface-low: "#0F0F12"
surface: "#15151A"
surface-high: "#1E1E25"
surface-highest: "#292933"
ink: "#F5F3EE"
ink-muted: "#A6A39C"
ink-subtle: "#817E77"
accent: "#E8B968"
accent-deep: "#C8943E"
on-accent: "#161005"
error: "#F07178"
success: "#5FD39E"
```

### Light (Warm Paper)
```yaml
canvas: "#F7F6F2"
surface-low: "#F1EFE9"
surface: "#FFFFFF"
surface-high: "#ECEAE2"
ink: "#171613"
ink-muted: "#5B5850"
ink-subtle: "#706C63"
accent: "#9A6D1F"
on-accent: "#FFFCF5"
```

## Spacing & Radii

- Horizontal page gutter: `20.dp`
- Section rhythm: `28.dp`
- Track thumbnails: `8.dp` (`48.dp` square)
- Album / playlist artwork: `12.dp`
- Hero Now Playing artwork: `20.dp`
- Grouped containers: `20.dp`
- Bottom sheets: `28.dp`
- Internal hairlines: `0.5.dp` at `8%` ink/white alpha (inset only, never stacked outer boxes)
