# Security Policy

## Supported versions

Only the latest release on [GitHub Releases](https://github.com/muhammadzaini213/Portable-Keyboard/releases/latest) gets security fixes. Please update before reporting.

| Version | Supported |
| --- | --- |
| Latest release | Yes |
| Older releases | No |

## Reporting a vulnerability

**Do not open a public issue for security problems.**

Report it privately by email to the maintainer, Muhammad Zaini, at [muhammadzaini1118@gmail.com](mailto:muhammadzaini1118@gmail.com). Put `[Portable Keyboard security]` at the start of the subject.

Please include:

- what the problem is and what an attacker could do with it,
- the affected part (keyboard, a plugin, the website, or the build scripts), Android version and Portable Keyboard version (the release tag, e.g. `v0.1.0+1`),
- steps to reproduce, or a proof of concept,
- any fix you have in mind.

You should get a first reply within 7 days. Once the issue is confirmed, a fix goes into the next release and the problem is described in its release notes, with credit to you unless you would rather stay anonymous.

## Security model

A keyboard sees everything that is typed, so these rules matter more than any feature:

- **No internet permission.** Neither the keyboard nor any plugin requests `android.permission.INTERNET`. Any network traffic from the app is a bug worth reporting.
- **Nothing typed is written to disk by the keyboard**, except the words it learns for suggestions, the emoji used last with the Emoji plugin and, with the Clipboard plugin, what was copied (for an hour, unless pinned; if the keyboard is not running then, until it next opens). All of it stays in the app's private storage and out of backups. Learned words can be switched off and cleared; what a plugin kept is deleted after the plugin is removed.
- **Password fields are off limits.** No suggestions, no learning and no clipboard history there. Fields that ask for no personalised learning teach the keyboard nothing.
- **The lock screen shows nothing private.** While the phone is locked there are no learned words and no copied texts.
- **Plugins run inside the keyboard process.** They are loaded only when signed with the same key as the keyboard. Anything that gets other code loaded is in scope.
- **Builds are signed with a debug key**, not a store key. Download the APKs only from this repository's Releases page.

Reports that let another app read what is typed, read learned words or clipboard history, or run code through the keyboard are in scope.
