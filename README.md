![Create: Stress Preview](art/banner.png)

# Create: Stress Preview

See what a machine will do to your kinetic network **before** you place it.

An addon for [Create](https://github.com/Creators-of-Create/Create) for Minecraft 1.21.1 (NeoForge) and 1.20.1 (Forge).

![Holding a press shows that the network will stop, 512 SU short](docs/images/overload.png)

**Download:** [GitHub releases](https://github.com/auuruum/create-stress-preview/releases). Pick the file for your version:

| Minecraft | Loader | Create |
|---|---|---|
| 1.21.1 | NeoForge 21.1.219 or newer | 6.0.10 or newer 6.0.x |
| 1.20.1 | Forge 47.1.3 or newer | 6.0.8 or newer 6.0.x |

## What it does

Wear Engineer's Goggles, hold a mechanism and aim where you want to place it. While there is a forecast, it takes the place of Create's goggle tooltip. It shows:

- how much SU the block adds
- SU in use out of the total capacity, now and after placement
- whether the network will stop, and how many SU are missing
- whether Create would break the block because of a rotation conflict or too much speed
- the combined total when the block joins separate networks
- the same for belts, before the second click

Blocks that change nothing, such as one more shaft at the end of a line, stay quiet.

| Rotation conflict | Joining networks |
|---|---|
| ![Warning that a shaft will break](docs/images/conflict.png) | ![Combined total of two networks](docs/images/join.png) |

## Rotation Speed Controller

Open the speed settings of a controller and move along the scale. Below it you see what the network would do at that speed, before you confirm, and the highest speed it can take.

![At 86 RPM the network would stop, the max speed is 85 RPM](docs/images/speed-controller.png)

## Client and server

The mod belongs on the client. It is optional on the server.

| Server has the mod | Numbers |
|---|---|
| Yes, or singleplayer | Exact, taken from Create's own totals |
| No | Marked with `≈`. Based on the loaded part of the network |

## Addons

There is no list of supported blocks. The mod replays Create's own rotation rules on the block you hold, so addons that follow Create's rules work too. If a block cannot be calculated, the tooltip says so instead of guessing.

Automated tests cover Create, Create Connected, Create: New Age and Create Crafts & Additions.

## Known limits

- `Max speed` is left out when a lot of blocks turn behind the controller. The forecast for the selected speed still works.
- The output of water wheels and windmills depends on what you build around them, so it is not predicted.
- Steam engines do not show a forecast.
- Blocks that switch themselves right after placement, such as Create Connected's centrifugal clutch, can show the wrong RPM. Their SU is correct.
- Networks where more than 4096 blocks would change are not calculated.

## Development

`common/` holds the code both versions share. `neoforge/` (1.21.1) and `forge/` (1.20.1) hold the rest, and each builds its own jar. Shared code must compile as Java 17.

    ./gradlew :forge:runClient          # play with the mod
    ./gradlew :forge:runGameTestServer  # forecast, place and compare every kinetic block
    ./gradlew :forge:runClientCheck     # drive a real client and take screenshots
    ./gradlew build                     # both jars, in neoforge/build/libs/ and forge/build/libs/
    scripts/server-check.sh true        # dedicated NeoForge server with the mod, or false for without

Use `:neoforge:` for the other version. `runGameTestServer` and `runClientCheck` write a `report.txt` in their folder under `run/` (NeoForge) or `run/forge/`. Check it: Gradle can report success even if the game failed to start.

See the [glossary](GLOSSARY.md), the [v1 spec](.scratch/stress-preview-v1/spec.md) and the [research](docs/research/01-market-and-feasibility.md).

## AI disclosure

The code, logo, banner and texts were made with a lot of help from AI. No image generator was used: the logo and banner are drawn by code from Create's own block models, and the tooltip on the banner is redrawn to match the game. The screenshots are from the real game.

## License

The code is under the [MIT](LICENSE) license. The logo and banner show blocks from Create, and those textures belong to the Create team.

This is an unofficial addon and is not affiliated with the Create team.
