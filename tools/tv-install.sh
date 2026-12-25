#!/usr/bin/env bash
# Builds La mia Home, saves how the TV is now, installs the app and takes a screenshot. For the first time and for updates.
#   tools/tv-install.sh                 when one TV is connected
#   TV=NAME tools/tv-install.sh         when several devices are connected
#   tools/tv-install.sh build           only builds and tests, needs no TV
# It finds Java 17 and the Android SDK by itself and says what is missing. It downloads nothing but what Gradle needs for the build.
set -u
case "${1:-}" in ""|build) ;; *) sed -n '2,6s/^# \{0,1\}//p' "$0"; exit 1 ;; esac
NO_TV=1; [ "${1:-}" = build ] || NO_TV=
. "$(dirname "$0")/tv-common.sh"

[ -n "$NO_TV" ] || right_tv tools/tv-install.sh

# Java 17 or later. The one in Android Studio will do.
java_of() { "$1/bin/java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1; }
JAVA=
for d in "${JAVA_HOME:-}" "$(/usr/libexec/java_home -v 17 2>/dev/null)" /opt/homebrew/opt/openjdk@17 /usr/local/opt/openjdk@17 \
  /usr/lib/jvm/*17* "/Applications/Android Studio.app/Contents/jbr/Contents/Home" "/c/Program Files/Eclipse Adoptium"/jdk-17* "/c/Program Files/Android/Android Studio/jbr"; do
  [ -n "$d" ] && [ -x "$d/bin/java" ] || continue
  v=$(java_of "$d"); if [ "${v:-0}" -ge 17 ] && [ "$v" -le 21 ]; then JAVA=$d; break; fi
done
[ -n "$JAVA" ] || stop "Java 17 was not found. It is free: https://adoptium.net/temurin/releases/?version=17"
export JAVA_HOME="$JAVA"

if ! grep -qs '^sdk.dir=' local.properties; then
  SDK=
  for d in "${ANDROID_HOME:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" "${LOCALAPPDATA:-/none}/Android/Sdk"; do [ -n "$d" ] && [ -d "$d/platform-tools" ] && SDK=$d && break; done
  [ -n "$SDK" ] || stop "The Android SDK was not found. It comes with Android Studio, or as \"command line tools\": https://developer.android.com/studio"
  export ANDROID_HOME="$SDK"
fi

say "Building. The first time takes some minutes."
LOG=$(mktemp); ./gradlew -q testDebugUnitTest assembleRelease ${NO_TV:+assembleDebug} >"$LOG" 2>&1 || { tail -30 "$LOG" >&2; stop "The build failed, so nothing was changed on the TV."; }
rm -f "$LOG"
OUT=$(sed -n 's/^build\.folder=//p' local.properties 2>/dev/null | tr -d '\r' | tail -1)
APK="${OUT:-app/build}/outputs/apk/release/app-release.apk"
[ -s "$APK" ] || stop "The build left no app at $APK."
say "Built: $APK"
[ -z "$NO_TV" ] || say "For the emulator: ${APK//release/debug}"
[ -z "$NO_TV" ] || exit 0

# 3: the TV is saved, but not everything of the app. An update leaves that where it is.
TV="$TV" bash tools/tv-backup.sh || [ $? = 3 ] || stop "No backup, so nothing was installed."
before=$(for d in $(folders); do same_tv "$d" && say "${d%/}"; done | tail -1)
answer=$(t install -r "$APK" 2>&1 | tr -d '\r')
case "$answer" in
  *Success*) say "Installed."
    [ ! -f "$before/la-mia-home.apk" ] || say "The way back to how it was: $before (see \"The version before an update\" in RESTORE.md)" ;;
  *INSTALL_FAILED_UPDATE_INCOMPATIBLE*) stop "The app on the TV was built on another computer. It can only be updated from there. To change computers: tools/tv-restore.sh original, then this again, then tools/tv-restore.sh mine. Settings come back, permissions have to be given again." ;;
  *) stop "The TV did not install the app: $answer" ;;
esac
rm -f screenshots/tv.png # never an old picture
sh_tv cmd package compile -m speed -f $APP >/dev/null
# Somebody may be watching something. Then the app waits until it is opened.
if free; then
  sh_tv am start -n $APP/.MainActivity >/dev/null; sleep 8; mkdir -p screenshots
  t exec-out screencap -p > screenshots/tv.png; say "Opened. Look at the picture before you say that it works: screenshots/tv.png"
else
  say "Another app is open on the TV ($FRONT), so La mia Home was not opened and there is no screenshot. When nobody is watching, open it from the apps of the TV, then:"
  say "  TV=$TV tools/tv-adb.sh exec-out screencap -p > screenshots/tv.png"; mkdir -p screenshots
fi
