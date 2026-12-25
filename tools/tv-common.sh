# Shared by the scripts for the TV.
APP=app.tvhome
cd "$(dirname "$0")/.." || exit 1
say() { printf '%s\n' "$*"; }
stop() { say "STOPPED: $*" >&2; exit 1; }

ADB=$(command -v adb || true)
for d in "${ANDROID_HOME:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" "${LOCALAPPDATA:-}/Android/Sdk"; do
  [ -z "$ADB" ] && [ -n "$d" ] && [ -x "$d/platform-tools/adb" ] && ADB="$d/platform-tools/adb"
done
[ -n "$ADB" ] || stop "adb was not found. It is part of Google's free \"SDK Platform-Tools\"."

# For what needs no TV: NO_TV=1 stops here.
[ -z "${NO_TV:-}" ] || return 0

# One device only. With several connected this never guesses: the wrong one would be changed.
TV=${TV:-}; NAMED=$TV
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

# Two TVs of the same model are told apart by their serial number. Backups before 0.25 only know the model.
SERIAL=$(sh_tv getprop ro.serialno)
folders() { ls -d backup-tv/*/ 2>/dev/null | sort; }
same_tv() {
  if [ -s "$1/serial.txt" ] && [ -n "$SERIAL" ]; then [ "$(cat "$1/serial.txt")" = "$SERIAL" ]
  else [ ! -f "$1/device.txt" ] || [ "$(cat "$1/device.txt")" = "$NAME" ]; fi
}
# The right TV may have dropped off the network while another device is still there. So the first time somebody has to say that it is this one.
right_tv() { # the command to repeat
  [ -z "$NAMED" ] || return 0
  for d in $(folders); do same_tv "$d" && return 0; done
  stop "This is the first time on this device. If \"$NAME\" is the right TV, start it with its name:  TV=$TV $1"
}
# Whether nobody is watching something: our app, a home screen or the settings are in front. FRONT is the app that is.
free() {
  FRONT=$(sh_tv dumpsys activity activities | grep -m1 topResumedActivity); FRONT=${FRONT#* u0 }; FRONT=${FRONT%%/*}
  case "$FRONT" in "$APP"|*launcher*|*tvsettings*|*.settings*|"") return 0 ;; *) return 1 ;; esac
}
installed() { [ -n "$(sh_tv pm path $APP)" ]; }
# The app's answer is the text between the quotes after data=
app_answer() { sed -n 's/.*data="\([^"]*\)".*/\1/p'; }
# For values on their way through the TV's own shell, which would otherwise read a $ or a space in them.
quoted() { printf "'%s'" "$(printf '%s' "$1" | sed "s/'/'\\\\''/g")"; }
