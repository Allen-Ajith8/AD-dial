# AD Phone

Android 14+ ARM64 prototype, package `dev.ad.phone`. The Doc directory describes the previous project.

Run `./build.ps1` in PowerShell 7.4+ from this directory. Use Rust stable with the aarch64-linux-android target, cargo-ndk, Android SDK platform 36, build tools 36.0.0, NDK 28 and a JDK (tested with 26). Set ANDROID_HOME and JAVA_HOME if installed elsewhere. The script runs the Rust tests and creates a debug signed out/AD-Phone.apk. Keep out/debug.jks locally to sign updates. The debug key is unsuitable for distribution.

Rust in src/lib.rs handles layouts, navigation, keypad, filtering and call priority. Android in app/src/main/java/dev/ad/phone renders the rows, queries providers, handles permissions and forwards Telecom events. src/glass.agsl shades control surfaces with a gradient fallback. No cloud service is used.

The first build fetches TensorFlow Lite 2.16.1 from Maven Central and verifies SHA-256 checksums. Offline builds can reuse both verified AARs in vendor/.

## Using AD Phone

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
