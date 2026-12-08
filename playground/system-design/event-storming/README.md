# Event Storming

Run: `java Demo.java`

What to look for: in the first run `PAYMENT_EXPIRED` has no reaction (hotspot), so the only unit
of stock stays locked. In the second run the expiry policy releases it.

Limits: a toy model with one order and one unit of stock. Real event storming happens on a wall
with people, not in code.
