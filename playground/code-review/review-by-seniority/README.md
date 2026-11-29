# Mereview junior vs senior vs peer (Code Review, Lesson 7.4)

```
java Demo.java
```

Yang perlu dilihat:

- Skenario 1: total habis dibagi, versi PR terlihat benar. Test dengan angka bulat tidak menangkap bug.
- Skenario 2: 100.000 dibagi 3, jumlah cicilan cuma 99.999.
- Skenario 3: sisa dibagikan, jumlah kembali 100.000.

Asumsi demo: nominal dalam rupiah utuh, dan `total` serta `months` positif. Aturan cicilan mana yang menanggung sisa adalah keputusan bisnis.
