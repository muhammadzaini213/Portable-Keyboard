#!/usr/bin/env python3
"""Makes the word lists of the keyboard and its language plugins from public ones.

Only needed to change the word lists themselves; the build uses the finished files.

  wordlist.py id_50k.txt en_50k.txt american-english [es_50k.txt]

  id_50k.txt, …            FrequencyWords, content/2018 (film subtitles)
  american-english         SCOWL, as packaged by Debian (wamerican)

Where they come from and their licences: dictionaries/README.md.
Writes dictionaries/id.txt and en.txt, and plugins/spanish/words-es.txt.

Output: one "word weight" per line, the most frequent first. A weight is 1 to 255 on a log scale
that both languages share (13 more is twice as frequent). Weight 0: a known word that is never
suggested.
"""
import math
import re
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUILT_ID = re.compile(r"(me|ber|di|ke|pe|ter|se)[a-z]{4,}|[a-z]{3,}(an|asi|itas|is|ik|if)")
WORD = re.compile(r"[a-z]+(-[a-z]+)*")

# Written in chats, rare in subtitles. The number is how often per million words, roughly.
CHAT_ID = {
    400: "yg gak ga nggak kalo aja udah lagi banget gue lo gw lu kayak gimana sih dong nih tuh kok deh",
    100: "dgn utk tp krn jg sm dr klo klau blm sdh udh tdk org bgt bs gmn knp skrg trs emg jgn hrs dpt "
         "sy km kmu dlm spt lg pd tau emang makasih makasi gini gitu gpp wkwk wkwkwk btw otw "
         "ngga enggak engga cuman doang mager gabut baper ngobrol ngerti ngapain kenapa gapapa gausah trus kluar bener temen pake dapet liat abis ntar entar kek kyk "
         "nanya pengen pingin bikin gede duit cewek cowok",
    20: "whatsapp instagram tiktok youtube facebook google gojek grab shopee tokopedia laptop charger wifi "
        "online offline chat grup posting upload download aplikasi email transfer ongkir jokowi jabodetabek",
}

CAPITAL_ID = """Indonesia Jakarta Bandung Surabaya Bali Jawa Sumatra Sumatera Kalimantan Sulawesi Papua Maluku
Yogyakarta Medan Semarang Makassar Palembang Balikpapan Samarinda Bogor Depok Bekasi Tangerang Malang Aceh Lombok
Inggris Amerika Jepang Cina Korea Belanda Jerman Prancis Perancis Rusia Australia Malaysia Singapura Arab Mesir
Senin Selasa Kamis Jumat Sabtu Januari Februari Maret April Juni Juli Agustus September Oktober November Desember
Tuhan Allah Islam Kristen Natal""".split()

# Known, but never suggested and never a correction.
QUIET = set((
    "fuck fucks fucked fucker fuckers fucking motherfucker motherfuckers motherfucking shit shits shitty "
    "bullshit asshole assholes bitch bitches cunt cunts dick dicks cock cocks pussy whore whores slut sluts "
    "bastard bastards faggot faggots fag fags nigger niggers nigga niggas retard retarded tits titties porn "
    "rape raped rapist cum jizz wank wanker twat dildo blowjob piss pissed dickhead arsehole spunk "
    "anjing bangsat bajingan brengsek keparat kontol memek ngentot entot jancok jancuk pelacur lonte "
    "sundal jalang perek pecun tolol goblok goblog bego idiot kampret tai bugil telanjang menelanjangi "
    "pemerkosa memperkosa diperkosa perkosa pemerkosaan banci bencong zakar pantatmu"
).split())
QUIET_ES = set((
    "puta putas puto putos putita hijoputa mierda mierdas coño joder jodido jodida jodidos jodidas jode jodas "
    "jodiendo jodí jódete cabrón cabrona cabrones gilipollas pendejo pendeja pendejos marica maricas maricón "
    "maricones verga polla pollas zorra zorras culero pinche chingar chinga chingada chingado cojones follar "
    "follando follado perra perras imbécil imbéciles violar violación violador violada tetas negrata negratas "
    "bollera sudaca"
).split())

# The English list has "didn" and "'t" apart. These are put together again, with the count of
# the first half shared out by how often it is followed by the second.
NT = "don didn doesn isn wasn wouldn couldn aren ain shouldn weren hasn hadn haven mustn".split()
AFTER = {
    "'m": "I", "'re": "you we they", "'ll": "I you he she it we they that",
    "'ve": "I you we they", "'d": "I you he she we they",
    "'s": "it that he she what there let who where here how",
}


def read(path):
    words = {}
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        word, count = line.rsplit(" ", 1)
        words[word] = int(count)
    return words


def weight(share):
    return max(1, min(255, round(13 * math.log2(max(share * 1e7, 1.0)))))


def misread(word, known):
    """Subtitles read from pictures confuse l and I: "lnternet"."""
    return any(c == "l" and word[:i] + "i" + word[i + 1:] in known and word not in known
               for i, c in enumerate(word))


def drop_typos(out, total, keep):
    """Drops words that are a far more common word with one letter lost, doubled or swapped."""
    weights = {w.lower(): weight(c / total) for w, c in out.items()}
    typos = set()
    for word, high in weights.items():
        if len(word) < 5 or high < 90:
            continue
        slips = {word[:i] + word[i + 1:] for i in range(1, len(word))}
        slips |= {word[:i] + word[i + 1] + word[i] + word[i + 2:] for i in range(len(word) - 1)}
        slips |= {word[:i] + word[i] + word[i:] for i in range(len(word))}
        typos |= {t for t in slips if t in weights and weights[t] < high - 60 and t not in keep}
    for word in [w for w in out if w.lower() in typos]:
        del out[word]


def english(counts, scowl):
    total = sum(counts.values())
    common = {w for w in scowl if w.islower()}
    # Sorted, so the result is always the same: "PM" wins over "Pm".
    names = {w.lower(): w for w in sorted(scowl, reverse=True) if not w.islower() and "'" not in w}
    out = {}
    for rank, (word, count) in enumerate(counts.items()):
        if not WORD.fullmatch(word) or (len(word) == 1 and word not in "ai") or word in NT:
            continue
        if word in common:
            out[word] = count
        elif word in names:
            out[names[word]] = count
        elif "-" in word:
            if rank < 25000 and all(len(p) > 1 and p in common for p in word.split("-")):
                out[word] = count
        # British spellings and everyday slang, but not the long tail of names and typos.
        elif rank < 9000 and len(word) > 3 and not misread(word, common) and not re.search(r"(.)\1\1", word):
            out[word] = count
    out["I"] = out.pop("i", counts["i"])
    for stem in NT:
        out[stem + "'t"] = counts.get(stem, 100)
    out["can't"] = counts["don"] // 3
    out["won't"] = counts["don"] // 8
    for tail, heads in AFTER.items():
        heads = heads.split()
        share = sum(counts[h.lower()] for h in heads)
        for head in heads:
            out[head + tail] = counts[tail] * counts[head.lower()] // share // (3 if tail == "'s" else 1)
    out["don"] = 2000
    drop_typos(out, total, {w.lower() for w in scowl})
    return out, total


def indonesian(counts, english_counts, english_total, scowl):
    total = sum(counts.values())
    known = {w.lower() for w in scowl}
    out = {}
    for rank, (word, count) in enumerate(counts.items()):
        if not WORD.fullmatch(word) or len(word) == 1 or misread(word, counts.keys()):
            continue
        # Untranslated English and names. Nothing is lost: both dictionaries are used together.
        there = english_counts.get(word, 0) / english_total
        if count / total < there * (0.5 if word in known else 10):
            continue
        # The tail is mostly names and typing mistakes. Endings like -nya are known to the keyboard.
        # Rare words stay when they are built like Indonesian ones.
        if weight(count / total) < 40 and (word in english_counts or not BUILT_ID.fullmatch(word)):
            continue
        if re.search(r"-(ku|mu|nya|lah|kah)$", word):
            continue
        out[word] = count
    drop_typos(out, total, known)
    for word in "dont cant wont didnt doesnt isnt wasnt im ive youre thats whats".split():
        out.pop(word, None)
    for per_million, words in CHAT_ID.items():
        for word in words.split():
            out[word] = max(out.get(word, 0), int(per_million * total / 1e6))
    for word in CAPITAL_ID:
        # Film subtitles rarely mention them; people here do.
        per_million = 300 if word in ("Indonesia", "Jakarta") else 60
        out[word] = max(out.pop(word.lower(), 0), int(per_million * total / 1e6))
    return out, total


WORD_ES = re.compile(r"[a-záéíóúüñ]+(-[a-záéíóúüñ]+)*")
CAPITAL_ES = """España México Argentina Colombia Perú Chile Venezuela Ecuador Bolivia Uruguay Paraguay Cuba Guatemala
Honduras Nicaragua Panamá Europa América Madrid Barcelona Sevilla Valencia Bogotá Lima Navidad Dios María José Juan
Carlos Luis Pedro Miguel Antonio Francisco Ana Carmen Pablo Diego Jorge""".split()


def plain(word):
    """Without accents. ñ is a letter of its own and stays."""
    apart = unicodedata.normalize("NFD", word.replace("ñ", "\0"))
    return "".join(c for c in apart if not unicodedata.combining(c)).replace("\0", "ñ")


def spanish(counts, english_counts, english_total, scowl):
    total = sum(counts.values())
    known = {w.lower() for w in scowl}
    out = {}
    for word, count in counts.items():
        if not WORD_ES.fullmatch(word) or (len(word) == 1 and word not in "aeouy") or misread(word, counts.keys()):
            continue
        # Untranslated English and names. "he", "come" and "red" are Spanish too, and more common here.
        there = english_counts.get(word, 0) / english_total
        if word != "come" and count / total < there * (0.03 if word in known else 2):
            continue
        if weight(count / total) < 50 and word in english_counts:
            continue
        # "tambien": the accent was left out.
        accented = max((counts.get(word[:i] + a + word[i + 1:], 0)
                        for i, c in enumerate(word) for p, a in zip("aeioun", "áéíóúñ") if c == p), default=0)
        if count < accented / 8:
            continue
        # "vámos": an accent too many. "trabajó" next to "trabajo" is a word.
        if word != plain(word) and count < counts.get(plain(word), 0) / 400 and word not in ("dé", "sé"):
            continue
        out[word] = count
    keep = {w for w, c in out.items() if weight(c / total) >= 45 or w != plain(w)}
    drop_typos(out, total, keep)
    for word in CAPITAL_ES:
        out[word] = max(out.pop(word.lower(), 0), int(20 * total / 1e6))
    return out, total


def quiet(word, more):
    word = word.lower()
    return "fuck" in word or word in more or word in QUIET or re.sub(r"(ku|mu|nya|lah|kah)$", "", word) in QUIET


def write(name, words, total, more=()):
    rows = [(0 if quiet(w, more) else weight(c / total), w) for w, c in words.items()]
    rows.sort(key=lambda r: (-r[0], r[1]))
    (ROOT / name).write_text("".join(f"{w} {n}\n" for n, w in rows), encoding="utf-8")
    print(f"{name}: {len(rows)} words")


def main():
    if len(sys.argv) not in (4, 5):
        sys.exit(__doc__)
    id_counts, en_counts = read(sys.argv[1]), read(sys.argv[2])
    scowl = set(Path(sys.argv[3]).read_text(encoding="utf-8").split())
    write("dictionaries/en.txt", *english(en_counts, scowl))
    write("dictionaries/id.txt", *indonesian(id_counts, en_counts, sum(en_counts.values()), scowl))
    if len(sys.argv) == 5:
        write("plugins/spanish/words-es.txt", *spanish(read(sys.argv[4]), en_counts, sum(en_counts.values()), scowl), QUIET_ES)


if __name__ == "__main__":
    main()
