# Keyboard

## Layouts

**The reference for key positions is Google Keyboard (Gboard), English QWERTY.** Keys for things
this keyboard does not have (voice, translate, GIF) are left out, not replaced.

Letters (rows are 10, 9 and 7 letters wide; the second row is indented by half a key):

```
q w e r t y u i o p
 a s d f g h j k l
⇧ z x c v b n m ⌫
?123  ,  space  .  ⏎
```

With the [Emoji plugin](PLUGINS.md#emoji-plugin), its key stands between the comma and the space bar.

Symbols (`?123`; `ABC` goes back):

```
1 2 3 4 5 6 7 8 9 0
@ # $ _ & - + ( ) /
=\< * " ' : ; ! ? ⌫
ABC  ,  1234  space  .  ⏎
```

`1234` opens the number pad:

```
+  1  2  3  %
-  4  5  6  space
*  7  8  9  ⌫
ABC , ?123  0  = .  ⏎
```

`=\<` opens the second page; `?123` goes back:

```
~ ` | • √ π ÷ × § ∆
£ ¢ € ¥ ^ ° = { } \
?123 % © ® ™ ✓ [ ] ⌫
ABC  <  space  >  ⏎
```

## Field types

| Field | Page |
|---|---|
| Number | big digits with `-` `,` `.` and space |
| Phone | big digits with `-` `+` `*` `#` |
| Date and time | big digits with `/` `:` `-` and space |
| E-mail | letters with `@` in place of the comma |
| Web address | letters with `/` in place of the comma |

`ABC` on a symbol page goes back to the page the field started with.

## Space bar

- Slide along it to move the cursor, one place per 9 dp. A slide types no space.
- The cursor stops at the ends of the text and never jumps to another field. It moves over an emoji as a whole, and follows the direction you slide in right-to-left text too.
- A long press opens Android's keyboard picker.

## Touch

- A letter is typed when the finger **lifts**, on the key under the finger at that moment.
- **Fast typing:** when a second finger lands while the first is still down, the first key is typed at once. No letter is lost and the order is kept.
- There are no dead gaps: a touch between two keys goes to the nearest one.
- Backspace acts on touch down and repeats while held (first after 400 ms, then every 50 ms). It deletes the selection if there is one, and never half an emoji.
- A cancelled gesture types nothing.

## Long press and previews

- Holding a key for 350 ms opens its alternatives above it: the digit on the top letter row, accents, and related punctuation. Slide sideways to choose, lift to type.
- The first alternative sits right above the key. The others go to the right, or to the left for keys on the right half.
- The digits are shown small in the corner of the top row. Other alternatives have no hint, to keep the keys calm.
- A pressed character key shows a preview above it. **Password fields show no previews.**
- Previews and alternatives are drawn in a see-through strip above the keys. Touches on that strip go to the app behind it.

## Feedback

- Every key vibrates on touch down, through Android's own keyboard feedback: no permission, and the phone's vibration settings still apply.
- Key sounds are off by default. When on, they play at the phone's default volume for key sounds.

## Settings

| Setting | Default |
|---|---|
| Vibrate on key press | on |
| Sound on key press | off |
| Show a preview of the pressed key | on |
| Suggestions | on |
| Automatic correction | on |
| Learn new words, and a button to clear them | on |
| App language: phone, English, Indonesian | phone |

A change applies the next time the keyboard opens. Settings open from the app and from Android's
keyboard list. They are kept in device-protected storage, so the keyboard also works for the
screen lock password right after a restart; nothing private is stored there.

## Shift

| State | Look | Changes to |
|---|---|---|
| Off | outline arrow | one tap: once |
| Once | gold arrow | off after one letter |
| Locked | gold key | a double tap (within 300 ms) locks; one tap unlocks |

Shift turns itself on at the start of a sentence when the field asks for it
(`getCursorCapsMode`). It never overrides a lock.

## Enter

The key follows the field: Go, Search, Send, Next, Done, Previous, or a new line. A field with
`IME_FLAG_NO_ENTER_ACTION`, or without an action, gets a new line.

## Theme

Dark-gold is the default and does not follow the system.

| Token | Value | Use |
|---|---|---|
| `bg` | `#1b1b1b` | keyboard background |
| `panel` | `#2d2d2d` | function keys |
| `panel2` | `#3a3a3a` | letter keys |
| `pressed` | `#4a4a4a` | a pressed key |
| `accent` | `#fed001` | Enter key, active Shift |
| `on_accent` | `#1a1a00` | text on gold |
| `text` | `#f2f2f2` | key labels |
| `muted` | `#9a9a9a` | hints |

## Sizes

- A row is 54 dp high in portrait and 40 dp in landscape.
- The system navigation bar never covers the keys.
- In landscape the keyboard does not switch to full-screen editing.
