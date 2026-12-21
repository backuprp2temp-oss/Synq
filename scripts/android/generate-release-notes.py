#!/usr/bin/env python3
"""Generate polished Markdown release notes for Sonora Android GitHub releases."""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import subprocess
import sys
from pathlib import Path

CONVENTIONAL_RE = re.compile(
    r"^(?P<type>[a-z]+)(?:\((?P<scope>[^)]+)\))?(?P<breaking>!)?:\s*(?P<desc>.+)$"
)
BUMP_RE = re.compile(r"^bump version to\s+", re.IGNORECASE)

SECTION_ORDER = [
    ("feat", "Features"),
    ("fix", "Fixes"),
    ("style", "Design & Polish"),
    ("refactor", "Improvements"),
    ("perf", "Performance"),
    ("docs", "Documentation"),
    ("other", "Maintenance"),
]

ABI_LABELS = {
    "arm64-v8a": "arm64-v8a (recommended for most phones)",
    "x86_64": "x86_64 (emulators & x86_64 devices)",
    "universal": "Universal (arm64-v8a + x86_64)",
}


def run_git(*args: str) -> str:
    result = subprocess.run(
        ["git", *args],
        check=False,
        capture_output=True,
        text=True,
        encoding="utf-8",
    )
    if result.returncode != 0:
        raise RuntimeError(f"git {' '.join(args)} failed: {result.stderr.strip()}")
    return result.stdout


def find_previous_tag(tag: str) -> str | None:
    tags_raw = run_git("tag", "--list", "android-v*", "--sort=-v:refname")
    tags = [line.strip() for line in tags_raw.splitlines() if line.strip()]
    if tag in tags:
        idx = tags.index(tag)
        if idx + 1 < len(tags):
            return tags[idx + 1]
    for candidate in tags:
        if candidate != tag:
            return candidate
    return None


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def read_sha256_sidecar(path: Path) -> str | None:
    sidecar = path.with_suffix(path.suffix + ".sha256")
    if not sidecar.is_file():
        return None
    text = sidecar.read_text(encoding="utf-8").strip()
    if not text:
        return None
    return text.split()[0]


def format_size(num_bytes: int) -> str:
    return f"{num_bytes / (1024 * 1024):.1f} MB"


def detect_abi(filename: str) -> str:
    lower = filename.lower()
    if "arm64-v8a" in lower:
        return "arm64-v8a"
    if "x86_64" in lower:
        return "x86_64"
    return "universal"


def capitalize_first(text: str) -> str:
    if not text:
        return text
    return text[0].upper() + text[1:]


def collect_changes(previous_tag: str | None, tag: str, repo: str) -> dict[str, list[str]]:
    rev_range = f"{previous_tag}..{tag}" if previous_tag else tag
    output = run_git("log", "--no-merges", "--pretty=format:%H%x09%s", rev_range)
    grouped: dict[str, list[str]] = {key: [] for key, _ in SECTION_ORDER}

    for line in output.splitlines():
        line = line.strip()
        if not line or "\t" not in line:
            continue
        sha, subject = line.split("\t", 1)
        short = sha[:7]
        commit_link = f"[`{short}`](https://github.com/{repo}/commit/{sha})"

        match = CONVENTIONAL_RE.match(subject.strip())
        if match:
            kind = match.group("type")
            scope = match.group("scope")
            desc = match.group("desc").strip().rstrip(".")
            if BUMP_RE.match(desc):
                continue
            if kind in ("feat", "fix", "style", "refactor", "perf", "docs"):
                bucket = kind
            elif kind in ("chore", "ci", "build", "test"):
                bucket = "other"
            else:
                bucket = "other"
            if kind == "fix":
                desc = re.sub(r"^fix\s+", "", desc, flags=re.IGNORECASE)
            label = capitalize_first(desc)
            if scope and scope not in ("android", "sonora"):
                entry = f"**{scope}:** {label} ({commit_link})"
            else:
                entry = f"{label} ({commit_link})"
        else:
            desc = subject.strip().rstrip(".")
            if BUMP_RE.match(desc):
                continue
            bucket = "other"
            entry = f"{capitalize_first(desc)} ({commit_link})"

        grouped[bucket].append(entry)

    return grouped


def build_downloads_table(assets_dir: Path | None) -> list[str]:
    if assets_dir is None or not assets_dir.is_dir():
        return []
    apks = sorted(assets_dir.glob("*.apk"))
    if not apks:
        return []

    order = {"arm64-v8a": 0, "x86_64": 1, "universal": 2}
    apks.sort(key=lambda p: (order.get(detect_abi(p.name), 9), p.name))

    lines = [
        "### Downloads",
        "",
        "| File | Architecture | Size | SHA-256 |",
        "| :--- | :--- | ---: | :--- |",
    ]
    for apk in apks:
        abi = detect_abi(apk.name)
        abi_label = ABI_LABELS.get(abi, abi)
        size = format_size(apk.stat().st_size)
        digest = read_sha256_sidecar(apk) or sha256_file(apk)
        short_hash = f"`{digest[:12]}…`"
        lines.append(f"| `{apk.name}` | {abi_label} | {size} | {short_hash} |")

    lines.append("")
    lines.append(
        "> Full SHA-256 checksums are attached alongside each APK as `.sha256` files."
    )
    lines.append("")
    return lines


def render_notes(
    *,
    tag: str,
    previous_tag: str | None,
    repo: str,
    sha: str | None,
    assets_dir: Path | None,
    signed: bool = False,
    downloads_table: list[str] | None = None,
) -> str:
    version = tag.removeprefix("android-")
    lines: list[str] = [
        f"Sonora for Android **{version}** — native YouTube Music and local audio player powered by Rust and Media3.",
        "",
    ]

    table = downloads_table if downloads_table is not None else build_downloads_table(assets_dir)
    if table:
        lines.extend(table)

    grouped = collect_changes(previous_tag, tag, repo)
    has_changes = any(grouped.values())
    if has_changes:
        lines.append("### What's Changed")
        lines.append("")
        for key, heading in SECTION_ORDER:
            entries = grouped[key]
            if not entries:
                continue
            lines.append(f"#### {heading}")
            for entry in entries:
                lines.append(f"- {entry}")
            lines.append("")

    signing_note = (
        "- **Signing:** Release-signed — installs directly over previous release-signed versions without losing your data"
        if signed
        else "- **Signing:** Debug-signed prerelease for testing — Google may occasionally block embedded WebView sign-in; manual cookie-header import is available in Settings"
    )
    lines.extend(
        [
            "### Requirements & Notes",
            "",
            "- **Android 8.0 (API 26)** or newer",
            "- **Sources:** YouTube Music (guest or signed-in) and local device files",
            signing_note,
            "",
        ]
    )

    footer_parts: list[str] = []
    if previous_tag:
        footer_parts.append(
            f"**Full Changelog:** [`{previous_tag}...{tag}`](https://github.com/{repo}/compare/{previous_tag}...{tag})"
        )
    if sha:
        footer_parts.append(
            f"**Commit:** [`{sha[:7]}`](https://github.com/{repo}/commit/{sha})"
        )
    if footer_parts:
        lines.append(" · ".join(footer_parts))
        lines.append("")

    return "\n".join(lines).rstrip() + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", required=True, help="Release git tag (e.g. android-v0.5.0)")
    parser.add_argument("--previous-tag", default=None, help="Previous tag to compare against")
    parser.add_argument(
        "--repo",
        default=os.environ.get("GITHUB_REPOSITORY", "backuprp2temp-oss/sonora-android"),
        help="GitHub repository slug (owner/name)",
    )
    parser.add_argument("--sha", default=os.environ.get("GITHUB_SHA"), help="Release commit SHA")
    parser.add_argument("--assets-dir", type=Path, default=None, help="Directory with APK/.sha256 assets")
    parser.add_argument("--signed", action="store_true", help="Mark notes as a persistent release-signed build")
    parser.add_argument("--out", type=Path, required=True, help="Output Markdown path")
    args = parser.parse_args()

    previous_tag = args.previous_tag or find_previous_tag(args.tag)
    markdown = render_notes(
        tag=args.tag,
        previous_tag=previous_tag,
        repo=args.repo,
        sha=args.sha,
        assets_dir=args.assets_dir,
        signed=args.signed,
    )
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(markdown, encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
