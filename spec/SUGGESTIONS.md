# Suggestions

Planned for `v0.3.0`.

- The bar shows up to three words: what was typed, the best match, and the next best.
- Suggestions combine three sources: words that start with the typed letters, near misses (neighbouring key, swapped, missing or extra letter), and learned words.
- The work runs on a background thread. A result that arrives after the next key press is dropped, so typing never waits.
- **Correction** replaces the word on Space or punctuation only when the typed word is unknown and the match is clear. Backspace right after it brings back what was typed.
- **Languages:** Indonesian and English are both active, because people mix them.

## Dictionaries

- One read-only file per language, sorted and compressed by prefix, with a frequency per word. It is mapped or read in blocks, not loaded into objects.
- Budget: 1 MB per language in the APK, 8 MB of extra memory for both.
- Word lists must have a licence that is compatible with GPL-3.0. The source and licence are listed next to the file.

## Learned words

- A word is learned after it has been typed twice and left uncorrected.
- Stored in the app's private storage, never backed up. Settings has an off switch and a clear button.
- Never learned: anything from password fields, fields with `IME_FLAG_NO_PERSONALIZED_LEARNING`, fields that turn suggestions off, and words with digits or `@`.
