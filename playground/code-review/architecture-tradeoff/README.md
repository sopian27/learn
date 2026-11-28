# Trade-off arsitektur: sync call vs replika lokal

Companion Lesson 6.2. Simulasi in-memory, tanpa HTTP, DB, atau Kafka asli.

Run: `java Demo.java`

## Yang dilihat

* Event telat: sync memberi harga terbaru, replika memberi harga lama.
* CustomerService down: sync gagal, replika tetap melayani.
* Baris terakhir: availability turun saat dua dependency harus hidup bersamaan.

Tidak ada pemenang. Yang menentukan: bisnis lebih tahan harga basi atau checkout yang gagal.
