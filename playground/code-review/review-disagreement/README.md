# Menangani pushback (Code Review, Lesson 7.3)

```
java Demo.java
```

Yang perlu dilihat:

- Skenario 1: dipanggil bergantian, kode PR terlihat benar. Ini sebabnya "udah gua tes, aman" bisa keluar.
- Skenario 2: dua request barengan, kuota 1 terpakai 2.
- Skenario 3: cek dan tambah dalam satu langkah, terpakai tetap 1.

Batasan demo: `CyclicBarrier` memaksa urutan terburuk. Demo membuktikan urutan itu mungkin terjadi, bukan seberapa sering terjadi di production.
