# Strategic vs Tactical Decisions

Run:

```
java StrategicVsTacticalDemo.java
```

What to look for:

- Direct read: the Order team renames one column and Reporting breaks.
- Via contract: the same rename stays inside the Order team.

The table is simulated with a `Map`, so no database is needed. "Who is allowed to read this table" is the strategic decision; the column name is the tactical one.
