# Plugins

The idea is FileKit's: extras are separate APKs, so the keyboard stays
small and people install only what they use.

| Package | Id | Kind | Adds |
|---|---|---|---|
| Keyboard (not a plugin) | `id.portablekeyboard.app` | | letters, symbols, suggestions, Indonesian and English |
| Emoji (`v0.4.0`) | `id.portablekeyboard.app.plugin.emoji` | panel | emoji by category, recently used, skin tones |
| Clipboard (`v0.5.0`) | `id.portablekeyboard.app.plugin.clipboard` | panel | local clipboard history |
| Language packs (`v0.5.0`) | `id.portablekeyboard.app.plugin.lang.<code>` | data | dictionary and layout |
| Swipe | after `v1.0` | input | swipe typing |

## Rules

- Signed with the **same key** as the keyboard.
- **No `<uses-permission>` at all** and no launcher activity, so no icon in the app drawer.
- The keyboard never downloads anything. "Get" opens GitHub Releases in the browser.

## Kinds

- **Data plugins** (planned) hold only assets. The keyboard reads them; no plugin code runs.
- **Panel plugins** hold code that makes a view shown in place of the keys.

## Why panels run inside the keyboard

FileKit's plugins run in their own process and answer messages. A panel has to appear inside
the keyboard window, and Android can only embed another process's view from Android 11 on. So
the keyboard loads the plugin's classes from its installed APK into its own process. That works
from Android 5.0 and adds no delay.

The cost is that a fault in a plugin is a fault in the keyboard. Therefore:

1. **Signature check before loading.** The signing certificate must be the keyboard's own. The package id must start with `id.portablekeyboard.app.plugin.`.
2. **API version.** A plugin made for another plugin API is listed as "Needs update" and is not loaded.
3. **Loaded on first use**, not at start. Without opening a panel, a plugin costs nothing.
4. **Crash guard**, in three layers. The plugin is switched off, and Settings → Plugins says why:
   - An error while a panel opens or closes is caught. The keyboard goes on.
   - An error later, while Android draws or touches the panel, ends the keyboard. Before that, the trace shows whose fault it was; Android starts the keyboard again without the plugin.
   - A marker is written before a plugin is called and removed after. If the keyboard was killed in between, for example because the plugin hung, the marker is still there at the next start.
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

## Building and releasing

```bash
android/build.sh                          # first: the keyboard and the contract
plugins/build-plugin.sh plugins/emoji     # plugins/emoji/build/PortableKeyboard-Emoji.apk
```

Every plugin has its own `VERSION`. Its APK is attached to each keyboard release as
`PortableKeyboard-<Name>.apk`.
