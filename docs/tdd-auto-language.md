# TDD evidence · English/Hindi automatic detection

The user journey was: as a user, I can speak English or Hindi without choosing a language, so that Kip inserts the matching offline transcript.

RED evidence:

- Added `LanguageGateTest` for buffering, confidence retries, fallback and cancellation.
- `./gradlew :app:testDebugUnitTest --tests app.hereisswapnil.thumbnapp.LanguageGateTest` failed because `LanguageGate` was not implemented.
- Checkpoint: `bd0b544`.

GREEN evidence:

- Implemented the gate, `tinylid` JNI bridge, English/Hindi model loading, buffered replay and editor-safe delayed insertion.
- `./gradlew :app:testDebugUnitTest` passed.
- `./gradlew :app:assembleDebug` passed with the arm64 native library and both language packs.
- `./gradlew :app:lintDebug` passed.
- Checkpoints: `e1e2ac0`, `ea607d0`, `99e053a`.

The passing tests prove the language gate’s state transitions and cancellation behavior. They do not establish acoustic Hindi accuracy, microphone startup behavior or cross-app insertion safety on physical devices; those remain release verification work.
