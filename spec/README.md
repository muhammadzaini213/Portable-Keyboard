# Portable Keyboard specification

Portable Keyboard is a small, offline Android keyboard. It feels like the keyboard people
already know, without the parts they did not ask for. Extras are plugins. These documents
describe the behaviour before the code exists. Change a spec in the same pull request that
changes the behaviour.

| Document | What it covers |
|---|---|
| [ROADMAP.md](ROADMAP.md) | Versions from `v0.1.0` to `v1.1.0`, and what comes after |
| [KEYBOARD.md](KEYBOARD.md) | Layouts, touch handling, Shift, the Enter key, theme, sizes |
| [SUGGESTIONS.md](SUGGESTIONS.md) | Suggestions, correction, dictionaries, learned words |
| [PLUGINS.md](PLUGINS.md) | Plugin packages: how they are found, checked, loaded and switched off |
| [REVIEW.md](REVIEW.md) | Speed, memory and privacy: what was measured and found |

## Ground rules

These hold for every feature. A change that breaks one needs its own discussion first.

1. **Offline only.** The keyboard and its plugins never request `android.permission.INTERNET`.
2. **What is typed stays private.** No logging of keys or text. Password fields get no suggestions, no learning and no history.
3. **Typing comes first.** A key press never waits for suggestions, disk or a plugin. Only a swipe waits: its word comes from a plugin.
4. **Small core.** Something not everybody needs is a plugin.
5. **Familiar.** Keys sit where Google Keyboard puts them.
6. **English and Indonesian** for every screen and message.
7. **GitHub Releases only.** No app store.
8. **No Gradle, no AndroidX.** `android/build.sh` builds everything with the framework and the Kotlin standard library.

## Platform

| | |
|---|---|
| Minimum | Android 5.0 (API 21) |
| Target | Android 14 (API 34) |
| Language | Kotlin, framework views only |
| ABI | any; there is no native code in the core |
| Package | `id.portablekeyboard.app` |
| Signing | one shared key for the keyboard and every plugin |
