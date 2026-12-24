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

This does the steps above for you, and also brings back the screensaver and sleep time from your first backup.

### Connect the TV

On the TV: **Settings → System → Developer options → Wireless debugging** on. If the TV and the computer were paired before, this is enough:

```bash
adb connect ADDRESS:PORT
```

The address and port are on that page of the TV. If it does not connect, put both devices in the same network and turn off any VPN.

### Bring back the original

```bash
tools/tv-restore.sh original
```

It tells you what it will do, asks, and makes a new backup first. It then

- stops La mia Home from opening with the Home button,
- sets the screensaver and the sleep time as they were,
- uninstalls La mia Home.

Nothing else is touched. If the sleep timer still has its permission, it stops and tells you where to withdraw it.

## Backups

```bash
tools/tv-backup.sh
```

makes a new folder in `backup-tv/` with the date as its name. **Run it before the first install and before every update.** It only reads.

| File | What it is |
| --- | --- |
| `la-mia-home.txt` | Your settings of La mia Home: order of the apps, look, team, town, list of films |
| `la-mia-home.apk` | The app as it was on the TV |
| `settings-*.txt` | The settings of the TV, to look up old values |
| `packages*.txt`, `home.txt`, `device.txt` | Which apps were there, which home screen, which TV |

The folder is private and Git ignores it. Do not share it: the settings of a TV can hold names and numbers of your devices, and the app file can contain your TMDB key.

It is not a copy of the whole TV. Your other apps, their sign-ins and their data are not in it, and neither script changes them.

## Your settings on a new install, or on another TV

```bash
tools/tv-restore.sh mine
```

takes the newest backup of this TV that has your settings. If the app is missing it is installed from there too. To use a certain backup, name its folder:

```bash
tools/tv-restore.sh mine backup-tv/2026-01-31_20-15-00
```

Permissions are not brought back, because only you can give them. Turn on again what you want: "Always open La mia Home", the screensaver, the sleep timer.

## Several devices connected

The scripts never guess. Name the one you mean:

```bash
TV=NAME tools/tv-restore.sh original
```

`adb devices` shows the names.
