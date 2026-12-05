# Domain-Driven Design: Strategic Design

   # Ubiquitous Language

   Ubiquitous Language = satu bahasa bersama yang dipakai developer dan orang business, di rapat, dokumen, tiket, dan kode. Bukan kamus teknis buat developer, dan bukan istilah business yang diterjemahkan sembarangan ke Inggris.

   cara kerjanya :
   1. Dengerin kata yang dipakai orang business
   2. Pakai kata itu persis di class, method, enum
   3. Kalau ada kata ambigu, tanya dan putuskan satu arti
   4. Kalau kode dan obrolan beda kata, salah satunya diubah
   5. Catat di glossary singkat

   real world:
   Tim yang menerapkan DDD, seperti di banyak perusahaan e-commerce dan fintech, biasanya menjaga glossary per tim dan membiasakan nama di kode sama dengan nama di dokumen produk.

   jangan di lakukan:
   1. Developer bikin istilah sendiri (flag, type2, process()) lalu "menerjemahkan" ke business di tiap rapat.
   2. Satu kata dipakai untuk beberapa kejadian (close, update, status).
   3. Glossary dibuat sekali di wiki lalu gak pernah dicocokkan dengan kode.
   4. Memaksa satu arti untuk satu kata di seluruh perusahaan.

   Tes Feynman: pakai kata yang sama untuk hal yang sama, di obrolan dan di kode.

   Aturan Emas: Kalau dua orang pakai kata yang sama, pastikan mereka membayangkan hal yang sama.

   Terapin: waktu dengar kata ambigu seperti "closed" atau "selesai" di rapat, tanya "maksudnya kejadian yang mana?" sebelum nulis kode.

   # Bounded Context

   # Context Mapping

   # Subdomain

   # Event Storming sebagai teknik discovery


