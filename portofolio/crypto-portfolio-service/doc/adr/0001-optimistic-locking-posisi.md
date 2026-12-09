# 1. Optimistic locking dengan retry untuk update posisi

Tanggal: 2026-12-09

## Status

Accepted

## Context

`POST /v1/portfolios/{id}/transactions` menyimpan transaksi, membaca `position`, menghitung `quantity` dan `total_cost` baru, lalu menulisnya. Tanpa pengaman, request bersamaan pada satu posisi bisa saling menimpa atau menjual melebihi saldo.

Asumsi saat keputusan dibuat: rebutan pada satu posisi jarang. Belum ada data traffic.

Alternatif yang tidak dipilih:

- **Pessimistic locking.** Request lain menunggu sambil memegang koneksi database, biaya yang tidak sebanding jika rebutan jarang.
- **Atomic update** (`UPDATE ... SET ... WHERE ...`). Aturan saldo dan perhitungan cost harus pindah ke SQL, sedangkan kami ingin keduanya tetap di Java. Atomic update belum dicoba dan belum diukur di service ini.

## Decision

Kami akan memakai optimistic locking (`@Version` pada `Position`) dengan retry, maksimal 10 percobaan, tiap percobaan dalam transaksi baru. Jeda antar percobaan acak (full jitter), dengan batas atas mulai 5 ms, berlipat dua, maksimal 200 ms.

Yang di-retry: konflik versi, serta pelanggaran `uq_position_portfolio_symbol` (dua transaksi pertama pada satu simbol) dan `uq_transaction_portfolio_idempotency`.

## Consequences

- Membaca posisi tidak mengunci baris.
- Retry harus di luar transaksi, sehingga `record` memakai `TransactionTemplate`, bukan `@Transactional`.
- Jeda retry tidak memegang koneksi database, tetapi menahan thread request.
- Jika 10 percobaan habis, API membalas `409`. Client boleh mengulang dengan `Idempotency-Key` yang sama.
- Pada satu baris yang ditulis terus-menerus, kerja terbuang banyak. Load test 2026-12-08, **sebelum** ada backoff: pada target 200 iterasi/s terjadi 10.360 retry dan 1,08% request error; pada 400 iterasi/s 33.688 retry dan 3,71%. Efek backoff belum terukur. Detail di [README](../../README.md).
- Kejadian retry habis hanya terlihat sebagai `409`; log konflik ada di level `debug`. Belum ada metrik atau alert.

## Review Trigger

- `409` muncul pada pemakaian nyata.
- Satu posisi ditulis banyak client sekaligus, misalnya bot trading atau import massal.

Jika salah satu terjadi, ukur ulang lalu bandingkan dengan atomic update dan pessimistic locking.
