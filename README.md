<div align="left">

# Portable Keyboard

**A small, offline Android keyboard that feels like the one people already know.**

</div>

[![Portable Keyboard](https://img.shields.io/badge/Portable_Keyboard-fed001?style=for-the-badge&logo=gnometerminal&logoColor=1a1a00)](https://muhammadzaini213.github.io/Portable-Keyboard/)
[![Android](https://img.shields.io/badge/Android-2d2d2d?style=for-the-badge&logo=android&logoColor=fed001)](#installation)
[![Kotlin](https://img.shields.io/badge/Kotlin-2d2d2d?style=for-the-badge&logo=kotlin&logoColor=fed001)](#installation)
[![License](https://img.shields.io/badge/License-GPL--3.0-fed001?style=for-the-badge&logo=gnu&logoColor=1a1a00)](LICENSE)

> Stable since `v1.0.0`. Tested on Android 5.0 and 14 emulators, and only briefly on one real phone: [what was not tested](spec/REVIEW.md#not-tested). What comes next is on the [roadmap](spec/ROADMAP.md).

## Preview

<p align="center">
  <img src="docs/preview-letters.png" alt="Suggestions for a mistyped word above the letters" width="32%">
  <img src="docs/preview-long-press.png" alt="Alternatives of the letter e above the keys" width="32%">
  <img src="docs/preview-emoji.png" alt="The emoji panel in place of the keys" width="32%">
</p>

> Suggestions, a long press, and the Emoji plugin on Android 14, in gold `#fed001` and dark `#1b1b1b`.

## Features

**Offline for real:** no internet permission, no account, no ads, no analytics.

**Familiar:** the keys sit where other Android keyboards put them.

**Small:** plain Kotlin with framework views, no AndroidX, no Gradle — an APK of about 390 KB, most of it word lists. On a Sony Xperia M2 Dual it used 15 MB of memory while typing; the keyboard that came with the phone used 23 MB and has an APK of 50 MB ([how it was measured](spec/REVIEW.md#on-a-real-phone)).

**Nothing gets lost:** with two thumbs, the next key may land before the last one lifts — both letters are typed, in order.

**Follows the field:** capitals at the start of a sentence, big digits in number fields, `@` and `/` within reach for addresses, and an Enter key that searches, sends or moves on.

**Suggestions in two languages:** Indonesian and English at the same time, from word lists on the phone. Clear mistakes are fixed on Space — Backspace brings the original back.

**Learns your words:** a new word is remembered after typing it twice, only on the phone. There is an off switch and a clear button.

**Long press for more:** digits on the top row, accents, and related punctuation. A second symbol page has the rest.

**Cursor on the space bar:** slide to move it — hold to switch to another keyboard.

**Fits the hand:** keys from 80 to 130 percent of the usual height, a one-handed mode on either side (hold Enter), and a page of its own for tablets.

**Works with TalkBack:** every key can be explored by touch, is read out, and is typed when the finger lifts.

**A few settings:** theme (dark gold, dark, light), size, vibration, sound, key previews, suggestions, correction, learning and the app language (English or Indonesian). That is all.

**Old phones too:** Android 5.0 and newer.

**Extras are plugins:** install only what gets used. Emoji, clipboard history, swipe typing and Spanish are separate APKs of 17 to 170 KB. A plugin that crashes is switched off, and the keyboard goes on.

## Download

Get `PortableKeyboard.apk` from [GitHub Releases](https://github.com/muhammadzaini213/Portable-Keyboard/releases/latest) or the [project site](https://muhammadzaini213.github.io/Portable-Keyboard/#download). Android 5.0 or newer.

Extras are on the same page. They have no icon of their own and show up the next time the keyboard opens:

- `PortableKeyboard-Emoji.apk`: an emoji key next to the space bar.
- `PortableKeyboard-Clipboard.apk`: a clipboard sign above the keys, with what was copied in the last hour.
- `PortableKeyboard-Swipe.apk`: type a word by sliding over its letters.
- `PortableKeyboard-Spanish.apk`: a globe key that changes to Spanish and back.

1. Install the APK and open **Portable Keyboard**.
2. **Turn it on** in Android's keyboard list.
3. **Choose it** as the current keyboard.

> Android warns that a keyboard can collect what is typed. It shows this for every keyboard; this one has no internet permission to send anything with.

**User guide:** [English](docs/Portable-Keyboard-User-Guide.pdf) · [Bahasa Indonesia](docs/Portable-Keyboard-Panduan-Pengguna.pdf) — from installing to the plugins.

## Roadmap

What comes next is in [spec/ROADMAP.md](spec/ROADMAP.md) and the [milestones](https://github.com/muhammadzaini213/Portable-Keyboard/milestones).

| Spec | Content |
|---|---|
| [KEYBOARD.md](spec/KEYBOARD.md) | layouts, touch, Shift, theme |
| [SUGGESTIONS.md](spec/SUGGESTIONS.md) | suggestions, correction, dictionaries |
| [PLUGINS.md](spec/PLUGINS.md) | how plugins are checked and loaded |
| [REVIEW.md](spec/REVIEW.md) | speed, memory and privacy: measurements and findings |

## Installation

```bash
git clone https://github.com/muhammadzaini213/Portable-Keyboard.git
cd Portable-Keyboard
mise install                 # 1. JDK 21 and Kotlin 2.5 from mise.toml
cd android
./build.sh                   # 2. build/PortableKeyboard-debug.apk
./build.sh install           # 3. adb install on the connected phone
./build.sh run               # 4. install and open the setup screen
for p in ../plugins/*/; do ../plugins/build-plugin.sh "$p"; done   # 5. the plugins
```

Needs the Android SDK with `build-tools;34.0.0` and `platforms;android-34` in `ANDROID_HOME` (default `~/SDKs/android`).

> The signing key lives in `~/.android/debug.keystore` — keep it, or updates will not install over the old APK.

## Versioning

Format `vMAJOR.MINOR.PATCH+BUILD_COUNT` — for example `v1.4.2+37`. `VERSION` is the only place it is written; the APK takes `versionName` and `versionCode` from it.

```bash
python3 scripts/version.py bump build    # 1. or major, minor, patch
python3 scripts/version.py check         # 2. every manifest matches VERSION
python3 scripts/version.py tag           # 3. prints the tag
```

## Project structure

```
Portable-Keyboard/
├── android/
│   ├── AndroidManifest.xml          # id.portablekeyboard.app, no permissions
│   ├── build.sh                     # Gradle-free build: aapt2 → kotlinc → R8 → apksigner
│   ├── res/                         # EN (values) + ID (values-in), colours, input method
│   ├── plugin-api/                  # what the keyboard and its plugins agree on
│   ├── src/id/portablekeyboard/app/
│   │   ├── KeyboardService.kt       # the input method: types into the app
│   │   ├── KeyboardView.kt          # draws the keys, turns touches into key presses
│   │   ├── Layouts.kt               # letter and symbol pages
│   │   ├── Fields.kt                # which page a text field gets
│   │   ├── Dictionary.kt            # reads a dictionary file
│   │   ├── Suggester.kt             # finds and scores words
│   │   ├── Learned.kt               # words the user taught
│   │   ├── WordStore.kt             # their private file
│   │   ├── Words.kt                 # runs the search on its own thread
│   │   ├── Typing.kt                # what counts as a word
│   │   ├── Plugins.kt               # finds and checks plugins
│   │   ├── PluginLoader.kt          # runs them, and switches off one that crashes
│   │   ├── PluginsActivity.kt       # the list in Settings
│   │   ├── Shift.kt                 # once, locked, off, automatic capitals
│   │   ├── Feedback.kt              # vibration and sound
│   │   ├── Prefs.kt                 # settings
│   │   ├── SetupActivity.kt         # turn on, choose, try
│   │   ├── SettingsActivity.kt      # vibration, sound, previews, language
│   │   └── Ui.kt                    # views shared by both screens
│   └── tests/
│       ├── jvm/                     # checks without a phone
│       └── device/                  # types with the real keyboard in an emulator (CI)
├── dictionaries/                    # Indonesian and English word lists, sources and licences
├── docs/                            # GitHub Pages site, user guide
├── plugins/
│   ├── build-plugin.sh              # builds one plugin APK
│   ├── clipboard/                   # the Clipboard plugin
│   ├── emoji/                       # the Emoji plugin
│   ├── spanish/                     # Spanish: a layout and a word list, no code
│   └── swipe/                       # the Swipe plugin
├── spec/                            # roadmap, keyboard, suggestions, plugins
├── scripts/
│   ├── version.py                   # bump / check the version
│   ├── wordlist.py                  # makes the word lists from their sources
│   ├── dictionary.py                # word list → the file the keyboard reads
│   └── emoji.py                     # Unicode's list → the plugin's emoji
├── VERSION                          # MAJOR.MINOR.PATCH+BUILD_COUNT
└── mise.toml                        # Java, Kotlin
```

## License

Copyright (C) 2026 Muhammad Zaini

GPL-3.0-or-later — see [LICENSE](LICENSE). The word lists are CC BY-SA 4.0 — see [dictionaries/](dictionaries/README.md). The emoji list is under the Unicode License — see [plugins/emoji/NOTICE.md](plugins/emoji/NOTICE.md).

## Privacy

A keyboard sees everything that is typed. Portable Keyboard has no internet permission, so it cannot send any of it anywhere. It does not log keys or text.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) and the [Code of Conduct](CODE_OF_CONDUCT.md). Report security problems privately as described in [SECURITY.md](SECURITY.md).

## Connect

[![GitHub](https://img.shields.io/badge/GitHub-Muhammad%20Zaini-fed001?style=for-the-badge&logo=github&logoColor=1a1a00)](https://github.com/muhammadzaini213)
[![Email](https://img.shields.io/badge/Email-muhammadzaini1118-2d2d2d?style=for-the-badge&logo=gmail&logoColor=fed001)](mailto:muhammadzaini1118@gmail.com)
