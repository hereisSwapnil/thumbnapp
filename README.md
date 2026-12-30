# Thumbnapp

**Keep your keyboard. Retire your thumbs.**

An Android-first concept for offline dictation from a floating button. The user keeps their current input method. Kip, a sleeping thumb, appears near supported editors. Tap to start, tap stop to insert, then decide whether to send.

## Before Android development

Start with the [phased delivery plan](docs/delivery.md). Current stage is design and planning. Validate safe editor access and microphone lifecycle before integrating speech.

- [Architecture and language choices](docs/architecture.md) and [decision records](docs/adr/README.md)
- [Screen-by-screen implementation](docs/screen-map.md) and [visual system](docs/design.md)
- [Testing, measurable gates and evidence template](docs/verification.md)
- [Platform feasibility notes and policy sources](docs/android-plan.md)

## Start here

Open [Thumbnapp.html](Thumbnapp.html) directly in a browser. It bundles its own fonts, vectors and scripts. No account, server or network required.

- **Demo** — drag Kip to either side. Type something or select part of a draft, tap the thumb, then tap the square. Try Undo, Cancel or Escape. The send control only adds a bubble to this local page.
- **App** — walk through the proposed permission flow, pause it or open Home. Settings lets you change side, tap hint and mascot motion.
- **Brand** — inspect the wordmark, icons, colors and 15 animated poses.

[Watch the silent clip](exports/floating-demo.mp4) · [Screen exports](exports) · [Design guide](docs/design.md) · [Android plan](docs/android-plan.md)

This repo contains a design prototype. The conversation, keyboard, timers and fixed English transcription are simulated. No microphone, native accessibility service, system permissions, Android package or TinyASR weights are included. Claims in mock screens describe intended product behavior.

Thumbnapp is a working name. [Thumbnap: App Blocker](https://play.google.com/store/apps/details?id=com.thumbrest.app&hl=en_IN) already exists. Review the name, including phonetic similarity, before registering public identifiers or publishing. The mascot and name assets are separable.

## Reproduce

Use Python 3.13, Node with npm, Chrome and FFmpeg. The checked-in HTML runs independently of these build tools.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python scripts/build.py
npm ci --ignore-scripts
npm test
node scripts/reel.cjs
```

Edit the layout in [prototype/index.html](prototype/index.html) and the vector sources in [scripts/art.py](scripts/art.py). The build regenerates the SVGs, color tokens and standalone HTML. Keep the palette in sync with the prototype styles when changing brand colors. Screenshots and the video are regenerated separately by the last two commands. The tests check the bundled artifact at six widths and check for outgoing page requests. They do not assess Android compatibility.

Font licenses accompany Bricolage Grotesque and Manrope in [brand/fonts](brand/fonts). The wordmark is outlined.
