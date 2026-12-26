# AD Phone

Android 14+ ARM64 prototype, package `dev.ad.phone`. The Doc directory describes the previous project.

Run `./build.ps1` in PowerShell 7.4+ from this directory. Use Rust stable with the aarch64-linux-android target, cargo-ndk, Android SDK platform 36, build tools 36.0.0, NDK 28 and a JDK (tested with 26). Set ANDROID_HOME and JAVA_HOME if installed elsewhere. The script runs the Rust tests and creates a debug signed out/AD-Phone.apk. Keep out/debug.jks locally to sign updates. The debug key is unsuitable for distribution.

Rust in src/lib.rs handles layouts, navigation, keypad, filtering and call priority. Android in app/src/main/java/dev/ad/phone renders the rows, queries providers, handles permissions and forwards Telecom events. src/glass.agsl shades control surfaces with a gradient fallback. No cloud service is used.

## Device checks

The first build fetches TensorFlow Lite 2.16.1 from Maven Central and verifies SHA-256 checksums. Offline builds can reuse both verified AARs in vendor/.

Install with `adb install -r out/AD-Phone.apk`. Use a test phone and a second line. Restore the previous default Phone app in Android Settings after testing.

- Check permissions denied and then granted. Check notification channels and full screen intent access. Open a tel link and confirm no automatic call.
- Call a test number. Check SIM choice, caller ID, timer, mute, speaker, headset removal, DTMF, hold and remote hangup.
- Ring while locked and unlocked. Check ringtone, answer, reject, notification actions and that the contact list stays behind the lock screen.
- Receive a second call. Decline it and verify that the first call and notification remain. Check swap and merge where supported.
- Test large text, short displays, search, glass rendering, battery saver and process recreation. Measure frame timing before judging performance.

Current scope includes up to 150 recent calls and eight starred numbers. The main screens follow the Android light and dark setting. The in-call screen uses a dark gradient in both modes. Voicemail playback, contact posters and live backdrop refraction are pending.
