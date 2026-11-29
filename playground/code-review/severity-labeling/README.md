# Severity labeling (Code Review, Lesson 7.1)

```
java Demo.java
```

Yang perlu dilihat:

- Blok "Sebelum": bug refund dobel tenggelam di antara komentar kosmetik, semuanya `UNLABELED`.
- Blok "Sesudah": cuma satu `BLOCKING`, langsung kelihatan.
- Ubah satu decoration (mis. `issue (non-blocking)`) dan lihat hitungannya berubah.
