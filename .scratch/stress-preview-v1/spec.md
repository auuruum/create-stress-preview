# Create: Stress Preview v1 spec

## Promise

Before placing a mechanism, the player sees what it will do to the network.

## Platform

Minecraft 1.21.1, NeoForge 21.1.219 or newer, Create 6.0.10 up to but not including 6.1. Required on the client, optional on the server. MIT.

## When a forecast appears

- The player wears Engineer's Goggles. A config option removes this requirement.
- The player holds a kinetic block and aims where it would be placed, including spots chosen by Create's placement helpers.
- For belts: the first shaft is selected and the player aims at the second.
- The placement would change load or capacity, join networks, break a block, or add a generator with unknown output.

## Rotation Speed Controller

While the speed settings are open, the forecast for the speed under the cursor appears below them, with `Max speed: N RPM`: the highest setting in the same direction that neither overloads the network nor breaks a block. It is left out when finding it would touch more than 4096 blocks.

## What it shows

| Case | Text |
|---|---|
| Connected | Name and added SU, then `Now` and `After`, each with SU in use / capacity and percentage |
| Overload | `Overstressed: N su short` as an extra line |
| Networks join | `Joins N networks` |
| Create would break a block | `Will break` and the reason |
| Output is not known in advance | `Added SU depends on the setup` |
| Block cannot be calculated | `Forecast unavailable` |

The forecast looks like Create's goggle tooltip, uses its position and colour settings, and replaces it while visible. `Now` and `After` each have the colour of their own stress level. Exactly 100% is not an overload. Numbers calculated only from client data are marked `≈`.

## How it works

- The forecaster replays Create's rotation rules on the real block entities, then restores them. There is no block list.
- With the mod on the server, totals come from Create's `KineticNetwork`. Without it, the client adds up the loaded network.
- The server limits how often and how far away a player can ask.

## Verification

- `runGameTestServer`: every kinetic block from Create and three addons, plus hand-written cases.
- `runClientCheck`: real placements in a real client.
- `scripts/server-check.sh`: a real client on a dedicated server, with the built jar installed and without the mod.

## Before release

- [x] Test on a dedicated server with and without the mod.
- [ ] Measure large networks, including the max speed search.
- [ ] Let people play with it.
- [ ] Icon and CurseForge page, without misleading AI images.

## Out of scope

Factory calculator, graphs, finding what caused an existing overload, ports to 1.20.1 and Fabric.
