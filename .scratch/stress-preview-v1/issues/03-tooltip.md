# Tooltip look and behaviour

Type: grilling
Status: resolved

## Question

What exactly do we show, where, when, and are goggles required?

## Answer

A compact Create-style tooltip near the crosshair: mechanism and RPM, load now → after / capacity, percentages, and a warning with the missing SU.

- Green: fine. Yellow: close to the limit. Red: the network will stop.
- Appears by itself when the player holds a mechanism and aims at a spot where it would connect to a network.
- Blocks that do not change the load show nothing.
- Engineer's Goggles are required by default. A config option turns that off.

## Update after the first playtest

The first version was too large, did not look like Create, and coloured a working 100% red. The forecast now replaces Create's goggle tooltip in the same style, with one `Now` line and one `After` line. RPM was dropped to keep it small.

## Update after the second playtest

`0su left` was confusing: a Stressometer shows what is left now, the forecast showed what would be left later. Both lines now show SU in use / capacity, and the title shows what the block adds. Stress bars were dropped, because the colour and percentage already say the same.
