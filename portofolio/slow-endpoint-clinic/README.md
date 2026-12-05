# Slow endpoint clinic

Latihan mendiagnosis query lambat di PostgreSQL dengan `EXPLAIN (ANALYZE, BUFFERS)`. Query 10 order terbaru per user pada 1 juta baris turun dari 28 ms ke 0,3 ms dengan satu composite index.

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

## Mengulang pengukuran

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

Waktu diukur dengan `curl` di mesin lokal setelah satu request pemanasan, dengan logging SQL `debug` aktif. Rentangnya 173 sampai 262 ms untuk `/listnplus1` dan 122 sampai 144 ms untuk `/list`.

98 adalah 1 query order ditambah 97 query user, satu per user unik. Dalam satu transaksi, `findById` untuk user yang sudah dimuat dijawab dari persistence context tanpa SQL.

Transaksi hanya menghilangkan query untuk user yang berulang, bukan N+1-nya: jumlah query tetap tumbuh mengikuti jumlah user unik.

| Varian `listNplus1` | Statement | Median |
|---|---|---|
| tanpa `@Transactional` (tiap `findById` sesi sendiri) | 101 | 337 ms |
| dengan `@Transactional(readOnly = true)` | 98 | 210 ms |

Kedua varian diukur pada waktu berbeda, jadi selisih milidetiknya jangan dianggap seluruhnya akibat 3 query yang hilang.

Mengulang: jalankan aplikasi, panggil tiap endpoint, lalu hitung baris `org.hibernate.SQL` di log untuk satu request.

```bash
curl -s -o /dev/null -w '%{time_total}\n' http://localhost:8080/listnplus1
curl -s -o /dev/null -w '%{time_total}\n' http://localhost:8080/list
```

## Batasan

Ini latihan query, bukan endpoint siap production. Yang diketahui dan belum diperbaiki:

- **IDOR.** `GET /users/{userId}/orders` tidak punya autentikasi maupun cek kepemilikan. Siapa pun yang bisa mengakses aplikasi bisa membaca order user lain dengan mengganti `userId`.
- **Urutan tidak pasti kalau `created_at` kembar.** Query hanya mengurutkan menurut `created_at`. Kalau dua order satu user punya nilai yang sama, urutan di antara keduanya, dan mana yang masuk 10 teratas, tidak dijamin. Data seed saat ini tidak punya pasangan kembar seperti itu, tetapi skema tidak mencegahnya. Perbaikannya `ORDER BY created_at DESC, id DESC`, dengan index yang mengikuti, lalu plan diukur ulang.
- **Jam di API bergeser 7 jam.** Order `540001` bernilai `2026-11-30 12:09:58` di database, tetapi API mengembalikan `2026-11-30T05:09:58+00:00`. Kolomnya `timestamp` tanpa zona waktu dan dipetakan ke `java.sql.Timestamp`, sehingga nilainya ditafsirkan memakai zona waktu JVM (di mesin pengukuran UTC+7) lalu ditulis sebagai UTC. Besar pergeseran mengikuti zona waktu mesin yang menjalankan aplikasi.
