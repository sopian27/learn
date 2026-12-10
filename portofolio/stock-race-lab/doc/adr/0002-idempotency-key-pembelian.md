# 2. Idempotency-Key untuk pembelian

Tanggal: 2026-12-10

## Status

Accepted

## Context

Client bisa mengirim ulang `POST /products/{id}/purchase-*` setelah timeout atau `409`. Tanpa pengaman, pembelian yang sama mengurangi stock dua kali. Pengiriman ulang juga bisa datang bersamaan dengan request pertama. Test `IdempotentPurchaseTest` membuktikan masalahnya sebelum perbaikan: dengan key yang sama, stock berkurang dua kali pada ketiga strategi.

Pola yang sama sudah dipakai di `crypto-portfolio-service` ([ADR 0002](../../../crypto-portfolio-service/doc/adr/0002-idempotency-key-transaksi.md)), tetapi tidak bisa disalin mentah. Di sana key disimpan di baris `portfolio_transaction` yang memang sudah ada. Di sini tabel `product` hanya menyimpan stock, tidak ada catatan pembelian, jadi alasan ADR itu menolak tabel terpisah tidak berlaku.

Alternatif yang tidak dipilih:

- **Kolom key di `product`.** Satu produk menerima banyak pembelian; satu kolom hanya bisa mengingat satu key.
- **Redis `SET NX` dengan TTL.** Penulisan key tidak ikut transaksi PostgreSQL, sehingga proses yang mati setelah key tersimpan tetapi sebelum commit membuat pengiriman ulang dianggap duplikat padahal stock tidak berkurang. Service ini juga tidak memakai Redis.
- **Cek di aplikasi saja.** Dua request bersamaan sama-sama tidak menemukan key lalu sama-sama membeli.
- **Menyimpan response JSON utuh.** Lebih umum, tetapi response hanya berisi `id` dan `stock`, jadi cukup menyimpan `stock_after`.

## Decision

Kami akan mewajibkan header `Idempotency-Key` (tidak kosong, maksimal 100 karakter) pada ketiga endpoint pembelian dan menyimpannya di tabel `purchase` dengan primary key `(product_id, idempotency_key)`.

- Key sama, `quantity` sama: balas `200` dengan stock **hasil pembelian pertama** (`stock_after`), bukan stock saat ini.
- Key sama, `quantity` beda: `422`.
- Tanpa header, kosong, atau lebih dari 100 karakter: `400`.
- Baris `purchase` di-insert sebelum stock diubah, dalam transaksi yang sama. Request bersamaan dengan key sama tertahan di primary key, lalu mengulang dan membalas hasil pemenang. Tanpa urutan ini, request kedua bisa gagal `409` terhadap stock yang sudah dihabiskan pemenang.
- Logika ini ada di satu method (`ProductService.purchase`), dipakai ketiga strategi locking. Retry untuk konflik versi dan untuk key ganda berada di loop yang sama, tiap percobaan dalam transaksi baru.

## Consequences

- Client harus membuat key unik per pembelian untuk satu produk. Header wajib, jadi client lama tanpa header mendapat `400`.
- Pembelian yang ditolak (`409` stock kurang, `404`) di-rollback bersama baris key-nya. Mengulangnya dievaluasi lagi dan hasilnya bisa berbeda.
- Key disimpan selamanya; tidak ada TTL atau pengarsipan. Tabel `purchase` tumbuh sebanyak pembelian.
- Perbandingan isi hanya `quantity`. Jika request mendapat field baru, perbandingan ini harus ikut diubah.
- `purchase.product_id` punya foreign key ke `product`. Insert dengan FK mengambil kunci `FOR KEY SHARE` pada baris produk, sedangkan jalur pessimistic memakai `FOR UPDATE`. Dugaan: dua pembeli dengan key berbeda bisa saling menunggu (deadlock). Dugaan ini **tidak teramati** dalam 6 run test paralel (50 pembeli, key berbeda) dan tidak dibuktikan salah. Jika `deadlock detected` muncul di log, kandidat pertama perbaikannya adalah menghapus FK.
- Satu retry yang berhasil tidak terlihat di response. Jumlah retry konflik versi tetap hanya terlihat lewat `retryCount()` di test.

## Review Trigger

- `PurchaseRequest` mendapat field baru.
- Response mendapat field yang berubah setelah pembelian (mis. harga), sehingga replay dari `stock_after` tidak lagi sama dengan response pertama.
- Ada endpoint tulis lain yang butuh idempotency.
- Ukuran `purchase` menuntut pengarsipan, sehingga key lama bisa hilang.
- Log `deadlock detected` muncul di jalur pessimistic.
