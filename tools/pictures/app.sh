#!/bin/sh
# app.sh SCENE LIGHT OUT.png
cd "$(dirname "$0")"; t=$(mktemp); { printf '#define SCENE %s\n#define LIGHT %s\n' "$1" "$2"; cat scenes.metal; } > "$t"; ./render "$t" scene "$3" 1920 1080 120; rm "$t"
