# Bounded Context (Lesson 4.2)

Run from this folder:

```
java Demo.java
```

What to look for: with one shared `active` flag, Support ending a support entitlement removes the
customer from the Sales upgrade list. After the split, `Sales.Customer` and `Support.Customer` share
only `CustomerId`, so each team's change stays inside its own model.

Limits: one file, in memory. Nested classes only imitate a boundary; nothing stops one from
reaching into the other. How contexts talk to each other is Lesson 4.3 (Context Mapping).
