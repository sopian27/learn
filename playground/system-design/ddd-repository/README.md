# Repository per aggregate root

Demo untuk Lesson 5.4. Tanpa Spring dan tanpa database; `Map` berperan sebagai tabel `order_line`.

```bash
java Demo.java
```

Yang perlu diperhatikan:

1. `updateLineRow` menulis satu baris langsung, order jadi 13 item padahal batasnya 10.
2. Perubahan yang sama lewat `Order.changeQuantity` ditolak.
3. Di repository in-memory ini, perubahan baru tersimpan setelah `save`. JPA beda: entity yang
   masih managed di dalam transaksi ikut tersimpan lewat dirty checking.
