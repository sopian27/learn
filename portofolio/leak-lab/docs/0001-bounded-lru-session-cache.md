# 1. Batasi cache session dengan LRU

Tanggal: 2026-12-03

## Status
Proposed

## Context
`LeakLabService` sebelumnya menyimpan satu entry per userId di `static HashMap` tanpa batas.
Dengan -Xmx128m dan 50 VU k6 (userId unik), aplikasi OOM: Java heap space.
Heap dump 182,308,204 bytes, objek terbesar: HashMap memoryLeakMap.
Retained size: 110,798,064 (84,6% heap), jumlah entry: 632,658.

Alternatif yang ditolak:
- Menaikkan -Xmx menjadi 1 GB. Hanya memperbesar kapasitas heap. Karena HashMap terus bertambah tanpa batas, OOM tetap berpotensi terjadi, hanya membutuhkan waktu lebih lama.

- Caffeine menyediakan fitur tambahan seperti time-based expiration, asynchronous loading, statistics, dan concurrent cache management. Namun, kebutuhan saat ini hanya membatasi jumlah entry menggunakan LRU eviction. LinkedHashMap dengan removeEldestEntry() sudah mencukupi. Menggunakan Caffeine akan menambah dependency dan kompleksitas konfigurasi yang belum dibutuhkan (YAGNI).

- Redis: untuk implementasi ini belum perlu, karena belum membutuhkan TTL, dan single instance bukan distributed system.

## Decision
Kami akan memakai LinkedHashMap access-order dibungkus
Collections.synchronizedMap, batas `maximum.cache.size` (default 100).

## Consequences
Lebih mudah:
- Penggunaan memori cache lebih stabil karena jumlah entry dibatasi maksimal 100. Ketika user unik meningkat dari 1.000 menjadi 1.000.000, ukuran cache tetap maksimal 100 entry.
- Risiko OOM akibat pertumbuhan `HashMap` tanpa batas dapat dikurangi secara signifikan.
- Kebutuhan heap (`-Xmx`) menjadi lebih mudah diprediksi karena pertumbuhan cache tidak lagi mengikuti jumlah user unik.

Lebih sulit / risiko: user yang idle, datanya tidak bisa dipulihkan dia harus melakukan login ulang kalau dipakai untuk session login, jadi ketika ter-evict ia akan ter-logout. Selain itu ada kondisi request berebut satu lock karena implementasi dari synchronizedMap.

Bukti: 
- `docs/before_fix.png` menunjukkan kondisi sebelum perbaikan dengan simulasi `maximum.cache.size=2000000000`. Penggunaan heap meningkat hingga sekitar 125 MB dari batas `-Xmx128m`.
- `docs/after_gc.png` menunjukkan kondisi setelah perbaikan dan garbage collection. Penggunaan heap berfluktuasi sekitar 17–42 MB.
- `docs/dominator_tree_before.png` menunjukkan dominator tree sebelum perbaikan, dengan `HashMap memoryLeakMap` sebagai objek yang mendominasi penggunaan heap.
- Kedua grafik menunjukkan pola berbeda: sebelum perbaikan heap terus meningkat mendekati batas maksimum, sedangkan setelah perbaikan penggunaan heap lebih terkendali.
- Grafik before mencatat pengujian sekitar pukul 12:57–01:00 AM (±3 menit).
- Grafik after mencatat pengujian sekitar pukul 12:03–12:10 AM (±7 menit).
- Durasi pengujian berbeda sehingga grafik belum sepenuhnya apple-to-apple.

## Review Trigger
- Tinjau ulang kalau aplikasi berjalan pada beberapa instance dan membutuhkan cache yang shared antar-instance.
- Tinjau ulang kalau kebutuhan bisnis mengharuskan data cache tetap tersedia meskipun aplikasi restart.
- Tinjau ulang kalau kebutuhan caching berkembang dan memerlukan fitur seperti TTL, asynchronous loading, atau advanced eviction policy yang sulit dipelihara dengan `LinkedHashMap`.
- Tinjau ulang kalau kapasitas 100 entry tidak lagi mencukupi berdasarkan hasil monitoring cache hit ratio.