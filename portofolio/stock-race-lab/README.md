# stock-race-lab

Lab kecil untuk satu pertanyaan: kalau banyak pembeli berebut stock yang sama, apa beda perilaku **optimistic locking** dan **pessimistic locking**?

Stack: Java 25, Spring Boot 3.5.6, Spring Data JPA, PostgreSQL 17, Flyway, Testcontainers.

## Masalahnya

Mengurangi stock dengan pola baca, cek, tulis tidak aman jika dijalankan paralel:

```
stock = 10
Transaksi A: baca 10
Transaksi B: baca 10
Transaksi A: tulis 9
Transaksi B: tulis 9     <- dua barang terjual, stock hanya turun 1
```

`@Transactional` saja tidak mencegahnya pada isolation level default PostgreSQL (`READ COMMITTED`).

## Dua solusi

**Pessimistic:** kunci baris saat dibaca (`@Lock(PESSIMISTIC_WRITE)`, di PostgreSQL menjadi `SELECT ... FOR UPDATE` atau variannya). Transaksi lain menunggu sampai transaksi pemegang kunci selesai.

**Optimistic:** tidak mengunci saat membaca. Kolom `@Version` diperiksa saat menulis:

```sql
UPDATE product SET stock = ?, version = 6 WHERE id = ? AND version = 5
```

Jika versinya sudah berubah, tidak ada baris yang ter-update dan Hibernate melempar optimistic locking failure. Service lalu mengulang pembelian dengan transaksi baru, maksimal 20 percobaan tanpa jeda. Jika semuanya konflik, API membalas 409.

Retry harus berada di luar transaksi: transaksi yang gagal sudah di-rollback, dan percobaan berikutnya harus membaca ulang stock dan versi terbaru. Karena itu jalur optimistic memakai `TransactionTemplate`, bukan `@Transactional`.

## Perbandingan

| | Pessimistic | Optimistic |
|---|---|---|
| Saat tabrakan | Menunggu giliran | Gagal, lalu diulang |
| Jawaban ke pembeli yang kalah | "Stock habis" (pasti) | "Stock habis", atau konflik jika percobaan habis (stock mungkin masih ada) |
| Biaya utama | Koneksi DB tertahan selama menunggu | Kerja yang terbuang dan retry |
| Risiko | Antrean panjang, lock timeout, deadlock jika mengunci banyak baris dengan urutan berbeda | Banyak kegagalan saat rebutan tinggi, retry storm |
| Cocok untuk | Rebutan tinggi pada baris yang sama, misalnya flash sale | Rebutan jarang, misalnya edit data oleh admin |

## Hasil percobaan

50 pembeli mulai serentak, masing-masing membeli 1 dari stock 10.

| Strategi (run) | Terjual | Ditolak: stock habis | Ditolak: konflik versi | Sisa stock |
|---|---|---|---|---|
| Pessimistic | 10 | 40 | 0 | 0 |
| Optimistic tanpa retry, run 1 | 10 | 0 | 40 | 0 |
| Optimistic tanpa retry, run 2 | 8 | 0 | 42 | 2 |
| Optimistic dengan retry, 3 run | 10 | 40 | 0 | 0 |

Yang bisa disimpulkan:

- Tidak ada strategi yang oversell atau kehilangan update: `terjual + sisa` selalu 10.
- Pessimistic dan optimistic dengan retry menghabiskan stock.
- Optimistic tanpa retry **tidak menjamin stock habis terjual**. Pada run 2 tanpa retry, dua barang tersisa padahal 42 pembeli ditolak. Hasilnya bergantung pada timing, jadi berubah antar run.

Percobaan ini bukan benchmark. Waktu eksekusi sengaja tidak dibandingkan: sampelnya terlalu kecil dan tanpa warm-up.

## Bug yang ditemukan test paralel

Versi awal jalur pessimistic memakai `stock <= quantity` untuk menolak pembelian. Akibatnya barang terakhir tidak pernah bisa dibeli: hanya 9 terjual, sisa 1. Test sekuensial lolos karena tidak pernah membeli tepat sebanyak sisa stock. Perbaikannya `stock < quantity`.

## API

| Method | Path | Body |
|---|---|---|
| POST | `/products` | `{"id":1,"stock":10}` |
| GET | `/products/{id}` | |
| POST | `/products/{id}/purchase-pessimistic` | `{"quantity":1}` |
| POST | `/products/{id}/purchase-optimistic` | `{"quantity":1}` |

Status pembelian: 200 berhasil, 400 quantity tidak valid, 404 produk tidak ada, 409 stock kurang atau konflik versi.

Dua endpoint terpisah dibuat untuk perbandingan. Di aplikasi nyata, strategi locking tidak perlu terlihat di URL.

## Menjalankan

Butuh JDK 25, Maven, dan Docker.

```bash
mvn test                  # PostgreSQL disediakan Testcontainers
docker compose up -d      # untuk menjalankan aplikasi secara lokal
mvn spring-boot:run
```

Angka percobaan dicetak oleh `PurchaseConcurrencyTest` dengan awalan `product 101` (pessimistic) dan `product 102` (optimistic).

## Belum dikerjakan

- Backoff dengan jitter untuk retry. Pada rebutan yang jauh lebih tinggi, 20 percobaan tanpa jeda bisa habis.
- Atomic update (`UPDATE ... SET stock = stock - ? WHERE id = ? AND stock >= ?`) sebagai strategi ketiga. Untuk kasus sesederhana pengurangan stock, ini sering menjadi pilihan paling praktis.
- Idempotency key, supaya request yang diulang client tidak membeli dua kali.
