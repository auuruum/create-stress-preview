# Stress Preview v1

Label: wayfinder:map

## Destination

A finished v1 spec, plus a small prototype that proved the forecast calculation in the real game.

## Notes

- Terms: [GLOSSARY.md](../../GLOSSARY.md). Facts: [market and feasibility](../../docs/research/01-market-and-feasibility.md).
- Skills: grilling, domain-modeling, prototype, research.
- Tracker: local markdown. Prototypes are allowed inside this map.
- Everything in the repo and the mod is in English.
- Gear Preview is All Rights Reserved: do not copy its code or assets.

## Decisions so far

Settled while naming the destination:

- Goal: do it well. Download count is not a criterion.
- Promise: show load now, load after placement, and whether the network will stop.
- Platform: Minecraft 1.21.1, NeoForge, Create 6.
- Server side is optional: exact forecast with it, approximate without it.
- Coverage: every kinetic mechanism, including addons.
- Code is written together with AI.
- Language: English first. All text goes through lang files so translations can be added later.

Closed tickets:

- [Universal forecast](issues/01-universal-forecast.md): works on the server without a block list; every Create case tested matched.
- [Client data accuracy](issues/02-client-accuracy.md): stored client totals are stale, so the client walks the network.
- [Tooltip look and behaviour](issues/03-tooltip.md): compact, near the crosshair, automatic, needs goggles.
- [Edge case behaviour](issues/04-edge-cases.md): warn before a block breaks, combined totals for joined networks, belts in v1.
- [Publishing and AI disclosure](issues/05-publishing.md): CurseForge and GitHub, AI help disclosed.
- [Name and license](issues/06-name-license.md): Create: Stress Preview, MIT.
- [Write the v1 spec](issues/07-spec.md): [spec](spec.md).

## Not yet specified

- Icon and project page.
- Which other addons to test, and performance on very large networks.

## Out of scope

- Factory calculator, graphs, finding what caused an existing overload.
- Ports to 1.20.1 and Fabric.
