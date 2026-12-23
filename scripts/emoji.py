#!/usr/bin/env python3
"""Makes plugins/emoji/assets/emoji.txt from Unicode's emoji-test.txt.

  emoji.py /usr/share/unicode/emoji/emoji-test.txt

Only needed when Unicode adds emoji. Source and licence: plugins/emoji/NOTICE.md.

Output: "=name" starts a category; then one emoji per line, followed by its five skin tones if it
has them, separated by tabs.
"""
import re
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "plugins/emoji/assets/emoji.txt"
GROUPS = {
    "Smileys & Emotion": "smileys", "People & Body": "people", "Animals & Nature": "nature",
    "Food & Drink": "food", "Travel & Places": "travel", "Activities": "activities",
    "Objects": "objects", "Symbols": "symbols", "Flags": "flags",
}
LINE = re.compile(r"([0-9A-F ]+?)\s*; fully-qualified\s*# \S+ E[\d.]+ (.*)")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    group, found = None, {}
    for line in Path(sys.argv[1]).read_text(encoding="utf-8").splitlines():
        if line.startswith("# group: "):
            group = GROUPS.get(line[9:].strip())
        match = LINE.match(line)
        if not match or not group:
            continue
        emoji = "".join(chr(int(c, 16)) for c in match[1].split())
        name, _, details = match[2].partition(": ")
        details = details.split(", ") if details else []
        tones = [d for d in details if d.endswith("skin tone")]
        key = (name, tuple(d for d in details if d not in tones))
        if not tones:
            found.setdefault(group, {})[key] = [emoji]
        elif len(tones) == 1 and key in found[group]:  # two people with two tones are left out
            found[group][key].append(emoji)
    lines = []
    for group, emoji in found.items():
        lines.append("=" + group)
        for row in emoji.values():
            assert len(row) in (1, 6), row
            lines.append("\t".join(row))
    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{sum(len(e) for e in found.values())} emoji in {len(found)} categories")


if __name__ == "__main__":
    main()
