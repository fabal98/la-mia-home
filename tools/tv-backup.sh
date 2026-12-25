#!/usr/bin/env bash
# Saves what this app or its set-up could change on the TV. Changes nothing itself.
# Ends with 3 when the TV is saved, but not all of what somebody set in the app.
#   tools/tv-backup.sh
# The backup lies in backup-tv/ on this computer. It is private: Git ignores the folder.
set -u
. "$(dirname "$0")/tv-common.sh"
right_tv tools/tv-backup.sh
missing=

# The version of the app is in the name of the folder, so that the one before an update is easy to find.
VERSION=$(sh_tv dumpsys package $APP | sed -n 's/^ *versionName=\([0-9A-Za-z.]*\).*/\1/p' | head -1)
DIR="backup-tv/$(date +%Y-%m-%d_%H-%M-%S)_${VERSION:-without-app}"
umask 077
mkdir -p "$DIR" || stop "Cannot write to $DIR."
say "$NAME" > "$DIR/device.txt"
[ -z "$SERIAL" ] || say "$SERIAL" > "$DIR/serial.txt"
for part in secure system global; do
  sh_tv settings list $part > "$DIR/settings-$part.txt"
  [ -s "$DIR/settings-$part.txt" ] || stop "The TV did not send its \"$part\" settings. This backup is not complete: $DIR"
done
sh_tv pm list packages > "$DIR/packages.txt"
sh_tv pm list packages -d > "$DIR/packages-disabled.txt"
sh_tv cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME > "$DIR/home.txt"
say "Saved: settings of the TV"

if installed; then
  sh_tv am broadcast -f 32 -n $APP/.BackupReceiver -a $APP.SAVE | app_answer > "$DIR/la-mia-home.txt"
  if [ -s "$DIR/la-mia-home.txt" ]; then say "Saved: settings of La mia Home"
  else rm -f "$DIR/la-mia-home.txt"; say "Not saved: the settings of La mia Home (versions before 0.11 cannot hand them over)"; missing=1; fi
  answer=$(sh_tv am broadcast -f 32 -n $APP/.BackupReceiver -a $APP.PICTURES); names=$(printf '%s\n' "$answer" | app_answer); lost=
  case "$answer" in *result=1*) ;; *) say "Not saved: your own pictures for apps, if there are any (versions before 0.25 cannot hand them over). Keep the originals." ;; esac
  for name in $names; do
    mkdir -p "$DIR/pictures"; n=0
    while :; do
      piece=$(sh_tv am broadcast -f 32 -n $APP/.BackupReceiver -a $APP.PICTURE --es name "$name" --ei part $n | app_answer)
      [ -n "$piece" ] || break
      printf '%s' "$piece" | (base64 -d 2>/dev/null || base64 -D) >> "$DIR/pictures/$name"; n=$((n + 1))
    done
    [ -s "$DIR/pictures/$name" ] || lost=1
  done
  if [ -n "$lost" ]; then say "Not saved: some of your own pictures for apps"; missing=1; elif [ -n "$names" ]; then say "Saved: your own pictures for apps"; fi
  apk=$(sh_tv pm path $APP | head -1 | sed 's/^package://')
  if t pull "$apk" "$DIR/la-mia-home.apk" >/dev/null 2>&1; then say "Saved: the app itself"; else say "Not saved: the app itself"; missing=1; fi
else
  say "La mia Home is not installed yet, so this is the state from before."
fi
say "Backup: $DIR"
[ -z "$missing" ] || exit 3
