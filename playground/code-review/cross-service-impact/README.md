# Cross-service impact: satu nilai enum baru

Companion Lesson 6.3. Simulasi in-memory, tanpa Kafka atau serializer asli.

Run: `java Demo.java`

## Yang dilihat

* Consumer dengan enum lama gagal dengan error yang jelas.
* Consumer dengan cabang `else` tetap jalan tetapi angkanya salah.
* Versi perbaikan menolak status yang tidak dikenal, bukan menebak.

Di sistem nyata, perilaku saat gagal baca bergantung pada konfigurasi deserializer dan error handler.
