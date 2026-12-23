# Plugins

The idea is FileKit's: extras are separate APKs, so the keyboard stays
small and people install only what they use.

| Package | Id | Kind | Adds |
|---|---|---|---|
| Keyboard (not a plugin) | `id.portablekeyboard.app` | | letters, symbols, suggestions, Indonesian and English |
| Emoji (`v0.4.0`) | `id.portablekeyboard.app.plugin.emoji` | panel | emoji by category, recently used, skin tones |
| Clipboard (`v0.5.0`) | `id.portablekeyboard.app.plugin.clipboard` | panel | local clipboard history |
| Spanish (`v0.5.0`), others later | `id.portablekeyboard.app.plugin.lang.<code>` | language | letters and dictionary |
| Swipe (`v1.1.0`) | `id.portablekeyboard.app.plugin.swipe` | swipe | swipe typing |

## Rules

- Signed with the **same key** as the keyboard.
- **No `<uses-permission>` at all** and no launcher activity, so no icon in the app drawer.
- The keyboard never downloads anything. "Get" opens GitHub Releases in the browser.

## Kinds

- **Language plugins** hold only assets. The keyboard reads them; no plugin code runs.
- **Panel plugins** hold code that makes a view shown in place of the keys.

- **The Swipe plugin** holds code that turns the way of a finger into words. It shows nothing.

## Why panels run inside the keyboard

FileKit's plugins run in their own process and answer messages. A panel has to appear inside
the keyboard window, and Android can only embed another process's view from Android 11 on. So
the keyboard loads the plugin's classes from its installed APK into its own process. That works
from Android 5.0 and adds no delay.

The cost is that a fault in a plugin is a fault in the keyboard. Therefore:

1. **Signature check before loading.** The signing certificate must be the keyboard's own. The package id must start with `id.portablekeyboard.app.plugin.`.
2. **API version.** The keyboard takes a range of versions, now 1 to 3. A plugin outside it is listed as needing an update of itself or of the keyboard, and is not loaded.
3. **Loaded on first use**, not at start: when its panel opens, when something is copied (Clipboard), or at the first swipe (Swipe).
4. **Crash guard**, in three layers. The plugin is switched off, and Settings → Plugins says why:
   - An error while a panel opens or closes is caught. The keyboard goes on.
   - An error later, while Android draws or touches the panel, ends the keyboard. Before that, the trace shows whose fault it was; Android starts the keyboard again without the plugin.
   - A marker is written before a plugin is called and removed after. If the keyboard was killed in between, for example because the plugin hung, the marker is still there at the next start. A swipe writes it only when it takes longer than a second, because writing is slower than reading a swipe.
5. **Its own classes.** A plugin sees Android and the shared contract, nothing else of the keyboard. It brings its own copy of Kotlin's library.
6. **The way back is the keyboard's.** The bottom row with ABC, Space, Backspace and Enter stays, so a panel cannot lock anyone in.

A crash is remembered for that version of the plugin: an update gets a new chance, and so does "Try again".

## What a panel gets

The contract is [`android/plugin-api/`](../android/plugin-api/src/id/portablekeyboard/plugin/Api.kt):

| Call | Does |
|---|---|
| `type(text)` | types at the cursor |
| `isPrivate()` | true in password fields and fields that ask to remember nothing |
| `storage()` | a private folder for this plugin, outside backups, deleted after the plugin is removed |
| `color(which)` | the keyboard's colours |

A panel plugin can also be a `ClipboardListener`: `copied(context, host, text, time)`. The keyboard only
calls the Clipboard plugin.

A panel cannot read the text in the app through this contract. It does run in the keyboard's
process, though, which is why only the project's own key is accepted.

## Discovery

The keyboard queries services for `id.portablekeyboard.action.PLUGIN` and reads the API version,
kind and entry class from the metadata. The service only marks the package; it is never started.
It looks each time a text field opens, on a background thread. Before the phone is unlocked for the
first time after a restart, Android hides plugins, so there are none on the lock screen.

## Status

| Status | Shown when |
|---|---|
| Not installed | the package is missing |
| On, off | the switch in Settings → Plugins |
| Crashed | this version crashed |
| Older or newer keyboard | the plugin API differs |
| Another key | the signature is not the keyboard's |

"Get" opens the releases page. "Remove" opens Android's page of the plugin: asking Android to remove
another app takes a permission, and the keyboard has none.

## Emoji plugin

- The key sits between the comma and the space bar, in ordinary text fields. Password, e-mail and web address fields have none.
- Categories follow Unicode 15.1 ([notice](../plugins/emoji/NOTICE.md)). Emoji the phone's font cannot draw are hidden.
- Long press shows the skin tones. Two people with two different tones are left out.
- The first tab holds the last 48 used. Fields that ask to remember nothing add none.

## Clipboard plugin

- Its sign is at the left of the bar above the keys, where Gboard has it, while there is no word to suggest. Password fields and the lock screen have none.
- Tap a text to type it. Every text can be pinned or deleted; "Clear" deletes all that are not pinned.
- Texts that are not pinned are deleted after one hour, and only the newest 50 are kept. The plugin does this while it runs. The keyboard does it too, each time it opens, also when the plugin is off.
- "Pause" keeps nothing new until "Resume".
- Never handed to the plugin: text marked as sensitive (Android 7 and later; password managers do this), copies made while a private field is open, pictures and files, and texts over 10,000 characters.
- The history is in the keyboard's private storage, outside backups: pinned texts in one file, the others in the folder `hour` (`Api.HOUR_FOLDER`), whose files the keyboard deletes an hour after they were written. All of it is deleted some minutes after the plugin is removed, when the keyboard is next used.
- Android lets only the current keyboard read the clipboard. What is copied while the keyboard is not running is taken in when the panel opens, but only the last text. Android 7 and older do not say when that was copied.

## Swipe plugin

- Works in the fields that have suggestions, on the letter page. Everywhere else, and for a slide shorter than 0.8 of a key, letters are typed as without it.
- The word is typed when the finger lifts, or when another finger comes down. A space is put before it where one is needed, and before the next letter that is tapped.
- The bar shows the word in the middle and up to two others beside it. Tapping one puts it in place of the word, as long as nothing else was typed.
- Backspace right after a swipe takes back the whole word.
- Capitals follow Shift. Swiped words are not corrected.
- When nothing fits, the letter under the finger is typed.

**What the plugin gets**, for each swipe: the dictionaries in use, the learned words (none on the lock
screen), the places of the letter keys, and the way of the finger. It gives back up to three words and
keeps nothing. Drawing, spaces and capitals are the keyboard's part.

**How it finds the word.** It walks through the dictionary's tree and keeps, for every point of the
swipe, the least it costs that the letters so far end there:

| Difference, squared and in keys | Cost |
|---|---|
| the first or last letter from where the finger started or stopped | 80 |
| another letter from the nearest fitting point | 30 |
| the way between two letters from the straight line, for each key of the way | 80 |

The score is the word's weight minus the cost, on the scale of [SUGGESTIONS.md](SUGGESTIONS.md#how-a-word-is-scored).
Double letters, `'` and `-` cost nothing, so `dont` finds `don't`. A learned word weighs 150.

**How often it is right**, with swipes made by a program that rounds its corners, not by people:

| Each letter missed by about | Usual words, as often as they are used | Less usual words |
|---|---|---|
| nothing | 97% first, 99% among three | 93% and 99% |
| 0.2 of a key | 94% and 99% | 90% and 99% |
| 0.35 of a key | 85% and 96% | 79% and 93% |

Words that lie on the same line, such as `to` and `too`, cannot be told apart: the more usual one is typed.

## Language plugins

A language plugin has `android:hasCode="false"` and two assets:

| File | Holds |
|---|---|
| `layout.txt` | the language's name, three rows of letters, and long presses where they differ from the usual |
| `words.dict` | the word list ([format](SUGGESTIONS.md)), made from `words-<code>.txt` by the build script |

```
name Español
row qwertyuiop
row asdfghjklñ
row zxcvbnm
long o 9óºòôöõø
```

Rows hold up to 12, 12 and 9 letters.

- With a language plugin on, a globe key next to the space bar goes to the next language, and the space bar shows its name. Holding the space bar still opens Android's list of keyboards.
- Indonesian and English stay together as one choice. A plugin's language is used alone, with the learned words.
- When the plugin is removed or switched off, the keyboard goes back to Indonesian and English.

## Building and releasing

```bash
android/build.sh                          # first: the keyboard and the contract
plugins/build-plugin.sh plugins/emoji     # plugins/emoji/build/PortableKeyboard-Emoji.apk
```

Every plugin has its own `VERSION`. Its APK is attached to each keyboard release as
`PortableKeyboard-<Name>.apk`.
