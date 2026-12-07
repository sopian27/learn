# Context Mapping (Lesson 4.3)

Run from this folder:

```
java Demo.java
```

What to look for: Billing adds a new status code `G`. The Sales code that conforms to Billing's
codes silently drops customer C-9. With the Anti-Corruption Layer, the translation lives in one
class, and an unmapped code fails loudly instead of silently.

Limits: one file, in memory. The ACL is a static class, not a separate package or service. No real
Billing integration, and Partnership and Customer-Supplier are described in the lesson only.
