# Stress Preview: market and feasibility

Date: 2026-12-25. Create was read at commit `c09e7a396d1a979ccd8637fd85551fa54132c33a` (branch `mc1.21.1/dev`, 6.0.11-dev). Paths are relative to `src/main/java/com/simibubi/create/`.

## Summary

1. No exact equivalent was found (an in-world forecast of network load before placement). That means "not found", not "does not exist".
2. It is feasible, but according to the code the client can hold stale SU values for ordinary blocks.
3. Demand is unproven. Similar narrow info mods have hundreds to about ten thousand downloads.
4. Modrinth bans projects made primarily by AI.

## Market

Downloads on 2026-12-25 from the Modrinth API, cfwidget (a CurseForge mirror) and, for Gear Preview, screenshots of its page.

| Mod | Downloads | What it does | In-world forecast before placement |
|---|---|---|---|
| [Cyber Goggles](https://modrinth.com/mod/create-cyber-goggles) | 543k Modrinth + 546k CurseForge | Large QoL pack, includes network SU | No, checked in code at `fa56889` |
| [Stress Debug](https://modrinth.com/mod/create-stress-debug) | 10.9k Modrinth | Network outline through walls, Forge 1.20.x | Not advertised |
| [Goggles Show RPM](https://modrinth.com/mod/creategsrpm) | 4.9k Modrinth | RPM in goggles | Not advertised |
| [Cogwheel](https://modrinth.com/mod/cogwheel) | 1.4k Modrinth | Graph planner with SU | No, separate screen |
| [Analyzer Lite](https://modrinth.com/mod/create-analyzer-lite) | 955 Modrinth | HUD with RPM, stress, node count | Not advertised |
| [Kinetic Lens](https://modrinth.com/mod/kinetic-lens) | 822 Modrinth | Who consumes SU, through a Stressometer | Not advertised |
| [Engineer's Logbook](https://www.curseforge.com/minecraft/mc-mods/engineers-logbook) | 562 CurseForge | Virtual workshop | No, not in the world |
| [Goggles Plus](https://modrinth.com/mod/create-goggles-plus) | 561 Modrinth | Remaining SU, top 5 consumers on overload | Not advertised |
| [NEXT PLANER](https://www.curseforge.com/minecraft/mc-mods/next-planer) | 354 CurseForge | 3D browser simulation with SU and RPM | No, but a close idea |
| [Gear Preview](https://www.curseforge.com/minecraft/mc-mods/create-gear-preview) | 47 CurseForge | RPM and direction before placement, cogwheels only | RPM only, no SU mentioned |

Main competitive risk: Cyber Goggles (MIT, updated 2026-12-20) already shows network SU and could add this feature.

Not checked: Reddit, because its search returned no data.

### Demand

- Title searches in Create's GitHub issues for `stress preview`, `placement stress` and `stress goggles` returned 0 results.
- The base game covers part of the need: with goggles an item shows `8x RPM` (`foundation/item/KineticStats.java`), and a Stressometer shows remaining SU.
- The mistake is reversible: break the block and the network runs again.

### Versions

Modrinth downloads summed over Create versions:

| Platform | Total | Latest release |
|---|---|---|
| 1.20.1 Forge | 17.9M | 6.0.8: 7.6M since 2025-11-02 |
| 1.21.1 NeoForge | 9.6M | 6.0.10: 6.6M since 2026-04-21 |
| 1.20.1 Fabric port | 9.8M | not compared |

By latest release, 1.21.1 is growing faster: about 0.8M per month against 0.55M.

## How Create calculates load

- Load is the sum of `impact * |theoretical RPM|`. Capacity is the sum of `capacity * |generated RPM|` (`content/kinetics/KineticNetwork.java`).
- A network is overloaded only when `capacity < stress`. Exactly 100% still runs (`content/kinetics/base/KineticBlockEntity.java`, `updateFromNetwork`).
- `BlockStressValues.getImpact(block)` is public and covers addons that register values.
- A press has impact 8, so it needs 512 SU at 64 RPM.

### Risk 1: stale client data

`KineticBlockEntity.updateFromNetwork` calls `sendData()` only when the overload state changes. `StressGaugeBlockEntity` sends data on every update. So a shaft can have old `stress` and `capacity` on the client. This comes from reading the code and has not been checked in game.

| Option | Pro | Con |
|---|---|---|
| A. Client only, read block fields | Simplest | Can show wrong numbers |
| B. Client only, walk the network | Works on any server | Cannot see unloaded chunks |
| C. Client and server | Exact `KineticNetwork` totals | Must be installed on the server |
| D. C, falling back to B marked `≈` | Accuracy and reach | Two code paths |

Option D was chosen.

### Risk 2: phantom stress in Create itself

[Issue #10516](https://github.com/Creators-of-Create/Create/issues/10516): network load can be too high after relogging. The mod would show the same wrong number.

## Publishing

- [Modrinth rules](https://modrinth.com/legal/rules), section 6: substantial AI code must be disclosed, projects made primarily or entirely by AI cannot be published, and AI images are not allowed on the project page or icon.
- [CurseForge moderation policies](https://support.curseforge.com/support/solutions/articles/9000197279-moderation-policies): no ban on AI code was found on this page. AI showcase images that may misrepresent the mod need a visible disclaimer.
- Create's code is MIT and its assets are All Rights Reserved (`LICENSE.md`), so its textures must not be copied.

## Name

`create-stress-preview` returned 404 on the Modrinth API, so it was free. CurseForge availability is not confirmed.
