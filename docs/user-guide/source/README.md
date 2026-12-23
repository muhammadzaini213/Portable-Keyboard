# User guide source

`build.py` makes `docs/Portable-Keyboard-User-Guide.pdf` (English) and
`docs/Portable-Keyboard-Panduan-Pengguna.pdf` (Indonesian) with ReportLab. Labels come from the
`strings.xml` files of the app and its plugins, so the guide quotes them exactly.

| File | Content |
|---|---|
| `build.py` | the text, in both languages |
| `labels.py` | reads the strings |
| `manual_kit.py` | page layout |

## Rebuild

The workflow [Android](../../../.github/workflows/android.yml) also takes the pictures, in both languages, when it is
started by hand. They come from `guide()` in `TypingTest.kt` and the `guide-*` part of `run.sh`.

```bash
gh workflow run android.yml --ref <branch>
gh run download <run> -n guide-en -D <shots-en>      # and guide-id

python3 -m venv /tmp/guide-venv && /tmp/guide-venv/bin/pip install reportlab pillow
/tmp/guide-venv/bin/python build.py en <shots-en> ../../Portable-Keyboard-User-Guide.pdf
/tmp/guide-venv/bin/python build.py id <shots-id> ../../Portable-Keyboard-Panduan-Pengguna.pdf
```

- Fonts: Noto Serif, Noto Serif Display, Lato and DejaVu Sans.
- The numbered markers have fixed places on the pictures. Look at every page after a change.
