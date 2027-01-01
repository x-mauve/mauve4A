"""Requests of Keyring carry a phrase. Every upstream sync touches the method that sends them."""

import os
import re

import corpus

# Everything in sendRequestInternal that looks at a request, its answer or the text of an error
LOOKS = ("AyuGhostUtils.interceptRequest(", ".hasAnyRequestHooks()", "FeedRequestNormalizer.normalize(",
         "ErrorDatabase.showErrorToast(", "FileLog.dumpResponseAndRequest(")


def send_request_internal():
    path = os.path.join(corpus.JAVA_ROOT, "org", "telegram", "tgnet", "ConnectionsManager.java")
    with open(path, encoding="utf-8") as source:
        text = source.read()
    start = text.index("private void sendRequestInternal(")
    return text[start:text.index("\n    }\n", start)].splitlines()


def is_guarded(lines, index):
    """The line itself or a block around it asks whether the request is quiet."""
    depth = len(lines[index]) - len(lines[index].lstrip())
    for line in reversed(lines[:index + 1]):
        indent = len(line) - len(line.lstrip())
        if not line.strip() or indent > depth or (indent == depth and line is not lines[index]):
            continue
        if re.search(r"!quiet\b|\bquiet \?", line):
            return True
        depth = indent
    return False


def test_nothing_looks_at_a_quiet_request():
    lines = send_request_internal()
    assert any("quiet = object instanceof app.exteraless.keyring.QuietRequest" in line for line in lines)
    for look in LOOKS:
        found = [i for i, line in enumerate(lines) if look in line]
        assert found, f"{look} is gone, check what replaced it"
        for index in found:
            assert is_guarded(lines, index), lines[index].strip()


def test_no_log_line_shows_a_quiet_request():
    lines = send_request_internal()
    for index, line in enumerate(lines):
        # A class name is harmless, and an ordinary request may show the rest
        shown = re.sub(r"\w+\.getClass\(\)\.getSimpleName\(\)", "", line)
        if "FileLog." in line and re.search(r"\b(object|normalizedObject|resp|response|error\.text|errorText)\b", shown):
            assert is_guarded(lines, index), line.strip()
