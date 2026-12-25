# Logos on the tiles

The pictures of this project show the original logos of apps and consoles. **The logo files are not part of the project**, so your home screen may look a little different at first.

**Why?** The logos are trademarks and belong to the companies. Using them on your own TV at home is one thing, handing the files out with a public project is another.

**What you see without them:**

| Tile | Without a logo file |
| --- | --- |
| An app on your TV | The banner that the app brings with it, usually with its logo. If it has none, its icon |
| Consoles | The name, as text |
| The style "Large logo" | The icon of the app, large. Soft light for a console |

Everything works without them. If you like it that way, there is nothing to do.

## Add them on your own computer

1. Find the logo. Good places, in this order:
   - the press, media or brand page of the company ("Netflix brand assets", "Spotify design guidelines")
   - [Wikimedia Commons](https://commons.wikimedia.org), often as SVG
2. Save it as a **PNG with a transparent background**, without empty space around it, about 560 pixels wide and at most 300 high.
3. Put it into `app/src/personal/res/drawable-nodpi/` under exactly this name:

   | App or console | File |
   | --- | --- |
   | PlayStation 5 | `logo_ps5.png` |
   | PlayStation 4 | `logo_ps4.png` |
   | Switch 2 | `logo_switch2.png` |
   | Switch | `logo_switch.png` |
   | Xbox | `logo_xbox.png` |
   | Steam Deck | `logo_steamdeck.png` |
   | Netflix | `logo_netflix.png` |
   | Crunchyroll | `logo_crunchyroll.png` |
   | Disney+ | `logo_disney.png` |
   | Prime Video | `logo_prime.png` |
   | DAZN | `logo_dazn.png` |
   | Spotify | `logo_spotify.png` |
   | YouTube Music | `logo_ytmusic.png` |
   | NordVPN | `logo_nordvpn.png` |

4. Build and install the app again.

An app without a logo here still looks right: its tile is made from its icon, and "Change picture" on the TV offers others. For a real logo, write a name of your own at its tile in [`Tile.kt`](app/src/main/java/app/tvhome/Tile.kt), such as `logo = "logo_plex"`, and give the file the same name. Only small letters, numbers and `_` are allowed.

Git ignores this folder, so the logos stay on your computer. An app that you built with them contains them: keep it for yourself.

## For AI assistants

Do this only if the person wants it. Many are happy with the banners of the apps.

1. Ask which logos they want. For the consoles it makes the largest difference.
2. Look on the official brand page first, then on Wikimedia Commons. No sites with collections of free logos: they often have old or wrong ones. Read the terms on the page, and tell the person if they do not allow this use.
3. Say which file you want to download, from where and how large it is, and wait for a yes. If a page needs an account or the acceptance of terms, the person does that part.
4. Turn an SVG into a PNG, cut off the empty space, and keep the transparency. Do not redraw a logo, change its shape or make one up. If you find none, say so.
5. Choose the version that can be read on the colour of the tile (`face` in `Tile.kt`): a light one on a dark tile, a dark or coloured one on a white tile. In the dark look the app itself turns white tiles dark and dark lettering light.
6. Build, then look at a screenshot in the dark and the light look. Check that nothing is cut off or blurred.
7. Run `git status`. No logo may show up there. Never commit one, and never put one in an issue or a pull request.
