# Edge case behaviour

Type: grilling
Status: resolved
Blocked by: 01

## Question

What do we show for generators, belts, a block that would break, joined networks and unknown mechanisms?

## Answer

- Generator: show the added SU when it can be known in advance, otherwise say that it depends on the setup.
- Unknown mechanism: "forecast unavailable", never a guessed number.
- Block that Create would destroy: warn before placement and give the reason.
- Joined networks: show the combined total and the number of joined networks.
- Blocks with no SU of their own (shafts, cogwheels): show the forecast only when the network's load or capacity would change.
- Belts: in v1, shown before the second click. They move to v1.1 only if they prove too complex.
