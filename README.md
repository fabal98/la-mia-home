<h1 align="center">La mia Home</h1>

<p align="center">
  A calm, cinematic home screen for Google TV and Android TV.<br>
  Your apps, your consoles and what you were watching. No ads, no account, no tracking.
</p>

<p align="center">
  <b>No cables, no coding.</b> It goes on your TV over your Wi-Fi, and an AI assistant on your computer does the technical part.<br>
  <a href="#let-your-ai-do-it"><b>Put it on my TV</b></a>
</p>

<p align="center">
  <a href="#what-it-does">What it does</a> ·
  <a href="#more-pictures">Pictures</a> ·
  <a href="#let-your-ai-do-it">Put it on my TV</a> ·
  <a href="#install">Install by hand</a> ·
  <a href="RESTORE.md">Go back</a> ·
  <a href="#privacy">Privacy</a>
</p>

<p align="center">
  <img alt="Android 8.0 or later" src="https://img.shields.io/badge/Android%20TV-8.0%2B-3ddc84">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2-7f52ff">
  <img alt="MIT licence" src="https://img.shields.io/badge/licence-MIT-blue">
</p>

![The home screen with a PlayStation 5 switched on](docs/images/home.webp)

## Before and after

| Google TV | La mia Home |
| --- | --- |
| ![The original Google TV home screen](docs/images/before.webp) | ![La mia Home with a wall of film posters behind Netflix](docs/images/home-films.webp) |

<sub>Left: a TCL TV with its original home screen. The account letter and the last watched title are hidden.</sub>

> **Your tiles may look a little different.** The pictures here show original logos. Those files belong to the companies, so they are not part of this project. Without them you see the banner that each app brings with it, and a console shows its name. Everything works the same, and you or your AI can add the logos on your own computer: [how to get the logos](LOGOS.md).

## What it does

- **Home screen.** Large app tiles, with a picture in Full HD behind each app. A console gets its own tile, in front, while it is switched on.
- **App pictures in your style.** A drawing, soft light in the colour of the app, its large logo, or a slanted wall of what is inside: film posters, games, album covers, club badges, or flags for a VPN. All of them can move gently, or stand still.
- **Any app fits in.** An app the project does not know gets a tile in the colour of its icon, without a square around it. Hold OK on an app and choose "Change picture" for another tile (icon, name or both), colour or background, with a preview. Or take a picture of your own, for the tile or the background: from a USB stick, or sent from the computer with `tools/tv-picture.sh PICTURE`. The app keeps a copy, which is also in the backup.
- **Continue watching.** Titles your apps share with the TV, with a large picture, the story and a mark for new episodes. Finished with one? Hold OK to take it out of the row.
- **Search that knows where things are.** Finds a film or series and says which of your apps has it, in your country or in others. It finishes titles while you type, and has ideas when you do not know what to watch: by kind, from what you are watching, or what is popular in your apps.
- **Film page.** Poster, story, rating, director and cast, trailer, similar titles, a list of your own, and a button that opens the title in the right app.
- **Quick settings.** Network, Bluetooth, picture, volume, sleep timer, evening light and VPN in one panel, and a page that explains the remote. You set the hours of the evening light.
- **HDMI inputs** in the menu, named after what is plugged in, with a live picture on request. Hold OK on one to say what it is, or to give it a name of your own, such as "Bedroom PC". A box without inputs shows nothing about them.
- **Consoles** with a tile and a picture of their own while they are on: PlayStation 5 and 4, Switch 2 and Switch, Xbox and Steam Deck. All but the Steam Deck have a page with new games.
- **Screensaver.** A clock in painted landscapes that follow the real weather, the sun and the moon. Or a wall of pictures that glides over the whole screen, one film or series at a time, northern lights, or photos: your own, or the best of Wikimedia Commons by theme. On a match day it can show your team's game in the colours of both clubs. You choose the clock, the forecast, how long a picture stays, and whether pictures move.
- **Your sport, not only football.** Follow as many teams, leagues, drivers and players as you like: football (men, women and national teams), Formula 1, IndyCar, NASCAR, tennis, NBA, WNBA, NFL, NHL, MLB, rugby, Australian football, golf and UFC.
- **What is on comes first.** The home screen shows the next or live event with its score. On a big day it turns black and white, with a countdown and your app in front. If you like, a reminder comes up to an hour before, with a button for your app. Messages tell you when something starts, when a goal falls and how it ended.
- **Pages for everything:** today, a calendar of the next seven days, results and tables. A football match also has line-ups, statistics and scorers.
- **Every part can be switched off,** for each team or league on its own. Watching later? Hide all results.
- **What is new for your console.** News and the games of PlayStation Plus, what is just out and what comes next, for PlayStation 5 and Nintendo Switch. You choose which of them you see.
- **A short setup at the first start:** language, place, keyboard, apps, what is connected over HDMI, the key for film details, the pictures, the clock, the screensaver and sport. It asks only what matters on your TV: nothing about HDMI on a box, nothing about the key when it is built in. A small TV shows how each style looks with your own apps. You can skip it.
- **Six clocks:** thin, bold, in the colour of the app, stacked, with hands, or small. The home screen and the screensaver can have different ones.
- **Glass menus.** The page shines through the menus at the side, blurred. You choose how much, or not at all, and see it before.
- **Your way.** Larger lettering for those who sit far away, 24 hours or AM/PM, Celsius or Fahrenheit, the town for the weather, and the VPN app you use.
- **In seven languages:** English, Deutsch, Español, Français, Italiano, Nederlands, Português.

**In development**

These are in the app and can be switched on under Settings, but they are not finished yet:

- **3D pictures** behind the apps, and 3D landscapes for the screensaver.
- **The light look,** a bright page instead of the dark one.

| | |
| --- | --- |
| ![Everything you follow, with a live match on top](docs/images/sport.webp) | ![The page of a match in the colours of the two teams](docs/images/match-page.webp) |
| ![Continue watching](docs/images/continue-watching.webp) | ![Film page](docs/images/film-page.webp) |
| ![Settings](docs/images/settings.webp) | ![Quick settings](docs/images/quick-settings.webp) |
| ![HDMI menu](docs/images/hdmi-menu.webp) | ![News and games for a console](docs/images/console-page.webp) |

## More pictures

**App pictures in four styles**

| | |
| --- | --- |
| ![Picture wall: posters behind Netflix](docs/images/style-wall.webp) | ![Soft light behind Netflix](docs/images/style-light.webp) |
| ![Large logo of Netflix](docs/images/style-logo.webp) | ![A drawing behind Netflix](docs/images/home-app.webp) |
| ![Choosing a picture of your own, with a preview](docs/images/choose-picture.webp) | ![YouTube with a picture of one's own behind it](docs/images/own-picture.webp) |

They move on the TV. [See them move on the website](https://fabal98.github.io/la-mia-home/#p-style).

**Six clocks, and a preview before you choose**

| | |
| --- | --- |
| ![Clock with hands on the home screen](docs/images/clock-dial.webp) | ![Hours above the minutes](docs/images/clock-stacked.webp) |
| ![Clock in the colour of the app](docs/images/clock-colour.webp) | ![Another clock on the screensaver](docs/images/saver-clock.webp) |
| ![A small TV in the settings shows the clock](docs/images/clock-preview.webp) | ![A small TV shows the screensaver](docs/images/saver-preview.webp) |

**A drawing for every app**

| | |
| --- | --- |
| ![Switch 2](docs/images/app-switch.webp) | ![Crunchyroll](docs/images/app-crunchyroll.webp) |
| ![DAZN](docs/images/app-dazn.webp) | ![Spotify](docs/images/app-spotify.webp) |
| ![Disney+](docs/images/app-disney.webp) | ![Prime Video](docs/images/app-prime.webp) |

**Your sport**

| | |
| --- | --- |
| ![A goal on the home screen](docs/images/goal.webp) | ![Statistics and line-ups](docs/images/match-details.webp) |
| ![Calendar of the next seven days](docs/images/calendar.webp) | ![The list of what you follow](docs/images/follow.webp) |

**The screensaver**

| | |
| --- | --- |
| ![A wall of film posters behind a large clock](docs/images/saver-wall.webp) | ![One film with its name](docs/images/saver-film.webp) |
| ![Match day, in the colours of the two clubs](docs/images/saver-match.webp) | ![Moving northern lights](docs/images/saver-lights.webp) |
| ![Lake at sunset](docs/images/screensaver.webp) | ![Painted landscape with northern lights](docs/images/screensaver-north.webp) |
| ![Forest in the snow](docs/images/screensaver-snow.webp) | ![Lighthouse at sunset](docs/images/screensaver-sea.webp) |
| ![A photo from Wikimedia Commons](docs/images/screensaver-photo.webp) | ![Settings of the screensaver](docs/images/screensaver-settings.webp) |

**Search with suggestions**

| | |
| --- | --- |
| ![Ideas above the keyboard](docs/images/search.webp) | ![Titles while typing](docs/images/search-typing.webp) |

**In development: 3D pictures and the light look**

| | |
| --- | --- |
| ![3D picture behind an app](docs/images/dev-3d.webp) | ![Home in the light look](docs/images/light-home.webp) |

**The first start, your language and the volume**

| | |
| --- | --- |
| ![Last question of the setup: your sport](docs/images/setup.webp) | ![Home screen in German](docs/images/german.webp) |
| ![A question of the setup: the clock style](docs/images/setup-clock.webp) | ![Volume](docs/images/volume.webp) |

<sub>The games on the console page and the live match Bologna – Juventus are invented for the pictures. In the app you see the real ones.</sub>

## State of the project

This is a young project made for one living room. Please read this before you install it:

- It has been tried on **two real TVs and a box** (TCL 75C89L, TCL QM8 85" and Onn 4K, all with Google TV) and on the Android TV emulator. The [list of tested TVs](TESTED.md) is waiting for yours: [tell us which TV you have](https://github.com/fabal98/la-mia-home/discussions/1), or ask there if you are not sure. On the 75C89L, version 0.25 was installed over 0.24 and kept all settings and permissions; the home screen, smoothness and the Home button were checked, in 0.25.1 the sound of a console after its live picture, in 0.24 the menu and preview of "Change picture", in 0.22 the quick settings, the settings and the problem report, and in 0.18 the screensaver. The HDMI step of the setup and the screens for boxes without inputs, new in 0.19, have so far only been seen on the emulator. The same goes for the tiles for Xbox, Steam Deck, PlayStation 4 and Switch and names of your own for inputs, new in 0.22, for tiles made from the icons of unknown apps, new in 0.23, and for pictures of your own for apps, new in 0.24. On other TVs, some things may look or work differently.
- **How smooth it is:** on that TV, with the same key presses in both, 0.3% of the pictures came late while moving through the apps, and 3.9% on Google TV's own home screen. Moving up and down it was 1.6% and 2.4%. Google TV needs less time for each picture (18 ms, here 24 ms). This was one short test, and the two screens show different things. The app used about 90 to 120 MB of memory, and 104 to 111 MB with its screensaver on.
- There is **no ready-made app to download** yet. You build it yourself, or [let your AI do it](#let-your-ai-do-it).
- The translations were made with an AI. Corrections by native speakers are very welcome.
- The list of starting apps is in the code ([`Tile.kt`](app/src/main/java/app/tvhome/Tile.kt)). Others can be added on the TV by holding OK in "All apps".
- It is a normal app. It does not replace system software and needs no root. [Going back](RESTORE.md) takes a minute.

## Install

**You need** a TV with Google TV or Android TV 8 or later, a computer in the same network, [JDK 17](https://adoptium.net/temurin/releases/?version=17), the Android SDK (platform 36) and `adb`. This is the way by hand. Not a programmer? [Let your AI do it](#let-your-ai-do-it).

**1. Connect the TV.** Settings → System → About, and press OK seven times on "Android TV OS build". Then Settings → System → Developer options → Wireless debugging → Pair device with pairing code.

```bash
adb pair ADDRESS:PAIRING_PORT CODE
adb connect ADDRESS:PORT
```

**2. Get the project.**

```bash
git clone https://github.com/fabal98/la-mia-home.git
cd la-mia-home
```

**3. Build and install.** This finds Java and the Android SDK, builds the app, saves how your TV is now, installs it and opens it. Use it for updates too.

```bash
TV=ADDRESS:PORT tools/tv-install.sh
```

The name of the TV is only needed the first time, or when several devices are connected. `tools/tv-adb.sh devices` shows it.

By hand it is `tools/tv-backup.sh`, `./gradlew assembleRelease` with `JAVA_HOME` and `ANDROID_HOME` set, and `adb install -r app/build/outputs/apk/release/app-release.apk`.

**4. Open La mia Home** from the apps on your TV. To open it with the Home button too, go to **Settings → Most used → Always open La mia Home** and follow the steps.

If the permission cannot be turned on, or turns itself off again, Android has locked it as a "restricted setting". That happens on the Onn 4K, for example. This lifts the lock for this app only:

```bash
adb shell appops set app.tvhome ACCESS_RESTRICTED_SETTINGS allow
```

Then turn "Always open La mia Home" on once more.

**5. Turn off wireless debugging** when you are done.

The release build is signed with the debug key of your own computer. Keep using the same computer for updates, or sign it with a key of your own. On Windows, run the scripts in Git Bash.

## Go back at any time

Google TV's home screen is never removed or changed. There are three ways back, all explained in [RESTORE.md](RESTORE.md):

| You want | Do this |
| --- | --- |
| To see Google TV for a moment | Settings → Most used → Go to Google TV |
| Google TV as your home screen again | Settings → Most used → Always open La mia Home → turn it off |
| Everything as it was, without the app | `tools/tv-restore.sh original`, or by hand with the remote |

After a new install, `tools/tv-restore.sh mine` brings your own settings back.

## Let your AI do it

No cables, no coding. Your computer talks to the TV over your Wi-Fi, and an AI assistant does the technical part. It tells you what to press on the remote, and asks before it changes a setting on your TV.

1. Open an AI assistant that can work on your computer, such as Claude Code, Codex, Cursor or Gemini CLI. A normal AI chat in the browser cannot do this.
2. Paste one of the texts below. They tell the assistant where the project is and what to read.
3. Answer its questions.

The computer and the TV have to be in the same network.

**Install it for me**

```text
Clone https://github.com/fabal98/la-mia-home and read AGENTS.md and
.claude/skills/install-on-tv/SKILL.md. Then install the app on my TV with me, step by step.
I am not a programmer. Ask before you change anything on the TV besides installing the app.
```

**Help me make my own**

```text
Clone https://github.com/fabal98/la-mia-home and read AGENTS.md and
.claude/skills/make-your-own/SKILL.md. I want my own TV home screen, with this one as an example.
Ask me what I like, and show me a picture before you build anything.
```

In Claude Code the two skills are found by themselves: `/install-on-tv` and `/make-your-own`.

Things you can ask for, in your own words:

- "Put Plex and Apple TV first and take DAZN out."
- "Get me the logos for my tiles, as in the pictures."
- "Make the backgrounds green and the letters larger."
- "Add Polish."
- "Here is a photo of my TV. Make the home screen look like this other picture."
- "Show my calendar for today next to the clock."
- "Save my settings, then update the app."
- "Take La mia Home off my TV and put everything back as it was."

[`AGENTS.md`](AGENTS.md) holds the rules: normal app only, back up settings first, ask before changing a button, never type keys into a chat. An AI can still make mistakes, so read what it wants to run on your TV.

## Make it yours

Language, look, team, apps, time format, the town for the weather and the VPN app are chosen on the TV, under Settings.

Everything here is optional. Both files stay on your computer and are ignored by Git.

**`local.properties`** says where the TV stands to begin with, for the weather, the screensaver and the streaming services. The setup of the first start then offers this town first. You can leave the file out: the setup asks for all of this.

```properties
home.place=Roma
home.latitude=41.90
home.longitude=12.50
home.country=IT

# Optional: a team to begin with (ESPN's number for it), and a build folder outside iCloud or Dropbox
home.team=111
home.team.name=Juventus
build.folder=/path/to/a/folder
```

**`tmdb-key.txt`** holds a free API key from [TMDB](https://www.themoviedb.org/settings/api) on a line of its own. Without it the search still works, but without film pages, large pictures, "where to watch", and the walls and the screensaver with films. The key is built into the app, so do not share an APK that you built with it.

You can also type a key in on the TV: in the setup at the first start, or later under **Settings → Films and series → Film details (TMDB key)**. That one stays on the TV and is in no backup.

**Logos.** Installed apps show their own banner. The original logos in the pictures above are trademarks and not part of this project. [LOGOS.md](LOGOS.md) explains where to find them, which size and name they need, and how your AI can help.

**Pictures.** The drawings behind the apps are made in [`Artwork.kt`](app/src/main/java/app/tvhome/Artwork.kt), the other styles and the walls in [`Pictures.kt`](app/src/main/java/app/tvhome/Pictures.kt), how they move in [`Motion.kt`](app/src/main/java/app/tvhome/Motion.kt), the painted landscapes in [`Painted.kt`](app/src/main/java/app/tvhome/Painted.kt). The 3D ones, still in development, are computed: their scenes are in [`tools/pictures`](tools/pictures) and can be computed again on a Mac.

## Privacy

There is no server, no analytics and no account. The app asks these services directly, and only for what it shows:

| Service | What is sent |
| --- | --- |
| TMDB, Cinemeta, Wikidata | Words you search for, titles in "Continue watching", film numbers, your country. For walls of films also which streaming service is meant |
| Apple's public music charts (only for a wall of album covers) | Your country |
| YouTube's picture server (only for a wall of trailers) | Nothing about you, only the numbers of the trailers |
| Open-Meteo | The coordinates of the town for the weather, and the name of a town while you look for one. At the first start the town of the TV's time zone, such as "Paris" |
| Wikimedia Commons (only with online photos) | Nothing about you, only the names of the pictures |
| GitHub (once a day, can be turned off under "Look for new versions") | Nothing about you, only the question for the newest version |
| ESPN | The leagues and the numbers of the teams or matches you follow, and a name you type under "Find by name" |
| PlayStation.Blog, Wikidata, Nintendo of Europe (when you open the page of a console) | Nothing about you or your account, only which list is wanted |

| Permission | Why |
| --- | --- |
| Read TV listings | To show "Continue watching" |
| Photos (optional) | For your own photos in the screensaver and your own pictures for apps. They stay on the TV |
| Accessibility service (optional) | To open this home screen when Google TV's opens. It only receives window changes of Google TV and that Home was pressed, not the content of the screen or what you type. Android shows its general warning all the same |
| Device admin (optional) | To put the TV in standby when the sleep timer ends |
| Exact alarms | So that the timer is on time |

Backups made with `tools/tv-backup.sh` stay on your computer, in a folder that Git ignores. The app hands over its settings only to a computer that you have approved for `adb`, not to other apps.

**A console has no sound after its live picture?** That was a mistake in the app up to 0.25, seen on a TCL 75C89L. Restart the TV (Off on the remote is not enough: unplug it for a minute) and update to 0.25.1.

**Something went wrong?** The app keeps a small report on the TV: when it started, crashes, a page that did not answer, too little memory, trouble with the Home button. It holds no names, places, apps, titles or keys, and it is never sent anywhere. Read it under Settings → About → Problem report, or fetch it with `tools/tv-report.sh`.

## Development

Plain Kotlin and Android views, without libraries in the app. Run the unit tests with `./gradlew testDebugUnitTest`.

An emulator has no HDMI inputs and shares no titles, so a debug build can invent them:

```bash
adb shell am start -n app.tvhome/.MainActivity --es demo_inputs ps5,switch,watch,apps,games
```

`xbox` and `deck` stand for the other two inputs.

Ideas and help are welcome, see [CONTRIBUTING.md](CONTRIBUTING.md). Next on the list: finish the 3D pictures and the light look, a source for MotoGP and other sports that are still missing, tests on other TVs, and more languages.

## Credits and licence

[MIT](LICENSE). The HDMI rules are adapted from [cleanyourtv](https://github.com/Gathin23/cleanyourtv) (MIT). The typeface is [Outfit](https://github.com/Outfitio/Outfit-Fonts) (SIL OFL 1.1). The films in the pictures are open films by [Blender Studio](https://studio.blender.org/films/) (CC BY).

This product uses the TMDB API but is not endorsed or certified by TMDB. Data on where to watch comes from JustWatch. App, console and club names and logos are trademarks of their owners, who have no connection with this project. Details in [NOTICE](NOTICE).
