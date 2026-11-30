# Architecture vs Design: dua jenis pintu

Companion untuk Library Lesson 1.1 (course system-design).

```bash
java ReversibilityDemo.java
```

Yang diperhatikan:

- Ganti rumus diskon: hasil berubah, tidak ada consumer yang perlu tahu.
- Ganti bentuk `orderId`: consumer yang mem-parse angka langsung gagal.
- Consumer yang menganggap ID sebagai teks tetap jalan.

Batasan demo: database, data lama, dan event yang sudah tersimpan tidak disimulasikan. Di sistem nyata, bagian itu yang paling mahal.
