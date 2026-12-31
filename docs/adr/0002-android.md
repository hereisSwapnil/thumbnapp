# 0002 · Kotlin with separate app and overlay surfaces

2026-12-31 · Proposed · Engineering plan

## Context

The most uncertain operations involve Android windows, changing input targets and microphone lifecycle. The first launch is Android only.

## Decision

Compose owns activity screens. A service-owned native View renders the overlay. A single Kotlin session coordinator manages events and effects across both.

## Alternatives and consequences

Flutter and React Native offer shared layouts but still require platform integrations for these risks. Compose in a service window could reuse UI primitives but adds lifecycle ownership. The split requires visual parity tests. Retain it only if the native overlay passes focus, accessibility and teardown checks.

## Implementation note · 0.6-dev

The current debug build retains native Android Views for both surfaces to reuse the existing overlay and installed Android toolchain. Activity screens use bundled fonts, rendered Kip poses and system theme detection. Compose remains a proposal. Evaluate migration against large-text, accessibility and navigation tests before changing toolkits.
