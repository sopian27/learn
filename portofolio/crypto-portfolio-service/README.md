# crypto-portfolio-service

Service REST untuk mencatat transaksi `BUY`/`SELL` aset kripto per portfolio dan membaca posisinya (jumlah dan total biaya per simbol). Fokusnya menjaga posisi tetap benar saat banyak request datang bersamaan: optimistic locking dengan retry (backoff dengan jitter), dan header `Idempotency-Key` supaya request yang diulang hanya tercatat sekali. Stack: Java 25, Spring Boot, PostgreSQL, Flyway.

## Endpoint

| Method dan path | Fungsi | Sukses |
|---|---|---|
| `POST /v1/portfolios` | Membuat portfolio. Body: `{"name": "utama"}` | `201` |
| `POST /v1/portfolios/{id}/transactions` | Mencatat transaksi. Wajib header `Idempotency-Key` (maksimum 100 karakter). Body: `{"symbol": "BTC", "type": "BUY", "quantity": "0.5", "price": "60000"}` | `201` |
| `GET /v1/portfolios/{id}/positions` | Daftar posisi: `symbol`, `quantity`, `totalCost` | `200` |
| `GET /v1/portfolios/{id}/valuation` | Nilai portfolio dari harga terakhir (`price_snapshot`, lewat cache Redis): `vsCurrency`, `totalValue`, `priceAsOf` (yang paling lama di antara posisi berharga, null jika tidak ada), `priceStatus` (status terburuk di antara posisi; `FRESH` jika portfolio kosong), `complete`, dan per posisi `price`, `priceAsOf`, `value`, `status` (`FRESH`, `STALE` lebih dari 5 menit, `UNAVAILABLE` tanpa snapshot, `price`/`value` null, bukan 0). `totalValue` hanya menjumlah posisi berharga dan `null` jika ada posisi tetapi tidak satu pun berharga (`"0"` hanya untuk portfolio tanpa posisi); `complete=false` jika ada yang `UNAVAILABLE`. Semua harga kosong tetap `200` (alasan di ADR 0003). Angka desimal ditulis tanpa nol di belakang dan tanpa notasi ilmiah (`100`, bukan `1E+2`). Nilai cache Redis yang rusak dianggap miss: kunci dihapus, harga dibaca dari database. Simbol dicocokkan persis, jadi `btc` tidak cocok dengan `BTC` | `200` |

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

## Load test endpoint baca (2026-12-09)

Endpoint yang diukur: `GET /v1/portfolios/{id}/valuation` dan `GET /v1/portfolios/{id}/report/history`. Semua run hanya membaca, tidak ada data yang berubah.

### Ringkasan

- Valuation lolos threshold pada 50 dan 200 iterasi/s (p95 sekitar 22 ms). Pada 500 dan 1000 iterasi/s gagal, tanpa request error.
- History dengan 1.000 transaksi per portfolio lolos pada 50 iterasi/s (p95 34 ms), gagal pada 200 dan 500.
- History dengan 20.000 transaksi per portfolio gagal threshold p95 300 ms bahkan pada 5 dan 20 iterasi/s. Pada 50 iterasi/s p95 7,2 detik; pada 100 iterasi/s pool koneksi Hikari habis dan satu request gagal.
- Satu mesin, satu kali jalan per level, 60 detik per run. Ini bukan angka kapasitas.

### Cara menjalankan

```bash
docker compose up -d
# database kosong setelah Flyway, lalu isi data:
psql -U portfolio -d portfolio_read -f load-test/seed-read.sql
# jalankan aplikasi (JDK 25) di port 8082 ke database portfolio_read, lalu:
k6 run -e ENDPOINT=valuation   -e RATE=200 load-test/read.js
k6 run -e ENDPOINT=history     -e RATE=50  load-test/read.js
k6 run -e ENDPOINT=history_deep -e RATE=20 load-test/read.js
```

Override: `-e BASE_URL=... -e LIMIT=100 -e DURATION=2m`. Hasil mentah ada di `results/` (`<nama>.json`, `<nama>.txt`) dan urutan run ada di `results/ladder.sh`.

### Setup pengukuran

- k6 2.4.0, JDK 25.0.1, Spring Boot 3.5.6, PostgreSQL 17 dan Redis di Docker. Aplikasi, k6, dan database di satu mesin.
- Database terpisah `portfolio_read`: 100 portfolio, posisi BTC dan ETH, dan 290.000 transaksi. Portfolio 1-90 punya 1.000 transaksi, portfolio 91-100 punya 20.000 transaksi. Dua baris `price_snapshot` (BTC 60000, ETH 3000, usd).
- Valuation memakai portfolio 1-100, `history` memakai portfolio 1-90, `history_deep` memakai portfolio 91-100. `limit` = 100 (default).
- Executor `constant-arrival-rate`, maksimum 200 VU, 60 detik per run. Tiga warmup (valuation 100/s, history 100/s, history_deep 20/s, masing-masing 40 detik) dijalankan dulu dan dibuang. Pool Hikari default (10), tanpa JVM flag.
- Threshold: p95 `http_req_duration` < 300 ms, error < 1%, checks > 99%, `dropped_iterations` = 0. Rate dan threshold adalah asumsi, bukan SLO.
- Poller harga memanggil CoinGecko dan tidak bisa dimatikan lewat properti, jadi baris harga asli bisa saja masuk ke `price_snapshot` selama test. Tidak dicek.

### Hasil

Latency dalam ms. "Selesai" adalah iterasi yang selesai; iterasi/s = selesai dibagi 60 detik (sedikit terlalu tinggi untuk run yang melewati 60 detik, misalnya d100). Semua run punya 0 request gagal kecuali d100.

Valuation:

| Run | Target /s | Selesai | Dropped | Iterasi/s | avg | p50 | p90 | p95 | p99 | max | Hasil |
|---|---|---|---|---|---|---|---|---|---|---|---|
| v50 | 50 | 3.001 | 0 | 50 | 11,3 | 8,0 | 17,9 | 22,1 | 68,9 | 157 | lolos |
| v200 | 200 | 12.001 | 0 | 200 | 9,6 | 6,4 | 15,5 | 23,1 | 66,7 | 261 | lolos |
| v500 | 500 | 29.240 | 761 | 487 | 68,6 | 14,2 | 231 | **341** | 646 | 1.924 | gagal |
| v1000 | 1000 | 42.842 | 17.160 | 714 | 267 | 238 | 459 | **554** | 761 | 1.824 | gagal |

History, 1.000 transaksi per portfolio:

| Run | Target /s | Selesai | Dropped | Iterasi/s | avg | p50 | p90 | p95 | p99 | max | Hasil |
|---|---|---|---|---|---|---|---|---|---|---|---|
| h50 | 50 | 3.000 | 0 | 50 | 13,1 | 9,2 | 24,3 | 33,6 | 61,1 | 180 | lolos |
| h200 | 200 | 11.689 | 311 | 195 | 114 | 18,0 | 350 | **604** | 1.297 | 3.342 | gagal |
| h500 | 500 | 19.720 | 10.282 | 329 | 587 | 413 | 1.203 | **1.663** | 3.033 | 6.967 | gagal |

History, 20.000 transaksi per portfolio (`history_deep`):

| Run | Target /s | Selesai | Dropped | Iterasi/s | avg | p50 | p90 | p95 | p99 | max | Error | Hasil |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| d5 | 5 | 300 | 0 | 5 | 255 | 197 | 464 | **663** | 1.329 | 1.501 | 0% | gagal |
| d20 | 20 | 1.201 | 0 | 20 | 152 | 111 | 300 | **372** | 476 | 739 | 0% | gagal |
| d50 | 50 | 2.758 | 243 | 46 | 2.387 | 1.706 | 5.268 | **7.194** | 11.412 | 16.894 | 0% | gagal |
| d100 | 100 | 2.412 | 3.588 | 40 | 4.946 | 3.486 | 9.491 | **11.865** | 17.296 | 32.884 | 0,04% (1) | gagal |

Angka tebal melewati threshold p95; `dropped_iterations` > 0 juga menggagalkan run. Satu-satunya request gagal (d100) adalah `SQLTransientConnectionException: HikariPool-1 - Connection is not available, request timed out after 30008ms (total=10, active=10, idle=0, waiting=188)` di log aplikasi.

CPU, memori, dan metrik pool tidak diukur pada run mana pun.

### Temuan

Terukur:

- Valuation: aman sampai 200 iterasi/s (p95 23 ms), gagal threshold pada 500. Throughput yang selesai tertahan di sekitar 490-710 iterasi/s.
- History: biaya per request bergantung pada kedalaman riwayat portfolio. Dengan 1.000 transaksi lolos pada 50/s, dengan 20.000 transaksi p95 sudah 372-663 ms pada 5-20/s. Ini sesuai desain query: window function menghitung seluruh riwayat portfolio dan `LIMIT` ada di luar CTE, jadi `limit` kecil tidak mengurangi kerja database.
- Pada 100 iterasi/s history dalam, pool Hikari (10 koneksi) penuh dengan 188 request menunggu, dan satu request timeout setelah 30 detik. Request lain tidak gagal tetapi lambat (p50 3,5 detik).
- d5 (5/s) lebih lambat daripada warmup 20/s (p50 197 ms lawan 50 ms) dan d20 (p50 111 ms). Pola ini tidak masuk akal bila latency hanya fungsi beban. Penyebabnya tidak diketahui.

Hipotesis (belum terbukti):

- d5 lambat karena cache buffer PostgreSQL dingin untuk portfolio 91-100 setelah run h500, atau karena gangguan dari poller dan GC. Perlu diulang dengan urutan run berbeda.
- Kegagalan v500 dan v1000 berasal dari batas CPU mesin test (pada test tulis sebelumnya batasnya juga sekitar 500 iterasi/s di mesin ini), bukan dari endpoint. Tanpa pengukuran CPU per proses ini tidak bisa dipastikan.

### EXPLAIN (ANALYZE, BUFFERS) query history

Query dijalankan lewat `psql` pada database `portfolio_read` (290.000 transaksi, PostgreSQL 17, `shared_buffers` 128 MB, `work_mem` 4 MB), saat database idle dan tanpa k6. Dua kali per kombinasi; angka di tabel adalah run kedua, dan run pertama selisihnya kurang dari 5 ms. Query dan parameter ada di `results/explain/q.sql`, output mentah di `results/explain/`.

| Portfolio | Baris | `limit` | Planning (ms) | Execution (ms) | Buffer hit |
|---|---|---|---|---|---|
| 1 (dangkal) | 1.000 | 50 | 1,0 | 2,6 | 32 |
| 95 (dalam) | 20.000 | 50 | 1,1 | 49,2 | 358 |
| 95 (dalam) | 20.000 | 1000 | 1,0 | 52,6 | 358 |

Rencana pada portfolio dalam: Bitmap Index Scan pada `idx_transaction_portfolio_created_at` (hanya kolom `portfolio_id` yang terpakai), Bitmap Heap Scan 20.000 baris, Sort `symbol, created_at, id` (quicksort 1,8 MB di memori, sekitar 22 ms), WindowAgg 20.000 baris (sekitar 20 ms), lalu Sort top-N dan Limit. Tidak ada spill ke disk, semua buffer `hit` (tidak ada `read`).

Yang ditunjukkan data ini:

- `limit` 50 dan 1000 sama biayanya (49 lawan 53 ms, selisih mendekati derau). Ini membuktikan klaim sebelumnya bahwa biaya mengikuti kedalaman riwayat, bukan `limit`.
- Biaya naik sekitar 19 kali (2,6 ke 49 ms) untuk 20 kali lipat baris, jadi kira-kira linier terhadap jumlah baris portfolio.
- Sort `symbol, created_at, id` dan WindowAgg bersama-sama makan sebagian besar waktu. Index yang ada tidak membantu urutan itu karena window mempartisi per `symbol`, sedangkan index berurutan `(portfolio_id, created_at DESC)`.

Yang tidak dijelaskan data ini:

- Waktu eksekusi 49 ms di database idle jauh di bawah p50 k6 pada d5 (197 ms) dan d20 (111 ms). Sekitar 60-150 ms berada di luar query: antrean pool, serialisasi, jaringan Docker, atau panas dingin cache. Jadi rencana query tidak menjelaskan anomali d5. Belum ada pengukuran yang memisahkan komponen itu.
- Bila satu koneksi menjalankan query 49 ms, batas teoretis per koneksi sekitar 20 query/s, dan sekitar 200/s untuk 10 koneksi bila CPU cukup. Throughput terukur di d50 hanya 46/s, jadi database dan aplikasi berebut CPU dengan k6 di mesin yang sama atau ada hambatan lain. Ini hipotesis, belum diukur.
- Memangkas riwayat yang dihitung belum dicoba. Index baru sudah dicoba (bagian berikut) tetapi belum dimigrasi.

### Eksperimen index `(portfolio_id, symbol, created_at, id)`

Index dibuat manual di `portfolio_read` (bukan migrasi), `ANALYZE`, query yang sama dari `q.sql`, lalu index dihapus lagi. Mesin sedang dipakai hal lain, jadi waktu antar-run bergeser; baca sebagai arah, bukan angka final. Output mentah: `results/explain/idx_*.txt` dan `idxforced_*.txt`.

| Kondisi (portfolio 95, 20.000 baris, `limit` 50) | Execution (ms) | Rencana |
|---|---|---|
| Index lama saja, run ulang di sesi ini (2 run) | 43,5 dan 51,7 | Bitmap Scan, Sort, WindowAgg |
| Index baru, pilihan planner (2 run) | 85,1 dan 143,8 | Bitmap Index Scan pada index baru, Sort tetap ada |
| Index baru, `enable_bitmapscan=off` dan `enable_seqscan=off` (2 run) | 24,4 dan 25,2 | Index Scan berurutan, tanpa Sort sebelum WindowAgg |

- Dengan index baru planner tidak memilih jalur tanpa Sort: ia tetap memilih Bitmap Scan lalu Sort. Waktu 85-144 ms jauh di atas baseline, tetapi run itu berlangsung saat mesin terlihat lebih sibuk (run `limit` 1000 pada index sama: 97 dan 74 ms), jadi selisihnya tidak bisa dianggap efek index.
- Bila jalur Index Scan dipaksa, Sort sebelum WindowAgg hilang dan waktu turun sekitar setengahnya (24-25 ms lawan 44-52 ms). Sisa biayanya WindowAgg 20.000 baris (sekitar 20 ms) dan top-N sort, jadi biaya tetap linier terhadap kedalaman riwayat.
- Baseline pembanding diukur ulang di sesi ini dengan dua run saja dan outputnya tidak disimpan sebagai file. `limit` 50 portfolio 1 (dangkal) tidak berubah (2,4 dan 2,4 ms).
- Kesimpulan sementara: index berpotensi memangkas sekitar 50% untuk portfolio dalam, tetapi planner belum mau memakainya dengan biaya dan statistik saat ini. Belum ada keputusan menambah migrasi: perlu ulangan lebih banyak di mesin idle, dan biaya tulis index tambahan pada tabel yang menerima insert belum diukur.

### Belum diukur

CPU dan memori per proses, metrik pool Hikari selama run, EXPLAIN saat database dibebani, hit rate Redis, jalur symbol tanpa snapshot (tanpa negative cache, tiap request ke database), efek poller CoinGecko, ulangan per level, run 2 menit, dan soak test.

### Langkah berikutnya

1. Ulangi d5 dan d20 dengan urutan run berbeda dan database baru dipanaskan, untuk memeriksa anomali d5.
2. Ukur `EXPLAIN` saat database sedang dibebani (bukan idle), misalnya dengan `auto_explain`, untuk membandingkan dengan angka idle di bawah.
3. Catat `hikaricp.connections.pending` dan CPU per proses di v500 dan d50.
4. Jalankan k6 di mesin terpisah sebelum menyebut angka kapasitas.
5. Keputusan yang belum diambil: `results/` berisi output mentah dan belum di-commit atau di-gitignore.
