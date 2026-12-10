"""Read one version's section from CHANGELOG.md (Keep a Changelog format).

Usage: changelog.py VERSION    print the section as Markdown, or nothing if
                               it is missing or empty
"""

import re
import sys
from pathlib import Path

CHANGELOG = Path(__file__).resolve().parents[2] / "CHANGELOG.md"


def section(version, text=None):
    """Return the section's entries as (heading, entry) pairs, in file order."""
    if text is None:
        text = CHANGELOG.read_text(encoding="utf-8")
    entries = []
    inside = False
    heading = None
    for line in text.splitlines():
        if line.startswith("## "):
            match = re.match(r"## \[?([^\]\s]+)\]?", line)
            inside = bool(match) and match.group(1) == version
            heading = None
        elif not inside:
            continue
        elif line.startswith("### "):
            heading = line[4:].strip()
        elif re.match(r"\s*[-*] ", line):
            entries.append([heading, line.strip()[2:].strip()])
        elif line.startswith(" ") and line.strip() and entries:
            # The file is hard-wrapped, but GitHub and Telegram keep line breaks.
            entries[-1][1] += " " + line.strip()
    return [tuple(entry) for entry in entries]


def to_markdown(entries):
    out = []
    current = None
    for heading, entry in entries:
        if heading and heading != current:
            out.append(("\n" if out else "") + f"### {heading}\n")
        current = heading
        out.append(f"- {entry}")
    return "\n".join(out)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    notes = to_markdown(section(sys.argv[1]))
    if notes:
        print(notes)
