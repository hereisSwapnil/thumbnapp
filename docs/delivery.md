# Phased delivery plan

Phase 0 covers design and planning. Phase 1 has started with a local debug harness. A debug-only accessibility overlay targets a separate synthetic editor APK. Physical-device compatibility trials remain open. Phase 2 passed 20 capture and release cycles on one Samsung device in the isolated test host. The remaining interruption and platform checks are listed in the [verification report](verification.md#phase-2-microphone-trials--2026-12-31). Phase 3 has a device benchmark and an early Phase 4 integration in the synthetic host. Phase 5 onboarding, Home, settings and in-app practice are in the 0.6-dev build. The larger speech corpus, compatibility matrix and usability gates remain open. The sequence is conditional on test evidence. No release date or universal device compatibility is assumed.

| Phase | Build or decide | Design work | Evidence required to advance |
|---|---|---|---|
| 0 · Reference | Review working name, current prototype, [architecture](architecture.md) and decision records | Check [design guide](design.md), assets and [screen map](screen-map.md) | Offline demo passes, missing native behavior listed, design owner reviews the flows |
| 1 · Editor feasibility | Create minimal Kotlin harness with synthetic drafts. Exercise eligibility, overlay placement, drag and simulated streaming insertion with no mic. | One static Kip and explicit insert action. Measure clearance around keyboards and composers. | [Editor trials](verification.md#editor-trials) pass, incompatible fields documented. If unsafe, disable affected contexts or stop. |
| 2 · Recording feasibility | Test explicit start, ongoing indication, permission denial, interruption, lock, release and app switching. No ASR yet. | Real recording indicator, cancel, stop and recovery. Validate disclosure before system settings. | Prove a compliant start path on every proposed Android version. Zero capture before a tap or after cleanup. Document policy review. A failed path blocks integration. |
| 3 · Engine | Pin runtime and English model, verify licenses and artifact digests, benchmark local fixtures in airplane mode. | Add loading, silence, microphone error and unavailable model states | [Recognition measures](verification.md#recognition-and-performance) reported by device. Measure first stable chunk and final flush latency. If budgets fail, optimize TinyASR or narrow support. |
| 4 · Vertical slice | Connect coordinator, editor, audio and engine. Add practice adapter, guards on stale results and one verified write per chunk. | Finalize listening, finishing, feedback and conditional undo on real host apps | Repeat phase 1 with real speech. Pass cancellation races, privacy inspection and process-death recovery. |
| 5 · Product beta | Build Compose onboarding, home, settings, privacy and repair. Reconcile actual OS state after returning from settings. | Dark mode, landscape, reduced motion, TalkBack, large fonts and adaptive icon masks | [Usability and accessibility](verification.md#experience-and-accessibility) pass. Freeze supported combinations. Clear the name before public identifiers. |
| 6 · Release candidate | Rebuild from pinned inputs, verify signed artifact and notices, complete Play disclosures and review video | Capture screenshots from the release build. Remove unsupported claims and prototype-only visuals. | Archive [release evidence](verification.md#release-evidence), obtain required approvals, stage rollout with a halt and rollback procedure. |

## Initial engineering backlog

1. Create a debug-only app with one ordinary field, selection replacement, password, multiline and delayed focus-switch examples. Use synthetic strings only.
2. Implement the pure state machine and a fake editor before enabling any service. Generate out-of-order events and assert at most one write per chunk.
3. Compare the same trials in host apps with different keyboards. Record window overlap and unsupported editors without collecting message content.
4. Review those results before investing in capture, ASR or store-facing polish.

The initial release excludes rewriting, accounts, cloud fallback, history, replacing the keyboard and iOS. Reopen Hindi and Hinglish separately after the English baseline is measured.
