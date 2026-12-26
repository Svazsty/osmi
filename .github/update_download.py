"""Refresh the download block and badge from paginated GitHub release data."""

import json
import re
import sys
from html import escape
from pathlib import Path


def newest_apk(pages):
    releases = [r for page in pages for r in page if r.get("published_at") and not r["draft"]]
    for release in sorted(releases, key=lambda r: (r["published_at"], r["id"]), reverse=True):
        apks = [a for a in release["assets"] if a["state"] == "uploaded"
                and a["size"] > 0 and a["name"].lower().endswith(".apk")]
        if not apks:
            continue
        # Prefer the usual Osmi filename if a release also contains device-specific builds.
        version = release["tag_name"].removeprefix("v")
        for asset in apks:
            if asset["name"] == f"Osmi-{version}.apk":
                return release, asset
        if len(apks) == 1:
            return release, apks[0]
        raise ValueError(f"Multiple APKs. Name the default download Osmi-{version}.apk")
    return None


def update(pages, root):
    selected = newest_apk(pages)
    if not selected:
        print("No published APK available.")
        return
    release, apk = selected
    version = escape(release["tag_name"].removeprefix("v").replace("-", " "))
    channel = "Beta" if release["prerelease"] else "Stable"
    title = f"Download Osmi {version} APK for Android"
    print(f"Selected {apk['browser_download_url']}")
    readme = root / "README.md"
    button = root / "docs/download-apk.svg"
    start, end = "<!-- osmi-download:start -->", "<!-- osmi-download:end -->"
    before, rest = readme.read_text(encoding="utf-8").split(start)
    _, after = rest.split(end)
    block = f"""
<p align="center"><strong>{channel}</strong> · Android 9+ · Kotlin · Jetpack Compose · Offline · Polish UI</p>

<p align="center">
  <a href="{escape(apk['browser_download_url'])}" title="{title}"><img src="docs/download-apk.svg" alt="{title}" width="270"></a>
  <br>
  <sub>{apk['size'] / 1048576:.2f} MiB · <a href="{escape(release['html_url'])}">Installation &amp; release notes</a></sub>
</p>
"""
    svg = button.read_text(encoding="utf-8")
    for pattern, value in [(r'(<title id="title">)[^<]*', title),
                           (r'(<text class="version" [^>]+>)[^<]*', version)]:
        svg, count = re.subn(pattern, lambda m: m[1] + value, svg)
        if count != 1:
            raise ValueError("Missing or duplicate download badge field")
    readme.write_text(before + start + block + end + after, encoding="utf-8")
    button.write_text(svg, encoding="utf-8")


if __name__ == "__main__":
    update(json.load(sys.stdin), Path.cwd())
