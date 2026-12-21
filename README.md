# iOS Keyboard for Android

An Android keyboard (a real `InputMethodService`) with an iOS 26-inspired design: refined rounded keys, a prediction bar, accent popups, configurable haptics, light and dark themes, English and Arabic, plus an optional translucent **Liquid Glass** style.

Written in Kotlin, no third-party libraries, no network access, no analytics. The only
permission it asks for is the one every keyboard must have (`BIND_INPUT_METHOD`).

## Install

1. Download `app-debug.apk` from the [Releases](../../releases) page (or the APK artifact
   of the latest Actions run).
2. Open it on the phone and allow installing from that source when Android asks.
3. Settings -> System -> Languages & input -> On-screen keyboard -> **Manage keyboards**,
   turn on **iOS Keyboard**.
4. In any text field, tap the keyboard-switch button in the navigation bar and pick
   **iOS Keyboard**.
5. Open the app itself for the style switch (Flat / Liquid Glass) and the autocorrect
   toggle.

## What it does

- **Layouts**: English QWERTY and Arabic, with a globe key that switches between them.
  Arabic rows follow the standard Arabic keyboard order and type right to left.
- **Layers**: letters, numbers and symbols, with `123` / `#+=` / `ABC` keys.
- **Shift**: tap for one capital, tap again for caps lock, tap again to turn it off.
  Shift turns itself on at the start of a sentence when the app asks for it.
- **Key popup**: press and hold a letter to get its accents (Arabic: hamza forms,
  taa marbuta, diacritics). Slide to the character you want and let go.
- **Haptics** on key presses (can be disabled in settings), **backspace auto-repeat** after a short hold.
- **Suggestions**: a prediction bar fed by a bundled frequency list (15,000 English and
  15,000 Arabic words). Tapping a suggestion commits it with a space.
- **Autocorrect** on space: a word that is not in the list and is one edit away from a
  common word gets replaced. It only fires for words of three letters or more, and words
  you type are remembered for the session.
- **Themes**: light and dark follow the system setting. The setup screen includes a keyboard preview and appearance / typing preferences.
- **Input privacy**: password, numeric, and other non-text fields do not use composing suggestions or autocorrection. Email and URL fields do not use autocorrection.
- **iOS-style toolbar**: quick access to emoji, clipboard paste, language switching, settings, and appearance.
- **Emoji picker**: offline emoji categories with one-tap insertion and backspace.
- **Multi-touch typing**: tracks independent Android touch pointers so two or more fingers can press separate keys without dropping a press.
- **Hold-to-delete**: backspace repeats while held, removes selected text, and switches to previous-word deletion on a longer hold.
- **In-app test playground**: the setup app includes a real editable text field for testing Arabic, English, multi-touch, backspace, and emoji with the installed IME.
- **iOS 26-inspired app identity**: refreshed blue glass launcher icon and a redesigned setup screen.
- **Rebuilt iOS-inspired key styling**: tuned key proportions, spacing, corner radii, shadows, light/dark palettes and translucent glass surfaces.
- **Key click audio**: optional short Android system click feedback on key presses and prediction selection, controlled from app settings and respecting system sound settings.
- **Multi-touch visual feedback**: each simultaneously held key is highlighted independently.
- **Typing feedback controls**: independent switches for key sound and haptic feedback.
- **Editor-aware layouts**: number fields open a numeric layout, phone fields open a centered dial pad, and the return key follows the editor action (Go, Search, Send, Next, Done).
- **Compact key geometry**: reduced key height and spacing, dedicated comma / space / period keys, and a consistent layout across English and Arabic.

## Liquid Glass

Two styles, switched in the app:

- **Flat** - the classic iOS look: opaque white/grey keys on a grey background.
- **Liquid Glass** - translucent keys with a soft sheen, a light hairline border and a
  see-through bar, so the app behind shows through.

Real background blur is used **on Android 12 (API 31) and newer**: the keyboard window is
translucent and asks the system for cross-window blur (`windowBlurBehindEnabled`,
`blurBehindRadius`), which blurs whatever the app behind the keyboard is drawing.
Two honest limits:

- Blur only appears when the app behind the keyboard allows it. Apps that draw their own
  opaque window, or that disable blur, show the frosted translucent look instead.
- On Android 11 and older there is no cross-window blur at all, so the glass style is a
  translucent frosted gradient. Nothing is faked to look like a blur.

## What it cannot do

Apple's autocorrect and prediction engine is proprietary and closed. This keyboard has
its own dictionary-based predictor instead: it is good at common words and one-keystroke
typos, but it is not Apple's engine and does not claim to be. No Apple artwork, fonts or
assets are copied; the look is rebuilt from shapes and the system font.

## Build

```bash
# needs JDK 17, Gradle 8.7, and Android SDK platform 35
gradle assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk` (version 1.2.0).

`.github/workflows/build.yml` does the same on every push to `main`, uploads the APK as
a workflow artifact and attaches it to the `v1.0.0` release, so no local Android Studio
is needed.

## Layout of the code

```
app/src/main/assets/keyboard.json     metrics, the four themes, and every key of every layout
app/src/main/assets/en_words.txt      frequency-ordered English words
app/src/main/assets/ar_words.txt      frequency-ordered Arabic words
.../IosImeService.kt                  the InputMethodService: state, InputConnection, blur
.../KeyboardView.kt                   draws keys, glyphs, popup, glass; handles touch
.../SuggestionStrip.kt                the prediction bar
.../Predictor.kt                      prefix suggestions and one-edit autocorrect
.../LayoutStore.kt                    parses keyboard.json
.../SetupActivity.kt                  style picker and setup steps
tools/render_preview.py               renders the keyboard from keyboard.json to PNG
```

`keyboard.json` is the single source of truth for the design: the app draws from it, and
`tools/render_preview.py` renders the same numbers with headless Chrome so the layout can
be checked without a device.

## Word lists

`en_words.txt` and `ar_words.txt` are the most frequent words from the
[FrequencyWords](https://github.com/hermitdave/FrequencyWords) lists (derived from
OpenSubtitles), filtered to letters only and trimmed to 15,000 entries each.
