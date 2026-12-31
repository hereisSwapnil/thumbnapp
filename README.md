# Thumbnapp

**Keep your keyboard. Retire your thumbs.**

An Android-first concept for offline dictation from a floating button. The user keeps their current input method. Kip, a sleeping thumb, appears near supported editors. Tap to start, watch stable words appear, then tap the same button to finish. You decide whether to send.

## Android development

Start with the [phased delivery plan](docs/delivery.md). Thumbnapp includes native onboarding, Home, real English dictation practice and automatic editor detection. The compatibility and release gates remain open. See the [approved streaming behavior](docs/adr/0004-streaming.md). A separate test APK remains available for compatibility trials. Support depends on the editor and available space above the keyboard.

- [Architecture and language choices](docs/architecture.md) and [decision records](docs/adr/README.md)
- [Screen-by-screen implementation](docs/screen-map.md) and [visual system](docs/design.md)
- [Testing, measurable gates and evidence template](docs/verification.md)
- [Platform feasibility notes and policy sources](docs/android-plan.md)
- [Release APK, Android App Bundle and signing configuration](android/release.md)

## Run the debug app

Use JDK 17, Android SDK 36, NDK 27.1.12297006, Rust 1.91.1, Python 3, curl and a physical arm64 API 33+ device. Set ANDROID_HOME to your SDK directory. The first build fetches pinned sources and weights. The app itself needs no network access.

```sh
cd android
rustup target add aarch64-linux-android
./gradlew lintDebug assembleDebug
# Optional test host
adb install -r fixture/build/outputs/apk/debug/fixture-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n app.hereisswapnil.thumbnapp.harness/app.hereisswapnil.thumbnapp.MainActivity
```

### First run · 0.12-dev

1. Tap **Get started** to review local speech processing and the included English pack. Setup skips existing grants. **Not now** opens Home, where **Continue setup** resumes missing steps.
2. Grant microphone and notification access. Review the accessibility disclosure, check the consent box and enable **Thumbnapp · Kip** in Android Accessibility → Installed apps. Return to Thumbnapp. Recording requires a separate tap on Kip.
3. Choose **Try dictation** or **Practice dictation** on Home. Tap Kip and speak when the practice indicator says **Listening**. Tap Kip again to finish the pending phrase. Leaving the field interrupts recording and keeps inserted words. For a phrase check, start with an empty practice field and read the displayed sentence. Practice compares the words without punctuation or case, and times the first verified write from your tap, including any pause before you speak. Leaving practice clears its draft.
4. Focus an ordinary text field in any app to show Kip automatically. Passwords, private input modes, unsupported field types and editors without a usable connection may hide Kip. Other apps control saving and syncing. Pause briefly before stopping and review the draft before sending.
5. Use **Settings** to change Kip’s side, hide the practice hint, reduce motion or replay setup. Dragging Kip also remembers its side. **Privacy** links to Android settings and bundled licenses. See also the [draft privacy notice](docs/privacy.md).

The app follows the system theme. To regenerate the Android illustrations from the source vectors, run `uv run --no-project --with cairosvg python scripts/android_art.py` from the repository root with Cairo installed.

### Offline speech and personal vocabulary

The debug app is labeled **Thumbnapp Test** and uses separate permissions and preferences. Open Settings → Personal vocabulary to add uncommon names, one per line. Save to apply hints on the next recording, or clear the list and save to remove them. Hints can influence similar-sounding words. Review the draft before sending.

**Insert confirmed text** and **Show live preview** are on by default. Watch the current phrase change in Practice or beside Kip. The lighter words are the newest guesses. Only TinyASR’s confirmed words enter the draft. Some fields cannot provide the readback this mode requires. Turning off preview keeps confirmed insertion. Turning off confirmed insertion restores early writes, which may miss corrections.

Practice can add line and paragraph breaks to longer recordings on Stop using bundled TinyPar. External editors keep earlier writes intact. On supported devices, **Raw microphone** requests unprocessed input for comparison. The standard microphone is the default.

See the [implementation and comparison](docs/tinyasr-web-parity.md) and [replay instructions](docs/web-replay.md).

### Phone-only recognition check

The optional instrumentation APK uses digital silence and a generated spoken fixture. Build the fixture with macOS say and FFmpeg. No audio is committed to Git. Set ANDROID_SERIAL to the physical phone before installing. Instrumentation restarts the app process, so end any dictation first.

```sh
cd android
./native/fixture.sh
# Optional six-voice accuracy set for the accuracy run below
bash native/accuracy.sh
./gradlew :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# With Home already set up and the phone unlocked, check the wide layout in landscape
adb shell am instrument -w -e wide true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Confirmed worker, verified Practice writes and paragraph formatting
adb shell am instrument -w -e parity true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Beam 1 and 2, stock and accelerated refresh, paragraph isolation
adb shell am instrument -w -e tuning true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Compare generated English speech at six speaking rates
adb shell am instrument -w -e accuracy true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Compare beam widths, streaming policies and personal vocabulary
adb shell am instrument -w -e compare true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Score the noisy and fast variants separately
adb shell am instrument -w -e challenging true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# One 15-minute worker session with minute-by-minute memory and thermal readings
adb shell am instrument -w -e endurance true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Check a single continuous 73-second worker session using generated speech
adb shell am instrument -w -e sustained true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Repeat with 30 ten-second inputs, padded with leading silence
adb shell am instrument -w -e extended true app.hereisswapnil.thumbnapp.harness.test/app.hereisswapnil.thumbnapp.RecognitionCheck
# Restore service binding after Android stops the instrumentation target
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Browser design reference

Open [Thumbnapp.html](Thumbnapp.html) directly in a browser. It bundles its own fonts, vectors and scripts. No account, server or network required.

- **Demo** — drag Kip to either side. Type something or select part of a draft, tap the thumb, then tap the square. Try Undo, Cancel or Escape. The send control only adds a bubble to this local page.
- **App** — walk through the proposed permission flow, pause it or open Home. Settings lets you change side, tap hint and mascot motion.
- **Brand** — inspect the wordmark, icons, colors and 15 animated poses.

[Watch the silent clip](exports/floating-demo.mp4) · [Screen exports](exports) · [Design guide](docs/design.md) · [Android plan](docs/android-plan.md)

The HTML is an earlier design prototype with insertion on Stop. The conversation, keyboard, timers and fixed English transcription are simulated. No microphone, native accessibility service, system permissions or TinyASR weights are included. Claims in mock screens describe intended product behavior.

Thumbnapp is a working name. [Thumbnap: App Blocker](https://play.google.com/store/apps/details?id=com.thumbrest.app&hl=en_IN) already exists. Review the name, including phonetic similarity, before registering public identifiers or publishing. The mascot and name assets are separable.

## Reproduce

Use Python 3.13, Node with npm, Chrome and FFmpeg. The checked-in HTML runs independently of these build tools.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python scripts/build.py
npm ci --ignore-scripts
npm test
node scripts/reel.cjs
```

Edit the layout in [prototype/index.html](prototype/index.html) and the vector sources in [scripts/art.py](scripts/art.py). The build regenerates the SVGs, color tokens and standalone HTML. Keep the palette in sync with the prototype styles when changing brand colors. Screenshots and the video are regenerated separately by the last two commands. The tests check the bundled artifact at six widths and check for outgoing page requests. They do not assess Android compatibility.

Font licenses accompany Bricolage Grotesque and Manrope in [brand/fonts](brand/fonts). The wordmark is outlined.
