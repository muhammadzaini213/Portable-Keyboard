# Suggestions

- The bar shows up to three words. An unknown word stands on the left as it was typed, with the best match in the middle and the next best on the right. A known word stays in the middle.
- Suggestions combine three sources: words that start with the typed letters, near misses, and learned words.
- The work runs on a background thread. A result that arrives after the next key press is dropped, so letters never wait.
- **Correction** replaces the word on Space or punctuation. Backspace right after it brings back what was typed.
- **Languages:** Indonesian and English are both active, because people mix them. A [language plugin](PLUGINS.md#language-plugins) is used alone. A missing accent costs almost nothing there: `tambien` becomes `también`, while `esta` and `está` are both words and stay.

## How a word is scored

Score = the weight of the word minus what the difference costs. 13 points are a factor of two in frequency.

| Difference | Cost |
|---|---|
| a missing `'` or `-` (`dont`) | 8 |
| a double letter typed once, or the other way round | 35 |
| two letters swapped (`yagn`) | 55 |
| the key next to it (`pagj`) | 60 |
| a letter missing or too many | 75 |
| another vowel | 85 |
| any other letter | 110 |
| a mistake in the first letter | 30 more |
| the word goes on after what was typed | 10, and 3 per letter |

One or two letters allow no mistakes, three or four allow about one, more allow about two.

## When a word is corrected

All of these must hold, otherwise the match is only offered:

- the typed word is in no dictionary, not learned, and not built from a known word with a usual ending or beginning (`laptopnya`),
- it has three letters or more, a vowel, and nothing but letters; a missing `'` is put in from two letters on,
- the match is a whole word, common enough, and clearly ahead of the second one.

## Where suggestions are off

Password, number, phone, e-mail and web address fields, and fields that ask for no suggestions
(`TYPE_TEXT_FLAG_NO_SUGGESTIONS`).

Correction also needs a field that asks for it (`TYPE_TEXT_FLAG_AUTO_CORRECT`) or takes several
lines, like a message. A name or a search is only offered suggestions.

## The bar

- 42 dp above the keys, where the previews of the top row also appear. It keeps its place while it is empty, so the keys never jump. Fields without suggestions have no bar.
- The word that Space will put in is gold.
- A tapped word gets a space. Punctuation typed next takes the place of that space.
- Backspace right after a correction brings back what was typed, and that word is not corrected again.
- The app's text is the truth: before a word is replaced, the keyboard checks that it really stands before the cursor.

## Dictionaries

- Word lists, their sources and licences: [`dictionaries/`](../dictionaries/README.md).
- Budget: 1 MB per language in the APK, 8 MB of extra memory for both. Now: under 210 KB each.
- Offensive words are known, so they are not "corrected", but they are never offered.

### Dictionary file

`PKD1`, the number of letters (1 byte), the letters (2 bytes each, big-endian), the size of the
affixes (1 byte) and the affixes (`endings|beginnings`, separated by spaces, UTF-8), then the nodes
of a prefix tree until the end of the file:

| Part of a node | Size |
|---|---|
| head: 128 = a word ends here, 64 = has children, the rest = length of the label | 1 |
| label, as places in the list of letters | 0 to 63 |
| weight, if a word ends here | 1 |
| highest weight below, if it has children | 1 |
| size of the children in bytes, if it has children: 7 bits per byte, low bits first | 1 to 5 |
| the children, the highest weight first | |

The highest weight lets the search skip branches that cannot win.

## Learned words

- A word is learned when it has been typed twice and left as it is, or at once when its own suggestion is tapped or a correction is undone.
- A word typed only once is remembered in memory, never saved.
- Up to 5000 words in the app's private storage, never backed up. Settings has an off switch and a clear button.
- While the phone is locked, learned words are not offered and nothing is learned.
- Never learned: anything from fields without suggestions or with `IME_FLAG_NO_PERSONALIZED_LEARNING`, and words with digits or signs.
