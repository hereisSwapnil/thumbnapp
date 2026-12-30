# 0002 · Kotlin with separate app and overlay surfaces

2026-12-31 · Proposed · Engineering plan

## Context

The most uncertain operations involve Android windows, changing input targets and microphone lifecycle. The first launch is Android only.

## Decision

Compose owns activity screens. A service-owned native View renders the overlay. A single Kotlin session coordinator manages events and effects across both.

## Alternatives and consequences

Flutter and React Native offer shared layouts but still require platform integrations for these risks. Compose in a service window could reuse UI primitives but adds lifecycle ownership. The split requires visual parity tests. Retain it only if the native overlay passes focus, accessibility and teardown checks.
