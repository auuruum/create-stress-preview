# Universal forecast

Type: prototype
Status: resolved

## Question

Can we get a correct forecast for any block through a temporary KineticBlockEntity, without a list of known blocks? Check a press, a cogwheel, a generator, two joined networks and addons. Compare with the real numbers after placement.

## Answer

Yes, on the server. [Prototype](https://github.com/auuruum/create-stress-preview/blob/prototype/universal-forecast/prototype/universal-forecast/README.md), [result](https://github.com/auuruum/create-stress-preview/blob/prototype/universal-forecast/prototype/universal-forecast/RESULT.txt).

Method: create a temporary block entity, replay Create's own `RotationPropagator` rules on it, add up SU, then restore every touched field. There is no block list.

Tested with Create 6.0.10, Create Connected, Create: New Age and Create Crafts & Additions:

| Group | Matched |
|---|---|
| Create | 297 / 297 |
| Create: New Age | 27 / 27 |
| Crafts & Additions | 11 / 11 |
| Create Connected | 102 / 108 |
| Hand-written scenarios | 22 / 22 |

- The scenarios include exactly 100% load, overload, waking a dead line, joining networks, generators, and blocks that break.
- No forecast changed kinetic state around the target.
- The 6 mismatches are two self-switching clutches from Create Connected. Their SU forecast was right, but RPM was wrong because they change their own state after placement.
- 12 Gantry Carriage cells were excluded because the block could not survive in the test rig.

Not covered: belts, Gantry Carriage, encased large cogwheels, two Crafts & Additions blocks (electric pump, servo motor), networks across unloaded chunks, running on the client, and performance on large networks.

Lesson for the real mod: a new generator first joins as a passive block and starts driving afterwards. Order matters.
