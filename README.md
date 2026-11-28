<p align="center">
  <img src="glyphforge-logo.svg" alt="GlyphForge Logo" width="144" height="144" />
</p>

<h1 align="center">GlyphForge</h1>

<p align="center">
  <strong>Pro Gamer Tag, Unicode Nickname Forge &amp; AI Identity Studio for Android</strong>
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android%20(API%2024%E2%80%9336)-22D3EE?style=flat-square&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4.21-A855F7?style=flat-square&logo=kotlin&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-10B981?style=flat-square&logo=jetpackcompose&logoColor=white" />
  <img alt="Firebase AI Logic" src="https://img.shields.io/badge/AI-Firebase%20AI%20Logic-F59E0B?style=flat-square&logo=firebase&logoColor=white" />
</p>

---

**GlyphForge** is a Jetpack Compose Material 3 Android application for crafting stylized gamer tags, clan handles, and social bios with game-safe Unicode compatibility validation, an interactive custom studio, an AI identity coach (**GlyphMuse**), HD graphic card gallery export, a persistent Clipboard Manager overlay, and system Share Sheet integration.

---

## Core Features

### 1. Instant Generator (`GeneratorScreen`)
- **Curated Vibe Feed:** Browse dozens of Unicode presets filtered across `All Vibes`, `Signature`, `Pro / Clan`, `Royal & Wings`, `Kaomoji`, and `Aesthetic / Bio`.
- **Smart Word Split:** Automatically splits compound names (e.g., `Star + gazer`, `Shadow + Wolf`) to style each word cleanly or insert custom dividers.
- **Clan Tags & Free Fire Invisible Space:** Prepend clan tags and copy the Free Fire invisible Hangul Filler space (`ㅤ`, `U+3164`) with one tap.
- **Session History:** Records finalized nicknames when pressing **Done / Enter** (plus randomizer, shuffle, Studio edits, and Muse suggestions), with recall and one-tap copy/share.
- **Theme Toggle:** Switch seamlessly between the **Cyber-Forge Dark** (`ObsidianBg`, `ElectricCyan`, `PlasmaViolet`) and clean **Light** Material 3 palettes.

### 2. Game Compatibility Filter (`GameCompatibilityPanel`)
Live UTF-16 character length metering, visual grapheme counting, and automatic glyph validation tailored to popular games and social platforms:

| Profile | Max UTF-16 Length | Rules Enforced |
| :--- | :---: | :--- |
| **Free Fire** | `12` | No ASCII spaces (`U+3164` substitution), no emojis, blocks unsupported supplementary math (`U+1D400–U+1D7FF`) & tile blocks |
| **PUBG / BGMI** | `14` | Blocks combining diacritics/overlays (`U+0300–U+036F`, `U+20D0–U+20FF`), math blocks, and emojis |
| **COD Mobile** | `14` | Replaces spaces with `_`, blocks combining marks/overlays, math blocks, and emojis |
| **Discord** | `32` | Full Unicode & emoji support |
| **Insta Bio** | `30` | Full Unicode & decorative symbols support |

### 3. Custom Studio (`StudioScreen`)
Build unique tags layer-by-layer with real-time game previews:
- **5 Builder Tabs:** `Frames` (`All`, `Royal`, `Cyber`, `Kaomoji`, `Clan`), `Fonts`, `Letter Swap` (per-character overrides), `Dividers`, and `FX & Pad` (combining overlays, digit styles, case transforms, and left/right symbol padding).
- **In-Game Preview Modes:** Preview your tag in `Plain`, `Lobby HUD`, `Kill Feed`, and `Profile Bio` layouts.
- **One-Tap Sanitize:** Automatically strip unsupported glyphs when targeting strict game profiles.

### 4. GlyphMuse AI Coach (`MuseScreen`)
A warm, conversational identity coach powered by **Firebase AI Logic** (protected by Firebase App Check) that asks guiding questions and proposes personality-matched stylized nicknames ready to copy, favorite, share, or open directly in Studio.
- Supports **Firebase AI Logic** out of the box (no API key required).
- Optional bring-your-own-key support for **Google Gemini API**, **OpenAI API**, and **Anthropic Claude API**, encrypted locally using **Android Keystore AES-256-GCM** (`SecureAiSecretStorage`).

### 5. Nickname Vault & Bulk Operations (`VaultScreen`)
- **Three Organized Tabs:** `Saved` favorites, `Copied` history, and `Session` history backed by Jetpack DataStore Preferences (`VaultRepository`).
- **Bulk Copy & Bulk Share:** Multi-select via long-press or the select toggle (`Select All`, `Deselect All`, `Copy (N)`, `Share (N)`) across Vault tabs and the Generator Session History panel.

### 6. Clipboard Manager Overlay (`ClipboardManagerSheet`)
- Accessible via the floating **Clipboard** FAB (and from the Muse header) without losing your current screen.
- Automatically tracks recent copied nicknames, lets you **pin favorite tags** across sessions, import text from the system clipboard, **Copy All** or **Share All** pinned nicknames, and export cards directly.

### 7. HD Image Card Export & System Share Sheet
- **Save Image Card (`NicknameCardExporter`):** Renders the selected nickname onto a high-resolution styled graphic card (`CardArtTheme` presets + optional metadata badges) and saves it to `Pictures/GlyphForge` via scoped `MediaStore` (with runtime `WRITE_EXTERNAL_STORAGE` handling only on Android 9 and below).
- **System Share Sheet (`NicknameShareHelper`):** Zero-permission `Intent.ACTION_SEND` + `Intent.createChooser` integration across Generator, Studio, Muse, Vault, Session History, and Clipboard Manager with rich `EXTRA_TITLE`, `EXTRA_SUBJECT`, and `ClipData` previews.

---

## Tech Stack & Architecture

- **Language:** Kotlin (`2.4.21`) with Coroutines & `StateFlow` (`collectAsStateWithLifecycle`)
- **UI Framework:** Jetpack Compose + Material Design 3 (`androidx.compose.material3`), Edge-to-Edge (`enableEdgeToEdge`), adaptive `NavigationBar` / `NavigationRail`, and responsive grids for phones, foldables, and tablets
- **Navigation:** Jetpack Navigation Compose (`ROUTE_GENERATOR`, `ROUTE_STUDIO`, `ROUTE_MUSE`, `ROUTE_VAULT`)
- **Persistence & Security:** Jetpack DataStore Preferences, Android Keystore (`AES/GCM/NoPadding`) for optional 3P API secrets, Firebase App Check (Play Integrity / Debug)
- **AI & Networking:** Firebase AI Logic (`com.google.firebase:firebase-ai`) + OkHttp (`4.10.0`) for optional direct provider endpoints
- **Performance:** Lightweight startup splash transition (`StartupSplashScreen`), LRU feed cache (`NicknameStylizerEngine`), `Dispatchers.Default` UI state pipeline, and lazy `MuseViewModel` initialization
- **Testing:** JUnit 4 + Robolectric (`4.16.1`) + `kotlinx-coroutines-test`

---

## Project Structure

```text
├── glyphforge-logo.svg                       # Project emblem SVG logo
├── README.md                                 # Project documentation
├── app/src/
│   ├── main/
│   │   ├── AndroidManifest.xml
│   │   ├── res/                              # Adaptive launcher icons, banner drawables, strings, fonts
│   │   └── java/com/example/
│   │       ├── MainActivity.kt               # Edge-to-edge host, navigation, clipboard/share/export orchestration
│   │       ├── ai/
│   │       │   ├── AppCheckHelper.kt         # Firebase App Check initialization
│   │       │   ├── NicknameMuseService.kt    # Firebase AI Logic & direct AI provider client
│   │       │   └── SecureAiSecretStorage.kt  # Android Keystore AES-256-GCM key vault
│   │       ├── data/
│   │       │   └── VaultRepository.kt        # DataStore persistence for favorites, history, pins & prefs
│   │       ├── domain/
│   │       │   ├── engine/
│   │       │   │   └── NicknameStylizerEngine.kt  # Unicode stylizer, word splitter, compatibility & LRU cache
│   │       │   └── model/
│   │       │       └── StylizerModels.kt     # Game profiles, fonts, frames, dividers, overlays & bulk helpers
│   │       └── ui/
│   │           ├── components/
│   │           │   ├── CardExportDialog.kt
│   │           │   ├── ClipboardManagerSheet.kt
│   │           │   ├── CommonComponents.kt
│   │           │   └── StartupSplashScreen.kt
│   │           ├── export/
│   │           │   ├── NicknameCardExporter.kt  # Canvas HD PNG renderer & MediaStore saver
│   │           │   └── NicknameShareHelper.kt   # Sharesheet payload builder & launcher
│   │           ├── screens/
│   │           │   ├── GeneratorScreen.kt
│   │           │   ├── MuseScreen.kt
│   │           │   ├── StudioScreen.kt
│   │           │   └── VaultScreen.kt
│   │           ├── state/
│   │           │   ├── GlyphForgeViewModel.kt
│   │           │   └── MuseViewModel.kt
│   │           └── theme/
│   │               ├── Color.kt
│   │               ├── Theme.kt
│   │               └── Type.kt
│   └── test/java/com/example/
│       ├── AesGcmCryptoTest.kt               # Encryption & secret storage unit tests
│       └── NicknameStylizerEngineTest.kt     # Engine, compatibility, bulk, export, pin & share unit tests
└── gradle/libs.versions.toml                 # Centralized Gradle version catalog
```

---

## Build & Run

### Prerequisites
- **Android SDK:** Compile SDK `36` (`minSdk 24`, `targetSdk 36`)
- **JDK:** Java 11+
- **Optional Firebase / AI Configuration:**
  - Place your Firebase project configuration at `app/google-services.json` for Firebase AI Logic and App Check.
  - Custom third-party secrets (if configured via Gradle Secrets plugin) can be declared in `.env` following `.env.example` without committing secrets to version control.

### Commands

```bash
# Build Debug APK
gradle :app:assembleDebug

# Run local JVM unit & Robolectric tests
gradle :app:testDebugUnitTest
```
