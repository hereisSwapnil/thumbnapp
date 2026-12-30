# Android architecture proposal

**Stage** — planning only. The repository contains a browser prototype. Package names below describe future code. The first technical deliverable is a disposable Android feasibility build.

## Technology choices

| Boundary | Proposed implementation | Reason |
|---|---|---|
| Application | Kotlin, Android SDK, Gradle Kotlin DSL, one Android app module initially | Direct access to editor connections, service callbacks, audio and lifecycle. Keep packaging simple until measurements justify splitting. |
| App screens | Jetpack Compose, Material 3 primitives with a Thumbnapp theme, Navigation Compose | Custom visual tokens with standard semantics, state restoration and font scaling |
| Floating UI | Android WindowManager, a small non-focusable custom View attached to the accessibility service | Explicit focus, window bounds and touch behavior without an activity lifecycle |
| State | Immutable Kotlin data classes, sealed events, coroutines and StateFlow | Serialize conflicting stop, cancel and focus events. Reuse a pure reducer in deterministic tests. |
| Input and recording | AccessibilityService with an accessibility input method, AudioRecord, microphone foreground service only along a permitted launch path | Test the OS boundary independently of recognition. API 33+ is an experiment baseline. |
| Recognition | Upstream TinyASR Rust runtime via its C interface and a minimal JNI adapter built with the Android NDK | Keep samples local. Isolate native model handles and the ABI from the screen code. |
| Storage | Preferences DataStore, packaged English model, in-memory session buffers | Only settings survive restart. No transcript database, backend, analytics SDK or runtime download in the initial version. |
| Dependencies | Constructor injection and a small application container | Replace platform boundaries with fakes in tests. Introduce a DI framework only if ownership becomes hard to track. |

## Ownership and dependency direction

Keep the app, accessibility service and any recording service in the same process at first. Scope live work to a session, never to a screen. Activity recreation can reattach to state. Process death always returns to idle.

```mermaid
flowchart TD
  UI[Compose activity and ViewModels] --> Prefs[Preferences DataStore]
  UI --> Core[Session coordinator and reducer]
  Window[Floating controls] --> Core
  Editor[Accessibility editor adapter] -->|focus and selection events| Core
  Core -->|safe UI state| Window
  Core -->|one authorized write| Editor
  Core --> Audio[Capture controller]
  Audio -->|bounded PCM queue| Decoder[Recognition worker]
  Decoder -->|JNI| Local[TinyASR and English model]
  Decoder -->|result with session ID| Core
  Prefs --> UI
```

| Future package | Owns | Must never own |
|---|---|---|
| app, ui | Setup, practice, settings, permission explanations | Live editor handles or background recording |
| session | Single serialized event loop, session generation, deadlines, cancellation | Android widgets or disk access |
| editor | Eligibility, editor token, immediate preflight, commit and invalidation | Audio or arbitrary screen scraping |
| overlay | Safe location, gestures, accessibility actions, rendering | Permission grants or text submission |
| capture | Recorder, audio route changes, indicators, notification stop and cleanup | Transcripts or files |
| recognition | Model lifecycle, format conversion if required, native errors, cancellation | UI references or direct insertion |
| preferences | Side, reduced motion, hint, language | Audio, text, editor identifiers or permission truth |

Define small interfaces at the session boundary. EditorPort exposes eligibility events and commitIfCurrent. CapturePort supplies frames and a stop reason. Recognizer exposes prepare, accept, finish and close. OverlayPort renders a presentation state with timer, normalized level, action availability and status only. Inject a clock and dispatchers. The in-app practice field uses its own editor adapter and cannot address another app.

## A single utterance

1. Read current permission and service state from Android. Use editor metadata and keyboard bounds to decide eligibility. Default to hidden for passwords, excluded screens, ambiguous targets and missing connections. Never infer that all sensitive fields identify themselves correctly.
2. A deliberate tap creates a fresh session ID and opaque editor token with target generation, selection and connection identity. Dragging consumes the tap. Arm only when the model is ready. Opening the keyboard alone cannot start audio.
3. Begin capture through the path validated in phase 2. Show listening only on positive recorder startup. A denied or blocked start returns a recoverable error without retrying in the background.
4. Feed a bounded queue on a dedicated audio dispatcher. Confirm PCM format, chunk size and finalization behavior against the pinned runtime. Run one native decode job at a time on a worker. Reject overflow explicitly. Only amplitude and elapsed time arrive at the overlay.
5. Stop releases the mic immediately. Finalize queued frames once. Cancel, timeout, interruption or a target change invalidates the generation first, drains the queue and releases resources. Ignore stale native callbacks even if cancellation was delayed.
6. On a non-empty final result, recheck the active connection, target, cursor and selection immediately on the editor thread. Consume the single write allowance before calling commitText. Any mismatch discards the result. A matching selection is replaced. No Enter event, automatic send, accessibility click or clipboard fallback.
7. The accessibility commit API returns void. A call alone cannot prove insertion. Never retry an uncertain write. Confirm success only with reliable editor feedback. Hide Undo unless the exact unchanged range can be verified safely. A failed check leaves editing to the user.
8. Drop references and clear owned sample buffers on every exit. Never store text in saved state, notifications, crash reports or logs. Terminate native handles safely after outstanding work has stopped. Do not promise zeroization of managed strings.

## State transitions

| From | Event | Next state and effect |
|---|---|---|
| Hidden | Eligible field and safe bounds | Ready, attach bubble |
| Ready | Tap | Arming, reserve one session |
| Arming | Recorder confirmed | Listening, show timer and stop |
| Arming | Denial or error | Blocked, offer recovery in app |
| Listening | Stop | Finishing, close capture before final decode |
| Finishing | Current final result | Committing, spend write token |
| Committing | Confirmed or uncertain | Ready, show only truthful feedback |
| Any active state | Cancel, invalidation, lock, service loss | Invalidate immediately, dispose, hide or return to Ready |
| Any state | Late event for old session | Ignore |

Recheck target on finalization even if all callbacks looked valid. Cross-process focus changes cannot be made atomic by a reducer. Treat any observed wrong-field write as a release blocker.

## Open constraints

- A visible overlay does not by itself establish eligibility to start microphone capture. If a visible activity is required, test the focus handoff explicitly and require a fresh user action when the target changes. If no compliant interaction preserves the draft, pause cross-app rollout.
- Confirm runtime library sizes, device ABI support, native page alignment, cold initialization and memory limits before expanding the device list. Start on physical arm64 hardware.
- A future iOS client would have its own Swift UI and capture lifecycle. Share only validated model assets, test fixtures and portable runtime interfaces. No Android overlay parity promise.

## Primary references

[Android architecture guidance](https://developer.android.com/topic/architecture/recommendations) · [Accessibility input connection](https://developer.android.com/reference/android/accessibilityservice/InputMethod.AccessibilityInputConnection) · [Foreground service start rules](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) · [TinyASR sources](https://github.com/dkaraush/tinyasr) · [Model card](https://huggingface.co/TelegramMessenger/TinyASR)
