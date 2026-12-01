# Fitness Functions

Run:

```
java FitnessFunctionDemo.java
```

What to look for:

- Build with shortcut: both rules print `FAIL`. The average latency is 293 ms, so an average-based check would have passed.
- Build after fix: both rules print `PASS`.

Dependencies and latencies are hand-written data. In a real project the dependency rule is usually an ArchUnit test, and the latency rule comes from a load test or production metrics. The demo only prints; a real CI gate must fail the build.
