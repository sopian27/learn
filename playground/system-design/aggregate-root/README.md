# Aggregate & Aggregate Root

Run: `java Demo.java`

What to look for: saving each order line on its own lets two stale checks both pass, so the order
ends above its limit. Saving the whole `Order` with a version rejects the stale write, and the retry
is stopped by the invariant.

Limits: the two users are interleaved by hand, not with threads. No JPA or database.
