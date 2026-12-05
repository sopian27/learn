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

## Hasil

| Metrik | Before | After |
|---|---|---|
| Akses `orders` | Parallel Seq Scan | Index Scan `idx_orders_user_created` |
| Node Sort | ada (top-N heapsort) | tidak ada |
| Baris `orders` yang keluar dari scan | 500 | 10 |
| Baris dibuang filter | sekitar 1 juta | tidak ada |
| Buffers (hit + read) | 7.356 | 16 |
| Execution Time | 28,134 ms | 0,307 ms |

Satu kali eksekusi per kondisi. Before seluruhnya dari shared buffers, after masih membaca 3 blok dari luar buffer. Pada run sebelumnya dengan cache dingin (`read=2508`), before memakan 273 ms. Karena waktu bergantung pada cache, angka yang lebih stabil untuk dibandingkan adalah Buffers.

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

**Write:** insert 100.000 baris ke salinan `orders` (1 juta baris), median dari 5 kali:

| Index pada salinan | Waktu |
|---|---|
| primary key saja | 258 ms |
| primary key + `(user_id, created_at DESC)` | 856 ms |

Di pengukuran ini bulk insert jadi sekitar 3,3 kali lebih lama. Salinan dibuat tanpa foreign key, jadi rasio pada tabel asli kemungkinan lebih kecil. Insert satu baris per transaksi belum diukur.
