# Dependency Inversion di level arsitektur (Lesson 3.2)

Jalankan dari folder ini:

```
java Demo.java
```

Yang dilihat: checkout lama gagal karena butuh Stripe asli. Checkout baru bisa dites pakai fake, dan ganti vendor ke Xendit tanpa mengubah `CheckoutAfter`.

Batasnya: semua kelas ada di satu file supaya ringkas. Di proyek nyata, `PaymentPort` dan `CheckoutAfter` ada di package domain, adapter di package infra, dan ArchUnit menjaga arah import.
