#!/usr/bin/env bash
# Puts things back from a backup made by tools/tv-backup.sh.
#   tools/tv-restore.sh original           the TV as it was before: Google TV's home screen, no La mia Home
#   tools/tv-restore.sh mine [FOLDER]      La mia Home with your settings again (newest backup, or the folder named)
# It says what it will do and asks first.
set -u
WHAT=${1:-}
case "$WHAT" in original|mine) ;; *) sed -n '2,5s/^# \{0,1\}//p' "$0"; exit 1;; esac
FROM=${2:-}
[ "${YES:-}" != 1 ] || [ -n "${TV:-}" ] || { echo "STOPPED: with YES=1 the device has to be named: TV=NAME" >&2; exit 1; }
. "$(dirname "$0")/tv-common.sh"

# YES=1 skips the question, for an assistant that has asked the person already. It then has to name the device too, so that nothing hits the wrong one.
ask() { [ "${YES:-}" = 1 ] && return; printf '%s [y/N] ' "$1"; { read -r yes </dev/tty; } 2>/dev/null || { yes=n; say; }; case "$yes" in y|Y|yes) ;; *) say "Nothing was changed."; exit 0;; esac; }
folders() { ls -d backup-tv/*/ 2>/dev/null | sort; }
same_tv() { [ ! -f "$1/device.txt" ] || [ "$(cat "$1/device.txt")" = "$NAME" ]; }

if [ "$WHAT" = original ]; then
  # The oldest backup of this TV knows how it was.
  OLD=; for d in $(folders); do if [ -s "$d/settings-secure.txt" ] && same_tv "$d"; then OLD=${d%/}; break; fi; done
  was() { [ -n "$OLD" ] && sed -n "s/^$1=//p" "$OLD/settings-secure.txt" | head -1; }
  say "This will:"
  say "  1. make a new backup, so that you can come back"
  say "  2. stop La mia Home from opening with the Home button"
  say "  3. set the screensaver and the sleep time as they were${OLD:+ (from $OLD)}"
  say "  4. uninstall La mia Home"
  say "Google TV's home screen is still on the TV and takes over by itself. Other apps and sign-ins are not touched."
  ask "Go on?"
  TV="$TV" bash tools/tv-backup.sh || stop "No backup, so nothing was changed."

  # Take only our own entry out of the list; other accessibility apps stay on.
  now=$(sh_tv settings get secure enabled_accessibility_services)
  case "$now" in *"$APP/"*)
    rest=$(printf '%s' "$now" | tr ':' '\n' | grep -v "^$APP/" | paste -sd: -)
    if [ -n "$rest" ]; then sh_tv settings put secure enabled_accessibility_services "$(quoted "$rest")"
    else sh_tv settings delete secure enabled_accessibility_services >/dev/null; sh_tv settings put secure accessibility_enabled 0; fi
    say "Done: the Home button opens Google TV";;
  esac
  back() { # name of the setting
    old=$(was "$1"); case "$old" in *"$APP/"*) old=;; esac
    if [ -n "$old" ]; then sh_tv settings put secure "$1" "$(quoted "$old")"; else sh_tv settings delete secure "$1" >/dev/null; fi
  }
  case "$(sh_tv settings get secure screensaver_components)" in *"$APP/"*) back screensaver_components; say "Done: the earlier screensaver";; esac
  if [ -n "$(was sleep_timeout)" ] && [ "$(was sleep_timeout)" != "$(sh_tv settings get secure sleep_timeout)" ]; then back sleep_timeout; say "Done: the earlier sleep time"; fi

  if installed; then
    answer=$(t uninstall $APP 2>&1 | tr -d '\r' | tail -1)
    case "$answer" in
      Success*) say "Done: La mia Home is uninstalled";;
      *DEVICE_POLICY*|*DELETE_FAILED*) stop "The sleep timer still has its permission, so Android keeps the app. On the TV open La mia Home > Settings > Sleep timer > Withdraw the permission, then run this again.";;
      *) stop "The TV did not uninstall the app: $answer";;
    esac
  fi
  t shell input keyevent KEYCODE_HOME
  say "Your TV is as it was before."
else
  if [ -n "$FROM" ]; then FROM=${FROM%/}; else for d in $(folders); do [ -s "$d/la-mia-home.txt" ] && same_tv "$d" && FROM=${d%/}; done; fi
  [ -n "$FROM" ] && [ -s "$FROM/la-mia-home.txt" ] || stop "No backup with settings of La mia Home was found."
  same_tv "$FROM" || say "Note: this backup was made on another TV ($(cat "$FROM/device.txt"))."
  say "This will:"
  installed || say "  - install La mia Home from $FROM"
  say "  - put back your settings of La mia Home from $FROM"
  ask "Go on?"
  if ! installed; then
    [ -f "$FROM/la-mia-home.apk" ] || stop "The app is not on the TV and not in this backup. Install it first."
    [ "$(t install "$FROM/la-mia-home.apk" 2>&1 | tr -d '\r' | tail -1)" = Success ] || stop "The TV did not install the app."
    say "Done: installed"
  fi
  text=$(cat "$FROM/la-mia-home.txt")
  case "$text" in *[!A-Za-z0-9+/=]*) stop "$FROM/la-mia-home.txt is damaged.";; esac
  answer=$(sh_tv am broadcast -f 32 -n $APP/.BackupReceiver -a $APP.RESTORE --es settings "$text" | app_answer)
  [ "$answer" = restored ] || stop "The app did not take the settings: ${answer:-no answer}"
  t shell am start -n $APP/.MainActivity >/dev/null 2>&1
  say "Done: your settings are back"
  say "Permissions are yours to give. After a new install, turn on again what you want in Settings: \"Always open La mia Home\", the screensaver, the sleep timer."
fi
