<div align="left">

# Portable Keyboard

**A small, offline Android keyboard that feels like the one people already know.**

</div>

[![Portable Keyboard](https://img.shields.io/badge/Portable_Keyboard-fed001?style=for-the-badge&logo=gnometerminal&logoColor=1a1a00)](https://muhammadzaini213.github.io/Portable-Keyboard/)
[![Android](https://img.shields.io/badge/Android-2d2d2d?style=for-the-badge&logo=android&logoColor=fed001)](#installation)
[![Kotlin](https://img.shields.io/badge/Kotlin-2d2d2d?style=for-the-badge&logo=kotlin&logoColor=fed001)](#installation)
[![License](https://img.shields.io/badge/License-GPL--3.0-fed001?style=for-the-badge&logo=gnu&logoColor=1a1a00)](LICENSE)

> In development. The first release will be `v0.1.0` — see the [roadmap](spec/ROADMAP.md).

## Features

**Offline for real:** no internet permission, no account, no ads, no analytics.

**Familiar:** the keys sit where other Android keyboards put them.

**Small:** plain Kotlin with framework views, no AndroidX, no Gradle — an APK of about 40 KB.

**Nothing gets lost:** with two thumbs, the next key may land before the last one lifts — both letters are typed, in order.

**Follows the field:** capitals at the start of a sentence, numbers first in number fields, and an Enter key that searches, sends or moves on.

**Old phones too:** Android 5.0 and newer.

**Extras are plugins (planned):** emoji, clipboard history and more languages come as separate APKs — install only what gets used.

## Roadmap

What comes next is in [spec/ROADMAP.md](spec/ROADMAP.md) and the [milestones](https://github.com/muhammadzaini213/Portable-Keyboard/milestones).

| Spec | Content |
|---|---|
| [KEYBOARD.md](spec/KEYBOARD.md) | layouts, touch, Shift, theme |
| [SUGGESTIONS.md](spec/SUGGESTIONS.md) | suggestions, correction, dictionaries |
| [PLUGINS.md](spec/PLUGINS.md) | how plugins are checked and loaded |

## Installation

```bash
git clone https://github.com/muhammadzaini213/Portable-Keyboard.git
cd Portable-Keyboard
mise install                 # 1. JDK 21 and Kotlin 2.5 from mise.toml
cd android
./build.sh                   # 2. build/PortableKeyboard-debug.apk
./build.sh install           # 3. adb install on the connected phone
./build.sh run               # 4. install and open the setup screen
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

## License

Copyright (C) 2026 Muhammad Zaini

GPL-3.0-or-later — see [LICENSE](LICENSE).

## Privacy

A keyboard sees everything that is typed. Portable Keyboard has no internet permission, so it cannot send any of it anywhere. It does not log keys or text.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) and the [Code of Conduct](CODE_OF_CONDUCT.md). Report security problems privately as described in [SECURITY.md](SECURITY.md).

## Connect

[![GitHub](https://img.shields.io/badge/GitHub-Muhammad%20Zaini-fed001?style=for-the-badge&logo=github&logoColor=1a1a00)](https://github.com/muhammadzaini213)
[![Email](https://img.shields.io/badge/Email-muhammadzaini1118-2d2d2d?style=for-the-badge&logo=gmail&logoColor=fed001)](mailto:muhammadzaini1118@gmail.com)
