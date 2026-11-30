# Architecture characteristics: performance vs freshness

Companion untuk Library Lesson 1.2 (course system-design).

```bash
java CacheTradeoffDemo.java
```

Yang diperhatikan:

- TTL 0 (tanpa cache): harga tidak pernah basi, tapi semua request kena database.
- TTL 60: hit database turun jauh, harga basi sebentar.
- TTL 600: hit database paling sedikit, harga basi paling lama.
- `clock` disuntik dari luar, jadi perilaku waktu bisa diuji tanpa menunggu.

Batasan demo: single thread, satu key, waktu disimulasikan. Latency, cache stampede, dan invalidation saat harga berubah tidak dimodelkan.
