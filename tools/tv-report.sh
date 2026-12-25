#!/usr/bin/env bash
# Fetches the problem report of La mia Home from the TV and shows it. Changes nothing.
#   tools/tv-report.sh
# It is also saved in backup-tv/ on this computer, a folder that Git ignores.
set -u
. "$(dirname "$0")/tv-common.sh"

installed || stop "La mia Home is not installed on this TV."
umask 077
mkdir -p backup-tv
FILE="backup-tv/report-$(date +%Y-%m-%d_%H-%M-%S).txt"
sh_tv am broadcast -f 32 -n $APP/.BackupReceiver -a $APP.REPORT | app_answer | (base64 -d 2>/dev/null || base64 -D) > "$FILE"
[ -s "$FILE" ] || { rm -f "$FILE"; stop "The app sent no report. Versions before 0.22 have none."; }
cat "$FILE"
say ""
say "Saved: $FILE"
