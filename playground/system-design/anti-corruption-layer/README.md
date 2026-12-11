# Anti-Corruption Layer

Companion for Lesson 5.5. A new Shipping service reads orders from a legacy system.

```
java Demo.java
```

What to look for:

1. `leakyCanShip` lists the codes that block shipping. Code `07` (fraud hold) is not on that
   list, so the held order ships.
2. `LegacyOrderTranslator` is the only place that knows the legacy codes and field formats.
3. An unknown code throws instead of being guessed.

The legacy system is a plain record here. In a real service the `PaidOrders` implementation
would call the legacy API or database, then pass the result through the translator.
