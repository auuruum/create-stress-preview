<!--
CurseForge page. Paste everything below this comment.
Summary: See what a machine will do to your Create network before you place it.
Avatar: art/logo.png (400x400)
License: MIT. Environment: client required, server optional. Required dependency: Create.
-->
![Create: Stress Preview](https://raw.githubusercontent.com/auuruum/create-stress-preview/main/art/banner.png)

You add one more Mechanical Press and the whole factory stops. This addon tells you **before** you place it.

Put on your Engineer's Goggles, hold a mechanism and aim where you want it. The tooltip shows how much SU it adds, what the network uses now, and what it will use after.

![Holding a press shows that the network will stop, 512 SU short](https://raw.githubusercontent.com/auuruum/create-stress-preview/main/docs/images/overload.png)

## Find the highest speed that works

Open the settings of a Rotation Speed Controller and move along the scale. You see the result of each speed before you confirm it. `Max speed` is the fastest your network can take.

![At 86 RPM the network would stop, the max speed is 85 RPM](https://raw.githubusercontent.com/auuruum/create-stress-preview/main/docs/images/speed-controller.png)

## It also warns you when

- the block would break because of a rotation conflict or too much speed
- the block joins separate networks, with their combined total
- a belt would overload the network, before you click the second shaft

Plain shafts that change nothing stay quiet.

## Do I need it on the server?

No. Install it on your client and it works on any server with Create.

- **Singleplayer, or the server has it too:** exact numbers.
- **Only you have it:** numbers are marked with `≈` and come from the part of the network you have loaded.

## Does it work with other addons?

Addons that follow Create's rotation rules work without special support. It is tested with Create Connected, Create: New Age and Create Crafts & Additions. If a block cannot be calculated, the tooltip says so instead of guessing.

## What it does not predict

- Water wheels and windmills: their output depends on what you build around them.
- Steam engines.
- Networks where more than 4096 blocks would change.

## Requirements

- **Minecraft 1.21.1:** NeoForge 21.1.219 or newer, Create 6.0.10 or newer 6.0.x
- **Minecraft 1.20.1:** Forge 47.1.3 or newer, Create 6.0.8 or newer 6.0.x

Found a wrong number? [Open an issue](https://github.com/auuruum/create-stress-preview/issues) with a screenshot.

---

**AI disclosure:** the code, logo, banner and this text were made with a lot of help from AI. No image generator was used: the logo and banner are drawn by code from Create's own block models, and the tooltip on the banner is redrawn to match the game. The screenshots are from the real game.

The code is open source under the MIT license. The logo and banner show blocks from Create, and those textures belong to the Create team.

This is an unofficial addon and is not affiliated with the Create team.
