# TinyASR web and Android dictation

31 December 2026 · Proposal for Thumbnapp at `1e0a574` · [TinyASR reference at c2e03f2](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84)

## Implementation status

The debug app now defaults to confirmed insertion with a revisable preview. Practice supports bounded, verified paragraph formatting. External fields require readback in confirmed mode and never receive paragraph replacements. Early insertion remains available. See the [current architecture](architecture.md), [replay harness](web-replay.md) and [verification notes](verification.md). The comparison below describes the original baseline and design rationale.

## Original proposal

**Recommendation** — Give Android a live, revisable preview and let TinyASR supply the exact words for each permanent insertion. Start in Practice, where the app controls the display. In other apps, show the preview next to Kip and write confirmed text once. Keep the current streaming option during the comparison. No additional punctuation model is needed to test this.

The reference is the linked repository's **live microphone** path with English selected. The web file uploader uses a different decoder. The web app can revise its entire transcript. [Android's accepted contract](adr/0004-streaming.md) protects earlier writes, keeps tentative words private and preserves the current keyboard. Showing tentative text even in an overlay needs an explicit product decision before rollout. Exact in-field revision in a third-party app would change that contract further.

## What I reproduced

I ran the repository's single-thread [WebAssembly binary](https://github.com/dkaraush/tinyasr/blob/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/web/tinyasr.wasm) under Node using the web worker's session functions. I fed the 14 existing synthetic PCM clips in 640-sample blocks, called finish once, then replayed each batch through the local Android debug classes. The simulation applied StreamingTranscript, SpeechWorker's nonblank/final filter, SentenceBuffer and formatSpeech for an empty draft. The comparison was against the same run's committed words with web spacing, including case and punctuation. Fixed English, no vocabulary, no TinyPar, unpaced. These short clips are below TinyPar's threshold.

| Run | Exact matches between Android formatting and the same engine's commits | Differences |
|---|---:|---|
| Web default beam 1 | 13 of 14 | Fast Aman greeting |
| Beam 2 in the same WASM engine | 12 of 14 | Fast Aman greeting and vocabulary clip |

These counts measure agreement, not accuracy. On fast Aman both runs committed “I will get back to you soon.” Android retained “Thanks for calling. I will get back to you soon.” The [fixture script](../android/native/accuracy.sh) confirms the greeting was spoken. On beam 2 the engine committed “Switnell” and Android kept “Swift” for “Swapnil”. Neither got the name right. Beam 2 did recognize “Thumbnapp” where beam 1 produced “Thumbna”. Keep personal vocabulary available.

Three controlled event sequences isolate the Android policy. Send the same five-word open partial twice, with successive 300 ms words and an empty tail, then send the commit below with matching times.

| Earlier open text | Native commit / web | Android sentence buffer |
|---|---|---|
| Hello Sam are you there | Hello, Sam are you there? | Hello Sam are you there? |
| Call John after the meeting | Call Jon after the meeting. | Call John after the meeting. |
| We can leave now thanks | We can leave. Now thanks. | We can leave. Now thanks. |

The last case works because a single mark can attach to the last issued word. A comma earlier in the prefix or a corrected name cannot use that path. At this point **nothing has been written into the editor yet** in sentence mode. Android can safely honor the correction by keeping the provisional text separate.

This is a host replay. It does not exercise the browser microphone, device capture, Android ARM decoder, overlay or keyboard. Scheduling can change live hypotheses. [Existing phone checks](verification.md) also found the greeting issue and measured decoder output separately from visible writes. Don't treat decoder timing as the user's wait.

## Where the architectures diverge

| Stage | Web microphone | Android today | Implication |
|---|---|---|---|
| Acquisition | Requests raw audio, retries with browser processing if near-silent. AudioWorklet resamples to 16 kHz floats and posts at least 640 samples. | MicProbe uses MIC, mono 16 kHz PCM16. SpeechWorker queues up to 150 audio blocks of 320 samples plus Stop. JNI converts to float. | Both feed a 40 ms internal frame. Device processing and rate conversion can affect recognition. Compare identical PCM first. |
| Runtime | Worker runs WASM with optional helper threads, downloads models and supplies a clock. | A serial executor owns JNI, Rust and bundled verified assets. Native std has a monotonic timer. | Keep offline loading, bounded queues and cancellation. Compare actual lag under load. |
| Recognition | Default auto language can replay earlier audio on a switch. Fixed English uses the first English pack. Beam 1, standard refresh. | English only, same pack and Silero VAD. Beam 2, optional user hints with bias 3. Build patch halves the nominal 320 ms refresh for the first 1.6 seconds. | Pin English, disable hints and isolate beam and refresh independently. Refresh is subject to onset and load limits. |
| Partial result | Displays committed words, revised open words and a visually lighter live tail. Each partial replaces both tentative arrays. | StreamingTranscript compares consecutive hypotheses, holds the latest word, uses pause confidence and promotes an agreed prefix to irreversible deltas. | Useful for early writes. In sentence mode it freezes choices before the user sees them. |
| Commit | Appends exactly that event's words, clears tentative text, then processes subsequent events in order. | TinyAsr collapses a push into one string and one “any commit” flag. Default sentence mode flushes buffered deltas on the flag. With the toggle off, Kip writes deltas immediately. | A batch can lose boundaries. A commit with no new delta can be filtered out. A following partial must stay tentative. |
| Rendering | Uses each word's join flag across regions. A new recording starts a paragraph. | Deltas lose leading join metadata. SentenceBuffer formats against its own string, then ConnectionEditor formats again at the cursor. | Preserve native spelling, punctuation, casing and joins within the utterance. Apply host spacing once at the edges. |
| Stop | Final re-decode, completion decision and commits. Optional TinyPar can replace the recording with line and paragraph breaks. | Finish drains queued speech. No TinyPar asset. The event parser rejects replace. | Handle replacement explicitly in an owned draft before enabling TinyPar. Never append the replacement as more speech. |
| Ownership | Page owns transcript, audio replay, language reset and file import. | Accessibility input connection targets another app. Selection, focus, composing state and readback can change. | Preserve cancellation, user control and no automatic send. File import, playback and recording retention are separate features. |

I compared the Git blob IDs of the cached compressed English pack and Silero VAD with the upstream tree. Both matched (`b3c9fc7d`, `a7c24864`). [Android fetch](../android/native/fetch.py) pins the same Rust revision. [The build script](../android/native/build.sh) changes the runtime refresh interval. Matching files do not guarantee identical output across CPU targets.

### What ends a sentence

[The Rust session](https://github.com/dkaraush/tinyasr/blob/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/src/session.rs#L441-L518) handles punctuation and completion. With the end-of-turn head active in normal mode it checks after 240 ms of quiet, checks again if necessary at 480 ms and can freeze then. Three seconds of quiet forces closure. During continuous speech, a repeated sentence boundary with a following word and at least 1.5 seconds of subsequent audio can freeze. A region exceeding 20 seconds can also be cut at a pause **mid-sentence**. Stop can produce an ellipsis for an unfinished thought. A commit is a stable span, not a guarantee of exactly one grammatical sentence.

[Web rendering](https://github.com/dkaraush/tinyasr/blob/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/web/index.html#L525-L578) follows these events without another sentence splitter. [TinyPar](https://github.com/dkaraush/tinyasr/blob/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/src/tinypar.rs#L1-L29) handles line and paragraph breaks. Live finish requires at least two committed pieces and 300 counted characters for replacement. It cannot explain missing commas on short messages.

## Implementation order

### 1. Preserve the event stream and lock down the comparison

- In [TinyAsr.kt](../android/app/src/main/java/app/hereisswapnil/thumbnapp/TinyAsr.kt) parse ordered partial, commit, end-of-turn and replace events. Keep word text, join and timestamps. Represent stream completion separately. Leave the JNI JSON transport intact.
- In [SpeechWorker.kt](../android/app/src/main/java/app/hereisswapnil/thumbnapp/SpeechWorker.kt) deliver all semantic changes, including empty clears and commits with no new legacy delta. Coalesce only consecutive previews. Bind work to the originating session and discard stale callbacks.
- Extend [RecognitionCheck](../android/app/src/androidTest/java/app/hereisswapnil/thumbnapp/RecognitionCheck.kt) with the three sequences above, commit followed by partial in one batch, multiple commits, empty finish, split/merged words, repeated words, pause and resume. Run the current and proposed paths side by side on fixtures only. Preserve the fast greeting as an explicit accuracy check.

### 2. Make Practice behave like the web app

- Maintain frozen words, open words and tail. Partial replaces open and tail. Commit appends its words once and clears both provisional arrays. End-of-turn is advisory. Finish processes all remaining events then clears the preview. Replace updates only the current recording in an app-owned view.
- Show frozen text normally, open text as revisable and tail with lighter styling. Keep the draft editable outside the active range. Cancel drops only pending speech. Test uninterrupted speech, thinking pauses, Stop immediately after a word, and restarting in the same draft.
- Compare the exact native result with the displayed words before any host-specific spacing. Flag omissions for review against audio. Avoid automatically merging discarded guesses back into the transcript.

### 3. Transfer that behavior to Kip

- In [KipService.kt](../android/app/src/main/java/app/hereisswapnil/thumbnapp/KipService.kt) bypass StreamingTranscript and SentenceBuffer for the new confirmed mode. Use a compact non-focusable preview near Kip if enabled, hide it on interruption, and never expose it in excluded fields. Keep the keyboard and target visible. If space is limited, fall back to confirmed writes without preview.
- In [Dictation.kt](../android/app/src/main/java/app/hereisswapnil/thumbnapp/Dictation.kt) render joined words once. Preserve forced-cut continuations, acronyms, decimals and quotes. Handle selection edges, existing punctuation and adjacent words separately. Replace the original selection only on the first real insertion. Split long writes within 1,024 UTF-16 units at safe word boundaries including added spaces.
- [ConnectionEditor.kt](../android/app/src/main/java/app/hereisswapnil/thumbnapp/ConnectionEditor.kt) currently accepts missing initial readback and simulates cursor progress. Require verified readback for the new path. Measure lost host coverage. On changed focus, unexpected composition, readback failure or an uncertain write, stop without retrying or undoing previous text. Preserve the existing option behind its setting during testing.
- Clarify the setting as “Insert confirmed text” if commits are used. Update the streaming decision and user-facing description together when the preview policy is chosen.

### 4. Tune only the remaining differences

Run a 2 × 2 test on the same device with beams 1 and 2 and stock versus accelerated refresh. Begin with fixed English and no hints. Repeat with vocabulary enabled, then compare supported raw capture with MIC under quiet and noisy conditions. Keep the existing defaults until measured. If long-form layout matters, evaluate bundled TinyPar in Practice, including memory growth with long recordings. Whole-recording replacement in external apps remains out of scope under the current contract. Revisit the [offline formatting experiments](offline-formatting-plan.md) only for errors present in native output itself.

## Acceptance and rollout

1. **Event fidelity** — For each identical event trace, match web text exactly after every batch in Practice, including resets and joins. In an initially empty verified external field, match commits exactly before optional paragraph replacement. Test nonempty drafts against explicit boundary expectations.
2. **Accuracy** — Score word deletions, substitutions, punctuation, capitalization and exact sentences separately. Review every dropped phrase against the recording, especially fast Aman. Add consented natural speech, names, questions, noise, 20+ second runs and long paragraphs. Keep the existing mode available if the new one drops more spoken words.
3. **Responsiveness** — On the same phone record median and p95 speech-to-preview, speech-to-first-verified-write, pause-to-commit and Stop-to-last-verified-write separately. Compare with the current build. Track queue depth, thermal state, memory and interruptions over 15 minutes. Use fixture timing and counters without logging personal speech.
4. **Editor safety** — Test Practice, the fixture, a messaging field and a multiline notes field with the user's keyboard. Include cursor moves, selection replacement, lock, app switch, notification Stop, rapid restart and unsupported readback. Require zero duplicate writes, wrong-field edits, automatic sends or writes after cancellation. Roll out behind a flag with the current path as rollback.

Reference details — [web worker and beam](https://github.com/dkaraush/tinyasr/blob/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/web/index.html#L118-L201), [language and mic capture](https://github.com/dkaraush/tinyasr/blob/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/web/index.html#L663-L798), [Android capture](../android/app/src/main/java/app/hereisswapnil/thumbnapp/MicProbe.kt), [JNI adapter](../android/native/bridge.c).
