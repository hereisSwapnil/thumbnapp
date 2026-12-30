# 0003 · Bundle English recognition locally

2026-12-31 · Proposed · Engineering plan

## Context

First launch must support offline speech. Users should not have to sign in, grant network access or download a model after setup.

## Decision

Evaluate a pinned TinyASR English pack with an isolated Rust/C runtime behind JNI. Treat capture and inference as separate replaceable ports.

## Alternatives and consequences

A hosted service breaks the offline goal. Device speech APIs can reduce package size but model availability varies. Bundling adds distribution, native build and memory costs. Acceptance depends on verified licensing, a repeatable native build, quality testing and physical-device budgets.
