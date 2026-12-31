#!/bin/bash
# Generate local synthetic test speech only. Requires installed macOS voices and ffmpeg.
set -euo pipefail
cd "$(dirname "$0")"
assets=../app/src/androidTest/assets
mkdir -p "$assets"
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT

generate_clip() {
    local id="$1" voice="$2" rate="$3" phrase="$4"
    say -v "$voice" -r "$rate" -o "$dir/$id.aiff" "$phrase"
    ffmpeg -loglevel error -y -i "$dir/$id.aiff" -ar 16000 -ac 1 -f s16le "$dir/accuracy-$id.pcm"
}
while IFS='|' read -r voice rate phrase; do
    fast=$((rate * 130 / 100))
    generate_clip "$voice" "$voice" "$rate" "$phrase"
    generate_clip "fast-$voice" "$voice" "$fast" "$phrase"
    printf '%s\t%s\t%s\t%s\n' "$voice" "$rate" "$phrase" "$fast" >> "$dir/accuracy.tsv"
done <<'CASES'
Samantha|172|Can you pick up some milk on your way home?
Daniel|153|The train is running late. Please wait by the main entrance.
Rishi|160|Let us review the project before lunch on Friday.
Karen|184|I really really like the new design.
Moira|145|Where did you leave the keys to the blue car?
Aman|175|Thanks for calling. I will get back to you soon.
CASES
generate_clip Vocabulary Rishi 155 "Please ask Swapnil to open Thumbnapp tomorrow."
cp "$dir"/accuracy-*.pcm "$dir/accuracy.tsv" "$assets/"
