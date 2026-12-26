<div align="center">
  <img src="app/src/main/res/drawable/img_spacewalk_orb_logo.png" width="112" alt="SpaceWalk Logo" />
  <h1>SpaceWalk</h1>
  <p><strong>v0.5.3</strong> — Calm obsidian voice & screen assistant for Android.<br />
  <strong>Gemini Live (BYOK) · 126+ AI Providers · Zero lock-in</strong></p>

  <p>
    <a href="https://github.com/SanchitKumaRR/SpaceWalk/releases/tag/v0.5.3">
      <img src="https://img.shields.io/badge/release-v0.5.3-45D0F5?style=flat-square" alt="Release v0.5.3" />
    </a>
    <img src="https://img.shields.io/badge/platform-Android%207.0%2B-9B7CE8?style=flat-square" alt="Android 7.0+" />
    <img src="https://img.shields.io/badge/BYOK-100%25%20Private-2BD576?style=flat-square" alt="100% BYOK" />
  </p>

  <p>
    Made by <strong>Sanchit Kumar</strong> (<a href="https://github.com/SanchitKumaRR">github.com/SanchitKumaRR</a>)<br />
    ⭐ <strong>Star at <a href="https://github.com/SanchitKumaRR/SpaceWalk">github.com/SanchitKumaRR/SpaceWalk</a></strong>
  </p>
</div>

---

## Download (v0.5.3)

Get the latest APK from **[GitHub Releases — v0.5.3](https://github.com/SanchitKumaRR/SpaceWalk/releases/tag/v0.5.3)**.

### Installing on Android 13+ (Allow Restricted Settings)

If Android greys out **Accessibility** after sideloading the APK:

1. Open **App info** for **SpaceWalk** (or tap **Open App info** right inside SpaceWalk's Setup / Phone check).
2. Tap **⋮** (three-dot menu, top right) → **Allow restricted settings**.
3. Go back to **Settings → Accessibility → SpaceWalk → Turn on**.

---

## What's New in v0.5.3

- **Iridescent Obsidian Orb Theme & Logo** — Custom cyan-violet glass orb launcher icon and deep obsidian UI (`#06070B`) with cyan (`#45D0F5`) and orchid-violet (`#9B7CE8`) accents.
- **Gemini Live (BYOK WebSocket Audio)** — Real-time bidirectional voice streaming directly with your own Google Gemini API key (`AIza...`), voice selector (`Puck`, `Kore`, `Aoede`, `Charon`, `Fenrir`), mute, live transcripts, and text input.
- **126+ AI Providers Directory** — Searchable catalog covering frontier APIs, gateways, fast inference hosts, regional clouds, and keyless local servers (Ollama, LM Studio, vLLM, llama.cpp, etc.).
- **Clean, Focused Workspace** — Preset prompts and extra clutter removed from the home screen; **Arena** tab removed for a streamlined 4-tab bar (**SpaceWalk · Studio · Reports · Settings**).
- **Allow Restricted Settings Guidance** — Built-in instructions and direct **Open App info** button inside both Setup and Phone check when Accessibility is unavailable.

---

## Features

- **100% BYOK (Bring Your Own Key)** — No hardcoded API keys, no account required, no forced backend.
  - Auto-detects key prefixes (`AIza...`, `sk-or-...`, `sk-...`, `nvapi-...`, `gsk_...`, `xai-...`, `csk-...`, `sk-ant-...`, `hf_...`, `pplx-...`, `r8_...`).
  - Verifies your key with a single harmless request before saving.
  - Encrypted on-device using **Android Keystore (AES-256-GCM)**.
- **Step-by-Step Setup Wizard** — Guides through microphone permission, BYOK provider selection, Accessibility & Overlay permissions, and readiness checks.
- **Floating Bar & Screen Control** — Compact floating bar above other apps with voice, stop/interrupt, screen inspection, and approval gates before sensitive actions.
- **Built-in Tools** — Interactive drawing canvas, big-integer math / code console, reports viewer, and one-tap context erase.

---

## Repository Structure

```text
SpaceWalk/
├── .github/
│   └── workflows/
│       └── android-debug-apk.yml   # GitHub Actions APK build
├── app/
│   ├── build.gradle.kts            # versionName = "0.5.3"
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/   # Kotlin + Jetpack Compose source
│       │   └── res/                # Iridescent orb icon, strings, themes
│       └── test/java/com/example/  # Unit & Robolectric tests
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── .env.example
├── .gitignore
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── README.md
└── settings.gradle.kts
```

---

## Build From Source

```bash
git clone https://github.com/SanchitKumaRR/SpaceWalk.git
cd SpaceWalk
./gradlew :app:assembleDebug
```

Open in **Android Studio** to run directly on an Android 7.0+ device or emulator.

To run local JVM tests:

```bash
./gradlew :app:testDebugUnitTest
```

---

## Security & Privacy

- API keys are **never** hardcoded or committed.
- All keys stay encrypted on your phone via **Android Keystore AES-256-GCM** and are sent only to the provider you select.
- Voice and screen data stay local unless you explicitly start a Gemini Live session or send a prompt.

---

<div align="center">
  Made by <strong>Sanchit Kumar</strong> · <a href="https://github.com/SanchitKumaRR">github.com/SanchitKumaRR</a><br />
  ⭐ Star at <a href="https://github.com/SanchitKumaRR/SpaceWalk">github.com/SanchitKumaRR/SpaceWalk</a>
</div>
