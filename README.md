# Text Status

A small personal Android app that turns typed text into WhatsApp-status-style images (1080x1920 PNG) with colored or gradient backgrounds.

- Kotlin + Jetpack Compose, Android 8.0+ (minSdk 26)
- Fully offline: no network permission, no accounts, no analytics
- Arabic and English UI, 8 bundled fonts (4 Arabic, 4 English), RTL and diacritics (tashkeel) support
- Backgrounds: 20 colors, custom color, 2-color gradients, random harmonious colors
- Controls: font, weight, size, line spacing, alignment, undo/redo, saved designs, dark/light mode
- Export to the gallery (Pictures/Text Status) or share

## About this project

This is a hobby project by Mohammad El-deeb (Structural Engineering student). It was written with the help of an AI assistant (Claude). It is a small app: it has no dependents, no external contributors and no published releases or downloads. It has been tried on one phone by its author, and has no automated tests.

## Build

JDK 17 and Android SDK 34. Run `./gradlew assembleRelease` (or open in Android Studio). The release build is unsigned; sign it with your own key. No signing key is included in this repository.

## Code

- `Model.kt`: design data, fonts, colors
- `Renderer.kt`: one routine draws both the preview and the export
- `Ui.kt`: Compose screens
- `Store.kt`: persistence, undo/redo
- `Export.kt`: save to gallery, share

## Licenses

Code: MIT (see `LICENSE`). Fonts: SIL Open Font License; each license is in `app/src/main/assets/licenses`. Fonts: Cairo, Tajawal, Amiri, Noto Naskh Arabic, Noto Sans Arabic, Poppins, Lora, Bebas Neue.
