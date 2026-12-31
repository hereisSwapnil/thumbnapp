# Kip and the floating button

## One recognizable action

The user is writing in another app. Keep their tap target predictable and the message field visible. The mock conversation and gray keyboard represent that app and the user's existing keyboard. They are reference scenery. The yellow button, listening strip and feedback are the Thumbnapp surfaces.

Use the primary promise “Keep your keyboard. Retire your thumbs.” in acquisition artwork. Use “Give your thumbs the day off.” on welcome. Let Kip carry the humor. Permission copy identifies the capability, when it is used and how to decline.

## Assets

| Use | File | Guidance |
|---|---|---|
| Launcher | [Icon](../brand/icons/launcher.svg) | Butter tile, capped Kip. The square export is for mask tests. |
| Floating control | [Bubble](../brand/icons/bubble.svg) | Use the simple face, plus the prototype mic badge. Entire button gets one accessible name. |
| App identity | [Horizontal](../brand/logos/horizontal.svg) | Keep clear space at least the height of the letter t on both sides. |
| Small title | [Wordmark](../brand/logos/wordmark.svg) | Use reverse on plum. Do not squeeze the letters. |
| Illustration | [Static library](../brand/kip) | One large character per app screen. Keep the host conversation clear. |
| Animation | [Animated vectors](../motion) | Standalone SVG motion studies for browsers. Use static equivalents under reduced motion. |
| Palette | [Tokens](../design/colors.json) | Plum on butter for core actions. Cream and milk for surfaces. Peach, mint, lilac and pink are supporting illustration colors. |

Use Bricolage Grotesque 800 for display text and Manrope 500–750 for body and controls. Android should scale text with user font preferences. The mock host keyboard uses a system font. Launcher layers are studies pending adaptive mask, tint and vector conversion checks. White facial openings in the monochrome study must become transparent cutouts on Android.

## Motion contract

| Event | Behavior | Exit |
|---|---|---|
| Keyboard visible | 54 dp bubble with 48 dp minimum hit area. Default right. Prefer last side. | Hide on loss of eligible editor. |
| Drag | Follow finger on a safe horizontal track. Consume drag release without recording. | Snap to left or right. Settings provides the same choice. |
| Tap | Transition from Kip to a plum disc in 210 ms. Keep the editor focused. | Show listening only once capture actually starts. |
| Listening | Five rounded bars respond to microphone level within the original hit target. | Tap the waveform to finish. Interruption drops pending speech and keeps inserted words. |
| Finishing | The bars settle into dots while the remaining audio decodes. | Stream stable chunks while listening. Flush only the remaining words on Stop. Never delay the native result for artwork. |
| Success | Show confirmation and guarded Undo for 4.5 s in the concept. | Dismiss on edit or focus change. Omit Undo in editors without safe verification. |
| Failure | Static confused Kip and brief recovery text. Preserve the draft. | Return to idle. Never restart recording automatically. |

Label the same button for start and finish in TalkBack. Offer side selection in Settings. Announce state changes, never each timer tick. Do not animate an idle overlay continuously. The gallery loops are for review. The live button should be still when idle. Reserve expressive poses for onboarding. Respect Android motion preferences with a static icon and recording label.

## Next designs after feasibility

Validate actual keyboard bounds before finalizing compact, landscape, split-screen, large-type and dark themes. Review denial, unavailable microphone, silent audio, editor change, unsupported field and interrupted session on real hardware. Keep accessibility disclosure accurate to the implemented data flow.
