# 1. Optimistic locking dengan retry untuk pengurangan stock

Tanggal: 2026-12-08

## Status

Accepted

## Context

Pembelian membaca stock, memeriksanya, lalu menulis stock baru. Tanpa pengaman, request yang berjalan bersamaan bisa oversell dan saling menimpa update.

Asumsi: rebutan pada satu baris produk jarang, setingkat edit data oleh admin. Asumsi ini belum didukung data traffic.

Pola pembelian belum tentu sama dengan edit admin. Edit admin datang dari sedikit orang dengan kecepatan manusia. Pembelian datang dari banyak pembeli dan bisa menumpuk pada satu produk populer. Jika asumsi ini salah, pilihan penggantinya adalah atomic update.

Test lab sengaja lebih berat daripada asumsi itu: 50 pembeli serentak membeli 1 barang dari stock 10. Hasilnya:

- Pessimistic dan optimistic dengan retry sama-sama menjual 10 barang, dengan sisa stock 0.
- Optimistic dengan retry mengulang 55, 56, 52, 52, dan 57 kali pada 5 run yang dicatat. Angka ini bukan rentang tetap: run lain menghasilkan 41. Pessimistic tidak pernah mengulang.
- Atomic update juga menjual 10 barang dengan sisa stock 0, tanpa retry.
- Optimistic tanpa retry pernah menyisakan 2 barang padahal 42 pembeli ditolak.

Alternatif yang tidak dipilih:

- **Pessimistic locking.** Tidak membuang percobaan, tetapi setiap pembelian mengunci baris dan menahan koneksi database selama menunggu. Biaya itu tidak sebanding jika rebutan jarang.
- **Optimistic tanpa retry.** Pembeli bisa ditolak karena konflik versi padahal stock masih ada.
- **Atomic update** (`UPDATE ... WHERE stock >= ?`). Lulus test paralel yang sama tanpa retry. Tidak dipilih selama asumsi rebutan jarang berlaku: aturan stock pindah dari entity ke query, dan `@Version` harus dinaikkan manual. Kecepatannya belum dibandingkan.

## Decision

Kami akan memakai optimistic locking (`@Version`) dengan retry, maksimal 20 percobaan, tiap percobaan dalam transaksi baru.

## Consequences

- Pembacaan tidak mengunci baris.
- Retry harus berada di luar transaksi, sehingga service memakai `TransactionTemplate`, bukan `@Transactional`.
- Saat rebutan tinggi, banyak kerja terbuang: pada 5 run yang dicatat, kira-kira satu retry per pembeli.
- Retry dilakukan tanpa jeda. Jika 20 percobaan habis, API membalas 409 walaupun stock mungkin masih ada. Kejadian ini dicatat sebagai log `WARN` `optimistic retries exhausted`. Belum ada metrik atau alert.
- Endpoint pessimistic dan atomic tetap ada di lab sebagai pembanding.

## Review Trigger

- Log `optimistic retries exhausted` muncul. Tanpa alert, log ini harus dicari sendiri.
- Produk akan dijual lewat flash sale atau skenario lain dengan banyak pembeli serentak pada satu baris.

Jika salah satu terjadi, kandidat pertama pengganti adalah atomic update.
