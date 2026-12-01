# Architecture Anti-patterns: Blast Radius

Run:

```
java BlastRadiusDemo.java
```

What to look for:

- Mud: changing `voucher` can affect all three other modules, including `payment`.
- Layered: `payment` is no longer affected. `report` still is, through `checkout`.

Dependencies are hand-written data. The demo shows possible impact, not actual breakage. In a real project, a cycle check (for example ArchUnit) reads the dependencies from the code.
