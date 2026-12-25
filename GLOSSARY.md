# Stress Preview

A Create addon that shows what will happen to a kinetic network if the player places the block they are holding.

## Language

**Forecast**:
The expected state of a **Network** after a block that has not been placed yet is placed.
_Avoid_: calculator, factory simulation

**Network**:
All connected Create mechanisms that share one **Load** and one **Capacity**.
_Avoid_: chain, line

**Load**:
The SU that mechanisms in a **Network** consume at their current speed.
_Avoid_: stress, usage

**Capacity**:
The SU that generators provide to a **Network**.
_Avoid_: power, supply

**Headroom**:
**Capacity** minus **Load**. Negative headroom means **Overload**.
_Avoid_: free power, remaining

**Overload**:
The state where **Load** exceeds **Capacity** and the **Network** stops. Exactly 100% is not an overload.
_Avoid_: 100%, maxed out

**Approximate Forecast**:
A **Forecast** made only from data available to the client. It is always marked with `≈`.
