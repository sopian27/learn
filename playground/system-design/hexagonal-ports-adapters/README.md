# Hexagonal: Ports & Adapters (Lesson 3.3)

Jalankan dari folder ini:

```
java Demo.java
```

Yang dilihat: sebelum, consumer Kafka lupa menyalin aturan minimal order sehingga order 500 lolos. Sesudah, REST dan Kafka sama-sama memanggil `PlaceOrderUseCase`, jadi aturannya cuma ada satu dan test-nya tidak butuh Spring.

Batasnya: semua kelas ada di satu file. Di proyek nyata, port dan `PlaceOrderService` ada di package domain/application, adapter di package terpisah, dan ArchUnit menjaga arah import.
