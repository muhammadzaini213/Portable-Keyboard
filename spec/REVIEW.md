# Review before 1.0

Speed, memory and privacy, reviewed for v0.9.0 in December 2026. The numbers come from emulators
in CI, **not from a real phone**. The `speed` part of the emulator tests measures them again for
every pull request and fails when a letter takes more than 100 ms or a search 50 ms on average.

## Speed

| | Android 5.0, 1 processor, 1 GB | Android 14, 2 processors, 2.5 GB |
|---|---|---|
| A letter, from lifting the finger to the text in the app | 1.2 ms, slowest 3.9 | 4.5 ms, slowest 26.1 |
| Space, with the correction already found | 7.3 ms, slowest 21.1 | 6.4 ms, slowest 8.7 |
| Opening the keyboard again | 114 ms, slowest 128 | 100 ms, slowest 124 |
| Search for a mistyped word (average, not median) | 25 ms, slowest 67; up to 34 and 100 in other runs | 5.5 ms, slowest 13.7 |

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

- A real phone, slow or fast, and its vibration and sound.
- TalkBack itself; the emulators do not have it. The tests check what the keyboard tells a screen reader.
- The lock screen on Android 5.0: its emulator does not wake up again once the screen is off. Tested on Android 14.
- An hour passing on a device; the checks change the time of the file instead.
- A plugin that hangs instead of crashing.
