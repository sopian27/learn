# crypto-portfolio-service

## Load test (2026-12-08)

### Ringkasan

Dengan 100 portfolio, semua threshold lolos sampai 200 iterasi/s. Pada 500 dan 1000 iterasi/s test gagal. Tidak ada request yang gagal di run mana pun. Angka ini berasal dari satu laptop, jadi bukan angka kapasitas produksi.

### Cara menjalankan

```bash
docker compose up -d
# jalankan aplikasi, lalu:
k6 run load-test/portfolio.js
```

Override: `-e BASE_URL=... -e PORTFOLIOS=100 -e RATE=50 -e DURATION=2m`.

Setiap run menambah data. Sebelum membandingkan dua run, reset database dengan `docker compose down -v && docker compose up -d` (menghapus seluruh data lokal).

### Setup pengukuran

- k6 2.4.0, JDK 25.0.1, Spring Boot 3.5.6, PostgreSQL 17 di Docker.
- Aplikasi, k6, dan database berjalan di satu mesin (12 thread CPU). Satu instance aplikasi lain tetap hidup dan memakai database yang sama.
- Log SQL Hibernate dimatikan, pool Hikari default (10), tanpa JVM flag.
- Executor `constant-arrival-rate`: 60% baca posisi, 35% BUY/SELL, 4% replay idempotency, 1% buat portfolio.
- Database tidak di-reset antar run.
- Rate dan threshold adalah asumsi, bukan SLO.

Threshold: p95 `record` < 500 ms, p95 `positions` < 300 ms, error < 1%, checks > 99%, `dropped_iterations` = 0.

### Hasil

Latency dalam ms untuk semua request HTTP.

| Run | Target iterasi/s | Portfolio | p50 | p95 | p99 | req/s | Error | Dropped | Hasil |
|---|---|---|---|---|---|---|---|---|---|
| baseline 1 | 50 | 100 | 9 | 25 | 65 | 53 | 0% | 0 | lolos |
| baseline 2 | 50 | 100 | 8 | 23 | 33 | 53 | 0% | 0 | lolos |
| baseline 3 | 50 | 100 | 6 | 15 | 19 | 54 | 0% | 0 | lolos |
| r200 | 200 | 100 | 9 | 23 | 47 | 196 | 0% | 0 | lolos |
| r500 | 500 | 100 | 329 | 918 | 1428 | 370 | 0% | 3856 | gagal |
| r1000 | 1000 | 100 | 426 | 969 | 1300 | 337 | 0% | 27013 | gagal |
| hot | 50 | 1 | 7 | 17 | 29 | 52 | 0% | 0 | tidak valid untuk contention |

Run `hot` paling banyak memakai 1 VU, sehingga request tidak pernah tumpang tindih. Uji contention diulang dengan rate lebih tinggi pada satu portfolio, di JVM yang baru start tanpa warmup:

| Run | Target iterasi/s | p95 `positions` | p95 `record` | Error | Dropped |
|---|---|---|---|---|---|
| hot200 | 200 | 1330 | 1550 | 0% | 427 |
| hot400 | 400 | 474 | 509 | 0% | 273 |

### Temuan

Terukur:

- Pada 500 dan 1000 iterasi/s, throughput tertahan di sekitar 310-345 iterasi/s dan p95 naik ke sekitar 1 detik. k6 mencapai batas 200 VU, sehingga rate target tidak tercapai.
- CPU host 90-100% selama r500. Aplikasi memakai sekitar 2 core, k6 kurang dari 1.
- Tidak ada 409 dari retry optimistic lock, termasuk pada satu portfolio.
- p99 tiga baseline adalah 65, 33, dan 19 ms. Selisih sebesar ini adalah noise.

Hipotesis (belum terbukti):

- Batas di atas 200 iterasi/s disebabkan CPU mesin test yang jenuh.
- Connection pool ikut berkontribusi.
- hot200 lebih lambat daripada hot400 karena JVM belum warmup. Latency hot200 jangan dipakai sebagai acuan.

### Belum diukur

Metrik pool Hikari, CPU PostgreSQL, query time, GC, jumlah retry optimistic lock, dan soak test.

### Langkah berikutnya

1. Catat `hikaricp.connections.pending` dan counter retry, lalu ulangi di 300 iterasi/s.
2. Jalankan load generator di mesin terpisah sebelum menyebut angka kapasitas.
3. Reset database sebelum membandingkan hasil sebelum dan sesudah perubahan.
