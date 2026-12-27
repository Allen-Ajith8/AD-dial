# AD Phone

Android 14+ ARM64 prototype, package `dev.ad.phone`. The Doc directory describes the previous project.

Run `./build.ps1` in PowerShell 7.4+ from this directory. Use Rust stable with the aarch64-linux-android target, cargo-ndk, Android SDK platform 36, build tools 36.0.0, NDK 28 and a JDK (tested with 26). Set ANDROID_HOME and JAVA_HOME if installed elsewhere. The script runs the Rust tests and creates a debug signed out/AD-Phone.apk. Keep out/debug.jks locally to sign updates. The debug key is unsuitable for distribution.

Rust in src/lib.rs handles layouts, navigation, keypad, filtering and call priority. Android in app/src/main/java/dev/ad/phone renders the rows, queries providers, handles permissions and forwards Telecom events. src/glass.agsl shades control surfaces with a gradient fallback. Caller directory networking is opt-in.

The first build fetches LiteRT 1.4.2 from Google Maven and verifies SHA-256 checksums. Offline builds can reuse both verified AARs in vendor/.

For a signed release set AD_KEYSTORE, AD_ALIAS, AD_STORE_PASS and AD_KEY_PASS in your local environment. Run `./build.ps1 -Release` and find the verified APK in out/release/. Preserve the original signing identity for updates. CI builds both debug packages on Windows.

## Using AD Phone

- Choose History from Calls or Settings for pages of 40 rows, with filters by date, call type and available SIM. Open a number for Preferred Line and private Call Notes. The contact editor's notes field belongs to the contact account and may sync.
- Long-press a favorite to move it. Manage Contacts supports local groups, sharing selected names and numbers as vCards, and reviewing exact shared numbers. Linking a pair requests Android aggregation. A shared number can belong to different people, so review both entries first.
- Settings → Appearance offers three reusable background posters, themes and keypad alignment. Privacy exports a limited JSON backup of theme, edge lighting, vibration, speaker and follow-up preferences. It excludes phone numbers, recordings, photos, filters, automatic answering and directory configuration.
- Block & Filter retains up to 100 local filter events. Allowlist rules take priority. Android screening is optional and requires the screening role and the separate screening switch. Calls can still pass through if Android cannot provide a number.
- Enable post-call shortcuts under Answer & End Calls to offer callback, message and notes on unlocked foreground calls. A busy result also offers one cancellable retry after ten seconds. Microphone recordings may omit one or both voices. Check consent before recording. Open Call Recording → Recordings for the player and sharing chooser.
- During an active call, More offers participant controls, bidirectional video upgrade and real-time text when the carrier exposes the relevant capabilities. Video asks before opening the front camera. Leaving the video screen requests audio only. Text is transmitted as you type.

### Optional directory

Settings → Privacy → Caller directory accepts a compatible HTTPS endpoint. No public directory, subscription or credentials ship with the app. Enabling it shares the caller's number and your IP with that server. Use a server you trust. The lookup runs only after a successful empty contact lookup for an eligible incoming Indian number. The separate manual tellows search opens your browser after confirmation.

The endpoint accepts a JSON POST body such as `{"number":"+91…"}` and returns HTTP 200 with up to 4096 bytes of JSON such as `{"name":"Example Business","spam":false}`. Redirects are disabled. Results are unverified, transient and never trigger blocking. Disable sharing and forget the URL from Privacy.

- Open the gear on Calls to choose a default ringtone, check call notifications and manage full-screen calls. On supported devices enable Live Alerts in system settings, then use the 15-second preview. The OS controls the placement and expansion of alerts.
- Tap a name and choose Ringtone under a specific number to override the dialer default. Use Dialer Default removes the override. The system notification channel controls sound and vibration. Keep incoming call notifications enabled.
- Choose Contact Photo & Poster to frame an image. Drag, pinch or use the slider. Reset restores automatic framing. Save keeps the crop separately from the photo and depth mask.
- During a call, open More for Add Call, Swap or Merge when available. Adding a call opens the keypad. Return to call exits without dialing. Call waiting options depend on the current line and carrier.

## Device checks

Run `./build.ps1 -DeviceChecks` for a separate test APK with synthetic data and no phone, contacts or call log permissions. The tests construct notifications and intents without placing calls. They also check the poster editor, ringtone settings, contact writes against a fake provider, and call state decisions.

```powershell
adb install -r out/device/AD-Phone.apk
adb shell am start -W -n dev.ad.phone.checks/dev.ad.phone.DeviceChecks
adb logcat -d -s AdPhoneChecks
./tests/verify-device.ps1
adb uninstall dev.ad.phone.checks
```

Install with `adb install -r out/AD-Phone.apk`. Use a test phone and a second line. Restore the previous default Phone app in Android Settings after testing.

- Check permissions denied and then granted. Check notification channels and full screen intent access. Open a tel link and confirm no automatic call.
- Call a test number. Check SIM choice, caller ID, timer, mute, speaker, headset removal, DTMF, hold and remote hangup.
- Ring while locked and unlocked. Check ringtone, answer, reject, notification actions and that the contact list stays behind the lock screen.
- Receive a second call. Decline it and verify that the first call and notification remain. Check swap and merge where supported.
- Test large text, short displays, search, glass rendering, battery saver and process recreation. Measure frame timing before judging performance.

Current scope includes up to 300 recent calls and 20 starred numbers. The main screens follow the Android light and dark setting. The in-call screen uses a contact poster or a gradient fallback.
