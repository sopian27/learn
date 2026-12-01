# Availability vs Consistency

Run:

```
java AvailabilityVsConsistencyDemo.java
```

What to look for:

- Stock, AP: one item is sold twice.
- Stock, CP: it is sold once, but the minority side rejects the request.
- Cart, AP with union merge: the new item survives, and the removed item comes back.

The partition and replicas are simulated with plain variables. There is no real network, quorum protocol or database.
