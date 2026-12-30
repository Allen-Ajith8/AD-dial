# AD Phone

An iOS-inspired **Liquid Glass** phone dialer for **Android 14+ (ARM64)** — powered by a fast **Rust** core, real-time GPU blur shaders, true **3-layer Contact Poster depth compositing**, and **100% private on-device processing**.

> **Tiny APK & updates:** Only **~2.45 MB** per install/update. The heavy HD AI depth & matting models are an optional one-time download stored locally across updates.

---

## Screenshots

| Incoming Call *(preview)* | During a Call *(preview)* | Calls & Recents *(preview)* |
| :---: | :---: | :---: |
| ![Incoming Call](docs/screenshots/incoming-call.jpg) | ![During a Call](docs/screenshots/active-call.jpg) | ![Calls and Recents](docs/screenshots/recents.jpg) |

| Keypad *(on device)* | Settings *(on device)* |
| :---: | :---: |
| ![Keypad](docs/screenshots/keypad.png) | ![Settings](docs/screenshots/settings.png) |

<sub>*Incoming Call, During a Call, and Calls & Recents are privacy-safe illustrative previews with fictional demo contacts. Keypad and Settings are real captures from a OnePlus 12R running AD Phone.*</sub>

---

## Why AD Phone?

- **Fast & Lightweight** — Layouts, navigation, search, T9 matching, filtering, and call priority run in **Rust** (`src/lib.rs`). Final APK is **2.45 MB**.
- **True 3-Layer Contact Posters** — Layer 3 (original photo + scrim) → Layer 2 (caller name with custom position, size & spacing) → Layer 1 (razor-sharp foreground person cutout via on-device **MODNet + Depth Anything V2**).
- **Liquid Glass & Spring Motion** — Real `Choreographer` damped spring animations, frosted glass blur, AGSL dual-light shading (`src/glass.agsl`), and tactile press feedback on every button.
- **Private by Design** — Zero ads, zero tracking, zero bundled cloud services. Contact posters, call history, filters, and recordings stay on your device.
- **Built-in GitHub Updates** — Check, download, and install slim **~2.45 MB** updates directly from **Settings → About → Software Update** with automatic update notifications.

---

## Key Features

- **Calling & Audio**: Looping ringtone & vibration (`CallRinger`) honoring Normal / Vibrate / Silent modes, instant silence on **any volume button**, proximity screen-off wake lock, call waiting, hold/swap/merge, and `CallEndpoint` audio device picker.
- **Contact Poster Studio**: Pinch-to-zoom framing, **Auto / Matte / Depth / Manual** depth modes, individual **Position**, **Size**, and **Spacing** sliders with `−`/`+` step buttons and per-control **Reset**.
- **Calls, Contacts & Keypad**: Grouped recents, swipe-to-delete, A–Z section headers with haptic right-edge index scrubber, live T9 keypad matching, editable digits, voicemail long-press `1`, and instant-load directory caching.
- **Block & Filter**: Block private/unsaved numbers, custom Blocklist/Allowlist/Prefixes, optional Android `CallScreeningService`, and local blocked history.
- **Call Recording & Alerts**: Foreground-service microphone call recording, optional Live Alerts on Android 16+, custom per-contact ringtones, and edge lighting.
- **Appearance**: Light / Dark / System themes, keypad alignment (Center / Left / Right), and clean iOS-style grouped Settings pages with ColorOS-style anchored popups.

---

## How to Install

1. Go to the **[Latest Release](https://github.com/Allen-Ajith8/AD-dial/releases/latest)** on GitHub.
2. Download **`AD-Phone.apk`** (~2.45 MB) and open it on your Android 14+ ARM64 phone *(allow **Install unknown apps** if prompted)*.
3. Open **AD Phone**:
   - First, it asks to become your **Default Phone app**.
   - Next, it asks for essential permissions (Contacts, Call Log, Phone, Microphone, Notifications, Bluetooth) in one step.
4. *(Optional — HD Depth Effect)* Go to **Settings → About → AI Depth Models** and tap **Download Models (~51 MB)** once. The models stay on your phone permanently across all future app updates. Until downloaded, the built-in lightweight portrait model still works offline.

### Updating Later

Open **Settings → About → Software Update** and tap **Check for Updates**:
- **Green (`✓ Up to date`)** — you’re on the latest release.
- **Yellow (`Update available`)** — shows release notes and a one-tap **Download & Install** button (~2.45 MB).

---

## Building from Source

### Requirements
- **PowerShell 7.4+** (or Windows PowerShell 5.1 with `System.IO.Compression.FileSystem` loaded)
- **Rust stable** with `aarch64-linux-android` target + `cargo-ndk`
- **Android SDK** platform `36`, build-tools `36.0.0`, NDK `28`
- **JDK 17+** (`ANDROID_HOME` and `JAVA_HOME` configured)

### Build Debug APK
```powershell
./build.ps1
```
Runs Rust unit tests (`cargo test --locked`), builds the ARM64 Rust library, compiles Java, fetches & SHA-256 verifies **LiteRT 1.4.2**, and writes a signed APK to **`out/AD-Phone.apk`**.

> Keep `out/debug.jks` locally to sign compatible updates. For a production release build, set `AD_KEYSTORE`, `AD_ALIAS`, `AD_STORE_PASS`, and `AD_KEY_PASS` and run `./build.ps1 -Release` (output in `out/release/`).

### Device Checks
Run the standalone synthetic test APK (no phone, contacts, or call-log permissions):
```powershell
./build.ps1 -DeviceChecks
adb install -r out/device/AD-Phone.apk
adb shell am start -W -n dev.ad.phone.checks/dev.ad.phone.DeviceChecks
adb logcat -d -s AdPhoneChecks
adb uninstall dev.ad.phone.checks
```

---

## Optional Caller Directory

**Settings → Privacy → Caller directory** accepts any compatible HTTPS endpoint you host. No credentials or public directory ship with AD Phone. It sends `{"number":"+91…"}` via POST only after an empty contact lookup for eligible incoming Indian numbers, with redirects disabled.

---

## License

**MIT License** — Copyright © 2026 **Allen Ajith**. See [LICENSE](LICENSE).
