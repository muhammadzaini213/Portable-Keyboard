# Roadmap

Versions follow `vMAJOR.MINOR.PATCH+BUILD_COUNT`. Each section is one milestone, and every
item has an issue in it. Patch releases in between are expected.

## Definition of done (every version)

- Works on Android 5.0 and on Android 14.
- All new text in English and Indonesian.
- README, the matching spec and the website are updated.
- Merged through a pull request, tagged `v…+…`, released with the APK attached.

## Versions

### v0.1.0: Foundation

- **Build:** the APK is built without Gradle ([README.md](README.md#platform)).
- **CI:** every pull request is built and checked; the keyboard types in emulators of the oldest and newest supported Android.
- **Typing:** a QWERTY keyboard in dark-gold with Shift, Backspace, Space, Enter, and a basic number and symbol page ([KEYBOARD.md](KEYBOARD.md)).
- **Setup screen:** turn the keyboard on, choose it, try it.

### v0.2.0: Everyday typing

- **Symbols and long press:** second symbol page, accents and alternatives on long press, and key previews.
- **Feedback:** vibration and sound, each with a switch.
- **Space bar:** slide to move the cursor; long press to change keyboard.
- **Field types:** number, phone, e-mail and web address layouts.
- **Settings:** a settings screen with an in-app language switch.

### v0.3.0: Suggestions

- **Dictionaries:** compact Indonesian and English word lists ([SUGGESTIONS.md](SUGGESTIONS.md)).
- **Suggestion bar:** three suggestions above the keys.
- **Correction:** automatic correction, with undo and an off switch.
- **Learned words:** remembers new words on the device, with an off switch and a clear button.

### v0.4.0: Plugins and emoji

- **Plugin system:** find, check, load and switch off plugins ([PLUGINS.md](PLUGINS.md)).
- **Plugins screen:** installed plugins, status, get and remove.
- **Emoji plugin:** panel with categories and recently used emoji.

### v0.5.0: Clipboard and languages

- **Clipboard plugin:** local history with pin and clear, which skips sensitive content.
- **Language plugins:** dictionary and layout packs, with one example language.

### v0.6.0: Comfort

- **Size:** keyboard height and one-handed mode.
- **Landscape and tablets:** layouts that fit wide screens.
- **Accessibility:** works with TalkBack.
- **Themes:** neutral light and dark, next to the dark-gold default.

### v0.9.0: Release candidate

- **Hardening:** bug fixes, speed and memory on a low-end phone, privacy review.
- **User guide:** English and Indonesian.

### v1.0.0: Stable

- **Stable release:** the `v0.9` line with its fixes, nothing new. Tested on emulators only; what a real phone shows is fixed in patch releases ([REVIEW.md](REVIEW.md#not-tested)).

### v1.1.0: Swipe typing

- **Swipe plugin:** type a word by sliding over its letters, with the installed dictionaries ([PLUGINS.md](PLUGINS.md#swipe-plugin)).

## Later

- More language plugins.

## Out of scope

- Accounts, sync, ads, analytics, online search, GIF search and AI writing tools.
- Voice typing. The switch-keyboard key can open a voice keyboard that is installed.
- Any place other than GitHub Releases.
