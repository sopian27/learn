# 2. Idempotency-Key untuk pencatatan transaksi

Tanggal: 2026-12-09

## Status

Accepted

## Context

Client bisa mengirim ulang `POST /v1/portfolios/{id}/transactions` setelah timeout atau `409`. Tanpa pengaman, `BUY` atau `SELL` yang sama tercatat dua kali dan posisi menjadi salah. Pengiriman ulang juga bisa datang bersamaan dengan request pertama.

Alternatif yang tidak dipilih:

- **Tabel idempotency terpisah yang menyimpan response.** Replay mengembalikan response asli apa adanya dan bisa dipakai endpoint lain, tetapi menambah tabel dan data ganda. Saat ini hanya satu endpoint yang membutuhkannya, dan seluruh isi `TransactionResponse` bisa dibentuk ulang dari baris `portfolio_transaction`.
- **Redis `SET NX` dengan TTL.** Duplikat bisa ditolak sebelum menyentuh database dan key kedaluwarsa sendiri, tetapi penulisan key tidak ikut transaksi PostgreSQL. Jika proses mati setelah key tersimpan dan sebelum commit, pengiriman ulang dianggap duplikat padahal transaksinya tidak ada. Service ini juga belum memakai Redis.
- **Cek di aplikasi saja.** Dua request bersamaan sama-sama tidak menemukan key lalu sama-sama menulis.

## Decision

Kami akan mewajibkan header `Idempotency-Key` (tidak kosong, maksimal 100 karakter) dan menyimpannya di `portfolio_transaction` dengan unique `(portfolio_id, idempotency_key)`.

- Key sama, isi sama (`symbol`, `type`, `quantity`, `price`): balas data transaksi pertama.
- Key sama, isi beda: `422`.
- Baris transaksi di-insert sebelum posisi diubah, dalam satu transaksi database. Request bersamaan dengan key sama tertahan di unique index, sehingga tidak gagal cek saldo `SELL` akibat hasil request pemenang.

## Consequences

- Client aman mengulang request dengan key yang sama.
- Client harus membuat key unik per transaksi dalam satu portfolio.
- Key disimpan selama baris transaksinya ada. Tidak ada masa kedaluwarsa, jadi key lama tidak bisa dipakai lagi.
- Request yang ditolak tidak menyimpan key, karena transaksinya di-rollback. Mengulangnya akan dievaluasi lagi dan hasilnya bisa berbeda.
- Perbandingan isi dilakukan per field. Field baru di request harus ditambahkan ke perbandingan itu.

## Review Trigger

- Request mendapat field baru.
- `TransactionResponse` mendapat field yang nilainya bisa berubah setelah transaksi dicatat, sehingga replay dari baris `portfolio_transaction` tidak lagi sama dengan response pertama.
- Endpoint tulis lain butuh idempotency.
- Ukuran `portfolio_transaction` menuntut pengarsipan, sehingga key lama bisa hilang.
