---
name: make-your-own
description: Helps someone turn La mia Home into their own TV home screen with an AI, or build a new one with this project as an example. Use when the user wants another look, other apps, new features, another language, or a home screen from scratch.
---

# Make your own TV home screen

The person has the taste, you have the tools. Read `AGENTS.md` first.

## 1. Find out what they like

Begin with a picture, not with questions about technology. Ask for a photo of their present home screen and one or two pictures of a look they like. Then find out:

- What do they do most on this TV: films, consoles, sport, music?
- What annoys them today?
- Which apps come first?

Say back in three or four lines what you understood.

## 2. Show it before you build it

Make a picture or a small web page of the home screen, 1920 × 1080, with their real apps. Let them choose between two or three clearly different directions. Go on only when they say yes: a drawing takes minutes to change, an app takes longer.

## 3. Change one thing at a time

Get the app as it is running on an emulator first. Then, for each wish: change it, build it, look at a screenshot, show it, ask. Keep a version in Git each time they are happy.

| Wish | Where |
| --- | --- |
| Other apps, order, colours, names | `Tile.kt` |
| Original logos on the tiles | [`LOGOS.md`](../../../LOGOS.md): where to find them, size and names |
| Another picture for one app | No code needed: hold OK on the app, "Change picture". Their own files get there with `tools/tv-picture.sh PICTURE` |
| Backgrounds of the apps | `Artwork.kt` for the drawings, `Pictures.kt` for the other styles and the walls, `Motion.kt` for how they move, 3D ones in `tools/pictures/` |
| Light and dark | `Look.kt` |
| Glass effect of the menus | `Glass.kt` |
| Consoles and what can be on an HDMI input | `CONSOLES` in `Tile.kt`, `Inputs.kt`. Never guess it from the number of the input |
| Another language | a new file like `German.kt`, `Lang.kt`, `res/values-…/strings.xml` |
| Screensaver | `Painted.kt` for the painted landscapes, `SaverPictures.kt` for walls, films, northern lights and match day, `Photos.kt` for photos, `Landscape.kt` and `tools/pictures/places.metal` for the 3D ones |
| Town, country, team | `local.properties` |
| Sport and console pages | `Pages.kt`, with `Follow.kt`, `Sports.kt`, `MatchInfo.kt` and `Games.kt` |
| New page or setting | `MainActivity.kt` |

Someone who wants a home screen of their own, not this one, should also get their own name, icon and `applicationId`, so that both can be installed next to each other.

## 4. Think like a sofa

- Read from three metres: no text below 14 sp, few words, strong contrast.
- One thing is selected, always, and it is obvious which.
- Keep 5 % free at the edges. Some TVs cut them off.
- Never more than three presses to something used daily.
- No sign-in, no ads, nothing that starts to play by itself.

## 5. Be honest about limits

- Apps decide what they share. Netflix and others show only some titles in "Continue watching".
- Nobody can put a new home screen on every TV. Some makers block replacing it; opening ours on top is the gentle way.
- Logos belong to their owners, so this project comes without them. They stay on the computer of the person and never go into a public repository.

## 6. On the TV

Save first, with `tools/tv-backup.sh`. When they like it on the emulator, go on with the `install-on-tv` skill.
