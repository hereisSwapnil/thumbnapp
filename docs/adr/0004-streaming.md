# 0004 · Continuous dictation into the current draft

2026-12-31 · Accepted for V1 · Product owner

## User experience

With every required permission granted, tap Kip in an eligible editor. Keep the current keyboard and app visible. Start previewing speech immediately while detecting English or Hindi. Resolve the language by the first native commit and keep it fixed for subsequent writes. Insert confirmed phrases during recording. Stop flushes only outstanding speech. There is no fixed session duration. Tap the same button again to release the mic and flush remaining speech once. The system notification also offers Stop. Internal cancellation immediately drops unfinished speech and keeps inserted text. Never send. Focus loss, external edits and interruption behave like Cancel.

## Engineering consequences

Use only bundled TinyASR. Streaming hypotheses can change. The adapter must emit ordered, non-overlapping stable deltas, including word separators, and keep tentative words out of the editor. Never append a complete cumulative hypothesis twice. Test stability and latency against a pinned build before shipping. If recognition cannot keep up within bounded buffers, stop safely and report the interruption.

Each session owns one editor generation. Only the first confirmed chunk may replace the initial selection. Each verified write establishes the expected cursor and revision for the next chunk. A missing sequence, unknown composition, changed target or uncertain result stops the stream. Never retry an uncertain write or remove earlier chunks on Cancel. Undo is a separate action requiring proof of the original range and unchanged contents.

## Compatibility

Include phones, tablets, foldables and multi-window layouts. Investigate older Android versions without weakening these guarantees. API 33 is the initial laboratory baseline. Permission grants alone do not prove microphone startup is allowed. Block activation when prerequisites are missing. Unsupported devices get an explanation, with no alternate recording screen, clipboard, other recognizer or cloud route.

## Web parity amendment · 31 December 2026

Confirmed mode displays a revisable preview by default. It is optional, non-interactive and cleared on interruption. Only native commits reach external drafts. Existing users who chose earlier insertion keep that setting. Only the app-owned Practice field may replace spaces with paragraph breaks at Stop, after checking the full inserted range and cursor. No cross-app rewrites.
