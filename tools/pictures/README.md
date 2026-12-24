# The pictures

Both kinds of picture are computed on a Mac with its graphics chip. They were made for this project; the formulas used are credited in `NOTICE`.

- `scenes.metal`: the 3D picture behind each app, eleven scenes, each in a dark and a light version.
- `places.metal`: the landscapes of the screensaver. Four places, five hours, three kinds of weather, split into sky and land.
- `render.swift`: runs one of them and writes a PNG.

```bash
swiftc -O render.swift -o render
./app.sh 7 0 football.png         # scene 0 to 10, light look 0 or 1
./place.sh 0 2 0 1 lake.png       # place 0 to 3, hour 0 to 4, weather 0 to 2, layer 0 to 2
```

The numbers are explained at the top of each `.metal` file. The app reads the results as WebP (`cwebp -q 90`) from `res/drawable-nodpi/scene_*.webp` and `assets/landscapes/`. Most pictures take under two minutes on an M1. For a quick look, make the size and the number of passes at the end of the scripts smaller.
