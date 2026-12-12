# Classic Monolith: satu transaksi vs tiga database

Companion untuk Lesson 6.1. Checkout yang sama, payment-nya timeout.

```bash
java ClassicMonolithDemo.java
```

Yang perlu dilihat:

* **Monolith**: stok tetap 10, order 0. Semua rollback.
* **Split**: stok jadi 9 dan order tersimpan, padahal payment gagal. Data setengah jadi.

Database di sini simulasi in-memory (snapshot lalu restore), bukan PostgreSQL.
