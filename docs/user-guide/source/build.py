"""Builds the Portable Keyboard user guide in English or Indonesian.

    python build.py <en|id> <shots_dir> <output.pdf>

<shots_dir> holds the pictures of the CI job "User guide pictures" in the same language. See README.md."""

import sys
from pathlib import Path

from PIL import Image

import manual_kit as mk
from labels import ROOT, load

lang, shots, out = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
L, CLIP, EMOJI = load(lang), load(lang, "plugins/clipboard"), load(lang, "plugins/emoji")
VERSION = (ROOT / "VERSION").read_text().split("+")[0]
work = shots / "_composed"
work.mkdir(exist_ok=True)


def t(en, id_):
    return id_ if lang == "id" else en


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;")


def U(key, texts=L):
    """A label exactly as the app shows it. Lato has no check mark."""
    return mk.ui(esc(texts[key]).replace("✓", '<font name="Symbol">✓</font>'))


def Q(key, texts=L):
    """A message, in quotes."""
    return "“" + esc(texts[key]).replace("%s", "…") + "”"


K = lambda s: mk.ui(esc(s))  # a key
C = mk.code_inline
SITE = "muhammadzaini213.github.io/Portable-Keyboard"


def fig(caption, *names, marks=(), legend=None, width=None, top=0, bottom=None):
    """One picture or several side by side. marks: (picture number, x, y) in screen pixels.
    top, bottom: show only this part of the screen."""
    parts = [Image.open(shots / f"guide-{n}.png").convert("RGB") for n in names]
    parts = [im.crop((0, top, im.width, bottom or (BOTTOM if top == KEYS else im.height))) for im in parts]
    scale, gap = 0.5, 36
    sized = [im.resize((round(im.width * scale), round(im.height * scale)), Image.LANCZOS) for im in parts]
    sheet = Image.new("RGB", (sum(i.width for i in sized) + gap * (len(sized) - 1), max(i.height for i in sized)), "white")
    x, origin = 0, []
    for im in sized:
        sheet.paste(im, (x, 0))
        origin.append(x)
        x += im.width + gap
    name = "_".join(names) + f"_{top}.png"
    sheet.save(work / name)
    points = [(round(mx * scale + origin[i]), round((my - top) * scale)) for i, mx, my in marks]
    return mk.figure(name, caption, marks=points, legend=legend, width=width or {1: 0.42, 2: 0.7, 3: 0.95}[len(names)])


KEYS = 900  # the keyboard and the last lines of the chat above it
BOTTOM = 1794  # above Android's own buttons
LETTER_MARKS = [(0, 540, 1175), (0, 1005, 1195), (0, 32, 1548), (0, 1052, 1548), (0, 32, 1682), (0, 400, 1722), (0, 1052, 1682)]
cover = work / "cover.png"
with Image.open(shots / "guide-suggestions.png") as im:
    im.convert("RGB").crop((0, 1254, 1080, 1794)).resize((1500, 750), Image.LANCZOS).save(cover)

mk.WORDS.update(t({}, {"figure": "Gambar", "contents": "Daftar Isi", "edition": "Edisi"}))
if lang == "id":
    mk.NOTE_LABELS.update(note="CATATAN", tip="TIPS", warn="PENTING", caution="HATI-HATI")

mk.setup(
    title="Portable Keyboard", subtitle=t("User Guide", "Panduan Pengguna"), shots=work, cover_image=cover, out=out,
    series=t("Offline Android keyboard", "Keyboard Android offline"),
    tagline=t(["Typing in Indonesian and English", "without the internet"],
              ["Mengetik dalam bahasa Indonesia dan Inggris", "tanpa internet"]),
    edition="1.0", date=t("December 2026", "Desember 2026"), url=SITE, author="Muhammad Zaini",
    subject=t("User Guide for Portable Keyboard", "Panduan Pengguna Portable Keyboard"))
mk.CFG["work"] = work

story = mk.cover_and_front_matter(imprint=[
    t("<b>Portable Keyboard — User Guide</b><br/>Edition 1.0, December 2026",
      "<b>Portable Keyboard — Panduan Pengguna</b><br/>Edisi 1.0, Desember 2026"),
    t(f"This edition describes Portable Keyboard {VERSION} for Android with the Emoji, Clipboard and Spanish plugins.",
      f"Edisi ini menjelaskan Portable Keyboard {VERSION} untuk Android beserta plugin Emoji, Clipboard, dan Spanyol."),
    t("The screenshots were taken on Android 14. The conversation and the address in them are made up.",
      "Tangkapan layar diambil di Android 14. Percakapan dan alamat di dalamnya rekaan."),
    t("Portable Keyboard is free software under the GNU General Public License, version 3 or later.",
      "Portable Keyboard adalah perangkat lunak bebas berlisensi GNU General Public License versi 3 atau yang lebih baru."),
])

# ---- 1 ---------------------------------------------------------------------------------
story += mk.chapter("1", t("Introduction", "Pendahuluan"),
                    t("What the keyboard does, and how this guide is arranged.", "Apa yang dilakukan keyboard ini, dan bagaimana panduan ini disusun."),
                    t("Before you begin", "Sebelum mulai"))
story += [
    mk.H2(t("What Portable Keyboard does", "Apa itu Portable Keyboard")),
    mk.P(t("Portable Keyboard is a small keyboard for Android phones and tablets. The keys sit where Google Keyboard puts them. It suggests and corrects words in Indonesian and English at the same time, from word lists on the phone. It has no internet permission, no account and no advertisements.",
           "Portable Keyboard adalah keyboard kecil untuk ponsel dan tablet Android. Letak tombolnya mengikuti Google Keyboard. Keyboard ini menyarankan dan mengoreksi kata bahasa Indonesia dan Inggris sekaligus, dari daftar kata yang ada di HP. Tidak ada izin internet, akun, maupun iklan.")),
    mk.P(t("What not everybody needs comes as a <i>plugin</i>, a separate download: emoji, a clipboard history, and Spanish.",
           "Hal yang tidak dibutuhkan semua orang disediakan sebagai <i>plugin</i> yang diunduh terpisah: emoji, riwayat clipboard, dan bahasa Spanyol.")),
    mk.H2(t("How this guide is organised", "Susunan panduan ini")),
    mk.table([[t("You want to", "Kamu ingin"), t("Chapter", "Bab")],
              [t("Install the keyboard and turn it on", "Memasang dan mengaktifkan keyboard"), "2"],
              [t("Type letters, symbols and accents, and move the cursor", "Mengetik huruf, simbol, dan aksen, serta menggeser kursor"), "3"],
              [t("Use suggestions and automatic correction", "Memakai saran kata dan koreksi otomatis"), "4"],
              [t("Change the size, the theme, the sound, or type with one hand", "Mengubah ukuran, tema, dan suara, atau mengetik dengan satu tangan"), "5"],
              [t("Add emoji, a clipboard history or Spanish", "Menambah emoji, riwayat clipboard, atau bahasa Spanyol"), "6"],
              [t("Know what is kept on the phone, and delete it", "Mengetahui apa yang disimpan di HP, dan menghapusnya"), "7"],
              [t("Understand a message or solve a problem", "Memahami pesan atau mengatasi masalah"), "8"]], [60, 10]),
    mk.H2(t("Conventions", "Konvensi")),
    *mk.bullets([
        t(f"Labels on the screen and keys are printed in a bold sans-serif face, for example {U('settings')} or {K('?123')}.", f"Label di layar dan tombol dicetak dengan huruf tebal tanpa kait, misalnya {U('settings')} atau {K('?123')}."),
        t("Numbered steps are to be carried out in order.", "Langkah bernomor dikerjakan berurutan."),
        t("Numbered markers on a screenshot match the numbered list beneath it.", "Penanda bernomor pada gambar sesuai dengan daftar bernomor di bawahnya."),
        t("<i>Hold</i> means: keep the finger on the key until something happens.", "<i>Tahan</i> berarti: biarkan jari di tombol sampai ada yang terjadi."),
        t("Android's own screens differ from phone to phone. Their names in this guide may not match yours exactly.", "Layar bawaan Android berbeda di tiap HP. Namanya di panduan ini bisa sedikit berbeda dengan HP-mu."),
    ]),
]

# ---- 2 ---------------------------------------------------------------------------------
story += mk.chapter("2", t("Getting Started", "Memulai"),
                    t("Install the keyboard, turn it on and make it the one you type with.", "Pasang keyboard, aktifkan, lalu jadikan keyboard yang kamu pakai."),
                    t("Installation and orientation", "Pemasangan dan pengenalan"))
story += [
    mk.H2(t("What you need", "Yang dibutuhkan")),
    mk.P(t("A phone or tablet with Android 5.0 or newer.", "HP atau tablet dengan Android 5.0 atau yang lebih baru.")),
    mk.H2(t("Installing", "Memasang")),
    *mk.steps([
        t(f"Open {C(SITE)} in the browser of the phone and download {C('PortableKeyboard.apk')}.", f"Buka {C(SITE)} di browser HP dan unduh {C('PortableKeyboard.apk')}."),
        t("Open the downloaded file. If Android asks, allow the browser to install apps.", "Buka file yang sudah diunduh. Kalau Android bertanya, izinkan browser memasang aplikasi."),
        t("Confirm the installation, and open Portable Keyboard.", "Konfirmasi pemasangan, lalu buka Portable Keyboard."),
    ]),
    mk.note("warn", t("Download the keyboard only from this site or from its releases page on GitHub. It is not in any app store.",
                      "Unduh keyboard ini hanya dari situs tersebut atau dari halaman rilisnya di GitHub. Keyboard ini tidak ada di toko aplikasi mana pun.")),
    mk.H2F(t("Turning it on", "Mengaktifkan"), fig(
        t("The first screen: before, and when the keyboard is ready.", "Layar pertama: sebelum aktif, dan saat keyboard siap dipakai."), "setup-off", "setup-ready")),
    *mk.steps([
        t(f"Tap {U('setup_enable_button')}. Switch on Portable Keyboard in Android's list and confirm the warning. Then go back.", f"Ketuk {U('setup_enable_button')}. Nyalakan Portable Keyboard di daftar Android dan setujui peringatannya. Lalu kembali."),
        t(f"Tap {U('setup_choose_button')} and choose Portable Keyboard.", f"Ketuk {U('setup_choose_button')} lalu pilih Portable Keyboard."),
        t(f"Both steps now say {U('setup_done')}. Tap the field under {U('setup_try')} and type something.", f"Kedua langkah kini bertanda {U('setup_done')}. Ketuk kolom di bawah {U('setup_try')} dan ketik sesuatu."),
    ]),
    mk.note("note", t("Android warns that a keyboard can collect what you type. It shows this warning for every keyboard that is added. Portable Keyboard has no internet permission, so it cannot send anything; see chapter 7.",
                      "Android memperingatkan bahwa keyboard bisa mengumpulkan yang kamu ketik. Peringatan ini muncul untuk setiap keyboard yang ditambahkan. Portable Keyboard tidak punya izin internet, jadi tidak bisa mengirim apa pun; lihat bab 7.")),
    mk.CondPageBreak(90 * mk.mm),
    mk.H2(t("Opening the settings", "Membuka pengaturan")),
    mk.P(t(f"Open the app Portable Keyboard and tap {U('settings')}. Android's keyboard list leads there too. A change applies the next time the keyboard opens.",
           f"Buka aplikasi Portable Keyboard lalu ketuk {U('settings')}. Daftar keyboard Android juga bisa membukanya. Perubahan berlaku saat keyboard dibuka berikutnya.")),
    mk.P(t(f"The app follows the language of the phone. {U('language')} sets it to English or Indonesian. This changes the screens of the app, not the words the keyboard suggests.",
           f"Aplikasi mengikuti bahasa HP. {U('language')} mengubahnya menjadi bahasa Inggris atau Indonesia. Yang berubah layar aplikasinya, bukan kata yang disarankan keyboard.")),
    mk.H2(t("Updating and removing", "Memperbarui dan menghapus")),
    mk.P(t("The keyboard cannot look for updates, because it has no internet permission. To update, download the new file from the same site and open it. Settings and learned words stay.",
           "Keyboard tidak bisa mencari pembaruan sendiri karena tidak punya izin internet. Untuk memperbarui, unduh file baru dari situs yang sama lalu buka. Pengaturan dan kata yang dipelajari tetap ada.")),
    mk.P(t("To go back to another keyboard, hold the space bar and choose it. Removing the app deletes everything the keyboard has kept.",
           "Untuk kembali ke keyboard lain, tahan tombol spasi lalu pilih keyboardnya. Menghapus aplikasi ini juga menghapus semua yang disimpan keyboard.")),
]

# ---- 3 ---------------------------------------------------------------------------------
story += mk.chapter("3", t("Typing", "Mengetik"),
                    t("The keys, and what happens when you hold or slide them.", "Tombol-tombolnya, dan apa yang terjadi saat tombol ditahan atau digeser."),
                    t("The keyboard", "Keyboard"))
story += [
    mk.H2(t("Typing a letter", "Mengetik huruf")),
    mk.P(t("A letter is typed when the finger lifts. If you touched the wrong key, slide to the right one before lifting.",
           "Huruf diketik saat jari diangkat. Kalau salah menyentuh tombol, geser ke tombol yang benar sebelum mengangkat jari.")),
    mk.H2(t("Capitals", "Huruf besar")),
    mk.P(t("Shift turns itself on at the start of a sentence, where the app asks for it. Its arrow then has the colour of the theme. Tap it to turn it off. After two quick taps the whole key is coloured and every letter is a capital, until you tap it once more.",
           "Shift menyala sendiri di awal kalimat kalau aplikasinya meminta. Tanda panahnya lalu berwarna sesuai tema. Ketuk untuk mematikannya. Setelah dua ketukan cepat, seluruh tombolnya berwarna dan semua huruf menjadi besar, sampai diketuk sekali lagi.")),
    mk.H2(t("The space bar", "Tombol spasi")),
    *mk.bullets([
        t("<b>Move the cursor:</b> slide left or right along the space bar. No space is typed.", "<b>Menggeser kursor:</b> geser jari ke kiri atau kanan di tombol spasi. Spasi tidak ikut terketik."),
        t("<b>Change the keyboard:</b> hold the space bar and choose from Android's list.", "<b>Mengganti keyboard:</b> tahan tombol spasi lalu pilih dari daftar Android."),
    ]),
    mk.H2F(t("The letter page", "Halaman huruf"), fig(t("The letter page.", "Halaman huruf."), "empty", top=KEYS, width=0.62, marks=LETTER_MARKS, legend=[
        t("<b>Bar.</b> Suggestions appear here while you type; see chapter 4.", "<b>Baris saran.</b> Saran kata muncul di sini saat mengetik; lihat bab 4."),
        t("<b>Digits.</b> Hold a key of the top row to type the small digit in its corner.", "<b>Angka.</b> Tahan tombol di baris teratas untuk mengetik angka kecil di sudutnya."),
        t("<b>Shift.</b> One tap for one capital, two quick taps for capitals only.", "<b>Shift.</b> Satu ketukan untuk satu huruf besar, dua ketukan cepat untuk huruf besar semua."),
        t("<b>Backspace.</b> Deletes one character, and keeps deleting while held.", "<b>Hapus.</b> Menghapus satu karakter, dan terus menghapus selama ditahan."),
        t(f"<b>{esc('?123')}.</b> Opens the symbols.", f"<b>{esc('?123')}.</b> Membuka halaman simbol."),
        t("<b>Space bar.</b> Types a space, moves the cursor and changes the keyboard.", "<b>Spasi.</b> Mengetik spasi, menggeser kursor, dan mengganti keyboard."),
        t("<b>Enter.</b> Starts a new line, or does what the field asks for: search, send, go on.", "<b>Enter.</b> Membuat baris baru, atau melakukan yang diminta kolomnya: mencari, mengirim, atau lanjut."),
    ])),
    mk.H2F(t("Accents and other characters", "Aksen dan karakter lain"), fig(t("Holding e shows its alternatives.", "Menahan huruf e menampilkan pilihannya."), "long-press", top=KEYS, width=0.55)),
    mk.P(t("Many keys have more characters. Hold the key until they appear, slide to the one you want, and lift the finger. Lifting without sliding types the first one. Hold the full stop for other punctuation.",
           "Banyak tombol punya karakter lain. Tahan tombol sampai pilihannya muncul, geser ke yang diinginkan, lalu angkat jari. Kalau jari diangkat tanpa digeser, yang diketik pilihan pertama. Tahan tombol titik untuk tanda baca lain.")),
    mk.H2F(t("Symbols and numbers", "Simbol dan angka"), fig(t("The symbols, more symbols, and the number pad.", "Halaman simbol, simbol lain, dan papan angka."), "symbols", "more-symbols", "numpad", top=KEYS)),
    mk.table([[t("Key", "Tombol"), t("Opens", "Membuka")],
              [K("?123"), t("digits, punctuation and common symbols", "angka, tanda baca, dan simbol umum")],
              [K("=\\<"), t("more symbols, such as currencies and mathematics", "simbol lain, seperti mata uang dan matematika")],
              [K("1234"), t("the number pad", "papan angka")],
              [K("ABC"), t("the letters again", "kembali ke huruf")]], [20, 80]),
    mk.H2F(t("Fields with keys of their own", "Kolom dengan tombol khusus"), fig(t("A number field, and an e-mail field.", "Kolom angka, dan kolom e-mail."), "number", "email", top=KEYS)),
    mk.P(t(f"The keyboard follows the field. Number, phone and date fields get large digits. E-mail fields have {K('@')} in place of the comma, and web addresses have {K('/')} there.",
           f"Keyboard mengikuti kolomnya. Kolom angka, telepon, dan tanggal mendapat angka besar. Kolom e-mail punya {K('@')} sebagai ganti koma, dan kolom alamat web punya {K('/')}.")),
]

# ---- 4 ---------------------------------------------------------------------------------
story += mk.chapter("4", t("Suggestions and Correction", "Saran Kata dan Koreksi"),
                    t("How the keyboard helps with words, and how to have the last say.", "Cara keyboard membantu menulis kata, dan cara tetap memegang kendali."),
                    t("The bar above the keys", "Baris di atas tombol"))
story += [
    mk.H2F(t("Suggestions", "Saran kata"), fig(t("A mistyped word, and the text after Space.", "Kata yang salah ketik, dan teksnya setelah spasi."), "suggestions", "corrected", top=KEYS)),
    mk.P(t("While you type, the bar shows up to three words. Tap one to put it in, with a space after it. Indonesian and English are searched together, so there is nothing to switch.",
           "Saat mengetik, baris saran menampilkan sampai tiga kata. Ketuk salah satu untuk memasukkannya, lengkap dengan spasi. Bahasa Indonesia dan Inggris dicari bersamaan, jadi tidak perlu berganti bahasa.")),
    mk.H2(t("Automatic correction", "Koreksi otomatis")),
    mk.P(t("A word on the bar in the colour of the theme will replace the typed one when you press Space or type punctuation. This happens only to clear mistakes; words the keyboard is unsure about are only offered.",
           "Kata di baris saran yang berwarna sesuai tema akan menggantikan ketikanmu saat spasi atau tanda baca ditekan. Ini hanya terjadi pada salah ketik yang jelas; kalau keyboard ragu, katanya hanya ditawarkan.")),
    *mk.bullets([
        t("<b>To keep your word,</b> tap it at the left of the bar before pressing Space.", "<b>Untuk mempertahankan katamu,</b> ketuk kata itu di sisi kiri baris saran sebelum menekan spasi."),
        t("<b>To undo a correction,</b> press Backspace right after it. The typed word comes back and is not corrected again.", "<b>Untuk membatalkan koreksi,</b> tekan tombol hapus tepat setelahnya. Ketikanmu kembali dan tidak dikoreksi lagi."),
    ]),
    mk.H2(t("Learned words", "Kata yang dipelajari")),
    mk.P(t("The keyboard remembers a new word after you have typed it twice, or at once when you keep it as described in this chapter. It then suggests the word and no longer corrects it.",
           "Keyboard mengingat kata baru setelah diketik dua kali, atau langsung saat kamu mempertahankannya seperti dijelaskan di bab ini. Setelah itu katanya ikut disarankan dan tidak lagi dikoreksi.")),
    mk.H2(t("Settings for words", "Pengaturan kata")),
    mk.table([[t("Setting", "Pengaturan"), t("Default", "Bawaan"), t("Meaning", "Arti")],
              [U("suggestions"), t("on", "menyala"), t("The bar above the keys.", "Baris saran di atas tombol.")],
              [U("correction"), t("on", "menyala"), t("Replaces clear mistakes on Space.", "Mengganti salah ketik yang jelas saat spasi ditekan.")],
              [U("learning"), t("on", "menyala"), t("Remembers new words.", "Mengingat kata baru.")],
              [U("clear_learned"), "–", t("Deletes every learned word, after a question.", "Menghapus semua kata yang dipelajari, setelah konfirmasi.")]], [38, 16, 46]),
    mk.note("note", t("There are no suggestions in fields for passwords, numbers, e-mail and web addresses, or where an app asks for none.",
                      "Saran kata tidak muncul di kolom kata sandi, angka, e-mail, dan alamat web, atau kalau aplikasinya meminta tanpa saran.")),
]

# ---- 5 ---------------------------------------------------------------------------------
story += mk.chapter("5", t("Size, Look and Feel", "Ukuran, Tampilan, dan Rasa"),
                    t("Make the keyboard fit your hand and your eyes.", "Sesuaikan keyboard dengan tangan dan matamu."),
                    L["settings"])
story += [
    mk.H2F(t("The settings screen", "Layar pengaturan"), fig(t("The settings, from top to bottom.", "Pengaturan, dari atas sampai bawah."), "settings-1", "settings-2", "settings-3")),
    mk.table([[t("Setting", "Pengaturan"), t("Default", "Bawaan"), t("Meaning", "Arti")],
              [U("vibrate"), t("on", "menyala"), t("The phone's own vibration setting still applies.", "Setelan getar di HP tetap berlaku.")],
              [U("sound"), t("off", "mati"), t("A click for every key.", "Bunyi klik di setiap tombol.")],
              [U("previews"), t("on", "menyala"), t("Shows the pressed key larger. Never in password fields.", "Menampilkan tombol yang ditekan lebih besar. Tidak pernah di kolom kata sandi.")],
              [U("theme"), U("theme_gold"), t("See section 5.2.", "Lihat bagian 5.2.")],
              [U("height_upright") + "<br/>" + U("height_sideways"), "100%", t("Height of the keys, from 80% to 130%.", "Tinggi tombol, dari 80% sampai 130%.")],
              [U("one_handed_upright") + "<br/>" + U("one_handed_sideways"), U("off"), t("See section 5.3.", "Lihat bagian 5.3.")]], [38, 16, 46]),
    mk.H2F(t("Themes", "Tema"), fig(t("Dark gold, dark and light.", "Emas gelap, gelap, dan terang."), "suggestions", "dark", "light", top=KEYS)),
    mk.P(t(f"{U('language_system')} is light or dark, as the phone is. The theme also colours the emoji and clipboard panels.",
           f"{U('language_system')} berarti terang atau gelap, mengikuti HP. Tema juga mewarnai panel emoji dan clipboard.")),
    mk.H2F(t("Typing with one hand", "Mengetik dengan satu tangan"), fig(t("One-handed mode.", "Mode satu tangan."), "hand", top=KEYS, width=0.55)),
    *mk.steps([
        t("Hold Enter until the keys move to one side.", "Tahan Enter sampai tombol-tombol bergeser ke satu sisi."),
        t("Use the arrow beside the keys to change the side.", "Pakai tanda panah di samping tombol untuk berpindah sisi."),
        t("Tap the button with the full width, or hold Enter again, to go back.", "Ketuk tombol lebar penuh, atau tahan Enter lagi, untuk kembali."),
    ]),
    mk.P(t("The phone held upright and sideways each remember their own choice.", "Posisi HP tegak dan mendatar masing-masing mengingat pilihannya sendiri.")),
    mk.H2(t("Tablets", "Tablet")),
    mk.P(t("On a tablet the letter page has Backspace and Enter at the right of the rows, a Shift key on both sides, and higher keys.",
           "Di tablet, halaman huruf punya tombol hapus dan Enter di sisi kanan baris, Shift di kedua sisi, dan tombol yang lebih tinggi.")),
    mk.H2("TalkBack"),
    mk.P(t("With Android's screen reader TalkBack, slide a finger over the keys to hear them, and lift it to type. The other characters of a key are in TalkBack's actions menu.",
           "Dengan pembaca layar TalkBack dari Android, geser jari di atas tombol untuk mendengar namanya, lalu angkat jari untuk mengetik. Karakter lain dari sebuah tombol ada di menu tindakan TalkBack.")),
]

# ---- 6 ---------------------------------------------------------------------------------
story += mk.chapter("6", "Plugin" if lang == "id" else "Plugins",
                    t("Add emoji, a clipboard history or another language, and nothing you do not use.", "Tambahkan emoji, riwayat clipboard, atau bahasa lain, tanpa hal yang tidak kamu pakai."),
                    t("Optional extras", "Tambahan opsional"))
story += [
    mk.H2F(t("Installing a plugin", "Memasang plugin"), fig(t("The plugin list, without and with plugins.", "Daftar plugin, tanpa dan dengan plugin terpasang."), "plugins-missing", "plugins-on")),
    *mk.steps([
        t(f"In {U('settings')}, tap {U('plugins')}. Under the plugin you want, tap {U('plugin_get')}.", f"Di {U('settings')}, ketuk {U('plugins')}. Di bawah plugin yang kamu mau, ketuk {U('plugin_get')}."),
        t("Download the file of the plugin and open it to install it.", "Unduh file pluginnya, lalu buka untuk memasangnya."),
        t("Open the keyboard again. The new key is there.", "Buka keyboard lagi. Tombol barunya sudah ada."),
    ]),
    mk.table([[t("Plugin", "Plugin"), t("File", "File"), t("Adds", "Menambah")],
              [U("plugin_emoji"), C("PortableKeyboard-Emoji.apk"), t("an emoji key", "tombol emoji")],
              [U("plugin_clipboard"), C("PortableKeyboard-Clipboard.apk"), t("a clipboard sign on the bar", "tanda clipboard di baris saran")],
              [U("plugin_spanish"), C("PortableKeyboard-Spanish.apk"), t("a globe key", "tombol bola dunia")]], [20, 48, 32]),
    mk.P(t(f"A plugin has no icon among the apps. The list has {U('plugin_turn_off')} and {U('plugin_remove')} for every installed one.", f"Plugin tidak punya ikon di daftar aplikasi. Di daftar plugin, setiap plugin yang terpasang punya tombol {U('plugin_turn_off')} dan {U('plugin_remove')}.")),
    mk.H2F("Emoji", fig(t("The emoji panel, and skin tones.", "Panel emoji, dan pilihan warna kulit."), "emoji", "emoji-tones", top=KEYS)),
    mk.P(t("Tap the emoji key beside the space bar. The signs at the top are the categories; the first holds the emoji you used last. Hold an emoji of a person to choose a skin tone.",
           "Ketuk tombol emoji di samping spasi. Tanda di bagian atas adalah kategorinya; yang pertama berisi emoji yang terakhir dipakai. Tahan emoji orang untuk memilih warna kulit.")),
    mk.H2F("Clipboard", fig(t("Copied texts, one of them pinned.", "Teks yang disalin, salah satunya disematkan."), "clipboard", top=KEYS, width=0.55)),
    mk.P(t(f"Tap the clipboard sign at the left of the bar, which is there while no word is being typed. Tap a text to type it. A copied text is kept for one hour. The pin beside a text keeps it until you delete it with the ×.",
           f"Ketuk tanda clipboard di sisi kiri baris saran, yang muncul saat tidak ada kata yang sedang diketik. Ketuk sebuah teks untuk mengetiknya. Teks yang disalin disimpan selama satu jam. Tanda pin di samping teks menyimpannya sampai kamu menghapusnya dengan ×.")),
    *mk.bullets([
        t(f"{U('pause', CLIP)} stops keeping new texts, until {U('resume', CLIP)}.", f"{U('pause', CLIP)} berhenti menyimpan teks baru, sampai {U('resume', CLIP)}."),
        t(f"{U('clear', CLIP)} deletes all texts that are not pinned.", f"{U('clear', CLIP)} menghapus semua teks yang tidak disematkan."),
    ]),
    mk.note("note", t("Passwords that a password manager marks as secret are not kept (Android 7 and newer), and neither is anything copied while a password field is open.",
                      "Kata sandi yang ditandai rahasia oleh pengelola kata sandi tidak disimpan (Android 7 ke atas), begitu juga apa pun yang disalin saat kolom kata sandi terbuka.")),
    mk.H2F(t("Spanish", "Bahasa Spanyol"), fig(t("Spanish, with suggestions that put in the accents.", "Bahasa Spanyol, dengan saran yang melengkapi aksennya."), "language", top=KEYS, width=0.55)),
    mk.P(t("Tap the globe key to type in Spanish, and again to return to Indonesian and English. The space bar shows the language.",
           "Ketuk tombol bola dunia untuk mengetik bahasa Spanyol, dan sekali lagi untuk kembali ke bahasa Indonesia dan Inggris. Tombol spasi menampilkan bahasanya.")),
]

# ---- 7 ---------------------------------------------------------------------------------
story += mk.chapter("7", t("Your Privacy", "Privasimu"),
                    t("What the keyboard keeps, where it keeps it, and how to delete it.", "Apa yang disimpan keyboard, di mana, dan cara menghapusnya."),
                    t("Data on the phone", "Data di HP"))
story += [
    mk.H2(t("What is never done", "Yang tidak pernah dilakukan")),
    mk.P(t("Neither the keyboard nor a plugin has the internet permission. What you type is not sent and not recorded in a log. You can check the permissions in Android's page of the app.",
           "Baik keyboard maupun pluginnya tidak punya izin internet. Yang kamu ketik tidak dikirim dan tidak dicatat di log. Izinnya bisa kamu periksa di halaman aplikasi di setelan Android.")),
    mk.H2(t("What is kept on the phone", "Yang disimpan di HP")),
    mk.table([[t("What", "Apa"), t("How long", "Berapa lama"), t("How to delete it", "Cara menghapus")],
              [t("Learned words", "Kata yang dipelajari"), t("until deleted", "sampai dihapus"), U("clear_learned")],
              [t("Copied texts (Clipboard plugin)", "Teks yang disalin (plugin Clipboard)"), t("one hour, pinned ones until deleted", "satu jam, yang disematkan sampai dihapus"), t(f"{U('clear', CLIP)}, or the × beside a text", f"{U('clear', CLIP)}, atau × di samping teks")],
              [t("Emoji used last (Emoji plugin)", "Emoji yang terakhir dipakai (plugin Emoji)"), t("the last 48", "48 terakhir"), t("remove the plugin", "hapus pluginnya")],
              [t("Settings", "Pengaturan"), t("until the app is removed", "sampai aplikasi dihapus"), t("remove the app", "hapus aplikasinya")]], [34, 32, 34]),
    mk.P(t("All of this lies in storage that other apps cannot read, and is left out of backups. If the hour of a copied text ends while the keyboard is not running, the text is deleted the next time the keyboard opens. What a removed plugin kept is deleted some minutes later, when the keyboard is next used.",
           "Semuanya ada di penyimpanan yang tidak bisa dibaca aplikasi lain, dan tidak ikut dicadangkan. Kalau batas satu jam sebuah teks habis saat keyboard tidak berjalan, teksnya dihapus saat keyboard dibuka berikutnya. Data milik plugin yang dihapus ikut terhapus beberapa menit kemudian, saat keyboard dipakai lagi.")),
    mk.H2(t("Passwords and the lock screen", "Kata sandi dan layar kunci")),
    mk.P(t("Password fields have no suggestions, no key previews, no clipboard, and teach the keyboard nothing. On the lock screen the keyboard offers no learned words and no copied texts.",
           "Kolom kata sandi tidak punya saran kata, pratinjau tombol, maupun clipboard, dan tidak mengajari keyboard apa pun. Di layar kunci, keyboard tidak menawarkan kata yang dipelajari maupun teks yang disalin.")),
]

# ---- 8 ---------------------------------------------------------------------------------
story += mk.chapter("8", t("Troubleshooting", "Mengatasi Masalah"),
                    t("Messages and symptoms, and what to do about them.", "Pesan dan gejala, serta cara mengatasinya."), t("Reference", "Rujukan"))
story += [
    mk.H2(t("Reporting a problem", "Melaporkan masalah")),
    mk.P(t(f"Report it at {C('github.com/muhammadzaini213/Portable-Keyboard/issues')} with the version, which stands at the bottom of the settings, and the version of Android. Leave out anything private.",
           f"Laporkan di {C('github.com/muhammadzaini213/Portable-Keyboard/issues')} beserta versinya, yang tertulis di bagian bawah pengaturan, dan versi Android. Jangan sertakan hal pribadi.")),
    mk.H2(t("Messages and symptoms", "Pesan dan gejala")),
    mk.table([[t("Message or symptom", "Pesan atau gejala"), t("Meaning", "Arti"), t("What to do", "Yang dilakukan")],
              [t("Another keyboard appears", "Yang muncul keyboard lain"), t("Portable Keyboard is on, but not chosen.", "Portable Keyboard aktif, tetapi belum dipilih."), t(f"Open the app and tap {U('setup_choose_button')}.", f"Buka aplikasi lalu ketuk {U('setup_choose_button')}.")],
              [Q("setup_no_settings"), t("The phone hides Android's list.", "HP menyembunyikan daftar Android."), t("Turn the keyboard on in the phone's settings.", "Aktifkan keyboard lewat setelan HP.")],
              [t("Android does not install the file", "Android menolak memasang file"), t("Installing from the browser is not allowed, or an older copy has another signature.", "Pemasangan dari browser belum diizinkan, atau salinan lama punya tanda tangan berbeda."), t("Allow it when Android asks. Otherwise remove the old copy first; its learned words are lost.", "Izinkan saat Android bertanya. Kalau tetap gagal, hapus salinan lama dulu; kata yang dipelajari ikut hilang.")],
              [t("No suggestions", "Saran kata tidak muncul"), t("The field asks for none, or they are off.", "Kolomnya tidak meminta saran, atau sarannya dimatikan."), t(f"Look at {U('suggestions')} in the settings.", f"Periksa {U('suggestions')} di pengaturan.")],
              [t("A word is always corrected", "Sebuah kata selalu dikoreksi"), t("The keyboard does not know it.", "Keyboard belum mengenalnya."), t("Press Backspace right after the correction. The word is learned.", "Tekan tombol hapus tepat setelah dikoreksi. Katanya akan dipelajari.")],
              [t("No vibration", "Tidak ada getaran"), t("It is off in the phone's settings.", "Getaran dimatikan di setelan HP."), t("Turn on vibration for touch in the phone's settings.", "Nyalakan getaran sentuhan di setelan HP.")],
              [Q("plugin_failed"), t("A plugin crashed.", "Sebuah plugin mengalami crash."), t(f"In {U('plugins')}, tap {U('plugin_try_again')}, or install a newer version.", f"Di {U('plugins')}, ketuk {U('plugin_try_again')}, atau pasang versi yang lebih baru.")],
              [Q("plugin_old"), t("The plugin is too old.", "Pluginnya terlalu lama."), t("Download it again.", "Unduh ulang pluginnya.")],
              [Q("plugin_keyboard_old"), t("The keyboard is too old.", "Keyboardnya terlalu lama."), t("Update the keyboard.", "Perbarui keyboardnya.")],
              [Q("plugin_other_key"), t("The file comes from somebody else.", "File itu berasal dari pihak lain."), t("Remove it, and download plugins only from this project.", "Hapus, dan unduh plugin hanya dari proyek ini.")]], [34, 30, 36]),
]

mk.build(story)
