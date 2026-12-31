# Where each design belongs

The [visual guide](design.md) specifies assets and motion. The [interactive study](../Thumbnapp.html) is a layout reference. [Continuous dictation](adr/0004-streaming.md) supersede its sample behavior. Its yellow poster, navigation tabs, sample keyboard, simulated phone and chat are presentation material and do not ship in the app.

## App-owned screens

| Phase | Surface and implementation | Visual choice | Behavior and recovery |
|---|---|---|---|
| 2, 5 | [Welcome](../exports/welcome.png) and [privacy](../exports/privacy.png), Compose | Full-size waving Kip, then shield pose on cream | Explain audio processing and third-party app ownership of inserted text. No preselected consent. |
| 3, 5 | [Languages](../exports/languages.png), Compose | Reading pose, one bundled English row | Verify pack before displaying ready. Corruption disables activation and offers repair guidance. |
| 2, 5 | [Microphone](../exports/mic.png) and [access disclosure](../exports/access.png), Compose | One action per page. Use direct language and visible decline. | Ask for recording permission in context. Explain precisely what accessibility can read and do. Open system settings after affirmative consent. Re-query OS state on resume. Denial retains access to help and settings. |
| 4, 5 | Practice and [completion](../exports/success.png) | App-owned disposable field, stable button, one short celebration | Test a real utterance locally. Separate permission completion from successful practice. Clear the sample on exit. |
| 5 | [Home](../exports/home.png), Compose | Resting Kip and concise readiness status | Require all necessary permissions for activation. Show missing prerequisites and one repair action. Never claim ready while the service is off. |
| 5 | [Settings](../exports/settings.png), Compose | Quiet rows, native switches, text labels | Persist button side, motion and hint. Provide access revocation instructions, language status, privacy and open-source notices. |

## Above another app

| Phase | Control | Behavior |
|---|---|---|
| 1 | [Idle bubble](../exports/floating.png) | Native overlay, 54 dp initial size. Use the compact icon plus mic badge. Position above the keyboard and clear of the active field. Hide when no safe position exists. |
| 2 | Listening | Keep the same 48–54 dp button. A plum disc with five gold bars tracks input level. Tap again to finish. The system notification retains Stop. |
| 4 | Finalizing and [inserted](../exports/inserted.png) | Show thinking pose only for visible waits. Acknowledge a verified edit, otherwise return to idle without claiming success. Provide Undo only when safe. |
| 4 | Failure | Silence offers retry. Lost focus discards the session. Permission loss stops capture and offers setup. Never overlay private draft text or show technical errors above host apps. |

## Translation to Android

- Map [colors](../design/colors.json) to semantic roles. Use plum on butter for the mic. Use milk with plum for light screens. Use midnight with cream and a butter accent for the proposed dark screens. Measure contrast after rendering.
- Use scalable sp for text and dp for placement. Keep app headings in Bricolage Grotesque, body in Manrope and system style for permission dialogs. Bundle licensed fonts. Respect system scaling.
- Convert simple SVG paths to Android vectors and compare rendered silhouettes at 24, 32, 48 and 108 dp. Keep launcher foreground, background and monochrome layers separate. Test circle, rounded square and themed masks.
- Recreate the body, cap and signal group transforms with native animation primitives. Avoid a WebView. Keep idle static, stop animation when hidden, use the OS animation setting and an in-app still option. Waveform redraws must not trigger screen-wide recomposition.
- Use the same semantic color and dimension tokens in the overlay and Compose. Store screenshot baselines for each independently. Include left-handed use, RTL mirroring, split-screen and screen-reader traversal.
