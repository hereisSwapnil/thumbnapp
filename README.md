<div align="center">
  <img src="docs/media/logo.png" alt="Thumbnapp logo" width="128" />

  # Thumbnapp

  **Keep your keyboard. Retire your thumbs.**

  Offline English dictation for Android. Kip, a floating thumb button, sits above the keyboard you already use. Tap to speak, tap again to finish, then send only when you choose.

  [Download the APK](https://github.com/hereisSwapnil/thumbnapp/releases/latest)
</div>

Thumbnapp is a dictation companion for the keyboard, messages, and apps you already write in. Open a text field, speak naturally, and review the draft before you send.

Speech stays on the phone. The English pack ships with the app. There is no account, no cloud fallback, and no transcript history.

## See it in the app

These screens are from Thumbnapp itself.

| Welcome | Home | Settings |
| :---: | :---: | :---: |
| ![Thumbnapp welcome screen with Kip waving](docs/media/welcome.png) | ![Thumbnapp home screen, Thumbs off duty](docs/media/home.png) | ![Thumbnapp settings for Kip, preview, and vocabulary](docs/media/settings.png) |

| Setup: voice stays here | English is ready | Kip is ready |
| :---: | :---: | :---: |
| ![Setup screen explaining on-device speech](docs/media/privacy-setup.png) | ![Setup screen showing the bundled English pack](docs/media/english-ready.png) | ![Setup complete screen inviting a practice dictation](docs/media/kip-ready.png) |

| Privacy | Offline language |
| :---: | :---: |
| ![Thumbnapp privacy screen](docs/media/privacy.png) | ![Offline English language screen](docs/media/offline-language.png) |

<p align="center">
  <img src="docs/media/app-tour.gif" alt="Thumbnapp walkthrough from welcome to home, settings, and privacy" width="280" />
</p>

## How it works

1. **Set up once.** Review on-device speech, allow the microphone and notifications, then enable **Thumbnapp · Kip** in Android Accessibility.
2. **Open any ordinary text field.** Kip appears above the keyboard when the field can accept dictation. Password and private fields keep Kip hidden.
3. **Tap Kip and speak.** Confirmed words enter the draft as you talk. A live preview can show the newest guesses before they are confirmed.
4. **Tap Kip again to finish.** Pause briefly, read the draft, and send it yourself. Thumbnapp never presses Send.

Practice dictation lives inside the app, so you can try a phrase before using Kip in other apps.

## What you get

- **Keep your keyboard.** Gboard, Samsung Keyboard, or whatever you already type with stays in place.
- **A floating control.** Drag Kip to the left or right. The same button starts and stops recording.
- **Offline English.** Recognition runs on the device with the included speech pack.
- **Confirmed insertion.** By default, Kip waits for a stable phrase before writing. You can switch to earlier writes in Settings.
- **Live preview.** Watch tentative words beside Kip or in Practice, or turn the preview off.
- **Personal vocabulary.** Add uncommon names or terms, one per line. Hints stay on the phone until you clear them.
- **You stay in control.** Review the draft. The receiving app owns the text after it is inserted.

## Privacy

Recording starts only after you tap Kip. Audio is processed on the phone and cleared as it is used. Thumbnapp keeps no recordings and no typing history.

Kip uses Accessibility to find a supported field, place the button, and verify each edit. Turn Kip off any time from Thumbnapp → Privacy, or from Android Accessibility.

Inserted text belongs to the app you are writing in, which may store or sync it under its own rules. Avoid dictating secrets. A draft [privacy notice](docs/privacy.md) describes the current behavior in more detail.

## Get the app

Download **Thumbnapp 1.0.1** from the [latest GitHub release](https://github.com/hereisSwapnil/thumbnapp/releases/latest).

The release APK is the signed install file for a 64-bit ARM phone. An Android App Bundle is included for store packaging.

1. Download `Thumbnapp-1.0.1.apk`.
2. Allow installs from the browser or files app you used, if Android asks.
3. Open Thumbnapp and finish setup, including **Thumbnapp · Kip**.
4. Open a text field and tap Kip above the keyboard.

Thumbnapp needs a 64-bit ARM Android phone. Use the same signing key for later updates so Android can install them over this build.

## Developers

Build notes, architecture, and release signing live in the repo docs:

- [Android release build](android/release.md)
- [Delivery plan](docs/delivery.md)
- [Architecture](docs/architecture.md)
- [Design](docs/design.md)

<div align="center">
  Made by <a href="https://github.com/hereisSwapnil">hereisSwapnil</a>
</div>
