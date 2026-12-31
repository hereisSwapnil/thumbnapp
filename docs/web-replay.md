# Replay synthetic English speech

Use the Android build prerequisites in the [README](../README.md), macOS speech voices, FFmpeg, Node and JDK 17. From the repository root run

```sh
bash android/native/fixture.sh
bash android/native/accuracy.sh
(cd android && ./gradlew :app:compileDebugKotlin)
node scripts/web-replay.cjs
```

The script downloads hash-checked WASM, JSON and Kotlin dependencies into a temporary directory. It uses the local Android pack and VAD. It feeds 14 synthetic clips in 640-sample blocks at beams 1 and 2. The Java harness compares the compiled Android parser, preview state and confirmed text against an independent rendering of each web event batch. A mismatch identifies the clip and batch. The batch count can vary with scheduling. No microphone, user audio, editor or TinyPar is involved. The phone checks in the README exercise native decoding, paragraph isolation and verified writes separately.
