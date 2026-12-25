#!/usr/bin/env bash
# Copies pictures to the TV, for the tile or the background of an app.
#   tools/tv-picture.sh PICTURE [PICTURE ...]
# On the TV: hold OK on an app, "Change picture", "Tile" or "Background", "My picture".
# They go into the folder "Pictures/La mia Home" of the TV and can be deleted there once they are chosen, as the app keeps a copy.
set -u
HERE=$(pwd)
. "$(dirname "$0")/tv-common.sh"

[ $# -gt 0 ] || stop "Name at least one picture:  tools/tv-picture.sh PICTURE"
right_tv "tools/tv-picture.sh PICTURE"
TO="/sdcard/Pictures/La mia Home"
files=()
for f in "$@"; do
  case "$f" in /*) ;; *) f="$HERE/$f" ;; esac
  [ -f "$f" ] || stop "There is no file \"$f\"."
  case "$(printf '%s' "$f" | tr '[:upper:]' '[:lower:]')" in *.png|*.jpg|*.jpeg|*.webp) ;; *) stop "\"$(basename "$f")\" is not a PNG, JPG or WebP picture." ;; esac
  files+=("$f")
done
sh_tv mkdir -p "$(quoted "$TO")"
for f in "${files[@]}"; do
  name=$(basename "$f")
  t push "$f" "$TO/$name" >/dev/null 2>&1 || stop "\"$name\" could not be copied."
  # Without this the TV would find it only after a restart.
  sh_tv am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "$(quoted "file://$(printf '%s' "$TO/$name" | sed 's/%/%25/g; s/ /%20/g; s/#/%23/g; s/?/%3F/g')")" >/dev/null
  say "Copied: $name"
done
say "On the TV: hold OK on an app, \"Change picture\", then \"Tile\" or \"Background\", then \"My picture\"."
