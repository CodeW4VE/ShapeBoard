# ShapeBoard

[![Release](https://img.shields.io/github/v/release/CodeW4VE/ShapeBoard?label=release)](https://github.com/CodeW4VE/ShapeBoard/releases)
![Minecraft](https://img.shields.io/badge/minecraft-1.21%20to%2026.4.1-62B47A)
[![License](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

*Read this in [Español](README_es.md).*

Scoreboards for areas of any shape. Outline a dig or build zone with a line of blocks in the sky,
run one command, and every block broken or placed inside that exact shape is counted.

![Flying out of the area removes the sidebar, flying back in restores it, live scores included](docs/demo.gif)

Full quality video with sound: [shapeboard-demo.mp4](https://github.com/CodeW4VE/ShapeBoard/releases/download/v1.0.1/shapeboard-demo.mp4)

- Any outline works: round corners, bulges, holes. Mining outside the real project does not count.
- A leaderboard sidebar appears only for players standing inside the shape, and goes away when they leave.
- Rank by blocks broken, placed, or both. Both are always counted, so a dig can turn into a build later.
- Progress bars for digs: how much is left in total, per layer, or down to a target Y.
- Server-side only. Players install nothing. Teams and team colors are left alone.

## Installation

1. A Fabric server with [Fabric API](https://modrinth.com/mod/fabric-api), Minecraft 1.21 to 26.4.1.
2. Put the jar for your Minecraft version in `mods/` (see [Which jar](docs/reference.md#which-jar)). Keep only one.
3. Restart. There is no config file.

Minecraft 26.x needs Java 25 and, for 26.3, Fabric Loader 0.19.5 or newer (0.20.1 for 26.4 and 26.4.1).

## Usage

1. Draw one closed line of a marker block (for example black concrete) at a Y above the build,
   say y150. Gaps up to 6 blocks are bridged; a bigger gap makes the scan fail and prints the
   coordinates of the open ends.
2. Within 64 blocks of the line, run:

   ```
   /shapeboard create quarry minecraft:black_concrete 150
   ```

   ```
   [ShapeBoard] Shape 'quarry' created in 45 ms: 797,680 columns inside,
   outline of 4,350 blocks. Objectives: quarry_break / quarry_place.
   ```

   For a plain box, skip the drawing and give two opposite corners, like WorldEdit:
   `/shapeboard createbox canefarm 120 64 -40 151 67 -9` (x1 y1 z1 x2 y2 z2, Tab fills in the block you look at,
   `~ ~ ~` is where you stand). Only blocks between the two Y count, both included.
   The older form with two corners and a ceiling Y still works and counts everything below that Y:
   `/shapeboard createbox spawnzone 30640 4768 31631 6079 150`.
3. Name it for the sidebar: `/shapeboard rename quarry Big Quarry`
4. Choose what it ranks by. The default is blocks broken, so set it for builds:

   ```
   /shapeboard metric quarry break    # digs (default)
   /shapeboard metric quarry place    # builds and decoration
   /shapeboard metric quarry both     # the sum
   ```

Everything broken or placed inside the shape and below the marker Y now counts into the vanilla
objectives `quarry_break` and `quarry_place`. Players walking in get a short message above the hotbar (once
every 15 minutes per zone) and a live top 15 sidebar; if they are not in the top 15, their own
line shows in the last slot. `/shapeboard hide` hides the sidebar, `/shapeboard quiet` mutes the
messages.

<!-- modrinth:end -->

## Reference

Every command, option and detail is in [docs/reference.md](docs/reference.md).

## Building from source

```
./gradlew build
```

The jar lands in `build/libs/`. Java 21+, Gradle downloads everything else. That builds for 1.21, which is the version the source tree is written against.

For every other Minecraft version:

```
python3 tools/multiversion.py            # all of them, into build/multiversion/
python3 tools/multiversion.py 26.2       # just one
python3 tools/multiversion.py 26.2 --errors   # compile only, list every error
```

One source tree, no branch per version: the differences between Minecraft releases are renames, and they live in a substitution table at the top of `tools/multiversion.py`. The 26 series also needs its own toolchain, since Minecraft stopped shipping obfuscated in 26.1 and there are no mappings to ask for any more, and that build script is derived from this one rather than kept beside it. Building the 26 jars locally needs a JDK 25 as well as the 21.

## License

MIT
