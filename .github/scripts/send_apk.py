import asyncio
import glob
import html
import json
import os
import re

import changelog

APK_GLOB = "TMessagesProj/build/outputs/apk/release/*.apk"
CAPTION_LIMIT = 1024
TITLE = "New CI Build!"


def commits():
    commits_file = os.environ.get("CI_COMMITS_FILE")
    if commits_file and os.path.isfile(commits_file):
        try:
            with open(commits_file, encoding="utf-8") as handle:
                lines = [line.strip() for line in handle if line.strip()]
            if lines:
                return lines
        except Exception:
            pass
    try:
        with open(os.environ["GITHUB_EVENT_PATH"], encoding="utf-8") as event:
            payload = json.load(event).get("commits") or []
    except Exception:
        payload = []
    out = []
    for commit in payload:
        subject = (commit.get("message") or "").strip().splitlines()
        if subject:
            out.append(subject[0])
    return out


def head_subject():
    lines = (os.environ.get("COMMIT_MESSAGE") or "").strip().splitlines()
    return lines[0] if lines else "без описания"


def entries():
    """What's new in this build, as (heading, entry) pairs."""
    version = "Unreleased"
    if os.environ.get("GITHUB_REF_TYPE") == "tag":
        version = os.environ["GITHUB_REF_NAME"].removeprefix("v")
    found = changelog.section(version)
    if found:
        return found
    # Newest first, so the oldest commits are the ones cut to fit.
    return [(None, subject) for subject in reversed(commits() or [head_subject()])]


def release_url():
    server = os.environ.get("GITHUB_SERVER_URL", "https://github.com")
    repository = os.environ.get("GITHUB_REPOSITORY", "")
    if os.environ.get("GITHUB_REF_TYPE") == "tag":
        tag = os.environ["GITHUB_REF_NAME"]
    else:
        tag = "ci-" + (os.environ.get("COMMIT_SHA") or "")[:7]
    return f"{server}/{repository}/releases/tag/{tag}"


def inline(entry):
    """Turn the inline Markdown used in the changelog into Telegram HTML."""
    out = html.escape(entry)
    out = re.sub(r"`([^`]+)`", r"<code>\1</code>", out)
    out = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", out)
    return re.sub(r"\[([^\]]+)\]\(([^)\s]+)\)", r'<a href="\2">\1</a>', out)


def quote(items, skipped):
    body = []
    current = None
    for heading, entry in items:
        if heading and heading != current:
            body.append(("\n" if body else "") + f"<b>{html.escape(heading)}</b>")
        current = heading
        body.append(f"• {inline(entry)}")
    if skipped:
        body.append(f'<a href="{html.escape(release_url())}">…and {skipped} more</a>')
    return "<blockquote expandable>" + "\n".join(body) + "</blockquote>"


def visible_length(text):
    """Caption length as Telegram counts it: UTF-16 units, without the markup."""
    plain = html.unescape(re.sub(r"<[^>]+>", "", text))
    return len(plain.encode("utf-16-le")) // 2


def caption():
    sha = (os.environ.get("COMMIT_SHA") or "")[:9]
    tail = f"<code>{sha}</code>\n{html.escape(os.environ.get('RUN_URL', ''))}"
    items = entries()
    total = len(items)

    while True:
        block = quote(items, total - len(items))
        text = "\n\n".join([f"<b>{TITLE}</b>", block, tail])
        if visible_length(text) <= CAPTION_LIMIT or not items:
            return text
        items = items[:-1]


async def main() -> None:
    from pyrogram import Client
    from pyrogram.enums import ParseMode

    apks = sorted(glob.glob(APK_GLOB), key=os.path.getmtime)
    if not apks:
        raise SystemExit(f"APK не найден: {APK_GLOB}")
    apk = apks[-1]
    print(f"{os.path.basename(apk)} — {os.path.getsize(apk) / 1024 / 1024:.1f} МБ")

    async with Client(
        "ci",
        api_id=int(os.environ["TG_API_ID"]),
        api_hash=os.environ["TG_API_HASH"],
        bot_token=os.environ["TG_BOT_TOKEN"],
        in_memory=True,
        no_updates=True,
    ) as app:
        message = await app.send_document(
            chat(),
            apk,
            caption=caption(),
            parse_mode=ParseMode.HTML,
            file_name=os.path.basename(apk),
            force_document=True,
        )
        print("отправлено, id =", message.id)


def chat():
    raw = os.environ["TG_CHAT_ID"].strip()
    try:
        return int(raw)
    except ValueError:
        return raw


if __name__ == "__main__":
    asyncio.run(main())
