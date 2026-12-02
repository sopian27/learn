# Clean Architecture: dependency rule (Lesson 3.4)

Jalankan dari folder ini:

```
java Demo.java
```

Yang dilihat: use case lama mengembalikan `HttpResponse`, jadi lingkaran dalam kenal HTTP. Use case baru memanggil output boundary miliknya sendiri, dan REST serta console cuma beda presenter.

Batasnya: semua kelas ada di satu file supaya ringkas. Di proyek nyata, entity, use case, dan boundary ada di package dalam, presenter dan controller di luar, dan ArchUnit menjaga arah import.
