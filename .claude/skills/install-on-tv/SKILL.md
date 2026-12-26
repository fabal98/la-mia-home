---
name: install-on-tv
description: Builds La mia Home and installs it on someone's own Google TV or Android TV, step by step. Use when the user wants the app on their TV, wants to update or remove it, or asks how to connect the TV.
---

# Install La mia Home on a TV

Do the work yourself and give the person one small step at a time. Read `AGENTS.md` first; its rules for a real TV apply to every step.

## 1. Check the computer

The project has to stay on this computer for updates and backups. Put it where it can stay, such as the home folder, not in a temporary one.

The first build loads Gradle and its libraries, about 450 MB on the disk, and Android platform 36 with its tools if they are missing, about 300 MB more. Tell the person and ask. After a yes run `tools/tv-install.sh build`: it looks for Java 17, the Android SDK and `adb`, says what is missing, and tries the build without a TV. Ask again before you install one of these programs. Offer the emulator to someone who wants to look first.

## 2. Ask what you need to know

Ask these together, not one by one:

- Which TV is it, and does it run Google TV or Android TV? Apple TV, Fire TV, Samsung, LG and Roku are different systems: say so, and stop, for all but Fire TV, which nobody has tested.
- Which apps do they use, also those that are not installed yet? Which order of letters for the search: QWERTY, QWERTZ or AZERTY?
- Which town, for the weather? Which country, for the streaming services?
- A football team, or none?
- For a TV: what is connected to which HDMI input? A PlayStation, a Switch, an Xbox, a soundbar, nothing? For a box or stick, leave this out: it has no inputs.

Write the answers to `local.properties` in the project folder:

```properties
home.place=Lyon
home.latitude=45.76
home.longitude=4.84
home.country=FR
# Only with a football team: ESPN's number for it, and its name
home.team=111
home.team.name=Juventus
```

 Look up the coordinates yourself. The setup on the TV then offers this town first. Everything else in sport (more teams, leagues, drivers, players) is chosen on the TV.

What is connected is also chosen on the TV, see step 5. Keep the answer until then, and never fill it in by guessing from the number of the input.

For film pages and "where to watch", a free TMDB key is needed. Ask whether they want one. If yes, create an empty `tmdb-key.txt`, explain where to get the key, and let the person paste it **into the file**. The app works without it. Say what is missing then: film pages, posters and "where to watch". Without a built-in key, the setup on the TV has a step "Film details" where the person can type one in, or skip it and do it later under Settings → Films and series.

The logos in the pictures of the project are not part of it, because they belong to the companies. Say so before the person wonders: apps show their own banner, consoles their name. Offer to get the logos, and if they want that, follow [`LOGOS.md`](../../../LOGOS.md) before you build. It can also be done later.

## 3. Connect the TV

The person does this part on the TV:

1. Settings → System → About → press OK on **Android TV OS build** seven times. Developer options appear.
2. Settings → System → Developer options → **Wireless debugging** on.
3. **Pair device with pairing code.** They tell you the address, port and code.

```bash
tools/tv-adb.sh pair ADDRESS:PAIRING_PORT CODE
tools/tv-adb.sh connect ADDRESS:PORT
```

Use `tools/tv-adb.sh` wherever you would write `adb`.

The port for `connect` is another one, on the page before. The code changes each time the page is opened.

If it does not connect: both devices must be in the same network, a VPN on either side must be off, and some routers keep devices apart. A phone hotspot for both is a quick way to find out. TVs without wireless debugging have USB or network debugging in the same menu (`tools/tv-adb.sh connect ADDRESS:5555`).

## 4. Save, build, install

```bash
tools/tv-install.sh
```

This builds, makes the backup, installs, opens the app and takes a screenshot. It finds Java 17 and the Android SDK by itself. It is also the way to update. When it ends with `STOPPED: …`, the line says why; solve that before you go on. The first time on a TV, and whenever several devices are connected, it wants the TV named: `TV=NAME tools/tv-install.sh`, where NAME is what `tools/tv-adb.sh devices` shows in front, such as `ADDRESS:PORT`. It shows which device it found. Check that this is the TV the person told you, and not another one in the house.

Look at `screenshots/tv.png` before you say that it works.

If a build fails over files with names ending in " 2", the project lies in a folder that iCloud or another service syncs. Set `build.folder` in `local.properties` to a folder outside it.

## 5. Go through the setup together

At the first start the app asks eight short questions, one more on a TV with HDMI inputs and one more when no TMDB key is built in. The person answers with the remote. Help with the step **HDMI inputs**: compare what the TV shows with what they told you in step 2. A name that is there already was reported by the device itself. For the others they press OK on the input and choose. A console gets its own tile only while it is on, and only if the app knows on which input it is.

After the last question the app asks by itself about **Continue watching**, the row with what was started in other apps. For this Android wants the permission to read TV listings. Tell the person before, so that they can decide: "Not now" is fine, and it is found again in the settings.

In the step **Your apps**, the usual apps that are on the TV are switched on. All others are off, and those that are not on the TV say so. Turn on what the person wants to see. Installing one is up to them: its tile then has a button for it.

Until the Home button opens it, Back on the home screen may lead to whatever was open before. Tell them where to find the app: among the apps of the TV.

Skipped, or something was plugged in later: Settings → Consoles and HDMI, or hold OK on the input in the menu. There they can also give the input a name of their own.

At the end look at the home screen: the weather should be under the date after a moment. "No internet" there means the TV has none; other apps on it will not work either. If a console has no sound after its live picture, the app is older than 0.25.1: restart the TV and update. If something else does not work, `tools/tv-report.sh` shows what the app wrote down on the TV.

The names of pages and settings in these guides are the English ones. On the TV they are in the language of the person, so say them as they are written there. The settings themselves are behind the last line of the quick settings, "All settings".

## 6. Things to offer, not to do

Explain each one and let the person decide:

- **Home button opens it:** in the app, Settings → Most used → Always open La mia Home. They grant an accessibility permission, which is only used to notice that Google TV's home screen has opened or that Home was pressed. If Android calls it a restricted setting, they must allow that on the app's page first. Where that page does not offer it, or the permission turns itself off again (reported from an Onn 4K), explain and ask, then run `tools/tv-adb.sh shell appops set app.tvhome ACCESS_RESTRICTED_SETTINGS allow`. It lifts the lock for this app only. The person still turns the permission on themselves.
- **Screensaver:** save the present one first with `tools/tv-adb.sh shell settings get secure screensaver_components`.
- **Glass effect:** how much shines through the menus at the side, under Settings → Appearance, with a preview.
- **Sleep timer:** needs device admin. It must be withdrawn before the app can be uninstalled.

## 7. Finish

Tell them in a few lines what is installed, what was changed besides, where the backup is, and how to undo it. Remind them to turn off wireless debugging.

**Remove it:** `tools/tv-restore.sh original`, or by hand as in [`RESTORE.md`](../../../RESTORE.md). Ask first: it uninstalls the app. The original home screen is back at once.

**After a new install:** `tools/tv-restore.sh mine` brings back the person's settings. Permissions are given again by the person.

## 8. Update

If wireless debugging was turned off after the installation, the person turns it on again. Pairing is not needed any more, but the port is a new one: `tools/tv-adb.sh connect ADDRESS:PORT`. Then:

```bash
git tag -f before-update
git pull --rebase
tools/tv-install.sh
```

The first line remembers the version of now, for the way back. If the person has changes of their own in the code, commit them before all three. If the last one stops, repeat only that one: the first would forget the version from before.

Settings and permissions stay. It has to be the same computer as before, because the app is signed there. When the update and the person changed the same lines of the code, keep what the person wanted and show it to them. If they liked the version before better, see "The version before an update" in [`RESTORE.md`](../../../RESTORE.md).
