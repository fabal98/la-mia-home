#!/usr/bin/env bash
# Saves what this app or its set-up could change on the TV. Changes nothing itself.
#   tools/tv-backup.sh
# The backup lies in backup-tv/ on this computer. It is private: Git ignores the folder.
set -u
. "$(dirname "$0")/tv-common.sh"

DIR="backup-tv/$(date +%Y-%m-%d_%H-%M-%S)"
umask 077
mkdir -p "$DIR" || stop "Cannot write to $DIR."
say "$NAME" > "$DIR/device.txt"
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
  else rm -f "$DIR/la-mia-home.txt"; say "Not saved: the settings of La mia Home (versions before 0.11 cannot hand them over)"; fi
  apk=$(sh_tv pm path $APP | head -1 | sed 's/^package://')
  if t pull "$apk" "$DIR/la-mia-home.apk" >/dev/null 2>&1; then say "Saved: the app itself"; else say "Not saved: the app itself"; fi
else
  say "La mia Home is not installed yet, so this is the state from before."
fi
say "Backup: $DIR"
