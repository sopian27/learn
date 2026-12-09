# crypto-portfolio-service

Service REST untuk mencatat transaksi `BUY`/`SELL` aset kripto per portfolio dan membaca posisinya (jumlah dan total biaya per simbol). Fokusnya menjaga posisi tetap benar saat banyak request datang bersamaan: optimistic locking dengan retry (backoff dengan jitter), dan header `Idempotency-Key` supaya request yang diulang hanya tercatat sekali. Stack: Java 25, Spring Boot, PostgreSQL, Flyway.

## Endpoint

| Method dan path | Fungsi | Sukses |
|---|---|---|
| `POST /v1/portfolios` | Membuat portfolio. Body: `{"name": "utama"}` | `201` |
| `POST /v1/portfolios/{id}/transactions` | Mencatat transaksi. Wajib header `Idempotency-Key` (maksimum 100 karakter). Body: `{"symbol": "BTC", "type": "BUY", "quantity": "0.5", "price": "60000"}` | `201` |
| `GET /v1/portfolios/{id}/positions` | Daftar posisi: `symbol`, `quantity`, `totalCost` | `200` |

Error:

- `400`: input tidak valid, misalnya desimal lebih dari 18 angka.
- `404`: portfolio tidak ditemukan.
- `409`: konflik tulis masih terjadi setelah 10 percobaan; boleh diulang dengan key yang sama.
- `422`: `SELL` melebihi saldo, atau `Idempotency-Key` dipakai ulang dengan body berbeda.

Kontrak API: [doc/openapi.yaml](doc/openapi.yaml).  
Keputusan desain: [ADR 0001, optimistic locking](doc/adr/0001-optimistic-locking-posisi.md) dan [ADR 0002, idempotency key](doc/adr/0002-idempotency-key-transaksi.md).

## Test

```bash
mvn test   # butuh Docker (Testcontainers)
```

| Kriteria "Selesai jika" di Spec | Test di `PortfolioServiceTest` |
|---|---|
| 1. Dua `BUY` pertama bersamaan menghasilkan satu `position` | `concurrentFirstBuysShareOnePosition` |
| 2. Key sama, berurutan dan bersamaan, tercatat sekali | `sameKeyInSequenceRecordsOnce`, `sameKeyConcurrentlyRecordsOnce` |
| 3. Key sama, body beda ditolak `422` | `sameKeyWithDifferentBodyIsRejected` |
| 4. Desimal ke-19 ditolak | `nineteenthDecimalIsRejected` (HTTP `400`: `PortfolioControllerTest.nineteenthDecimalIs400`) |
| 5. Dua `SELL` yang melebihi saldo, tepat satu berhasil | `onlyOneOfTwoOversizedSellsSucceeds` |

## Zona waktu `created_at`

Migration V1 membuat `portfolio.created_at` dan `portfolio_transaction.created_at` sebagai `TIMESTAMP` (tanpa zona). Nilai lama diperkirakan tertulis sebagai jam dinding Asia/Jakarta (WIB, UTC+7), bukan UTC; perkiraan ini berasal dari perbandingan dengan jam commit, bukan dari konfigurasi zona JVM. Migration [V4](src/main/resources/db/migration/V4__created_at_timestamptz.sql) mengubah kedua kolom ke `TIMESTAMPTZ` dengan `AT TIME ZONE 'Asia/Jakarta'`.

Tampilan sepuluh baris terbaru `portfolio_transaction` di bawah hanya menunjukkan cara `timestamptz` ditampilkan: untuk instan apa pun, `utc_time` selalu 7 jam di belakang `jakarta_time`. Tabel ini bukan bukti bahwa konversi V4 benar.

```text
created_at             |utc_time               |jakarta_time           |
-----------------------+-----------------------+-----------------------+
2026-12-08 14:56:13.766|2026-12-08 07:56:13.766|2026-12-08 14:56:13.766|
2026-12-08 14:56:13.554|2026-12-08 07:56:13.554|2026-12-08 14:56:13.554|
2026-12-08 14:56:13.503|2026-12-08 07:56:13.503|2026-12-08 14:56:13.503|
2026-12-08 14:56:13.373|2026-12-08 07:56:13.373|2026-12-08 14:56:13.373|
2026-12-08 14:56:12.552|2026-12-08 07:56:12.552|2026-12-08 14:56:12.552|
2026-12-08 14:56:12.252|2026-12-08 07:56:12.252|2026-12-08 14:56:12.252|
2026-12-08 14:56:12.110|2026-12-08 07:56:12.110|2026-12-08 14:56:12.110|
2026-12-08 14:56:11.785|2026-12-08 07:56:11.785|2026-12-08 14:56:11.785|
2026-12-08 14:56:11.307|2026-12-08 07:56:11.307|2026-12-08 14:56:11.307|
2026-12-08 14:56:11.252|2026-12-08 07:56:11.252|2026-12-08 14:56:11.252|
```

V4 sudah dijalankan lewat Flyway di DB dev pada 2026-12-09: `flyway_schema_history` berisi V1 sampai V4, jumlah baris tetap (1.669 dan 40.349), dan rentang `created_at` menjadi 07:41:19 sampai 07:56:14 UTC, tepat 7 jam lebih awal dari jam dinding lama. Kolom `created_at` kedua tabel kini bertipe `timestamp with time zone`. Bukti yang dipakai: backup sebelum revert dibandingkan per `id` dengan nilai sesudah V4 (1.669 dari 1.669 dan 40.349 dari 40.349 baris sama persis), dan di sesi `TimeZone = Asia/Jakarta` rentangnya 14:41:19 sampai 14:56:14 +07, sama dengan rentang jam dinding V1 yang tercatat sebelum V4. Batasnya: backup diambil setelah kolom berubah ke `timestamptz` di luar Flyway, jadi bukan salinan jam dinding V1 asli per baris, dan zona Jakarta untuk data V1 tetap perkiraan. Detail di ADR 0003. `ALTER COLUMN ... TYPE` menulis ulang tabel dan menahan kunci `ACCESS EXCLUSIVE`; untuk tabel besar jalankan di luar jam sibuk.

Latar belakang dan batasnya ada di [ADR 0003](doc/adr/0003-price-snapshot.md). Database lain yang menjalankan V1 dengan zona JVM berbeda harus dicek zonanya sebelum V4.

## Load test (2026-12-08)

Semua angka di bawah diukur **sebelum** retry memakai backoff dengan jitter. Efek backoff belum terukur: satu sesi perbandingan hot200 (dua kali sebelum, dua kali sesudah) dibuang karena hasil antar ulangan untuk kode yang sama berbeda jauh.

### Ringkasan

- 100 portfolio: semua threshold lolos pada 50 dan 200 iterasi/s. Pada 500 dan 1000 iterasi/s gagal, tanpa request error.
- Satu baris `position` (contention): pada 200 dan 400 iterasi/s sebagian transaksi ditolak `409` setelah 10 percobaan.
- Query konsistensi posisi terhadap ledger kosong setelah seluruh run: tidak ditemukan lost update.
- Satu laptop, satu kali jalan per level. Ini bukan angka kapasitas.

### Cara menjalankan

```bash
docker compose up -d
# jalankan aplikasi, lalu:
k6 run load-test/portfolio.js
# contention: semua tulisan ke satu baris position
k6 run -e PORTFOLIOS=1 -e SYMBOLS=1 -e RATE=200 load-test/portfolio.js
```

Override: `-e BASE_URL=... -e PORTFOLIOS=100 -e SYMBOLS=5 -e RATE=50 -e DURATION=2m`.

Untuk menghitung retry optimistic lock, jalankan aplikasi dengan `--logging.level.dev.cryptoportfolio=debug` dan hitung baris `Write conflict`. Baris `attempt 10` berarti request berakhir `409`.

Setiap run menambah data. Sebelum membandingkan dua run, reset database dengan `docker compose down -v && docker compose up -d` (menghapus seluruh data lokal).

### Setup pengukuran

- k6 2.4.0, JDK 25.0.1, Spring Boot 3.5.6, PostgreSQL 17 di Docker.
- Aplikasi, k6, dan database di satu mesin (12 thread CPU). Instance aplikasi lain yang idle tidak dimatikan; ia memakai database berbeda.
- Database terpisah `portfolio_load`, tidak di-reset antar run.
- Log SQL Hibernate dimatikan, log `dev.cryptoportfolio` di level debug, pool Hikari default (10), tanpa JVM flag.
- Dua sesi: (warmup 50/s, r50, r200) dan (warmup 100/s, r500, r1000, hot200, hot400), masing-masing dengan JVM baru. Warmup 70 detik, run lain 2 menit.
- Executor `constant-arrival-rate`, maksimum 200 VU. Mix: 60% baca posisi, 25% BUY, 14% SELL, 1% buat portfolio. 4% iterasi (semuanya SELL) mengulang request dengan key yang sama secara berurutan, bukan bersamaan.
- Rate dan threshold adalah asumsi, bukan SLO.

Threshold: p95 `record` < 500 ms, p95 `positions` < 300 ms, error < 1%, checks > 99%, `dropped_iterations` = 0.

### Hasil

Semua run 2 menit. r50 sampai r1000 memakai 100 portfolio dan 5 symbol; hot memakai 1 portfolio dan 1 symbol. Latency dalam ms. Iterasi/s dihitung sebagai iterasi selesai dibagi 120 detik.

| Run | Target /s | Selesai | Dropped | Iterasi/s | p95 `positions` | p95 `record` | p50 / p99 semua | Error | Retry | Hasil |
|---|---|---|---|---|---|---|---|---|---|---|
| r50 | 50 | 6.001 | 0 | 50 | 7 | 15 | 6 / 17 | 0% | 1 | lolos |
| r200 | 200 | 24.001 | 0 | 200 | 6 | 15 | 5 / 16 | 0% | 0 | lolos |
| r500 | 500 | 59.380 | 621 | 495 | **391** | 317 | 23 / 599 | 0% | 78 | gagal |
| r1000 | 1000 | 65.227 | 54.774 | 544 | **690** | **601** | 341 / 866 | 0% | 104 | gagal |
| hot200 | 200 | 23.856 | 145 | 199 | **495** | **1680** | 10 / 2300 | **1,08%** (270) | 10.360 | gagal |
| hot400 | 400 | 25.240 | 22.761 | 210 | **870** | **3450** | 577 / 3700 | **3,71%** (972) | 33.688 | gagal |

Angka tebal melewati threshold; `dropped_iterations` > 0 juga menggagalkan run. Persentase error dihitung terhadap semua request, termasuk baca, sehingga porsi tulisan yang gagal lebih besar. Jumlah baris `attempt 10` (1.242) sama dengan jumlah request gagal di hot200 dan hot400.

CPU, satu sampel di tengah tiap run (core dari 12):

| Run | Host | Aplikasi | PostgreSQL | k6 |
|---|---|---|---|---|
| r200 | 30% | 0,5 | 0,2 | 0,2 |
| r500 | 85% | 1,7 | 1,5 | 0,6 |
| r1000 | 92% | 1,7 | 1,6 | 0,8 |
| hot200 | 49% | 0,5 | 0,2 | 0,3 |
| hot400 | 83% | 1,7 | 1,5 | 0,3 |

### Cek konsistensi data

Dijalankan setelah seluruh run (147.747 transaksi, 5.504 posisi). Hasilnya 0 baris.

```sql
SELECT p.portfolio_id, p.symbol, p.quantity,
       SUM(CASE WHEN t.type = 'BUY' THEN t.quantity ELSE -t.quantity END) AS ledger
FROM position p
JOIN portfolio_transaction t
  ON t.portfolio_id = p.portfolio_id AND t.symbol = p.symbol
GROUP BY p.id
HAVING p.quantity <> SUM(CASE WHEN t.type = 'BUY' THEN t.quantity ELSE -t.quantity END);
```

Query ini memeriksa `quantity`, bukan `total_cost`.

### Temuan

Terukur:

- Optimistic locking tanpa backoff tidak cukup untuk satu baris yang ditulis terus-menerus: throughput berhenti di sekitar 200 iterasi/s dan sebagian request mendapat `409`.
- Dengan 100 portfolio, konflik jarang (paling banyak 104 per run) dan tidak ada `409`.
- Pada r500 dan r1000, aplikasi, PostgreSQL, dan k6 bersama memakai sekitar 4 core, sedangkan host 85-92%. Sekitar 6-7 core sisanya **tidak teridentifikasi**.

Hipotesis (belum terbukti):

- Batas di sekitar 500 iterasi/s berasal dari CPU mesin test (kandidat: overhead VM Docker, proses lain).
- Connection pool ikut berkontribusi.

Variasi antar sesi besar:

- Satu sesi lain pada hari yang sama dibuang: bahkan 50 iterasi/s gagal (p95 beberapa detik) dengan CPU host tinggi. Penyebabnya tidak diketahui.
- Run 45 detik sebelumnya pada r500 menghasilkan sekitar 400 iterasi/s dan p95 sekitar 900 ms, jauh dari tabel di atas.

### Belum diukur

Metrik pool Hikari, query time, GC, pemakai CPU di luar tiga proses di atas, dan soak test.

### Langkah berikutnya

1. Ulangi perbandingan hot200 sebelum dan sesudah backoff di mesin yang idle.
2. Catat `hikaricp.connections.pending` di 500 iterasi/s.
3. Jalankan load generator di mesin terpisah sebelum menyebut angka kapasitas.
