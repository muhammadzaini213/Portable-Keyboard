# Contributing to Portable Keyboard

Thanks for helping! Bug reports, ideas and pull requests are all welcome. Please follow the [Code of Conduct](CODE_OF_CONDUCT.md). Report security problems privately as described in [SECURITY.md](SECURITY.md), not in public issues.

## Reporting bugs and ideas

Every change starts with an [issue](https://github.com/muhammadzaini213/Portable-Keyboard/issues/new/choose), bugs included. Include:

- the version (the release tag, e.g. `v0.1.0+1`),
- the phone model and Android version,
- the app you were typing in, what you did, what you expected, and what happened,
- a screenshot, if it helps. Leave out anything private you typed.

Planned work is tracked in [milestones](https://github.com/muhammadzaini213/Portable-Keyboard/milestones), one per version, with the details in [`spec/`](spec/).

## Labels

Every issue and pull request gets at least one of each:

| Group | Labels |
|---|---|
| Type | `bug`, `enhancement`, `documentation` |
| Platform / scope | `android`, `website`, `plugin`, `spec`, `ci`, `versioning` |
| Area | `typing`, `layout`, `suggestions`, `emoji`, `clipboard`, `accessibility`, `performance`, `ui`, `i18n`, `security` |

## Project layout

| Part | Path | Language |
|---|---|---|
| Keyboard app | `android/` | Kotlin, framework views only, no Gradle, API 21+ |
| Checks | `android/tests/` | Kotlin: `jvm/` on the computer, `device/` in an emulator |
| Website | `docs/index.html` | one static HTML file (GitHub Pages) |
| Specification | `spec/` | Markdown |
| Versioning | `VERSION`, `scripts/version.py` | Python 3, standard library |

## Development setup

```bash
mise install                 # JDK 21 and Kotlin 2.5 from mise.toml
cd android && ./build.sh     # needs the Android SDK, build-tools 34 + platform 34, in ANDROID_HOME
for p in ../plugins/*/; do ../plugins/build-plugin.sh "$p"; done
tests/jvm/run.sh             # layouts and Shift, no phone needed
```

GitHub Actions also types with the real keyboard in emulators of Android 5.0 and 14 ([`android/tests/device/`](android/tests/device/)) and keeps screenshots of each run.

## Guidelines

- **Never request the internet permission**, in the app or in a plugin.
- **Never log keys or text**, not even in debug code.
- **Keep typing fast.** No disk access and no waiting on the path of a key press.
- **Keep dependencies out.** Ask in an issue before adding any.
- **Mind Android 5.0.** Anything newer than API 21 needs a check of `SDK_INT` and a fallback.
- **Write text in both languages:** `res/values/` (English) and `res/values-in/` (Indonesian).

## Pull requests

1. Find or open the issue first.
2. Create a branch from `main`: `feat/…`, `fix/…`, `docs/…`, `ci/…` or `chore/…`.
3. Make focused commits in the Conventional Commits style (`feat(android): …`).
4. Bump the version in the pull request, then run `python3 scripts/version.py check`:

   | Situation | Command |
   |---|---|
   | First pull request of a milestone `vX.Y.0` | `python3 scripts/version.py set X.Y.0` |
   | Any later pull request in that milestone | `python3 scripts/version.py bump build` |
   | Fix for a released version, before the next milestone starts | `python3 scripts/version.py bump patch` |

   `BUILD_COUNT` goes up with every merged pull request and never resets.
5. Update the README, the matching `spec/` file and the website if behaviour changed.
6. Open the pull request against `main` with labels, the milestone and `Closes #n`, and say how you tested it.

`main` only accepts changes through pull requests.

## License

By contributing, you agree that your contributions are licensed under the [GNU General Public License v3.0 or later](LICENSE).
