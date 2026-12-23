# Keyboard

## Layouts

Letters (rows are 10, 9 and 7 letters wide; the second row is indented by half a key):

```
q w e r t y u i o p
 a s d f g h j k l
⇧ z x c v b n m ⌫
?123  ,  space  .  ⏎
```

Symbols (`?123`; `ABC` goes back):

```
1 2 3 4 5 6 7 8 9 0
@ # $ _ & - + ( ) /
=\< * " ' : ; ! ? ⌫
ABC  ,  space  .  ⏎
```

`=\<` opens the second symbol page, which comes in `v0.2.0`. Until then the slot is left out
and the other keys of that row share its space.

Number, phone and date fields open on the symbol page.

## Touch

- A letter is typed when the finger **lifts**, on the key under the finger at that moment.
- **Fast typing:** when a second finger lands while the first is still down, the first key is typed at once. No letter is lost and the order is kept.
- There are no dead gaps: a touch between two keys goes to the nearest one.
- Backspace acts on touch down and repeats while held (first after 400 ms, then every 50 ms). It deletes the selection if there is one, and never half an emoji.
- A cancelled gesture types nothing.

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
