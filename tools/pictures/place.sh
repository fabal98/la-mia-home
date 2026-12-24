#!/bin/sh
# place.sh PLACE HOUR WEATHER LAYER OUT.png
cd "$(dirname "$0")"; t=$(mktemp); { printf '#define PLACE %s\n#define TIME %s\n#define MOOD %s\n#define LAYER %s\n' "$1" "$2" "$3" "$4"; cat places.metal; } > "$t"; ./render "$t" place "$5" 2130 1080 40; rm "$t"
