import asyncio
import glob
import html
import json
import os
import re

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


def quote(entries, skipped):
    if not entries:
        return None
    body = [f"• {html.escape(entry)}" for entry in entries]
    if skipped:
        body.insert(0, f"…and {skipped} more")
    return "<blockquote expandable>" + "\n".join(body) + "</blockquote>"


def visible_length(text):
    """Caption length as Telegram counts it: UTF-16 units, without the markup."""
    plain = html.unescape(re.sub(r"<[^>]+>", "", text))
    return len(plain.encode("utf-16-le")) // 2


def caption():
    sha = (os.environ.get("COMMIT_SHA") or "")[:9]
    tail = f"<code>{sha}</code>\n{html.escape(os.environ.get('RUN_URL', ''))}"
    entries = commits() or [head_subject()]
    skipped = 0

    while True:
        parts = [f"<b>{TITLE}</b>"]
        block = quote(entries, skipped)
        if block:
            parts.append(block)
        parts.append(tail)
        text = "\n\n".join(parts)
        if visible_length(text) <= CAPTION_LIMIT or not entries:
            return text
        entries = entries[1:]
        skipped += 1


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
