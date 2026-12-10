"""Release notes and the Telegram caption built by .github/scripts."""

import html
import re
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / ".github" / "scripts"))

import changelog  # noqa: E402
import send_apk  # noqa: E402

RUN_URL = "https://github.com/x-mauve/mauve4A/actions/runs/1"
SAMPLE = """# Changelog

## [Unreleased]

## [1.1.0-preview.1] - 2026-01-02

### Added

- **One:** first line
  wrapped line.

### Fixed

- Second & `code`.

## [1.1.0] - 2026-01-03

- Third.
"""


@pytest.fixture
def build(monkeypatch, tmp_path):
    path = tmp_path / "CHANGELOG.md"
    path.write_text(SAMPLE, encoding="utf-8")
    monkeypatch.setattr(changelog, "CHANGELOG", path)
    for name in ("CI_COMMITS_FILE", "GITHUB_EVENT_PATH"):
        monkeypatch.delenv(name, raising=False)
    monkeypatch.setenv("GITHUB_REF_TYPE", "tag")
    monkeypatch.setenv("GITHUB_REF_NAME", "v1.1.0-preview.1")
    monkeypatch.setenv("GITHUB_REPOSITORY", "x-mauve/mauve4A")
    monkeypatch.setenv("COMMIT_SHA", "a8bdffb38aaaa")
    monkeypatch.setenv("COMMIT_MESSAGE", "Bump the version")
    monkeypatch.setenv("RUN_URL", RUN_URL)
    return path


def test_section_matches_the_exact_version():
    assert changelog.section("1.1.0", SAMPLE) == [(None, "Third.")]
    assert changelog.section("1.1.0-preview.1", SAMPLE) == [
        ("Added", "**One:** first line wrapped line."),
        ("Fixed", "Second & `code`."),
    ]
    assert changelog.section("Unreleased", SAMPLE) == []
    assert changelog.section("9.9.9", SAMPLE) == []


def test_caption_shows_the_tagged_version(build):
    text = send_apk.caption()
    assert "<b>One:</b> first line wrapped line." in text
    assert "Second &amp; <code>code</code>." in text
    assert "Third" not in text


def test_run_link_stays_whole_and_outside_the_quote(build):
    assert send_apk.caption().split("</blockquote>")[1].endswith("\n" + RUN_URL)


def test_empty_unreleased_falls_back_to_commits(build, monkeypatch):
    monkeypatch.setenv("GITHUB_REF_TYPE", "branch")
    assert "Bump the version" in send_apk.caption()


def test_long_changelog_is_cut_with_a_link(build):
    items = "".join(f"- Entry {i} {'x' * 100}\n" for i in range(30))
    build.write_text(f"## [1.1.0-preview.1]\n\n{items}", encoding="utf-8")
    text = send_apk.caption()
    plain = html.unescape(re.sub(r"<[^>]+>", "", text))
    assert len(plain) <= send_apk.CAPTION_LIMIT
    assert "/releases/tag/v1.1.0-preview.1" in text
    assert re.search(r"…and \d+ more", text)
    assert text.endswith(RUN_URL)
