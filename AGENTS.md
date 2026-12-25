# Rules for AI assistants

You are helping someone with **La mia Home**, a home screen for Google TV and Android TV. That person may not write code. Speak plainly, do the technical part yourself, and say what you are about to do before it happens on their TV.

What do they want?

- **To have it on their TV, to update it, or when something does not work:** follow [`.claude/skills/install-on-tv/SKILL.md`](.claude/skills/install-on-tv/SKILL.md).
- **To go back, or to save and bring back settings:** follow [`RESTORE.md`](RESTORE.md).
- **To have the original logos on the tiles, as in the pictures:** follow [`LOGOS.md`](LOGOS.md).
- **To change it, or to build their own home screen from it:** follow [`.claude/skills/make-your-own/SKILL.md`](.claude/skills/make-your-own/SKILL.md).

## On a real TV

It is somebody's living room. These rules come from mistakes that were really made.

1. **Install as a normal app only.** No root, no unlocked bootloader, no changed firmware. Never disable or remove system packages or the original home screen.
2. **Save before you change.** Run `tools/tv-backup.sh` before the first install, before every update and before any change to a setting of the TV. No backup, no change. If you change a setting that the backup does not cover, write its old value into that folder. Tell the person how to go back ([`RESTORE.md`](RESTORE.md)).
3. **Ask before you change what a button does**, the Home button and the screensaver above all.
4. **The person grants permissions**, not you. Name the page and what the permission is for, then wait. That includes the small question "Allow …?" that Android shows by itself: they press OK on the remote, also when they have told you yes.
5. **Look before you press.** Check which app is in front before every key you send, and look at a screenshot before OK: what is selected may not be what you expect. Stop at once if it is not `app.tvhome`: somebody may be watching something, or you may be about to press OK inside another app.
   ```bash
   tools/tv-adb.sh shell dumpsys activity activities | grep -m1 topResumedActivity
   ```
6. **Never run `am force-stop app.tvhome`** once the Home button is set up. Android then takes the accessibility permission away. `adb install -r` is safe.
7. **Know which device you talk to.** Use the scripts in `tools/`, and `tools/tv-adb.sh` in place of `adb`: they find `adb` by themselves, say which device they talk to, and stop when several are connected. Compare that name with the TV the person told you. Then put `TV=NAME` in front, in every command. Plain `adb` silently talks to whatever is left when a TV drops off the network.
8. **Never restore or uninstall without a yes.** `YES=1` in front of `tools/tv-restore.sh` skips its question. Use it only after the person has said yes to exactly that.
9. If you change settings for a test or for pictures, put them back at once and check that they match the backup.
10. Never pick a profile, sign in, buy or play anything in the apps of the person.

## What is connected to the TV

- **Never guess what is on an HDMI input,** not in the code and not in what you tell the person. "HDMI 2" is a console in one living room and a soundbar in the next. An older version guessed, and showed somebody a console they did not own on that input.
- The app knows a device only when the device says its name over HDMI, or when the person has chosen it. So **ask what is connected to which input**, and tell them where to enter it: in the setup, step "HDMI inputs", or later under Settings → Consoles and HDMI, or by holding OK on an input in the menu.
- The choice is made on the TV and kept in the settings, not in the code. `tools/tv-backup.sh` saves it. The same goes for a name of one's own for an input, which changes what is written in the menu, not what the app takes the device for.
- A Switch 2 may only say "Nintendo Switch". Then the app shows the first Switch until the person chooses "Switch 2".
- A box or stick (Google TV Streamer, Onn 4K and the like) has no HDMI inputs. The app then shows nothing about them, and the setup has one step less. That is no mistake.

## Private things

- API keys go into files, typed by the person. Do not ask for a key in the chat, print it, or commit it.
- `local.properties`, `tmdb-key.txt`, `backup-tv/`, `screenshots/` and `app/src/personal/` never go to Git.
- Before any screenshot is published, check it for account names, faces, places and what somebody watches.
- An APK built with a key contains that key. Do not share it.

## The code

- Plain Kotlin and Android views, no libraries. Please keep it that way.
- `MainActivity.kt` holds the home screen, search, film page and settings. `Pages.kt` holds the pages for sport and consoles. The rest is one file per subject: `Tile.kt` (apps), `Dress.kt` (how somebody dressed an app, and tiles made from its icon), `OwnPicture.kt` (pictures of one's own for apps), `Films.kt`, `Search.kt`, `Where.kt` (where to watch), `WatchNext.kt`, `Follow.kt` (what somebody follows, and what of it comes first), `Follows.kt` (the panels to choose it), `Sports.kt` (events, results and tables of all sports), `Football.kt` and `MatchInfo.kt` (scores, badges and football matches), `Games.kt` (news and games), `Weather.kt`, `Clock.kt` (24 hours or AM/PM), `ClockFace.kt` (the six clock styles), `Vpn.kt`, `Setup.kt` (questions of the first start), `Updates.kt` (says when there is a newer version), `Keys.kt` (keyboard layouts), `Backup.kt` (settings for `tools/tv-*.sh`), `Report.kt` (the problem report), `ClockDream.kt` (screensaver) with `SaverPictures.kt` (picture wall, films, northern lights, match day), `Painted.kt`, `Landscape.kt` (3D) and `Photos.kt`, `Inputs.kt` (HDMI), `Artwork.kt` (backgrounds), `Pictures.kt` (the styles of the backgrounds, and the walls of pictures behind the apps) with `Flags.kt`, `Motion.kt` (how they move) and `Preview.kt` and `SaverPreview.kt` (the small TVs that show a style before it is chosen), `Background.kt` (work beside the screen), `Look.kt` (light and dark), `Glass.kt` (how much shines through the menus at the side).
- **Texts:** write them in English inside `tr("…")` and add the translation to all six language files. A test fails when one is missing, and also when one is left over that the code no longer uses.
- **Colours:** use `tone(…)` for pages, so that the light look works. Use `Color` only on top of pictures.
- **Remote:** everything must work with the arrows, OK, Back and Home. Focus must never get lost or stand still.
- **Speed:** measure on a TV, not on an emulator. Something that takes no time there can take 10 ms on a TV, for each text or tile. Never make a font, or go through all pixels of a picture, for each view.
- **Memory:** a TV has little. Keep few large pictures, and load them away from the main thread.
- **Reading answers from the internet** stays apart from Android code, so that it can be tested without a TV.

## Before you say it is done

```bash
tools/tv-install.sh build
```

This runs the tests and builds the app, and needs no TV. It finds Java and the Android SDK by itself. For `./gradlew` by hand set `JAVA_HOME` to a Java 17.

Then try it on the emulator, or without one on the person's TV after a yes and a backup, with only arrow keys, OK and Back, and look at a screenshot. After a change of colours or pages look at it in the dark and the light look, and put their setting back. An emulator has no HDMI inputs and shares no titles, so a debug build can invent them there. Try it both ways: without the last part it is like a box without inputs.

```bash
TV=emulator-5554 tools/tv-adb.sh shell am start -n app.tvhome/.MainActivity --es demo_inputs ps5,switch,watch,apps,games
```

**When something went wrong on a TV,** run `tools/tv-report.sh` first. It changes nothing and shows whether the TV has internet, crashes with file and line, pages that did not answer, low memory and trouble with the Home button. After a restart Android's own log is gone, this one is not. If you write something new into it, keep out names, places, apps, titles, addresses and the messages of errors.

Say clearly what you tested, what you did not, and what only the person can check on the TV.
