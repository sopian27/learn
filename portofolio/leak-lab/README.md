# Leak Lab

Spring Boot app with a deliberate memory leak, used to practice heap dump analysis (Backend Fundamentals, Module 3).

## Task (you write the code)

1. Add an endpoint `GET /sessions/{userId}` that stores a per-request object in an unbounded static `Map`. This is the leak.
2. Run with a small heap and a dump on OOM:
   `java -Xmx128m -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=docs/leak.hprof -jar target/leak-lab-0.0.1-SNAPSHOT.jar`
3. Generate load until OOM (any loop of `curl` with unique userIds).
4. Open `docs/leak.hprof` in Eclipse MAT or VisualVM. Find the leaking class via dominator tree.
5. Fix the leak. Re-run the same load and capture the heap graph.

## Done when

- Screenshot of dominator tree pointing at the leaking map.
- Heap graph before and after the fix.
- ADR: why a bounded cache, not a bigger `-Xmx`.
