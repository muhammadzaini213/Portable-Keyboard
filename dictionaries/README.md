# Word lists

`id.txt` and `en.txt` hold one `word weight` per line. `android/build.sh` turns them into the
files the keyboard reads ([`scripts/dictionary.py`](../scripts/dictionary.py)); the format is in
[`spec/SUGGESTIONS.md`](../spec/SUGGESTIONS.md).

A weight is 1 to 255 on a log scale: 13 more is twice as frequent. Weight 0 is a known word that is
never suggested, used for offensive words.

The Spanish list belongs to its plugin: [`plugins/spanish/NOTICE.md`](../plugins/spanish/NOTICE.md).

## Sources and licences

These files have their own licence. They are **not** under the GPL-3.0-or-later of the code.

| Source | Used for | Licence |
|---|---|---|
| [FrequencyWords](https://github.com/hermitdave/FrequencyWords) by Hermit Dave, `content/2018` at commit `525f9b5`, made from [OpenSubtitles 2018](http://opus.nlpl.eu/OpenSubtitles2018.php) | words and how often they are used | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| [SCOWL](http://wordlist.aspell.net/) by Kevin Atkinson, as `american-english` in Debian's `wamerican` 2020.12.07-2 | which English words are real, and their capitals | permissive, notice below |

`id.txt` and `en.txt` are changed versions of the FrequencyWords lists and are shared under
**CC BY-SA 4.0**. Changes: names, foreign words and typing mistakes removed, contractions put
together, chat words added, counts turned into weights. [`scripts/wordlist.py`](../scripts/wordlist.py)
does all of it.

| Input | SHA-256 |
|---|---|
| `id_50k.txt` | `f2eea0da9735b7040efbfa813f5f875ec931de5a0ec70a6f28213ea60a87bb38` |
| `en_50k.txt` | `5351ff405b1126ef555791dd4d9798a48e3e9a501a9fc481a9da957752cfb458` |
| `es_50k.txt` | `dcff3ad4316192f4dc4ff7d26e637c6ff314ef1ca0f3f720c5649018a71056c0` |

### SCOWL notice

> Copyright 2000-2011 by Kevin Atkinson
>
> Permission to use, copy, modify, distribute and sell these word lists, the associated scripts, the
> output created from the scripts, and its documentation for any purpose is hereby granted without
> fee, provided that the above copyright notice appears in all copies and that both that copyright
> notice and this permission notice appear in supporting documentation. Kevin Atkinson makes no
> representations about the suitability of this array for any purpose. It is provided "as is" without
> express or implied warranty.
