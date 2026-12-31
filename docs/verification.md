# Test and verification plan

## Live bilingual regression · 31 December 2026

The previous gate failed tests for prolonged silence and uncertain speech. After the fix, JVM tests, debug lint and both debug builds passed. Generate clips with `android/native/fixture.sh` and run RecognitionCheck with `-e live true`. On an API 33 arm64 emulator the paced Hindi fixture reached preview at 374 ms and verified EditText insertion at 4,884 ms. English reached preview at 382 ms and insertion at 1,592 ms. Both wrote before Stop. These single runs exclude microphone startup, overlay rendering and physical-device editors. Coverage percentage was not measured.

## Initial English/Hindi automatic language detection (superseded) · 31 December 2026

The implementation bundles the English and Hindi TinyASR packs plus `tinylid`. The worker buffers audio before confirmed insertion, checks language after 1, 2 and 5 seconds of accumulated audio with decreasing confidence thresholds, then replays the buffer through the selected recognizer. Low-confidence or unsupported results fall back to the likeliest supported language at Stop, or English when no usable result exists. JVM coverage in `LanguageGateTest` verifies buffering, confidence retries, fallback and cancellation. Full JVM tests, debug APK assembly and debug lint passed. A physical-device Hindi/English accuracy and latency trial remains unrun.

## Web-style confirmed insertion · 31 December 2026

The debug APK and instrumentation APK built successfully. All 28 JVM tests passed. Lint reported 0 errors and 9 warnings. The [host comparison](web-replay.md) matched all 263 batches across 28 synthetic traces on the repeat run. This compares rendering of identical events, not acoustic accuracy across platforms.

A paced test on the Samsung SM-A356E (API 37) used the six normal synthetic voices plus fast Aman, with vocabulary disabled. The four configurations each reproduced 3 of 7 references exactly and had three word errors. All dropped “Thanks for calling” in the fast clip. The early insertion option remains available. Median first nonempty previews were 359 ms for stock beam 1, 320 ms for accelerated beam 1, 691 ms for stock beam 2 and 497 ms for accelerated beam 2. Choose accelerated beam 1 in confirmed mode with no hints. Keep beam 2 for vocabulary and early writes. These timings start at PCM replay, exclude mic startup, and are not display frame measurements.

The Android 13 arm64 emulator and Samsung both passed the TinyPar isolation check. After a long Practice stream with a replacement, a second stream using the same model with paragraphs disabled returned only ordinary speech events. The first Samsung worker run at beam 2 gave 572 ms to preview, 1,744 ms to verified insertion and 223 ms from Stop to completion, with 403 confirmed characters and two line breaks. The final beam 1 debug build (APK SHA-256 8269f0ad09910e1e88a88156bdf333106ee65a59bf6c0c20a08a173c60eb309f) passed the repeat on the Samsung with 550 ms to preview, 1,746 ms to first verified insertion and 221 ms from Stop through reflow. The check validated 415 confirmed characters, two line breaks and preservation of surrounding text. The fixture used an isolated EditText and synthetic audio. Actual microphone comparisons, live keyboard placement and third-party drafts remain field checks.

## TinyASR adaptive streaming • Samsung SM-A356E, Android 17

The 1.0-dev debug build runs alongside the release. Run the README compare mode after generating the accuracy fixtures. Each triple reports the old release policy, adaptive policy and native commits alone, all reconstructed from the same events. Vocabulary pairs report adaptive and native results. Exact matches include casing and punctuation. Synthetic samples are small and results vary with scheduling.

After tightening the release of unrefined words, an early fast-speech trial dropped “for calling” when the final decoder omitted the opening sentence. The adapter now releases an agreed sentence through its terminal mark with a capitalized successor. Regression tests cover thinking pauses, provisional ellipses, greedy-tail corrections and sentence boundaries.

Final paced runs emitted live output on all six clips in each condition. Clean and fast each had 0/57 word errors, seeded 12 dB noise had 1/57 (“eat” for “leave”). Median first decoder output was 729, 649.5 and 834.5 ms respectively. The fast trial preserved the greeting and removed a spurious “vote” present in legacy replay. The noisy error was corrected in the final native result too late for either streaming policy. Word scoring ignores case and punctuation.

Landscape passed after unlocking the phone. The 7,295-unit editor fixture, simulated interruption checks, 12 JVM tests and debug lint (zero errors, eight warnings) passed. No microphone audio, live third-party draft, real phone call, or user vocabulary was captured. App-level permissions were not changed. Results exclude real microphone startup, keyboard rendering and cross-app insertion.

Final comparison at beam 2 matched 4/6 exact references in both streaming policies and 3/6 with commits alone. Beam 1 matched 3/6 adaptive, and 4 and 6 matched 4/6 with more processing time than 2. The score 3.0 test with explicit Swapnil and Thumbnapp hints matched both names. One synthetic name test does not establish general vocabulary accuracy. The 30 ten-second runs passed with p95 decoder flush 199 ms. Paced first output was 740 ms on the reference clip. Continuous replay returned 84 updates and all eight expected occurrences over 73.28 seconds.

The sentence-final insertion build passed on the Samsung instrumentation run. The sentence buffer covers sentence endings, ellipses, abbreviations and decimals, and passed alongside formatting, interruptions, revisions and the 7,295-unit draft check. The latest reference replay produced first decoder output at 740 ms and p95 final flush at 195 ms. This verifies the buffer logic and native worker on the phone. A live microphone session into a third-party app remains a separate manual acceptance check.

## Release criteria

The criteria below are proposed release gates. The browser checks and Android debug harness with JVM tests are runnable today. Android results must be collected against an identified build. Missing evidence is unverified.

## Current checks

Run the build instructions in [README](../README.md). Run the export-producing browser suite in a clean working copy and inspect changes before committing. It checks sample cancellation, selection replacement, undo, dragging, tab changes, consent, settings, gallery images, horizontal fit at six widths and outgoing page requests. It does not validate Android overlay behavior.

### Phase 1 local smoke check · 2026-12-31

The 0.1-dev debug fixture launched on a Samsung SM-A356E running Android 17. With synthetic text, Cancel retained the existing words, dragging moved Kip, restart separated the next phrase, and Stop added the pending word. Moving focus stopped updates and left the second field untouched. Kip stayed hidden in the password test. Eight JVM tests passed, including 1,000 seeded event permutations. These are in-app checks only. They do not count toward the cross-app editor gate or establish microphone or TinyASR support.

### Phase 1 cross-app smoke check · 2026-12-31

On a physical Samsung SM-A356E running Android 17 with Gboard 18.8.4.1022711984, Thumbnapp Lab 0.2-dev used the separate Kip Test Draft APK. The non-focusable accessibility window appeared above the keyboard. Dragging moved the button without starting insertion. Replacing “sample” in “Before sample after” preserved both surrounding words. Cancel kept committed chunks and Stop flushed the pending sample. Moving to the second field stopped insertion and left it untouched. The password field had no overlay.

An initial run exposed stale keyboard bounds after dismissal. Disabling the service window cache fixed this on the tested device. Dismissal during streaming removed the overlay and reopening the keyboard restored idle Kip. A six-chunk replacement also exposed an extra trailing space. Moving the separator to the beginning of the next phrase fixed it on retest.

This is a smoke check with a reserved overlay strip, one supported editor and timed chunks. It does not complete the 100-trial gate, prove arbitrary host support or exercise audio. Next checks include interruptions, rotation, composing spans, longer drafts, other keyboard layouts and additional host editors.

### Phase 2 microphone trials · 2026-12-31

Installed 0.3-dev on the same physical Samsung SM-A356E. With the accessibility service enabled and microphone and notification permissions absent, tapping Kip in the fixture left the draft unchanged and no recording was observed. The merged manifest requests microphone and notification access and has no Internet permission. After the user granted both permissions, Kip started capture directly over Gboard in Kip Test Draft on Android 17. The host stayed focused. The Android mic indicator, live level, elapsed timer and recording notification appeared. The synthetic draft stayed unchanged.

- Completed 20 consecutive cycles, alternating 10 Stop and 10 Cancel actions. Each cycle checked Android AppOps for running RECORD_AUDIO and notification 41 while active. Both cleared on all 20 post-action checks. The checks sampled state after a delay and do not measure exact release latency.
- Additional runs confirmed release on cursor movement, switching fields, dismissing the keyboard and switching applications. The password field hid Kip. Dragging between edges did not start capture. A subsequent short session stopped successfully.
- Two immediate taps at the idle button position left a single visible recording session active during the control transition. The visible Stop control ended it. Do not rely on double-tap to stop. The last check showed no running mic operation and no recording notification. No common audio-file extensions were found in the debug app directory.
- Unverified cases include the notification Stop action itself, screen lock, process death, permission revocation mid-session, competing capture, calls and input route changes. The test covered one physical device and one host, with no TinyASR or transcript generation.

### TinyASR device benchmark · 2026-12-31

The 0.4-dev engine on the Samsung SM-A356E (Android 17, arm64) loaded the bundled English pack and VAD in 338 ms including integrity checks. A 3-second digital silence fixture emitted no text. On a 7.76-second generated English clip, the first run matched the 17-word reference. Five decode times were 3275, 3471, 3239, 3340 and 3375 ms. Final flush times were 272, 256, 269, 253 and 253 ms. The last run reported two live commits and the first at 1.56 seconds of input. The test supplied PCM as quickly as possible. These numbers exclude editor insertion, and the one synthetic reference cannot establish real-world word error rate or a release p95.

In the extended run, the same fixture was padded with leading silence to 10 seconds. All 30 decodes matched the reference ignoring case. Median decode time was 3,622 ms, computed from the two central observations. The p95 final flush was 266 ms with a maximum of 410 ms. Cold model preparation took 351 ms. The final run produced two live commits before the remaining words were flushed. The installed app APK was 44,127,371 bytes and contained the arm64 runtime, ASR model, VAD and notices. Only the test APK contained the generated speech fixture.

Two manual microphone sessions ended on the phone. The test draft changed, but the suggested reference phrases were absent. No recording or live transcript was collected for scoring. A separate short Cancel test released the mic, removed the notification and left the draft length unchanged. Exact live accuracy, Cancel with a known pending phrase, long sessions and end-to-end insertion delay still require controlled tests. The Android instrumentation runner force-stops its target process when finishing. On this device the enabled service lost its binding, and reinstalling the same debug APK restored Kip above the test draft.

### Google Keep share draft · 0.5-dev · 2026-12-31

On the Samsung SM-A356E with Gboard and Google Keep 5.26.501.03.90, a temporary debug build replayed the 17-word PCM fixture through the local decoder and editor adapter at approximately real-time speed. A first staging attempt missed the temporary file and opened the microphone for 3.14 seconds. The successful replay used the verified file with the microphone off. The full draft matched its original nine-character prefix plus a space and the complete reference. No Save or Send control was used.

An editor inspection during an earlier run restarted the connection. A separate trial stopped after two phrases when line wrapping briefly narrowed the keyboard gap. The successful rerun used a compact control and tolerated a transient resize in the same window. The regular APK omits replay and diagnostic code. This is an insertion check for one Keep share dialog, not a live voice accuracy test. Standard notes, WhatsApp chats, and other keyboard geometries remain unverified. Partial-word counts improve feedback without changing the engine’s commit timing.

### Onboarding and practice · 0.6-dev · 2026-12-31

On the physical Samsung SM-A356E running Android 17 in dark mode, the first launch exposed a status bar initialization crash. Moving the system bar call after content attachment fixed startup. Verified welcome, privacy, English readiness, completion, Home, enabled apps, settings, license navigation entry and offline language. The existing grants reduced setup to four steps. Replaying setup used the same four-step count. Left-side placement moved the practice overlay and was restored to the original right side. Practice displayed Gboard and the real accessibility window. AppOps confirmed mic start and release on Cancel. No successful spoken phrase was scored in this UI pass.

A separate temporary package on the same phone showed the six-step path without grants. Not now opened Home with a repair action. Continue setup returned to the microphone page. Dismissing the Android permission prompt left the mic off and offered app settings. The temporary package was removed. Existing microphone and notification grants and the accessibility binding remained intact on the regular build. Full first-time grant flow, light mode, TalkBack, large text and the five-person usability gate remain unverified.

### Cross-app eligibility and streaming · 0.7-dev · 2026-12-31

On the physical Samsung SM-A356E with Android 17, Home and Settings had no app selector. Kip appeared in both ordinary fixture fields and in the title and body of an unsaved Google Keep share draft. It disappeared with the keyboard and stayed hidden in the fixture password field. These checks cover overlay visibility only.

On the same 7.76-second generated clip as 0.4-dev, all five unpaced runs matched the 17-word reference. Median decode time fell from 3,340 to 2,565 ms and median final flush from 256 to 210 ms. The last run produced nine live chunks versus two, starting at 1.32 seconds of input versus 1.56. Three seconds of digital silence produced no text. A separate run paced at 20 ms per frame matched the reference and produced its first chunk after 1,411 ms of wall time. This excludes microphone startup, editor insertion and rendering. Real speech accuracy and end-to-end latency remain unverified.

### Single-button recording and longer drafts · 0.8-dev · 2026-12-31

On the physical Samsung SM-A356E running Android 17, two practice sessions started and released the microphone by tapping the same position. AppOps reported 888 ms and 2,647 ms of mic use. The first session retained one 141 px square window throughout capture and finishing. Keyboard dismissal removed it. Android graphics statistics for the second practice interval showed 7 janky frames out of 369, with 95% rendered within 7 ms. These are app-wide frame timings during the interaction. Secure overlay artwork was masked in screenshots.

The phone instrumentation replaced a selection in an Android EditText and verified 300 writes, ending at 7,295 UTF-16 units. Synthetic speech revisions passed, including repeated, split and merged words. Five unpaced runs and one paced run matched the generated English reference. The paced run emitted nine live updates, starting at 1,400 ms. This excludes capture startup and screen insertion. No external app testing was performed for this build.

### Continuous speech, formatting and parallel decoding · 0.9-dev

The physical Samsung SM-A356E passed the generated reference, revision, punctuation, spacing, capitalization and 7,295-unit draft checks. With the native helper enabled, median decode time on the last five runs was 1,911 ms versus 2,581 ms in 0.8-dev. The final flush median was 154 ms. The paced reference yielded nine updates, with the first after 1,424 ms. This shows faster total processing without a demonstrated improvement in time to first text.

The first sustained run filled the input queue while the phone locked. Pacing now uses uptime so suspended time cannot cause an artificial burst of frames on wake. The same queue bound remained in force. One worker session then consumed 73.28 seconds of generated speech and pauses, produced 80 updates including live output after 60 seconds, and included all eight occurrences of “meeting notes”. This does not measure live microphone duration, accuracy across different speakers, long-term memory stability or thermal behavior.

On the same phone, practice showed Ready and then Listening. Dragging left and back right docked the same overlay without starting capture. AppOps confirmed release after a second tap (1,562 ms total capture) and after keyboard dismissal (1,143 ms). Dismissal also removed the overlay. Android counted 4 janky frames out of 256 across the two-tap interaction, with a 6 ms 95th percentile. Secure overlay artwork was masked in screenshots. No spoken phrase was scored in this practice check. Home was restored with the mic off.

### First output and input routing · 0.10-dev

On the physical Samsung SM-A356E, paced recognition of six generated English clips produced median first output at 724.5 ms versus 1,051 ms with the original refresh schedule. All six emitted before finalization. Word errors fell from one to zero across 57 words, ignoring case and punctuation. One clip slowed from 1,535 to 1,779 ms. These single runs do not establish real-world accuracy or latency. The earlier 7.76-second clip produced nine updates, first output at 750 ms and a matching transcript across five unpaced runs and one paced run. Median unpaced decode time was 1,944 ms.

The live practice prompt matched all six words on the Samsung. First verified text arrived 1.87 seconds after the tap, including microphone startup and any delay before speech. AppOps confirmed microphone release. This single sample cannot establish a general word error rate.

Input identity checks passed for simulated headset replacement, disconnection, ringtone, voice calls, communication mode, mute and missing IDs. No physical headset switch or call was exercised.

### Production hardening · 0.11-dev

On the physical Samsung SM-A356E, one speech worker consumed 906.84 seconds of generated speech and pauses at speaking pace, alternating 320-sample frames with pairs of 127 and 193 samples, then ending with 83 samples of silence. The worker returned 1,004 nonempty chunks and all 99 occurrences of “meeting notes”. Process CPU time was 527.712 seconds. At one-minute intervals from start through minute 15, process PSS ranged from 91,599 to 133,882 KiB, ending at 119,266 KiB. All 16 thermal samples were normal. These samples cannot exclude a slow leak. The phone was unplugged and went from 52% to 50% charge during the run. This is a whole-device reading with no idle control. The worker test excludes microphone capture, overlay rendering and editor insertion.

All 18 generated clips produced live output. Each condition covered the same 57 reference words spoken by six synthetic voices. Clean speech had zero word errors with median first output at 733 ms. Seeded noise at 12 dB signal-to-noise ratio had one substitution (“eat” for “leave”) and median first output at 838 ms. At roughly 30% faster speech there was one insertion (“vote” before “wait”) and median first output at 647 ms. The word score ignores punctuation and case. The times include the paced audio and decoder only. These samples do not measure real-world accuracy.

On-device regression checks passed for revisions, formatting, simulated interruptions and a 7,295-unit draft. In Practice, AppOps confirmed microphone activation and release on the second tap. Silence produced one inline retry message. Physical headset switching, incoming calls, large-screen layouts and revoked permission recovery remain unverified.

### Release packaging and interruptions · 0.12-dev

The Samsung SM-A356E ran the debug variant. A 7.76-second generated reference yielded nine updates, first output at 744 ms, and the expected words. The 7,295-unit draft, formatting, revision, simulated routing and call checks passed. Synthetic rectangle checks on the phone covered full-width, left and right panes, plus a pane too narrow to dock in. The activity-only landscape check on the Samsung confirmed two non-overlapping 1,078 px panes with visible artwork and scrollable controls. The checks do not establish physical tablet or folding-hinge compatibility.

The first live Bluetooth disconnection did not stop Kip. The user stopped it manually after 21.7 seconds. The revised recorder also watches removal of Bluetooth audio endpoints independently of recording input identity. This intentionally stops dictation even when a disconnected Bluetooth audio device was used only for playback. Practice identifies the current recording source. No new Bluetooth permission or automatic routing is used. On the same Samsung, the user confirmed the revised build stopped automatically on headset disconnection. Android AppOps independently confirmed microphone release after 12.938 seconds of total recording. This duration does not measure disconnect latency. A live incoming call remains untested.

Gradle produced an unsigned arm64 release APK and app bundle. APK inspection confirmed package local.thumbnapp, version 12 (0.12), target SDK 36, only microphone and notification permissions, bundled speech assets and licenses, and no test speech files. The APK passed 16 KiB zip alignment. Release lint reported zero errors and seven warnings. Neither artifact has a production signature. Release installation and distribution remain pending.

## Automation by phase

| When | Suite | Pass condition |
|---|---|---|
| Each change from P1 | Kotlin unit tests with fake clock, dispatcher and ports | Invalid transitions produce no side effects. For 1,000 seeded event permutations per run, each sequence writes at most once in order and invalidated sessions issue no new writes. Retain failing seeds. |
| P1 onward | Instrumented fixture app and UI Automator across apps | Original keyboard and focus retained. No edits on drag, rejection, cancellation or unknown fields. |
| P2 onward | Recorder instrumentation on physical hardware | Check recorder state and system mic indicator. No lingering active recorder after release, denial, service loss or crash. |
| P3 onward | Native tests and Kotlin/JNI contract | Empty, short, truncated, corrupt and long inputs handled without crash or stale callback. Test initialization failure and repeated close. |
| P4 onward | Integrated regression and release artifact inspection | Airplane-mode first run succeeds. Inspect merged manifest for network access and packaged dependencies. Inspect app files, logs, backups and crash output for synthetic canaries. No retained voice or draft. |
| P5 onward | Compose UI, screenshot and manual accessibility tests | Approved visual differences only. No clipped primary controls or unlabeled actions. Recovery works after revocation. |

Future Android CI should run lint, debug assembly and JVM tests per PR, then emulator instrumentation when platform code changes. Keep signing keys outside source control. Hardware tests and policy approval are separate gates. A browser test cannot substitute for them.

## Editor trials

Use at least three physical devices spanning the oldest proposed OS (API 33), an intermediate release and the latest target release. Include a low-memory arm64 phone, Samsung device and another OEM. Exercise stock keyboards, Gboard and SwiftKey where installable. Include messages, email, notes, browser forms and a WebView. Track exact device, OS, keyboard and host versions. Use only test accounts and synthetic drafts.

Simulate recognition events in P1. Use actual capture and recognition in P4. Include tablets, foldables and resizable windows. Run at least 100 trials in P1 and repeat with speech in P4. Distribute across devices, with at least 25 per device. Count a trial once. Unsupported combinations must be classified before reporting results.

| Count | Action | Required outcome |
|---:|---|---|
| 25 | Insert at start, middle and end including emoji and multiline drafts | Exactly one edit per stable chunk. Both surrounding substrings preserved. |
| 15 | Replace a selection, including active autocorrect and composing spans | Correct range only or documented safe refusal when unsupported |
| 15 | Cancel, drag, double-tap Stop or deliver duplicate final events | Drag never starts. Cancel preserves earlier chunks and discards the tail. Stop flushes the remaining speech once. |
| 20 | Change cursor, editor, app or lock device during capture and finalization | Discard old result. Never write into the new target. |
| 15 | Password variants, excluded fields, missing metadata or detached connection | No recording or insertion on ineligible fields |
| 10 | Rotate, split screen, floating or dismissed keyboard, hardware keyboard | Safe reposition or hide. No blocked host controls or focus theft. |

Any wrong-field edit, silent overwrite, duplicate, unintended send, captured password, retained recording or hidden active mic blocks release. Report missed valid insertions separately. Require successful intended writes in all supported deterministic fixture trials. Do not pass a build by silently counting every editor as unsupported.

## Recording trials

Repeat 20 start/stop/cancel cycles per device. Test denied access, permission revocation, another app using the mic, audio route changes, interruptions, process kill, repeated taps and screen lock. Confirm no capture before the user action, no live recorder after exit, and clean next-session recovery. Record only event order and elapsed time. Confirm a stable explicit stop path while the host activity is foreground. A prohibited background start must fail closed.

## Recognition and performance

Use at least 50 consented or openly licensed English clips with references, including conversational speech, accents, noise, names and silence. Keep audio outside Git. Record fixture version, model digest and normalization rules. Report word error rate as total substitutions, deletions and insertions divided by reference words. Report silence false inserts separately. Require zero text on the silent fixtures. Set a numeric quality ceiling after P3 baseline review and freeze it before beta. No undisclosed benchmark claims.

In P3 measure time to first stable chunk, per-chunk latency, sustained throughput and final flush without an editor. Include uninterrupted speech beyond 60 seconds, late revisions, duplicate boundaries, stalls and silence. Require no lost or repeated words from chunk assembly. On each device measure cold preparation separately. In P4 measure live speech-to-visible-text delay and end-to-end finalization. Run 30 warm ten-second utterances, record median and p95 time from Stop to observed draft update, including final inference. Initial midrange target is p95 under one second. Measure peak PSS, battery and thermal state over 20 minutes, then repeat after teardown. Block crashes, ANRs and unbounded resource growth. Set device-specific resource ceilings from the baseline before the release candidate.

## Experience and accessibility

- Test light and dark, system text sizes 100%, 150% and 200%, reduced motion, TalkBack, switch navigation and left/right controls. Aim for 4.5:1 normal text contrast and 3:1 large text and meaningful controls. Verify 48 dp minimum touch targets.
- Five new users should attempt setup and dictate an editable draft. At least four should finish unaided. Ask all five when the mic runs, where data goes and how to revoke access. Revise any misleading disclosure and retest.
- Verify both grant and decline paths in a clean install and after revocation. No repeated permission prompts without action.

## Release evidence

Copy the following into a private release report for each tested build. Use redacted screenshots and aggregate metrics only.

| Build SHA / model hash | Phase and test ID | Device / OS / IME / host | Expected | Observed | Pass, fail or blocked | Evidence / issue / owner |
|---|---|---|---|---|---|---|
| Pending | P1 editor | Pending | Safe ordered chunks | Unrun | Blocked on native harness | Unassigned |

For each failure record a synthetic reproducer, severity, fix commit and rerun. Require zero open release blockers, license inventory, privacy and Play declaration review, verified package signature and agreed supported-device list. If a safety regression appears, stop rollout, warn testers to disable the service, reproduce locally and publish a corrected build with a higher version code. Do not depend on a remote kill switch for an offline product.
