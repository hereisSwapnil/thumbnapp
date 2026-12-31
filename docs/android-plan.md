# Android feasibility and release plan

## Decision

Build a companion for the user's existing keyboard. No bundled IME, clipboard fallback, background always-listening mode or automatic send action. V1 uses only bundled English TinyASR. Include tablets, foldables and large phones. Investigate older releases only with equivalent safety. Treat Android 13+ as a starting point for research because API 33 exposes [AccessibilityInputConnection](https://developer.android.com/reference/android/accessibilityservice/InputMethod.AccessibilityInputConnection). Set a public minimum only after measurement.

## 1. Prove insertion and overlay geometry

Make a local Kotlin test app and a user-enabled accessibility service. First stream synthetic chunks from a deliberate tap, before adding audio. Evaluate [AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService) with FLAG_INPUT_METHOD_EDITOR and a non-focusable accessibility overlay. Minimize event types, screen inspection and retained data. Avoid separate draw-over-other-apps access if the accessibility overlay suffices.

- Show only with a supported editable target, a visible input surface and a safe location. Exclude password, sensitive, blocked and uncertain fields. If safety cannot be determined, hide.
- Track editor identity, session generation and selection. Preserve focus and avoid the field, selection handles, keyboard controls and system gestures. Discard results on target change, lock, interruption, cancellation or invalid connection.
- Commit each stable chunk once through the current input connection. Verify the new caret before continuing. Never synthesize Send. Suppress automatic retries on ambiguous results. Only undo if the same editor and inserted range remain unchanged and safely identifiable. Do not log text.
- Exercise Gboard, Samsung Keyboard and SwiftKey in messages, mail, notes and a browser. Include multiline selections, WebViews, ongoing autocorrection, floating keyboards, rotation, split screen, large text and a hardware keyboard.

**Gate:** verify 100 deliberate insertion/cancel trials across at least three devices with zero wrong-field, duplicate or unintended sends. List unsupported combinations. Stop broad compatibility claims when bounds or editor identity are uncertain.

## 2. Prove microphone lifecycle

Check the latest [foreground service restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start), especially while-in-use microphone rules. Do not assume a bubble tap or an enabled accessibility service permits background mic startup. Test a visible user-started recording interaction, notification and stop affordance on each target Android release. Require all necessary grants before activation. If the direct floating interaction fails, mark the combination unsupported. No alternate recording flow. Do not bypass platform restrictions.

Request microphone access in context. Keep recording state visible. Release the recorder on stop, cancellation, lock, service shutdown, phone calls, permission revocation and audio failures. Gate all listening visuals on confirmed capture. No recording during setup or at boot.

## 3. Integrate TinyASR

Review the [model card](https://huggingface.co/TelegramMessenger/TinyASR) and [runtime](https://github.com/dkaraush/tinyasr). Pin the English pack, confirm license and notices for the full dependency set, and verify model integrity. Bundle for first use offline. Prototype native inference through JNI off the UI thread. Use bounded memory, no stored audio, no analytics and no network permission in the initial build.

Measure cold start, peak memory, battery, correction rate and p95 live chunk and stop-to-final-update latency on low-memory, midrange and flagship devices. Target under one second for a ten-second sample on midrange hardware. Test airplane mode, silence, noisy rooms, names and accents. Hindi and code-switching require independent evaluation.

## 4. Policy and beta

Review [Google Play AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491). Document the specific accessibility functionality. Plan prominent disclosure and affirmative consent before system settings, an accurate declaration and a reviewer demo. Do not claim disability-tool status for a general dictation product. Reassess if narrower APIs meet the need. Approval has not been obtained.

Clear the product name before store artwork, public package names and marketing. Validate five first-time setup sessions and ask testers what is recorded, where audio goes and how to disable access. iOS requires a separate product investigation.
