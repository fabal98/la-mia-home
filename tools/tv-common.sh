# Shared by tv-backup.sh and tv-restore.sh.
APP=app.tvhome
cd "$(dirname "$0")/.." || exit 1
say() { printf '%s\n' "$*"; }
stop() { say "STOPPED: $*" >&2; exit 1; }

ADB=$(command -v adb || true)
for d in "${ANDROID_HOME:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
  [ -z "$ADB" ] && [ -n "$d" ] && [ -x "$d/platform-tools/adb" ] && ADB="$d/platform-tools/adb"
done
[ -n "$ADB" ] || stop "adb was not found. It is part of Google's free \"SDK Platform-Tools\"."

# One device only. With several connected this never guesses: the wrong one would be changed.
TV=${TV:-}
if [ -z "$TV" ]; then
  found=$("$ADB" devices | awk -F'\t' '$2 == "device" {print $1}')
  [ -n "$found" ] || stop "No TV is connected. See \"Connect the TV\" in RESTORE.md."
  [ "$(printf '%s\n' "$found" | wc -l)" -eq 1 ] || stop "Several devices are connected. Choose one, for example:  TV=NAME $0
$found"
  TV=$found
fi
t() { "$ADB" -s "$TV" "$@" </dev/null; }
sh_tv() { t shell "$@" | tr -d '\r'; }
[ "$(t get-state 2>/dev/null)" = device ] || stop "\"$TV\" does not answer."
NAME="$(sh_tv getprop ro.product.manufacturer) $(sh_tv getprop ro.product.model)"
say "Device: $NAME"

installed() { [ -n "$(sh_tv pm path $APP)" ]; }
# The app's answer is the text between the quotes after data=
app_answer() { sed -n 's/.*data="\([^"]*\)".*/\1/p'; }
# For values on their way through the TV's own shell, which would otherwise read a $ or a space in them.
quoted() { printf "'%s'" "$(printf '%s' "$1" | sed "s/'/'\\\\''/g")"; }
