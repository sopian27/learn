# Slow endpoint clinic

Latihan mendiagnosis query lambat di PostgreSQL dengan `EXPLAIN (ANALYZE, BUFFERS)`. Tiga kasus pada 1 juta baris `orders`: query 10 order terbaru per user (28 ms ke 0,3 ms dengan satu composite index), N+1 (98 statement ke 1), dan laporan bulanan dengan `SUM() OVER` dan `RANK()`.

## Isi

- [Menjalankan](#menjalankan)
- [Query](#query)
- [Hasil](#hasil)
- [Diagnosis](#diagnosis)
- [Perbaikan](#perbaikan)
- [Biaya index](#biaya-index)
- [N+1](#n1)
- [Laporan bulanan per kategori](#laporan-bulanan-per-kategori)
- [Mengulang pengukuran index](#mengulang-pengukuran-index)
- [Batasan](#batasan)

## Menjalankan

Butuh JDK 25, Maven, dan Docker.

```bash
docker compose up -d --wait
mvn spring-boot:run
docker compose exec postgres psql -U clinic -d clinic
```

Migrasi Flyway ada di [src/main/resources/db/migration](src/main/resources/db/migration).

## Query

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT o.id, u.name AS user_name, o.total, o.created_at
FROM orders o
JOIN users u ON o.user_id = u.id
WHERE o.user_id = 1
ORDER BY o.created_at DESC
LIMIT 10;
```

### Pemakai query: `GET /users/{userId}/orders`

Endpoint ini memanggil `findLatestByUserId` di [OrdersRepository.java](src/main/java/dev/clinic/repository/OrdersRepository.java). SQL di log Hibernate (`org.hibernate.SQL`), satu statement per request:

```sql
select o1_0.id,u1_0.name,o1_0.total,o1_0.created_at
from orders o1_0
join users u1_0 on o1_0.user_id=u1_0.id
where o1_0.user_id=?
order by o1_0.created_at desc
fetch first 10 rows only
```

Plan di bawah diukur dari SQL tulisan tangan di atas. Join, filter, urutan, dan limit keduanya sama. SQL Hibernate sudah dicek lewat `PREPARE` dan `EXPLAIN (ANALYZE, BUFFERS)`, baik custom plan maupun generic plan: node-nya sama dengan plan after dan Buffers 16. Tanpa index, SQL Hibernate juga menghasilkan `Parallel Seq Scan` dan `Sort`.

## Hasil

| Metrik | Before | After |
|---|---|---|
| Akses `orders` | Parallel Seq Scan | Index Scan `idx_orders_user_created` |
| Node Sort | ada (top-N heapsort) | tidak ada |
| Baris `orders` yang keluar dari scan | 500 | 10 |
| Baris dibuang filter | sekitar 1 juta | tidak ada |
| Buffers (hit + read) | 7.356 | 16 |
| Execution Time | 28,134 ms | 0,307 ms |

Satu kali eksekusi per kondisi. Before seluruhnya dari shared buffers, after masih membaca 3 blok dari luar buffer. Karena waktu bergantung pada cache, angka yang lebih stabil untuk dibandingkan adalah Buffers.

## Diagnosis

1. Node yang mahal adalah `Parallel Seq Scan on orders`: seluruh tabel dibaca.
2. `Rows Removed by Filter: 333167` adalah angka per loop, dan `loops=3` (2 worker + 1 leader). Total sekitar 1 juta baris dibuang demi 500 baris.
3. Ke-500 baris itu lalu diurutkan (`Sort`) hanya untuk mengambil 10 teratas.

<details>
<summary>Plan before</summary>

```text
Limit  (cost=13635.17..13635.19 rows=10 width=27) (actual time=25.263..28.040 rows=10 loops=1)
  Buffers: shared hit=7356
  ->  Sort  (cost=13635.17..13636.41 rows=498 width=27) (actual time=25.261..28.036 rows=10 loops=1)
        Sort Key: o.created_at DESC
        Sort Method: top-N heapsort  Memory: 26kB
        Buffers: shared hit=7356
        ->  Nested Loop  (cost=1000.28..13624.41 rows=498 width=27) (actual time=0.413..27.798 rows=500 loops=1)
              Buffers: shared hit=7356
              ->  Index Scan using users_pkey on users u  (cost=0.28..8.29 rows=1 width=13) (actual time=0.020..0.024 rows=1 loops=1)
                    Index Cond: (id = 1)
                    Buffers: shared hit=3
              ->  Gather  (cost=1000.00..13611.13 rows=498 width=22) (actual time=0.390..27.665 rows=500 loops=1)
                    Workers Planned: 2
                    Workers Launched: 2
                    Buffers: shared hit=7353
                    ->  Parallel Seq Scan on orders o  (cost=0.00..12561.33 rows=208 width=22) (actual time=0.105..19.977 rows=167 loops=3)
                          Filter: (user_id = 1)
                          Rows Removed by Filter: 333167
                          Buffers: shared hit=7353
Planning:
  Buffers: shared hit=12
Planning Time: 0.298 ms
Execution Time: 28.134 ms
```

</details>

## Perbaikan

Index ditambahkan lewat [V3__idx_orders_user_created.sql](src/main/resources/db/migration/V3__idx_orders_user_created.sql):

```sql
CREATE INDEX idx_orders_user_created ON orders (user_id, created_at DESC);
```

<details>
<summary>Plan after</summary>

```text
Limit  (cost=0.70..40.04 rows=10 width=27) (actual time=0.110..0.129 rows=10 loops=1)
  Buffers: shared hit=13 read=3
  ->  Nested Loop  (cost=0.70..1955.63 rows=497 width=27) (actual time=0.109..0.126 rows=10 loops=1)
        Buffers: shared hit=13 read=3
        ->  Index Scan using idx_orders_user_created on orders o  (cost=0.42..1941.12 rows=497 width=22) (actual time=0.074..0.085 rows=10 loops=1)
              Index Cond: (user_id = 1)
              Buffers: shared hit=10 read=3
        ->  Materialize  (cost=0.28..8.30 rows=1 width=13) (actual time=0.003..0.003 rows=1 loops=10)
              Buffers: shared hit=3
              ->  Index Scan using users_pkey on users u  (cost=0.28..8.29 rows=1 width=13) (actual time=0.024..0.026 rows=1 loops=1)
                    Index Cond: (id = 1)
                    Buffers: shared hit=3
Planning:
  Buffers: shared hit=16 read=1
Planning Time: 0.876 ms
Execution Time: 0.307 ms
```

</details>

### Kenapa urutan kolomnya `user_id` dulu, baru `created_at`

- `user_id` dipakai dengan equality (`= 1`). Di B-tree, semua entry milik satu user jadi satu rentang yang bersebelahan.
- `created_at` dipakai untuk `ORDER BY`. Di dalam rentang satu user, entry sudah terurut menurut `created_at`.
- Kalau dibalik, `(created_at, user_id)`, index terurut menurut waktu untuk semua user. Postgres harus menelusuri entry user lain sampai menemukan 10 milik user ini.
- `DESC` mengikuti arah query. Untuk query ini, index `ASC` juga bisa dipakai lewat backward scan, jadi yang menentukan adalah urutan kolom.

### Kenapa Sort hilang

Index sudah mengembalikan baris user tersebut dalam urutan `created_at DESC`, jadi tidak ada yang perlu diurutkan. `Limit` bisa berhenti setelah 10 baris. Sebelumnya semua 500 baris harus dikumpulkan dan diurutkan dulu.

## Biaya index

**Disk:** 30 MB (31.563.776 byte). Sebagai pembanding, data tabel `orders` 57 MB dan `orders_pkey` 21 MB.

```sql
SELECT pg_size_pretty(pg_relation_size('idx_orders_user_created'));
```

**Write:** insert 100.000 baris ke salinan `orders` (1 juta baris), dengan dan tanpa index.

Cara mengulang: jalankan blok ini di `psql`. Semua pekerjaan terjadi di schema `bench_tmp`, tabel `orders` asli hanya dibaca. `DROP SCHEMA` di baris terakhir menghapus schema itu beserta isinya.

<details>
<summary>SQL benchmark write</summary>

```sql
CREATE SCHEMA bench_tmp;
CREATE TABLE bench_tmp.pk_only (LIKE public.orders);
CREATE TABLE bench_tmp.with_idx (LIKE public.orders);
ALTER TABLE bench_tmp.pk_only ADD PRIMARY KEY (id);
ALTER TABLE bench_tmp.with_idx ADD PRIMARY KEY (id);
INSERT INTO bench_tmp.pk_only SELECT * FROM public.orders;
INSERT INTO bench_tmp.with_idx SELECT * FROM public.orders;
CREATE INDEX ON bench_tmp.with_idx (user_id, created_at DESC);
CHECKPOINT;

\timing on
-- 5 putaran, bergantian: pk_only lalu with_idx
INSERT INTO bench_tmp.pk_only SELECT id + 1000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.with_idx SELECT id + 1000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.pk_only SELECT id + 2000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.with_idx SELECT id + 2000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.pk_only SELECT id + 3000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.with_idx SELECT id + 3000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.pk_only SELECT id + 4000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.with_idx SELECT id + 4000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.pk_only SELECT id + 5000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
INSERT INTO bench_tmp.with_idx SELECT id + 5000000, user_id, total, category_id, created_at FROM public.orders WHERE id <= 100000;
\timing off

DROP SCHEMA bench_tmp CASCADE;
```

</details>

Ambil median dari 5 baris `Time:` untuk tiap tabel. `id` digeser per putaran supaya primary key tidak bentrok. Tiap tabel salinan bertambah 100.000 baris per putaran.

Hasil blok di atas, dijalankan 3 kali:

| Run | primary key saja (median) | primary key + `(user_id, created_at DESC)` (median) | Rasio |
|---|---|---|---|
| 1 | 226 ms | 638 ms | 2,8 |
| 2 | 470 ms | 1193 ms | 2,5 |
| 3 | 221 ms | 702 ms | 3,2 |

Waktu absolut bisa berbeda dua kali lipat antar run. Yang konsisten: di pengukuran ini bulk insert dengan index butuh 2,5 sampai 3,2 kali lebih lama. Salinan dibuat tanpa foreign key, jadi rasio pada tabel asli kemungkinan lebih kecil. Insert satu baris per transaksi belum diukur.

## N+1

Dua endpoint mengembalikan 100 order terbaru dari semua user. Isi respons keduanya sama persis.

`/listnplus1` sengaja dipertahankan sebagai pembanding untuk latihan ini, bukan untuk production. Pakai pola `/list`.

| | `GET /listnplus1` | `GET /list` |
|---|---|---|
| Cara | ambil 100 order, lalu `usersRepository.findById` per order, dalam `@Transactional(readOnly = true)` | satu query JOIN dengan proyeksi DTO |
| Statement SQL per request | 98 | 1 |
| Waktu respons (median 5 request) | 210 ms | 126 ms |

Waktu diukur dengan `curl` di mesin lokal setelah satu request pemanasan, dengan logging SQL `debug` aktif. Logging itu memperlambat kedua endpoint, dan `/listnplus1` lebih terkena karena menulis 98 baris log, jadi selisih 210 vs 126 ms kemungkinan melebih-lebihkan efek N+1. Belum diukur ulang dengan logging `info`. Rentangnya 173 sampai 262 ms untuk `/listnplus1` dan 122 sampai 144 ms untuk `/list`.

98 adalah 1 query order ditambah 97 query user, satu per user unik. Dalam satu transaksi, `findById` untuk user yang sudah dimuat dijawab dari persistence context tanpa SQL.

Transaksi hanya menghilangkan query untuk user yang berulang, bukan N+1-nya: jumlah query tetap tumbuh mengikuti jumlah user unik.

| Varian `listNplus1` | Statement | Median |
|---|---|---|
| tanpa `@Transactional` (tiap `findById` sesi sendiri) | 101 | 337 ms |
| dengan `@Transactional(readOnly = true)` | 98 | 210 ms |

Kedua varian diukur pada waktu berbeda, jadi selisih milidetiknya jangan dianggap seluruhnya akibat 3 query yang hilang.

Mengulang: jalankan aplikasi (port 8080), panggil tiap endpoint, lalu hitung baris `org.hibernate.SQL` di log untuk satu request.

```bash
curl -s -o /dev/null -w '%{time_total}\n' http://localhost:8080/listnplus1
curl -s -o /dev/null -w '%{time_total}\n' http://localhost:8080/list
```

## Laporan bulanan per kategori

`GET /reports/monthly-by-category`: omzet per bulan per kategori, dengan `SUM() OVER` untuk total per kategori dan `RANK() OVER` untuk peringkat kategori dalam bulan yang sama. Seluruh agregasi ada di SQL, dalam satu query (`monthlyCategoryReport` di [OrdersRepository.java](src/main/java/dev/clinic/repository/OrdersRepository.java); di kode alias kolom hasil memakai camelCase berkutip agar cocok dengan getter projection, jadi `rank_category` di bawah adalah `"rankCategory"` di repo dan `ORDER BY bulan, "rankCategory"`):

```sql
WITH monthly_category AS (
    SELECT
        DATE_TRUNC('month', o.created_at) AS bulan,
        o.category_id,
        c.name AS category_name,
        COUNT(*) AS jumlah_order,
        SUM(o.total) AS omzet,
        SUM(SUM(o.total)) OVER (PARTITION BY o.category_id) AS total_per_category
    FROM orders o
    JOIN categories c ON o.category_id = c.id
    GROUP BY DATE_TRUNC('month', o.created_at), o.category_id, c.name
)
SELECT
    bulan, category_id, category_name, jumlah_order, omzet, total_per_category,
    RANK() OVER (PARTITION BY bulan ORDER BY omzet DESC) AS rank_category
FROM monthly_category
ORDER BY bulan, rank_category;
```

Hasilnya 60 baris: 5 kategori leaf dikali 12 bulan. Query dijalankan dengan `EXPLAIN (ANALYZE, BUFFERS)` tanpa `SETTINGS` dan tanpa optimasi apa pun, jadi nilai `jit` dan `work_mem` run ini tidak tercatat di plan (seri bergantian di bawah memakai `SETTINGS`). Tabel dan plan di bawah berasal dari satu run yang dicatat (890 ms). Run lain di sesi yang sama berkisar 826 sampai 950 ms.

| Metrik | Nilai (run yang dicatat) |
|---|---|
| Akses `orders` | Parallel Seq Scan, 1 juta baris |
| Execution Time | 890 ms |
| Temp file | ada (`temp read=6195 written=6217`, sort `external merge` di worker) |
| JIT total | 897 ms |

<details>
<summary>Plan</summary>

```text
Incremental Sort  (cost=496613.27..590148.62 rows=1000000 width=124) (actual time=864.738..867.975 rows=60 loops=1)
  Sort Key: monthly_category.bulan, (rank() OVER (?))
  Presorted Key: monthly_category.bulan
  Full-sort Groups: 2  Sort Method: quicksort  Average Memory: 27kB  Peak Memory: 27kB
  Buffers: shared hit=7448, temp read=7397 written=7423
  ->  WindowAgg  (cost=496206.08..516206.06 rows=1000000 width=124) (actual time=864.687..867.936 rows=60 loops=1)
        Buffers: shared hit=7445, temp read=7397 written=7423
        ->  Sort  (cost=496206.06..498706.06 rows=1000000 width=116) (actual time=864.674..867.895 rows=60 loops=1)
              Sort Key: monthly_category.bulan, monthly_category.omzet DESC
              Sort Method: quicksort  Memory: 29kB
              Buffers: shared hit=7445, temp read=7397 written=7423
              ->  Subquery Scan on monthly_category  (cost=111128.85..273495.22 rows=1000000 width=116) (actual time=861.446..867.844 rows=60 loops=1)
                    Buffers: shared hit=7442, temp read=7397 written=7423
                    ->  WindowAgg  (cost=111128.85..273495.22 rows=1000000 width=116) (actual time=861.442..867.835 rows=60 loops=1)
                          Buffers: shared hit=7442, temp read=7397 written=7423
                          ->  Finalize GroupAggregate  (cost=71162.50..255995.22 rows=1000000 width=84) (actual time=859.849..867.749 rows=60 loops=1)
                                Group Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                Buffers: shared hit=7442, temp read=7397 written=7423
                                ->  Gather Merge  (cost=71162.50..228495.21 rows=833334 width=84) (actual time=859.680..867.583 rows=180 loops=1)
                                      Workers Planned: 2
                                      Workers Launched: 2
                                      Buffers: shared hit=7442, temp read=7397 written=7423
                                      ->  Partial GroupAggregate  (cost=70162.48..131307.76 rows=416667 width=84) (actual time=487.859..658.294 rows=60 loops=3)
                                            Group Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                            Buffers: shared hit=7442, temp read=7397 written=7423
                                            ->  Incremental Sort  (cost=70162.48..119849.42 rows=416667 width=50) (actual time=484.546..618.743 rows=333333 loops=3)
                                                  Sort Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                                  Presorted Key: o.category_id
                                                  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                  Pre-sorted Groups: 5  Sort Method: quicksort  Average Memory: 438kB  Peak Memory: 438kB
                                                  Buffers: shared hit=7442, temp read=7397 written=7423
                                                  Worker 0:  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                    Pre-sorted Groups: 5  Sort Method: external merge  Average Disk: 7728kB  Peak Disk: 7728kB
                                                  Worker 1:  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                    Pre-sorted Groups: 5  Sort Method: external merge  Average Disk: 9624kB  Peak Disk: 9624kB
                                                  ->  Merge Join  (cost=59042.85..66340.53 rows=416667 width=50) (actual time=393.072..488.010 rows=333333 loops=3)
                                                        Merge Cond: (o.category_id = c.id)
                                                        Buffers: shared hit=7356, temp read=3513 written=3527
                                                        ->  Sort  (cost=58959.48..60001.15 rows=416667 width=18) (actual time=392.980..429.734 rows=333333 loops=3)
                                                              Sort Key: o.category_id
                                                              Sort Method: quicksort  Memory: 841kB
                                                              Buffers: shared hit=7353, temp read=3513 written=3527
                                                              Worker 0:  Sort Method: external merge  Disk: 12528kB
                                                              Worker 1:  Sort Method: external merge  Disk: 15576kB
                                                              ->  Parallel Seq Scan on orders o  (cost=0.00..11519.67 rows=416667 width=18) (actual time=297.395..324.203 rows=333333 loops=3)
                                                                    Buffers: shared hit=7353
                                                        ->  Sort  (cost=83.37..86.37 rows=1200 width=36) (actual time=0.040..0.043 rows=9 loops=3)
                                                              Sort Key: c.id
                                                              Sort Method: quicksort  Memory: 25kB
                                                              Buffers: shared hit=3
                                                              Worker 0:  Sort Method: quicksort  Memory: 25kB
                                                              Worker 1:  Sort Method: quicksort  Memory: 25kB
                                                              ->  Seq Scan on categories c  (cost=0.00..22.00 rows=1200 width=36) (actual time=0.027..0.028 rows=9 loops=3)
                                                                    Buffers: shared hit=3
Planning:
  Buffers: shared hit=212
Planning Time: 1.361 ms
JIT:
  Functions: 61
  Options: Inlining true, Optimization true, Expressions true, Deforming true
  Timing: Generation 4.746 ms (Deform 1.493 ms), Inlining 230.586 ms, Optimization 362.280 ms, Emission 299.458 ms, Total 897.070 ms
Execution Time: 890.435 ms
```

</details>

### Percobaan: `jit = off` dan `work_mem` lebih besar

Status: **eksperimen di psql, belum menjadi perbaikan di aplikasi.** `SET` hanya berlaku di sesi psql itu. Endpoint `/reports/monthly-by-category` berjalan dengan setting database apa adanya (di sesi psql seri bawah `SHOW jit` = `on`, `jit_above_cost` = 100000; `work_mem` endpoint belum dicatat dengan `SHOW work_mem;`; lihat "Cara setting sampai ke aplikasi" di bawah).

Tidak ada perubahan query atau index. Dua setting per sesi, query sama:

```sql
SET jit = off;
SET work_mem = '64MB';
EXPLAIN (ANALYZE, BUFFERS, SETTINGS) <query di atas>;
```

#### Kenapa JIT dipertimbangkan planner

Planner menaksir `rows=1000000` untuk node `GroupAggregate`, padahal hasil nyatanya `rows=60`. Total cost plan di seri bawah 505830, jauh di atas ambang `jit_above_cost` (100000), sehingga PostgreSQL meng-compile query dengan JIT. Dugaan bahwa taksiran itulah pemicunya belum diuji (misalnya dengan `ANALYZE`). Blok `JIT:` menghitung waktu kompilasi dari semua proses (leader dan worker), dan waktu itu termasuk di Execution Time. Efek ke waktu dinding diukur di seri bergantian di bawah. Ini juga alasan JIT bukan masalah di query `/users/{userId}/orders`: cost-nya kecil, jauh di bawah ambang.

#### Run awal

Run awal di sesi lain dengan `jit` aktif sangat lambat (Execution Time 1209 dan 4857 ms) dan penyebabnya tidak diketahui, jadi tidak dijadikan pembanding. Perbandingan ada di seri bergantian di bawah.

`work_mem`: semua sort di plan memakai `quicksort` di memori (terbesar sekitar 32 MB per worker), tanpa `external merge`. Tidak ada spill untuk dihilangkan, jadi `work_mem` tidak terbukti berpengaruh.

#### Seri bergantian: `jit` off vs on

Satu sesi psql, `work_mem = '64MB'`, query dari repo, disalin ke [scripts/bench-jit.sh](scripts/bench-jit.sh) yang mengulang seri ini, `EXPLAIN (ANALYZE, SETTINGS)`. Salinan itu saya bandingkan dengan `OrdersRepository.monthlyCategoryReport()` di working tree: sama setelah spasi dinormalkan. Perubahan itu belum di-commit, jadi cek ulang kalau repository berubah. Tie-breaker `, category_id` di `ORDER BY` ditambahkan setelah seri pertama dan tidak ada di query seri pertama; seri kedua (skrip) memakainya. Skrip mencetak `SHOW jit` dan `SHOW jit_above_cost` di baris pertama keluarannya (`on` dan 100000). Run 0 (off) adalah pemanasan dan tidak dihitung. Lalu off dan on bergantian, 5 run per sisi:

| Run | `jit` | Blok `JIT:` | JIT Total | Execution Time |
|---|---|---|---|---|
| 0 (pemanasan) | off | tidak ada | - | 878 ms |
| 1 | off | tidak ada | - | 598 ms |
| 2 | on | `Functions: 61` | 1092 ms | 1000 ms |
| 3 | off | tidak ada | - | 551 ms |
| 4 | on | `Functions: 61` | 861 ms | 707 ms |
| 5 | off | tidak ada | - | 482 ms |
| 6 | on | `Functions: 61` | 796 ms | 745 ms |
| 7 | off | tidak ada | - | 492 ms |
| 8 | on | `Functions: 61` | 798 ms | 665 ms |
| 9 | off | tidak ada | - | 457 ms |
| 10 | on | `Functions: 61` | 919 ms | 830 ms |

| Sisi | Median | Min-maks |
|---|---|---|
| `jit = off` | 492 ms | 457 sampai 598 ms |
| `jit = on` | 745 ms | 665 sampai 1000 ms |

Di mesin ini, plan ini, 5 run per sisi: `jit = on` lebih lambat sekitar 250 ms pada median (745 vs 492 ms; seri kedua di bawah memberi sekitar 110 ms), dan rentang kedua sisi tidak tumpang tindih di seri ini. Di seri kedua di bawah, rentangnya tumpang tindih. Ini satu seri, satu sesi, satu mesin, jadi jangan dibaca sebagai angka tetap. Run awal (1209 dan 4857 ms) jauh lebih lambat daripada semua run `jit = on` di seri ini, jadi variasi antar-sesi besar. Dugaan penyebabnya ada di bagian akhir.

Dua catatan metodologi. Sisi `on` tidak punya pemanasan sendiri, jadi run 2 (1000 ms) kemungkinan memuat biaya JIT pertama; median tahan terhadap itu. Di tiap pasangan `off` selalu lebih dulu, dan di seri pertama waktu cenderung turun (`off`: 598 ke 457 ms), yang menguntungkan sisi `on`, jadi selisih sekitar 250 ms ini perkiraan konservatif. Di seri kedua `off` juga turun dari 883 ke 494 ms lalu naik lagi ke 612 ms, jadi catatan ini berlaku sebagian.

Cek ulang dengan skrip yang sama, satu sesi psql. Keluarannya tersaring: hanya baris Settings, Functions, Timing, Execution Time, plan penuh tidak disimpan, di [scripts/bench-jit.out](scripts/bench-jit.out). Run 0 (off, 648 ms) pemanasan. Seri ini diukur ulang dengan skrip versi terakhir, query dengan tie-breaker, dan menggantikan seri kedua yang lebih lama:

| Run | `jit` | Execution Time |
|---|---|---|
| 1 | off | 883 ms |
| 2 | on | 718 ms |
| 3 | off | 512 ms |
| 4 | on | 662 ms |
| 5 | off | 609 ms |
| 6 | on | 665 ms |
| 7 | off | 494 ms |
| 8 | on | 788 ms |
| 9 | off | 612 ms |
| 10 | on | 1047 ms |

Median `off` 609 ms (494 sampai 883), median `on` 718 ms (662 sampai 1047). Arah sama dan selisih median sekitar 110 ms, tetapi di seri ini rentangnya tumpang tindih (`off` run 1, 883 ms, lebih lambat dari `on` run 2, 718 ms) dan selisihnya jauh lebih kecil daripada di seri pertama. Angka mutlak bergeser dari seri pertama, jadi jangan dibaca sebagai nilai tetap. `Timing: Total` JIT bisa lebih besar dari Execution Time (run 2: 885 vs 718 ms) karena waktu JIT dijumlahkan lintas proses (leader dan worker paralel), bukan waktu dinding.

Versi skrip sebelumnya membuka psql baru di setiap run, jadi tiap run memakai backend baru dan mengukur hal lain, bukan replikasi seri ini. Itu juga petunjuk, belum terbukti, bahwa run awal yang sangat lambat (1209 dan 4857 ms) berasal dari sesi baru.

Plan run median tiap sisi (run 7 dan run 6 di tabel):

<details>
<summary>Plan run 7 (492 ms, median `jit = off`, `work_mem = 64MB`)</summary>

```text
Incremental Sort  (cost=412294.77..505830.12 rows=1000000 width=124) (actual time=490.041..490.227 rows=60 loops=1)
  Sort Key: monthly_category.bulan, (rank() OVER (?))
  Presorted Key: monthly_category.bulan
  Full-sort Groups: 2  Sort Method: quicksort  Average Memory: 27kB  Peak Memory: 27kB
  ->  WindowAgg  (cost=411887.58..431887.56 rows=1000000 width=124) (actual time=489.972..490.189 rows=60 loops=1)
        ->  Sort  (cost=411887.56..414387.56 rows=1000000 width=116) (actual time=489.963..490.123 rows=60 loops=1)
              Sort Key: monthly_category.bulan, monthly_category.omzet DESC
              Sort Method: quicksort  Memory: 29kB
              ->  Subquery Scan on monthly_category  (cost=97453.66..250703.22 rows=1000000 width=116) (actual time=379.269..490.074 rows=60 loops=1)
                    ->  WindowAgg  (cost=97453.66..250703.22 rows=1000000 width=116) (actual time=379.267..490.058 rows=60 loops=1)
                          ->  Finalize GroupAggregate  (cost=59766.50..233203.22 rows=1000000 width=84) (actual time=328.513..489.872 rows=60 loops=1)
                                Group Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                ->  Gather Merge  (cost=59766.50..205703.21 rows=833334 width=84) (actual time=322.998..489.568 rows=180 loops=1)
                                      Workers Planned: 2
                                      Workers Launched: 2
                                      ->  Partial GroupAggregate  (cost=58766.48..108515.76 rows=416667 width=84) (actual time=168.752..306.800 rows=60 loops=3)
                                            Group Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                            ->  Incremental Sort  (cost=58766.48..97057.42 rows=416667 width=50) (actual time=166.221..265.599 rows=333333 loops=3)
                                                  Sort Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                                  Presorted Key: o.category_id
                                                  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                  Pre-sorted Groups: 5  Sort Method: quicksort  Average Memory: 15013kB  Peak Memory: 15013kB
                                                  Worker 0:  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                    Pre-sorted Groups: 5  Sort Method: quicksort  Average Memory: 8582kB  Peak Memory: 8582kB
                                                  Worker 1:  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                    Pre-sorted Groups: 5  Sort Method: quicksort  Average Memory: 12758kB  Peak Memory: 12758kB
                                                  ->  Merge Join  (cost=50495.85..57793.53 rows=416667 width=50) (actual time=86.912..171.140 rows=333333 loops=3)
                                                        Merge Cond: (o.category_id = c.id)
                                                        ->  Sort  (cost=50412.48..51454.15 rows=416667 width=18) (actual time=86.760..110.775 rows=333333 loops=3)
                                                              Sort Key: o.category_id
                                                              Sort Method: quicksort  Memory: 28779kB
                                                              Worker 0:  Sort Method: quicksort  Memory: 22552kB
                                                              Worker 1:  Sort Method: quicksort  Memory: 24597kB
                                                              ->  Parallel Seq Scan on orders o  (cost=0.00..11519.67 rows=416667 width=18) (actual time=0.012..35.926 rows=333333 loops=3)
                                                        ->  Sort  (cost=83.37..86.37 rows=1200 width=36) (actual time=0.137..0.141 rows=9 loops=3)
                                                              Sort Key: c.id
                                                              Sort Method: quicksort  Memory: 25kB
                                                              Worker 0:  Sort Method: quicksort  Memory: 25kB
                                                              Worker 1:  Sort Method: quicksort  Memory: 25kB
                                                              ->  Seq Scan on categories c  (cost=0.00..22.00 rows=1200 width=36) (actual time=0.066..0.069 rows=9 loops=3)
Settings: work_mem = '64MB', jit = 'off'
Planning Time: 0.221 ms
Execution Time: 491.904 ms
```

</details>

<details>
<summary>Plan run 6 (745 ms, median `jit = on`, `work_mem = 64MB`, dengan blok `JIT:`)</summary>

```text
Incremental Sort  (cost=412294.77..505830.12 rows=1000000 width=124) (actual time=741.645..741.864 rows=60 loops=1)
  Sort Key: monthly_category.bulan, (rank() OVER (?))
  Presorted Key: monthly_category.bulan
  Full-sort Groups: 2  Sort Method: quicksort  Average Memory: 27kB  Peak Memory: 27kB
  ->  WindowAgg  (cost=411887.58..431887.56 rows=1000000 width=124) (actual time=741.587..741.823 rows=60 loops=1)
        ->  Sort  (cost=411887.56..414387.56 rows=1000000 width=116) (actual time=741.541..741.739 rows=60 loops=1)
              Sort Key: monthly_category.bulan, monthly_category.omzet DESC
              Sort Method: quicksort  Memory: 29kB
              ->  Subquery Scan on monthly_category  (cost=97453.66..250703.22 rows=1000000 width=116) (actual time=731.208..741.695 rows=60 loops=1)
                    ->  WindowAgg  (cost=97453.66..250703.22 rows=1000000 width=116) (actual time=731.204..741.682 rows=60 loops=1)
                          ->  Finalize GroupAggregate  (cost=59766.50..233203.22 rows=1000000 width=84) (actual time=726.516..741.513 rows=60 loops=1)
                                Group Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                ->  Gather Merge  (cost=59766.50..205703.21 rows=833334 width=84) (actual time=726.090..741.261 rows=180 loops=1)
                                      Workers Planned: 2
                                      Workers Launched: 2
                                      ->  Partial GroupAggregate  (cost=58766.48..108515.76 rows=416667 width=84) (actual time=412.528..572.641 rows=60 loops=3)
                                            Group Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                            ->  Incremental Sort  (cost=58766.48..97057.42 rows=416667 width=50) (actual time=410.046..530.629 rows=333333 loops=3)
                                                  Sort Key: o.category_id, (date_trunc('month'::text, o.created_at)), c.name
                                                  Presorted Key: o.category_id
                                                  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                  Pre-sorted Groups: 5  Sort Method: quicksort  Average Memory: 965kB  Peak Memory: 965kB
                                                  Worker 0:  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                    Pre-sorted Groups: 5  Sort Method: quicksort  Average Memory: 16829kB  Peak Memory: 16829kB
                                                  Worker 1:  Full-sort Groups: 5  Sort Method: quicksort  Average Memory: 28kB  Peak Memory: 28kB
                                                    Pre-sorted Groups: 5  Sort Method: quicksort  Average Memory: 15871kB  Peak Memory: 15871kB
                                                  ->  Merge Join  (cost=50495.85..57793.53 rows=416667 width=50) (actual time=340.082..424.038 rows=333333 loops=3)
                                                        Merge Cond: (o.category_id = c.id)
                                                        ->  Sort  (cost=50412.48..51454.15 rows=416667 width=18) (actual time=339.962..364.677 rows=333333 loops=3)
                                                              Sort Key: o.category_id
                                                              Sort Method: quicksort  Memory: 1847kB
                                                              Worker 0:  Sort Method: quicksort  Memory: 32173kB
                                                              Worker 1:  Sort Method: quicksort  Memory: 30388kB
                                                              ->  Parallel Seq Scan on orders o  (cost=0.00..11519.67 rows=416667 width=18) (actual time=263.765..290.301 rows=333333 loops=3)
                                                        ->  Sort  (cost=83.37..86.37 rows=1200 width=36) (actual time=0.066..0.070 rows=9 loops=3)
                                                              Sort Key: c.id
                                                              Sort Method: quicksort  Memory: 25kB
                                                              Worker 0:  Sort Method: quicksort  Memory: 25kB
                                                              Worker 1:  Sort Method: quicksort  Memory: 25kB
                                                              ->  Seq Scan on categories c  (cost=0.00..22.00 rows=1200 width=36) (actual time=0.030..0.031 rows=9 loops=3)
Settings: work_mem = '64MB'
Planning Time: 0.320 ms
JIT:
  Functions: 61
  Options: Inlining true, Optimization true, Expressions true, Deforming true
  Timing: Generation 4.383 ms (Deform 1.829 ms), Inlining 133.845 ms, Optimization 366.764 ms, Emission 291.032 ms, Total 796.024 ms
Execution Time: 744.584 ms
```

</details>

#### Cara setting sampai ke aplikasi

Pilihan, dengan trade-off masing-masing:

| Cara | Cakupan | Catatan |
|---|---|---|
| `SET LOCAL jit = off;` di awal transaksi | Satu transaksi, jadi satu endpoint | Paling sempit dan paling aman. Hilang otomatis saat commit, tidak bocor ke request lain lewat connection pool. Perlu `@Transactional` pada `monthlyCategoryReport` (saat ini belum ada) dan SQL `SET LOCAL` lewat `EntityManager` atau `JdbcTemplate`, bukan lewat repository. Tanpa transaksi, `SET LOCAL` tidak berlaku. |
| `ALTER ROLE clinic SET jit = off;` | Semua query role itu, semua endpoint | Satu perintah, tanpa ubah kode. Berlaku juga untuk query yang justru terbantu JIT. |
| `spring.datasource.hikari.connection-init-sql` | Setiap koneksi dari pool | Sama luasnya dengan `ALTER ROLE`, tetapi hidup di konfigurasi aplikasi. Kalau dipakai untuk `work_mem`, nilai besar berlaku di semua koneksi. |

Rekomendasi untuk lab ini: `jit = off` lebih cepat pada median di kedua seri (arahnya konsisten, besarnya tidak) (selisih median sekitar 250 ms di seri pertama, 492 vs 745 ms, dan sekitar 110 ms di cek ulang, 609 vs 718 ms; dua seri di satu mesin, rentang tumpang tindih di seri kedua, jadi besar selisihnya tidak pasti), `work_mem` tidak: tidak ada spill di plan itu, dan nilai besar berisiko ke RAM (batasnya per node sort/hash per koneksi). Opsi yang paling sempit adalah `SET LOCAL jit = off` di transaksi laporan (butuh `@Transactional`), tetapi belum dicoba di aplikasi. Mematikan `jit` lewat `ALTER ROLE` atau `connection-init-sql` berisiko memperlambat query analitik lain yang justru terbantu JIT. Index tidak dicoba: query ini membaca semua baris `orders`, jadi index tidak mengurangi scan.

Belum diimplementasikan dan belum diukur lewat endpoint.

## Mengulang pengukuran index

Repo yang baru di-clone sudah punya index dari V3, jadi "before" harus dibuat dengan membuang index itu sementara. Lakukan hanya di database lab ini.

Jalankan `docker compose up -d --wait`, lalu `mvn spring-boot:run` sampai aplikasi selesai start (Flyway membuat skema dan data). Setelah itu buka `psql`:

```bash
docker compose exec postgres psql -U clinic -d clinic
```

1. Buang index, perbarui statistik, lalu ukur **before**:

```sql
DROP INDEX idx_orders_user_created;
ANALYZE orders;

EXPLAIN (ANALYZE, BUFFERS)
SELECT o.id, u.name AS user_name, o.total, o.created_at
FROM orders o
JOIN users u ON o.user_id = u.id
WHERE o.user_id = 1
ORDER BY o.created_at DESC
LIMIT 10;
```

2. Buat index lagi dengan definisi yang sama seperti V3, lalu ukur **after**:

```sql
CREATE INDEX idx_orders_user_created ON orders (user_id, created_at DESC);
ANALYZE orders;

EXPLAIN (ANALYZE, BUFFERS)
SELECT o.id, u.name AS user_name, o.total, o.created_at
FROM orders o
JOIN users u ON o.user_id = u.id
WHERE o.user_id = 1
ORDER BY o.created_at DESC
LIMIT 10;
```

Jangan lewatkan langkah 2. Flyway sudah mencatat V3 sebagai terpasang, jadi restart aplikasi tidak membuat index itu lagi.

Waktu dan pembagian `hit`/`read` bergantung pada cache dan mesin. Jalankan query beberapa kali, dan bandingkan bentuk plan serta total Buffers.

## Batasan

Ini latihan query, bukan endpoint siap production. Yang diketahui dan belum diperbaiki:

- **IDOR.** `GET /users/{userId}/orders` tidak punya autentikasi maupun cek kepemilikan. Siapa pun yang bisa mengakses aplikasi bisa membaca order user lain dengan mengganti `userId`.
- **Urutan tidak pasti kalau `created_at` kembar.** Query hanya mengurutkan menurut `created_at`. Kalau dua order satu user punya nilai yang sama, urutan di antara keduanya, dan mana yang masuk 10 teratas, tidak dijamin. Data seed saat ini tidak punya pasangan kembar seperti itu, tetapi skema tidak mencegahnya. Perbaikannya `ORDER BY created_at DESC, id DESC`, dengan index yang mengikuti, lalu plan diukur ulang.
- **Jam di API bergeser 7 jam.** Order `540001` bernilai `2026-11-30 12:09:58` di database, tetapi API mengembalikan `2026-11-30T05:09:58+00:00`. Kolomnya `timestamp` tanpa zona waktu dan dipetakan ke `java.sql.Timestamp`, sehingga nilainya ditafsirkan memakai zona waktu JVM (di mesin pengukuran UTC+7) lalu ditulis sebagai UTC. Besar pergeseran mengikuti zona waktu mesin yang menjalankan aplikasi. Endpoint laporan bulanan tidak terkena: pengelompokan `DATE_TRUNC('month', created_at)` dilakukan di database, jadi bulannya tidak ikut bergeser. Tetapi jam di endpoint order tetap bergeser.
- **Laporan bulanan membaca seluruh tabel tiap request.** `/reports/monthly-by-category` memindai 1 juta baris `orders` tanpa filter tanggal dan tanpa cache, jadi biayanya naik mengikuti ukuran tabel dan berulang di setiap pemanggilan. Perbaikan yang mungkin: filter rentang bulan, cache hasil, atau tabel ringkasan (materialized view) yang di-refresh berkala. Belum dikerjakan.
