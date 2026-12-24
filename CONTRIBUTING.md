# Contributing

Thank you for looking at this. The project is small, so the rules are too.

- **Found a bug?** Open an issue and say which TV you have, its Android version, and what you pressed.
- **Want to change something?** For more than a small fix, open an issue first so that we agree on it.
- **Before a pull request:** run `./gradlew testDebugUnitTest assembleDebug`, and try the change with only the arrow keys, OK, Back and Home.
- **A translation sounds wrong?** Correct it in the file of that language, such as `German.kt`. A new language needs one such file, a line in `Lang.kt` and a `strings.xml`.
- **Working with an AI?** Fine. Have it read [AGENTS.md](AGENTS.md), and check yourself what you send.
- **Tested on another TV?** That helps a lot, also when everything works. Please tell us in an issue.

## Please do not add

- API keys, or an APK that was built with one
- Logos or pictures that belong to others
- Analytics, ads, or services that need an account

## Good to know

- `MainActivity.kt` holds the home screen, search and settings, `Pages.kt` the pages for sport and consoles. The rest is split by subject, such as `Films.kt`, `Weather.kt` and `Inputs.kt`.
- Texts are written in English inside `tr("…")` and translated in six files. A test fails when one is missing.
- Code that reads answers from the internet is kept apart from Android, so that it can be tested without a TV.
- Do not run `adb shell am force-stop app.tvhome` on a TV where the Home button is set up. Android then withdraws the accessibility permission.
