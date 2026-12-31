# Android architecture proposal

**Stage** — Phase 5 interface work alongside Phase 4 compatibility probes. The [debug app](../android) uses Android Views and a process-scoped TinyASR worker. Practice shares the recognition pipeline and verifies the focused EditText directly on the main thread. External fields use the accessibility input connection. A private IME marker identifies the practice layout for placement. The disposable field disables saved state and autofill. Setup progress and display preferences use SharedPreferences. The current build checks OS grants, live service binding and model readiness. The second APK hosts a synthetic editor. KipService checks the focused editor and keyboard, then presents a non-focusable accessibility window. The accessibility input connection verifies each committed phrase by readback. The service has no package filter. It listens for focus and window events without subscribing to text change events. EditorInfo, input generation, focused window, selection, composing state and readback guard writes. When the focused node is available, check its identity, sensitivity and bounds. Otherwise a floating dialog needs a clear gap, or a full-width host needs an input connection and initial selection. Estimated placement above a bottom composer can overlap custom layouts. These checks do not establish safe placement in arbitrary apps. Editor readback verifies absolute cursor offsets, the selected range and up to 1,024 UTF-16 units on either side. There is no total draft limit. Selections above 2,048 units and individual chunks above 1,024 units are rejected. Changes outside the verified area that preserve cursor position may go undetected. The rest of this document describes the planned production architecture. [Streaming decisions](adr/0004-streaming.md) govern V1.

## Current recording and decoding path

KipService owns a single MicProbe while the accessibility service is bound. The direct tap path checks the focused editor, keyboard geometry, interactive and unlocked state, microphone permission, notification availability and audio mode. It creates no secondary activity or independent background service. The notification has a session-specific Stop action. A stopped session cannot be restarted by a notification or a late callback.

A dedicated worker opens AudioRecord at 16 kHz mono PCM16. It reads at most 320 samples per iteration, updates the peak indicator, passes a bounded copy to the decoder and clears the buffer. The timer requires actual frames and an active recording configuration with an unsilenced client. A missing or silenced configuration, route change or read failure ends the session. The single decoder worker owns the TinyASR model and stream. A bounded queue holds at most 150 frames plus a dedicated finish slot. The worker reuses up to 16 cleared buffers for full frames. Short reads are packed into 320-sample blocks. A normal finish submits any remaining samples at their exact length before sending the finish marker. Cancellation clears the unfinished block and queued audio. Overflow interrupts the session. Cancel drops queued frames and ignores late results. Stop releases capture before flushing the stream. Confirmed insertion uses beam width one for plain English. Explicit vocabulary hints and early insertion use beam two. Devices with at least four online cores use one additional native helper for matrix operations. The build stages a separate copy of the verified TinyASR source and shortens the normal full-context refresh interval from 320 to 160 ms during the first 1.6 seconds of each session. Existing load and speech onset guards remain in effect. The single Kip button reads microphone level directly. A second tap or the notification action finishes the phrase.

The arm64 build compiles the pinned Rust runtime with its C interface and a small JNI adapter. The worker starts streaming with the resident pack (initially English). During detection, only preview events can reach the UI. TinyLID checks a rolling three-second PCM window every second and again at the first commit or Stop if undecided. A confident result, a second usable prediction, two seconds since the first words, or the first commit resolves the language. With no usable prediction the current pack stays active. A switch clears the preview and replays the window once before any editor write. Silero VAD is used by tinylid and recognition. The app verifies all unpacked asset digests before opening the native models. The runtime and model notices ship in assets. This is an Android feasibility experiment, with no assumption of cross-device compatibility or Play approval.

### Optional early insertion

Turning off confirmed insertion enables the adaptive adapter. It distinguishes full-context open words from the greedy tail. The first agreed word can appear as soon as the current full-context pass includes it and a successor is present. For subsequent words, prefer two matching full-context snapshots with two refined successors or 800 ms of following word timestamps. A repeated terminal mark before a capitalized successor can release sooner. During an unfinished pause (p ≤ 0.5), protect an extra word and suppress provisional ellipses. This signal never stops capture. A native commit releases outstanding words, including on Stop. Timings are evidence from the recognizer, not wall-clock deadlines.

The service takes a snapshot of the manually entered vocabulary when a session starts. The worker supplies up to 1,024 UTF-16 units as standard UTF-8 to TinyASR's context API with score 3.0. Empty vocabulary skips biasing. The context never includes editor contents. Native decoding already adapts the refresh gap under load.

### Confirmed insertion (default)

SpeechWorker delivers ordered native events. WebTranscript replaces the current preview on each partial, clears it on commit and emits only committed words with their join flags. End-of-turn alone cannot write text. Stop processes the final batch once. ConfirmedEdges adapts spacing next to existing text and defers a terminal mark if the draft already has one. Each insertion is verified against the selected range and surrounding text. Missing initial readback blocks confirmed mode. The optional early insertion path retains the old unverified fallback.

TinyPar is enabled only for confirmed Practice. It can reflow the latest recording at Stop if the focused field, selection, original text and word boundaries still match. Native retention stops at 8,192 bytes of word text and falls back to normal commits. The service tracks at most 16,384 UTF-16 units in Practice. External sessions never retain the full transcript for formatting.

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
  Core -->|one verified write per chunk| Editor
  Core --> Audio[Capture controller]
  Audio -->|bounded PCM queue| Decoder[Recognition worker]
  Decoder -->|JNI| Local[TinyASR and English model]
  Decoder -->|stable delta with session ID and sequence| Core
  Prefs --> UI
```

| Future package | Owns | Must never own |
|---|---|---|
| app, ui | Setup, practice, settings, permission explanations | Live editor handles or background recording |
| session | Single serialized event loop, session generation, chunk ordering, operation deadlines, cancellation | Android widgets or disk access |
| editor | Eligibility, editor token, immediate preflight, commit and invalidation | Audio or arbitrary screen scraping |
| overlay | Safe location, gestures, accessibility actions, rendering | Permission grants or text submission |
| capture | Recorder, audio route changes, indicators, notification stop and cleanup | Transcripts or files |
| recognition | Model lifecycle, format conversion if required, native errors, cancellation | UI references or direct insertion |
| preferences | Side, reduced motion, hint, language | Audio, text, editor identifiers or permission truth |

Define small interfaces at the session boundary. EditorPort exposes eligibility events and commitIfCurrent. CapturePort supplies frames and a stop reason. Recognizer exposes prepare, accept, finish and close. OverlayPort renders a presentation state with timer, normalized level, action availability and status only. Inject a clock and dispatchers. The in-app practice field uses its own editor adapter and cannot address another app.

## A single utterance

1. Read current permission and service state from Android. Use editor metadata and keyboard bounds to decide eligibility. Default to hidden for passwords, excluded screens, ambiguous targets and missing connections. Never infer that all sensitive fields identify themselves correctly.
2. A deliberate tap creates a fresh session ID and opaque editor token with target generation, selection and connection identity. Dragging consumes the tap. Arm only with every required grant, a verified TinyASR packs and no unresolved composition. Opening the keyboard alone cannot start audio.
3. Begin capture through the path validated in phase 2. Show listening only on positive recorder startup. A denied or blocked start returns a recoverable error without retrying in the background.
4. Feed a bounded queue on a dedicated audio dispatcher. Confirm PCM format, chunk size and finalization behavior against the pinned runtime. Run one native decode job at a time on a worker. Reject overflow explicitly. Only amplitude and elapsed time arrive at the overlay.
5. The adapter turns evolving hypotheses into non-overlapping stable deltas. Keep partial words out of the editor. Serialize callbacks by session and sequence. Ignore duplicates, abort on gaps and never rewrite earlier chunks. Bound the queue and discard processed audio. No fixed recording duration.
6. Before each write verify the original editor generation, connection, expected revision, caret, selection and composition on the editor thread. External editors are tried with a 1,024-unit surrounding-text window first, then smaller windows when needed for compatibility; every accepted write still requires a matching readback. Spend that sequence number before calling commitText. Only the first nonempty chunk can replace the initial selection. No Enter event, send, accessibility click or clipboard fallback.
7. The accessibility commit API returns void. Wait for reliable feedback confirming the exact edit and updated caret before allowing another chunk. Distinguish our own changes from external edits. On ambiguous feedback, concurrent edits or lost focus, halt without retry. Never undo earlier words on Cancel.
8. Stop closes capture immediately, drains ordered stable chunks and flushes any pending tail once. Cancel, lock, service loss and interruption invalidate pending work first and discard tentative speech. Never claim an in-flight write was rolled back. Clear owned audio and release handles on every exit. No audio or text in logs, saved state, notifications or crash reports.

## State transitions

| From | Event | Next state and effect |
|---|---|---|
| Hidden | Eligible field, prerequisites and safe bounds | Ready, attach bubble |
| Ready | Tap | Arming, reserve one session |
| Arming | Recorder confirmed | Listening, show timer and stop |
| Arming | Denial or error | Blocked, offer setup |
| Listening or Finishing | Next stable chunk | Verify and write once, await confirmation before processing another |
| Listening | Stop | Finishing, close capture and finalize once |
| Finishing | Final flush acknowledged or empty | Ready, no further writes |
| Any active state | Cancel, invalidation, lock, service loss or uncertainty | Invalidate immediately, dispose, preserve prior edits |
| Any state | Late event for old session | Ignore |

Recheck target on finalization even if all callbacks looked valid. Cross-process focus changes cannot be made atomic by a reducer. Treat any observed wrong-field write as a release blocker.

## Open constraints

- A visible overlay does not by itself establish eligibility to start microphone capture. If a direct tap cannot start capture compliantly in place, exclude that combination. No separate recorder or fallback engine.
- Confirm runtime library sizes, device ABI support, native page alignment, cold initialization and memory limits before expanding the device list. Start on physical arm64 hardware.
- A future iOS client would have its own Swift UI and capture lifecycle. Share only validated model assets, test fixtures and portable runtime interfaces. No Android overlay parity promise.

## Primary references

[Android architecture guidance](https://developer.android.com/topic/architecture/recommendations) · [Accessibility input connection](https://developer.android.com/reference/android/accessibilityservice/InputMethod.AccessibilityInputConnection) · [Foreground service start rules](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) · [TinyASR sources](https://github.com/dkaraush/tinyasr) · [Model card](https://huggingface.co/TelegramMessenger/TinyASR)
