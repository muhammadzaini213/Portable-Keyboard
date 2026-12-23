#!/usr/bin/env python3
"""Turns a word list ("word weight" per line) into the file the keyboard reads.

  dictionary.py dictionaries/id.txt out/id.dict

The language is the end of the list's name: id.txt, words-es.txt.

The format is described in spec/SUGGESTIONS.md. Used by android/build.sh.
"""
import sys
from pathlib import Path

# Endings and beginnings that make new words out of known ones. A word made with them counts as known.
AFFIXES = {
    "id": ("nya ku mu lah kah pun", "di ke se ter ku nge"),
    "en": ("'s", ""),
    "es": ("me te se lo la los las le les nos mente", ""),
}


def varint(n):
    out = bytearray()
    while n > 127:
        out.append(n & 127 | 128)
        n >>= 7
    out.append(n)
    return bytes(out)


def build(words, code):
    """words: sorted [(word, weight)]. Returns the bytes of the nodes below the common beginning."""

    def node(rows, start):
        """rows share the letters up to start and at least one more. Returns (highest weight, bytes)."""
        first, last = rows[0][0], rows[-1][0]
        end = start + 1
        while end < len(first) and end < len(last) and first[end] == last[end] and end - start < 63:
            end += 1
        label = bytes(code[c] for c in first[start:end])
        weight = rows[0][1] if len(first) == end else None
        rest = rows[1:] if weight is not None else rows
        head = len(label) | (128 if weight is not None else 0) | (64 if rest else 0)
        out = bytes([head]) + label + (bytes([weight]) if weight is not None else b"")
        best = weight or 0
        if rest:
            top, children = level(rest, end)
            best = max(best, top)
            out += bytes([best]) + varint(len(children)) + children
        return best, out

    def level(rows, start):
        nodes, i = [], 0
        while i < len(rows):
            j = i
            while j < len(rows) and rows[j][0][start] == rows[i][0][start]:
                j += 1
            nodes.append(node(rows[i:j], start))
            i = j
        nodes.sort(key=lambda n: -n[0])  # likely words first: the search can stop sooner
        return max(n[0] for n in nodes), b"".join(n[1] for n in nodes)

    return level(words, 0)[1]


def main():
    source, target = Path(sys.argv[1]), Path(sys.argv[2])
    words = {}
    for line in source.read_text(encoding="utf-8").splitlines():
        word, weight = line.rsplit(" ", 1)
        words[word] = int(weight)
    alphabet = sorted(set("".join(words)))
    if len(alphabet) > 255:
        sys.exit("error: more than 255 different letters")
    affixes = "|".join(AFFIXES.get(source.stem.split("-")[-1], ("", ""))).encode()
    data = b"PKD1" + bytes([len(alphabet)]) + "".join(alphabet).encode("utf-16-be")
    data += bytes([len(affixes)]) + affixes
    data += build(sorted(words.items()), {c: i for i, c in enumerate(alphabet)})
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(data)
    print(f"{target.name}: {len(words)} words, {len(data) // 1024} KB")


if __name__ == "__main__":
    main()
