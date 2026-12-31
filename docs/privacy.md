# Thumbnapp privacy notice

Draft for the Android development build

## When you type

With the Thumbnapp · Kip accessibility service enabled, Android allows Thumbnapp to inspect screen content and interact with editable fields across apps. Kip checks the focused window, editor type and keyboard position to decide where to appear. This happens before you tap the button. Kip excludes fields identified as passwords or private inputs. Apps can identify their fields incorrectly. Avoid dictating sensitive information.

## When you dictate

Tap Kip to start recording. Thumbnapp processes speech on your device using its bundled English and Hindi recognizers. In automatic mode, the first spoken audio is held briefly in memory while the bundled language detector chooses English or Hindi; no text is inserted during that decision. The app has no internet permission. Audio and recognition results are held in memory for processing. Thumbnapp does not save audio files, maintain a transcript history, send recordings to a server or include third-party analytics.

Kip reads the selection and nearby text to check where it can safely insert words. It may replace selected text. Its verification window covers up to 1,024 UTF-16 code units on either side of the selection. Confirmed insertion checks edits as it writes. Early insertion may proceed without readback in editors that do not expose surrounding text. A change outside that window may go undetected.

By default, unconfirmed words appear briefly beside Kip or in Practice. Turn off Show live preview in Settings to hide them. Confirmed phrases enter the draft as you speak. Review the draft for errors. Thumbnapp does not press Send. The receiving app and keyboard may store, process or sync the text according to their own settings and policies.

## Your controls

- Tap Kip again or use Stop in the recording notification to finish. Notifications are required so that the microphone control stays available.
- Closing the keyboard or leaving the field interrupts dictation. Removing a Bluetooth audio device can also stop recording, even when the phone microphone is active. Words already inserted stay in the draft. Delete them in the receiving app if needed.
- To disable the overlay, open Thumbnapp → Privacy → Accessibility settings, then turn off Thumbnapp · Kip. On some phones it appears under Installed apps.
- To change microphone or notification access, open Thumbnapp → Privacy → App permissions. Missing access prevents recording.
- Optional personal vocabulary is saved in private app preferences. Only terms entered in Settings are used as local recognition hints. Clear the list and save to remove it. The app does not learn vocabulary from drafts.
- Your choice of insertion, microphone and preview settings is saved in private app preferences. The current unfinished sentence remains in memory and is cleared when dictation is canceled or completed.
- Practice text and timing are temporary. Leaving the practice page clears the draft. The app retains setup progress, permission prompt history and display preferences locally. Clearing application data removes these settings and does not remove text in other apps.
