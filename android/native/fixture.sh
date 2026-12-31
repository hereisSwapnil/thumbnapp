#!/bin/bash
# Create a repeatable non-user speech clip for the optional instrumentation APK.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p ../app/src/androidTest/assets
dir=$(mktemp -d)
trap 'rm -f "$dir/phrase.aiff"; rmdir "$dir"' EXIT
say -v Samantha -r 158 -o "$dir/phrase.aiff" 'Keep your keyboard. [[slnc 1400]] Please send the meeting notes to the team tomorrow morning. [[slnc 900]] Thank you very much.'
ffmpeg -loglevel error -y -i "$dir/phrase.aiff" -ar 16000 -ac 1 -f s16le ../app/src/androidTest/assets/phrase.pcm
