# Plugins

Planned for `v0.4.0`. The idea is FileKit's: extras are separate APKs, so the keyboard stays
small and people install only what they use.

| Package | Id | Kind | Adds |
|---|---|---|---|
| Keyboard (not a plugin) | `id.portablekeyboard.app` | | letters, symbols, suggestions, Indonesian and English |
| Emoji | `id.portablekeyboard.app.plugin.emoji` | panel | emoji by category, recently used |
| Clipboard | `id.portablekeyboard.app.plugin.clipboard` | panel | local clipboard history |
| Language packs | `id.portablekeyboard.app.plugin.lang.<code>` | data | dictionary and layout |
| Swipe | after `v1.0` | input | swipe typing |

## Rules

- Signed with the **same key** as the keyboard.
- **No `<uses-permission>` at all** and no launcher activity, so no icon in the app drawer.
- The keyboard never downloads anything. "Get" opens GitHub Releases in the browser.

## Kinds

- **Data plugins** hold only assets. The keyboard reads them; no plugin code runs.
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
4. **Crash guard.** A marker is written before a plugin is called and removed after. If the keyboard restarts and finds the marker, that plugin is switched off and Settings says why.

## Discovery

The keyboard queries services for `id.portablekeyboard.action.PLUGIN` and reads the API version,
kind and entry class from the metadata. The service only marks the package; it is never started.
