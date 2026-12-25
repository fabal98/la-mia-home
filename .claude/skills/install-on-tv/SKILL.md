---
name: install-on-tv
description: Builds La mia Home and installs it on someone's own Google TV or Android TV, step by step. Use when the user wants the app on their TV, wants to update or remove it, or asks how to connect the TV.
---

# Install La mia Home on a TV

Do the work yourself and give the person one small step at a time. Read `AGENTS.md` first; its rules for a real TV apply to every step.

## 1. Check the computer

Look for JDK 17, the Android SDK with platform 36, and `adb`. Name what is missing and how large it is, and ask before you download anything. Offer the emulator to someone who wants to look first.

## 2. Ask what you need to know

Ask these together, not one by one:

- Which TV is it, and does it run Google TV or Android TV? Apple TV, Fire TV, Samsung, LG and Roku are different systems: say so, and stop, for all but Fire TV, which nobody has tested.
- Which town, for the weather? Which country, for the streaming services?
- A football team, or none?
- For a TV: what is connected to which HDMI input? A PlayStation, a Switch, an Xbox, a soundbar, nothing? For a box or stick, leave this out: it has no inputs.

Write the answers to `local.properties` (see the README). Look up the coordinates yourself. Everything else in sport (more teams, leagues, drivers, players) is chosen on the TV.

What is connected is also chosen on the TV, see step 5. Keep the answer until then, and never fill it in by guessing from the number of the input.

For film pages and "where to watch", a free TMDB key is needed. Create an empty `tmdb-key.txt`, explain where to get the key, and let the person paste it **into the file**. The app works without it. Say what is missing then: film pages, posters and "where to watch". Without a built-in key, the setup on the TV has a step "Film details" where the person can type one in, or skip it and do it later under Settings → Films and series.

The logos in the pictures of the project are not part of it, because they belong to the companies. Say so before the person wonders: apps show their own banner, consoles their name. Offer to get the logos, and if they want that, follow [`LOGOS.md`](../../../LOGOS.md) before you build. It can also be done later.

## 3. Connect the TV

The person does this part on the TV:

1. Settings → System → About → press OK on **Android TV OS build** seven times. Developer options appear.
2. Settings → System → Developer options → **Wireless debugging** on.
3. **Pair device with pairing code.** They tell you the address, port and code.

```bash
adb pair ADDRESS:PAIRING_PORT CODE
adb connect ADDRESS:PORT
```

The port for `connect` is another one, on the page before. The code changes each time the page is opened.

If it does not connect: both devices must be in the same network, a VPN on either side must be off, and some routers keep devices apart. A phone hotspot for both is a quick way to find out. TVs without wireless debugging have USB or network debugging in the same menu (`adb connect ADDRESS:5555`).

## 4. Save, build, install

```bash
tools/tv-backup.sh
./gradlew testDebugUnitTest assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell cmd package compile -m speed -f app.tvhome
adb shell am start -n app.tvhome/.MainActivity
```

The backup comes first, also before an update, and it has to end with the line `Backup: …`. If it stops, find out why before you go on.

If a build fails over files with names ending in " 2", the project lies in a folder that iCloud or another service syncs. Set `build.folder` in `local.properties` to a folder outside it.

Take a screenshot and look at it before you say that it works:

```bash
adb exec-out screencap -p > screenshots/first.png
```

## 5. Go through the setup together

At the first start the app asks eight short questions, one more on a TV with HDMI inputs and one more when no TMDB key is built in. The person answers with the remote. Help with the step **HDMI inputs**: compare what the TV shows with what they told you in step 2. A name that is there already was reported by the device itself. For the others they press OK on the input and choose. A console gets its own tile only while it is on, and only if the app knows on which input it is.

Skipped, or something was plugged in later: Settings → Consoles and HDMI, or hold OK on the input in the menu. There they can also give the input a name of their own.

If something does not work later, `tools/tv-report.sh` shows what the app wrote down on the TV.

## 6. Things to offer, not to do

Explain each one and let the person decide:

- **Home button opens it:** in the app, Settings → Most used → Always open La mia Home. They grant an accessibility permission, which is only used to notice that Google TV's home screen has opened or that Home was pressed. If Android calls it a restricted setting, they must allow that on the app's page first. Where that page does not offer it, or the permission turns itself off again (reported from an Onn 4K), explain and ask, then run `adb shell appops set app.tvhome ACCESS_RESTRICTED_SETTINGS allow`. It lifts the lock for this app only. The person still turns the permission on themselves.
- **Continue watching:** needs the permission to read TV listings. The app asks for it.
- **Screensaver:** save the present one first with `adb shell settings get secure screensaver_components`.
- **Glass effect:** how much shines through the menus at the side, under Settings → Appearance, with a preview.
- **Sleep timer:** needs device admin. It must be withdrawn before the app can be uninstalled.

## 7. Finish

Tell them in a few lines what is installed, what was changed besides, where the backup is, and how to undo it. Remind them to turn off wireless debugging.

**Remove it:** `tools/tv-restore.sh original`, or by hand as in [`RESTORE.md`](../../../RESTORE.md). Ask first: it uninstalls the app. The original home screen is back at once.

**After a new install:** `tools/tv-restore.sh mine` brings back the person's settings. Permissions are given again by the person.
