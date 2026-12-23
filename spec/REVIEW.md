# Review before 1.0

Speed, memory and privacy, reviewed for v0.9.0 in December 2026. The numbers come from emulators
in CI, except those under [On a real phone](#on-a-real-phone). The `speed` part of the emulator tests measures them again for
every pull request and fails when a letter takes more than 100 ms or a search 50 ms on average.

## Speed

| | Android 5.0, 1 processor, 1 GB | Android 14, 2 processors, 2.5 GB |
|---|---|---|
| A letter, from lifting the finger to the text in the app | 1.2 ms, slowest 3.9 | 4.5 ms, slowest 26.1 |
| Space, with the correction already found | 7.3 ms, slowest 21.1 | 6.4 ms, slowest 8.7 |
| Opening the keyboard again | 114 ms, slowest 128 | 100 ms, slowest 124 |
| Search for a mistyped word (average, not median) | 25 ms, slowest 67; up to 34 and 100 in other runs | 5.5 ms, slowest 13.7 |
| A swiped word (`v1.1.0`) | 56 ms, slowest 73 | 49 ms, slowest 75 |

- Medians of 82 letters, 15 spaces and 10 openings, with a short pause after every key.
- Letters never wait for a search. Space does when it is pressed before the search is done, so on a very slow phone it can take as long as the slowest search.
- Drawing was not judged: the emulators draw without a graphics chip.

## Memory

| | Android 5.0 | Android 14 |
|---|---|---|
| Portable Keyboard, after typing | 23.7 MB | 31.4 MB |
| Android's own open-source keyboard, only opened | 25.6 MB | 30.6 MB |

- Total PSS from `dumpsys meminfo`, with both dictionaries loaded and no plugin. One measurement each.
- Of that, the Java heap, which holds the dictionaries, was 5.8 MB and 3.5 MB: within the budget of 8 MB.

## On a real phone

v1.0.0 on a Sony Xperia M2 Dual with Android 8.1, December 2026, next to the keyboard that came
with the phone (Android's open-source one, `com.android.inputmethod.latin`).

| | Portable Keyboard | The phone's own keyboard |
|---|---|---|
| Memory while typing | 15.3 MB | 23.1 MB |
| Of that, graphics | 3.9 MB | 8.1 MB |
| Swapped out, not in the numbers above | 5.9 MB | 6.6 MB |
| APK | 0.39 MB, with Emoji and Clipboard 0.47 MB | 50.3 MB |
| Android permissions granted | 0 | 11 |

- Memory is total PSS from `dumpsys meminfo`, the average of three rounds, taken in turns after typing "hello" in the search field of Android's settings. The rounds were 14.9 to 15.5 MB and 22.6 to 24.0 MB.
- Emoji and Clipboard were installed and on.
- Both keyboards had been running before; neither was started fresh for a round.
- That field shows no suggestions, so memory with suggestions on screen was not measured.
- One phone and one other keyboard. It says nothing about Gboard, and on the emulators above the two keyboards were about equal.

## Privacy

Read for this review: every place where the keyboard and its plugins write a file or a setting,
load code, or could write to the log.

| What is kept | Where | Until |
|---|---|---|
| Learned words | private storage, no backup | cleared in Settings |
| Copied texts | private storage, no backup | an hour, or the next time the keyboard opens after it |
| Pinned texts | private storage, no backup | deleted in the panel, or the plugin is removed |
| Emoji used last | private storage, no backup | the plugin is removed |
| Settings, crashed plugins | device-protected storage | the app is removed |

Held up: no permissions in any APK, nothing typed or copied goes to the log, private fields have
no suggestions, learning, previews or clipboard, and plugins are checked again right before their
code runs.

Found and fixed in v0.9.0, first in typing and then in privacy:

- A letter typed right after Backspace could be deleted in its place when the app was busy ([issue 44](https://github.com/muhammadzaini213/Portable-Keyboard/issues/44)).
- Copied texts stayed longer than an hour when the plugin was off ([issue 40](https://github.com/muhammadzaini213/Portable-Keyboard/issues/40)).
- Learned words were offered on the lock screen ([issue 41](https://github.com/muhammadzaini213/Portable-Keyboard/issues/41)).
- A failed write could leave a second file with learned words ([issue 42](https://github.com/muhammadzaini213/Portable-Keyboard/issues/42)).

## Not tested

- Everyday use on a real phone: speed, vibration, sound, suggestions and the plugins. Only five letters and the memory were tried on one.
- TalkBack itself; the emulators do not have it. The tests check what the keyboard tells a screen reader.
- The lock screen on Android 5.0: its emulator does not wake up again once the screen is off. Tested on Android 14.
- An hour passing on a device; the checks change the time of the file instead.
- A plugin that hangs instead of crashing.
