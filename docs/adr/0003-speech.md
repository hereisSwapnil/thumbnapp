# 0003 · Bundle English and Hindi recognition locally

2026-12-31 · Accepted for V1 · Product owner

## Context

First launch must support offline speech. Users should not have to sign in, grant network access or download a model after setup.

## Decision

Use pinned TinyASR English and Hindi packs plus the bundled tinylid language detector with an isolated Rust/C runtime behind JNI. Automatic mode chooses one language per utterance before confirmed insertion. Treat capture and inference as separate replaceable ports.

## Alternatives and consequences

A hosted service breaks the offline goal. Device speech APIs can reduce package size but model availability varies. Bundling adds distribution, native build and memory costs. Release depends on verified licensing, a repeatable native build, quality testing and physical-device budgets.

## Debug implementation · 0.4-dev

- [TinyASR source](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84) at API version 10, compiled with Rust for aarch64-linux-android. The [source manifest](../../android/native/sources.txt) pins the files used in the build.
- [Quantized weights](https://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models) include the en-ru-uk model and Silero VAD. Each recognizer session requests only en. No automatic language identification or alternate engine is loaded.
- The [build input script](../../android/native/fetch.py) verifies compressed asset SHA-256 digests. The app verifies decompressed digests at model preparation. TinyASR and Silero license files accompany the APK.
- TinyASR can revise partial words. In 0.7-dev the adapter also accepts repeated word prefixes ahead of a commit, holding back the last word. Early words can differ from a later final decode. Continuous speech can still delay a commit until a sentence boundary or an internal split. No fixed interval between visible updates is promised.
