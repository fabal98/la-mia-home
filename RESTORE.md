# Going back

La mia Home is a normal app that lies on top of Google TV. Google TV's own home screen, your other apps and your sign-ins stay where they are, so there is always a way back.

## Just for a moment

In La mia Home: **Settings → Most used → Go to Google TV**. The next press of the Home button may bring La mia Home back.

## Google TV as your home screen again

In La mia Home: **Settings → Most used → Always open La mia Home**, and turn it off. From now on the Home button opens Google TV. La mia Home stays installed as an app.

If you cannot reach that page, use the settings of the TV: **System → Accessibility → La mia Home → off**. On some TVs the menu has a slightly different name.

## Everything as it was, with the remote only

1. In La mia Home, turn off **Settings → Most used → Always open La mia Home**.
2. If you used the sleep timer: **Settings → Most used → Sleep timer → Withdraw the permission**. Without this step Android refuses to uninstall the app.
3. If La mia Home is your screensaver, choose another one in the settings of the TV (often **System → Ambient mode** or **Screensaver**).
4. In the settings of the TV: **Apps → See all apps → La mia Home → Uninstall**.

## Everything as it was, with a computer

This does the steps above for you, and also brings back the screensaver from your first backup.

### Connect the TV

On the TV: **Settings → System → Developer options → Wireless debugging** on. If the TV and the computer were paired before, this is enough:

```bash
tools/tv-adb.sh connect ADDRESS:PORT
```

The address and port are on that page of the TV. If it does not connect, put both devices in the same network and turn off any VPN.

### Bring back the original

```bash
tools/tv-restore.sh original
```

It tells you what it will do, asks, and makes a new backup first. It then

- stops La mia Home from opening with the Home button,
- sets the screensaver as it was,
- uninstalls La mia Home.

Nothing else is touched. Pictures that were copied to the TV stay there, and it tells you how to delete them. If the TV now goes to sleep after another time than in the first backup, it tells you both and how to change it. If the sleep timer still has its permission, it stops and tells you where to withdraw it.

## Backups

```bash
tools/tv-backup.sh
```

makes a new folder in `backup-tv/` with the date and the version of the app as its name. **Run it before the first install and before every update.** It only reads.

| File | What it is |
| --- | --- |
| `la-mia-home.txt` | Your settings of La mia Home: order of the apps, look, team, town, list of films |
| `pictures/` | Your own pictures for apps |
| `la-mia-home.apk` | The app as it was on the TV |
| `settings-*.txt` | The settings of the TV, to look up old values |
| `packages*.txt`, `home.txt`, `device.txt`, `serial.txt` | Which apps were there, which home screen, which TV |

The folder is private and Git ignores it. Do not share it: the settings of a TV can hold names and numbers of your devices, and the app file can contain your TMDB key.

It is not a copy of the whole TV. Your other apps, their sign-ins and their data are not in it, and neither script changes them.

## Your settings on a new install, or on another TV

```bash
tools/tv-restore.sh mine
```

takes the newest backup of this TV that has your settings. If the app is missing it is installed from there too. To use a certain backup, name its folder:

```bash
tools/tv-restore.sh mine backup-tv/2026-01-31_20-15-00_0.25
```

Permissions are not brought back, because only you can give them. Turn on again what you want: "Always open La mia Home", the screensaver, the sleep timer. Android asks again for photos when you choose another picture of your own, and La mia Home asks again about Continue watching.

## The version before an update

Android does not put an older version over a newer one, so the app has to come off once in between. Take the newest folder that has the older version at the end of its name: it was made just before the update. It holds that app, your settings and your pictures:

```bash
tools/tv-restore.sh original
tools/tv-restore.sh mine backup-tv/FOLDER_WITH_THE_OLDER_VERSION
```

Name the folder. Without it the newest one is taken, and that has the version you want to leave. Then give the permissions again, as above.

These are the settings from before the update. If something was changed on the TV since then and should stay, run `tools/tv-restore.sh mine` once more without a folder: it puts the newest settings into the older app.

The project on the computer still has the newer version, and the next `tools/tv-install.sh` would bring it back. If the update was made as described in the install guide, this takes the project back too:

```bash
git tag -f after-update
git reset --keep before-update
```

What you had changed in the code before the update is still there. What was committed after it stays under the name `after-update`. New changes are committed as usual, and the next update works as always: it brings the newer version and keeps your changes.

## Several devices connected

The scripts never guess. Name the one you mean:

```bash
TV=NAME tools/tv-restore.sh original
```

`tools/tv-adb.sh devices` shows the names.
