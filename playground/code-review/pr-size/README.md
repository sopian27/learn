# PR Size Demo (Lesson 8.1)

```
java PrSizeDemo.java
```

Yang diperhatikan:

- PR raksasa: lock file tidak dihitung, tapi tetap ditandai karena membawa dua tujuan.
- PR rename: satu tujuan, tapi 600 baris. Wajar lolos kalau rename mekanis dari IDE, asal dijelaskan di deskripsi.
- PR refund: kecil dan test ikut di PR yang sama.

Ukur PR asli: `git diff --numstat main...HEAD`
