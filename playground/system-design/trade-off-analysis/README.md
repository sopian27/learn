# Trade-off analysis: syarat mati, bobot, sensitivity check

Companion untuk Library Lesson 1.3 (course system-design).

```bash
java TradeoffMatrixDemo.java
```

Yang diperhatikan:

- REST sinkron punya skor mentah tinggi, tapi gugur di syarat mati sehingga tidak ikut dinilai.
- Dengan bobot sekarang, tabel job menang tipis.
- Bobot "consumer baru" naik dari 1 ke 3, pemenangnya pindah ke Kafka.

Batasan demo: skor adalah penilaian, bukan hasil pengukuran. Tidak ada pengiriman notifikasi, database, atau Kafka sungguhan.
