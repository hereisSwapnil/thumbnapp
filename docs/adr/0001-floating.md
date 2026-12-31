# 0001 · Keep the user's existing keyboard

2026-12-31 · Accepted for design · Product owner

## Context

People want a one-tap dictation control while keeping their keyboard, languages and autocorrect.

## Decision

Place a draggable Kip next to supported inputs. Only explicit user action initiates speech. Stable chunks enter the draft live. Stop flushes the tail. Cancel keeps committed text. See [0004](0004-streaming.md). Never send.

## Alternatives and consequences

A full IME gives direct editing integration but forces keyboard switching and requires a typing product. A copy-only recorder is simpler but adds manual transfer. The floating approach depends on Android permissions, supported editors and Play review. Validate these first. If feasibility fails, revisit the product decision explicitly.
