# Test and verification plan

The criteria below are proposed release gates. Only the existing browser checks are runnable today. Android results must be collected against an identified build. Missing evidence is unverified.

## Current checks

Run the build instructions in [README](../README.md). Run the export-producing browser suite in a clean working copy and inspect changes before committing. It checks sample cancellation, selection replacement, undo, dragging, tab changes, consent, settings, gallery images, horizontal fit at six widths and outgoing page requests. It does not validate Android overlay behavior.

## Automation by phase

| When | Suite | Pass condition |
|---|---|---|
| Each change from P1 | Kotlin unit tests with fake clock, dispatcher and ports | Invalid transitions produce no side effects. For 1,000 seeded event permutations per run, each session makes at most one write and no invalidated session writes. Retain failing seeds. |
| P1 onward | Instrumented fixture app and UI Automator across apps | Original keyboard and focus retained. No edits on drag, rejection, cancellation or unknown fields. |
| P2 onward | Recorder instrumentation on physical hardware | Check recorder state and system mic indicator. No lingering active recorder after release, denial, service loss or crash. |
| P3 onward | Native tests and Kotlin/JNI contract | Empty, short, truncated, corrupt and long inputs handled without crash or stale callback. Test initialization failure and repeated close. |
| P4 onward | Integrated regression and release artifact inspection | Airplane-mode first run succeeds. Inspect merged manifest for network access and packaged dependencies. Inspect app files, logs, backups and crash output for synthetic canaries. No retained voice or draft. |
| P5 onward | Compose UI, screenshot and manual accessibility tests | Approved visual differences only. No clipped primary controls or unlabeled actions. Recovery works after revocation. |

Future Android CI should run lint, debug assembly and JVM tests per PR, then emulator instrumentation when platform code changes. Keep signing keys outside source control. Hardware tests and policy approval are separate gates. A browser test cannot substitute for them.

## Editor trials

Use at least three physical devices spanning the oldest proposed OS (API 33), an intermediate release and the latest target release. Include a low-memory arm64 phone, Samsung device and another OEM. Exercise stock keyboards, Gboard and SwiftKey where installable. Include messages, email, notes, browser forms and a WebView. Track exact device, OS, keyboard and host versions. Use only test accounts and synthetic drafts.

Run at least 100 trials in P1 and repeat with speech in P4. Distribute across devices, with at least 25 per device. Count a trial once. Unsupported combinations must be classified before reporting results.

| Count | Action | Required outcome |
|---:|---|---|
| 25 | Insert at start, middle and end including emoji and multiline drafts | Exactly one intended edit. Both surrounding substrings preserved. |
| 15 | Replace a selection, including active autocorrect and composing spans | Correct range only or documented safe refusal when unsupported |
| 15 | Cancel, drag, double-tap Stop or deliver duplicate final events | Zero writes on drag or cancel. At most one after Stop. |
| 20 | Change cursor, editor, app or lock device during capture and finalization | Discard old result. Never write into the new target. |
| 15 | Password variants, excluded fields, missing metadata or detached connection | No recording or insertion on ineligible fields |
| 10 | Rotate, split screen, floating or dismissed keyboard, hardware keyboard | Safe reposition or hide. No blocked host controls or focus theft. |

Any wrong-field edit, silent overwrite, duplicate, unintended send, captured password, retained recording or hidden active mic blocks release. Report missed valid insertions separately. Require successful intended writes in all supported deterministic fixture trials. Do not pass a build by silently counting every editor as unsupported.

## Recording trials

Repeat 20 start/stop/cancel cycles per device. Test denied access, permission revocation, another app using the mic, audio route changes, interruptions, process kill, repeated taps and screen lock. Confirm no capture before the user action, no live recorder after exit, and clean next-session recovery. Record only event order and elapsed time. Confirm a stable explicit stop path while the host activity is foreground. A prohibited background start must fail closed.

## Recognition and performance

Use at least 50 consented or openly licensed English clips with references, including conversational speech, accents, noise, names and silence. Keep audio outside Git. Record fixture version, model digest and normalization rules. Report word error rate as total substitutions, deletions and insertions divided by reference words. Report silence false inserts separately. Require zero text on the silent fixtures. Set a numeric quality ceiling after P3 baseline review and freeze it before beta. No undisclosed benchmark claims.

On each device measure cold preparation separately. Run 30 warm ten-second utterances, record median and p95 time from Stop to observed draft update, including final inference. Initial midrange target is p95 under one second. Measure peak PSS, battery and thermal state over 20 minutes, then repeat after teardown. Block crashes, ANRs and unbounded resource growth. Set device-specific resource ceilings from the baseline before the release candidate.

## Experience and accessibility

- Test light and dark, system text sizes 100%, 150% and 200%, reduced motion, TalkBack, switch navigation and left/right controls. Aim for 4.5:1 normal text contrast and 3:1 large text and meaningful controls. Verify 48 dp minimum touch targets.
- Five new users should attempt setup and dictate an editable draft. At least four should finish unaided. Ask all five when the mic runs, where data goes and how to revoke access. Revise any misleading disclosure and retest.
- Verify both grant and decline paths in a clean install and after revocation. No repeated permission prompts without action.

## Release evidence

Copy the following into a private release report for each tested build. Use redacted screenshots and aggregate metrics only.

| Build SHA / model hash | Phase and test ID | Device / OS / IME / host | Expected | Observed | Pass, fail or blocked | Evidence / issue / owner |
|---|---|---|---|---|---|---|
| Pending | P1 editor | Pending | Single safe edit | Unrun | Blocked on native harness | Unassigned |

For each failure record a synthetic reproducer, severity, fix commit and rerun. Require zero open release blockers, license inventory, privacy and Play declaration review, verified package signature and agreed supported-device list. If a safety regression appears, stop rollout, warn testers to disable the service, reproduce locally and publish a corrected build with a higher version code. Do not depend on a remote kill switch for an offline product.
