# Client data accuracy

Type: prototype
Status: resolved

## Question

How stale are stress and capacity on an ordinary shaft, and does walking the loaded network on the client give the right number? Do we need a server packet for the exact mode?

## Answer

Stored client totals are stale, and walking the network fixes it.

- After placing the fourth press, an ordinary shaft on the client still stored 1536 SU while the server had 2048.
- Adding up the loaded network on the client matched the server forecast in all 9 client scenarios.
- The server packet is still needed for networks that reach into unloaded chunks.

Checked later on a dedicated server: with the mod the forecast is exact, without it the client gets the same numbers and marks them `≈`.
