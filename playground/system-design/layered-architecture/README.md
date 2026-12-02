# Layered Architecture: aturan bisnis yang bocor (Lesson 3.1)

Jalankan dari folder ini:

```
java Demo.java
```

Yang dilihat: checkout menolak order 500, import massal meloloskannya. Setelah aturan pindah ke `Order`, objek order yang tidak valid tidak bisa dibuat.

Batasnya: `OrderRepository` masih menerima `OrderRow` mentah. Di aplikasi nyata, repository harus menerima `Order`, bukan row atau angka lepas, supaya jalan pintasnya tertutup.
