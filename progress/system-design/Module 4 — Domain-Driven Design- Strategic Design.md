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

   Bounded Context adalah batas tempat satu model dan bahasa konsisten; kata yang sama boleh beda arti di luar batas.

   jangan di lakukan:
   1. Membuat satu Customer "universal" yang harus memuaskan semua tim.
   2. Memotong batas berdasarkan layer atau tabel (UserService, AddressService), bukan berdasarkan bahasa dan aturan.
   3. Model terpisah, tapi dua context tetap baca-tulis tabel yang sama. Batasnya cuma di gambar.
   
   Tes Feynman: satu kata cukup punya satu arti di satu ruangan, bukan di seluruh gedung.

   Aturan Emas: Sebelum debat definisi siapa yang benar, cek dulu apakah kalian lagi ada di konteks yang sama.

   Terapin: waktu dua tim ribut soal arti "aktif", tanya "dipakai untuk memutuskan apa?" sebelum menambah kolom.

   # Context Mapping

   Context Map = peta yang menunjukkan hubungan antar bounded context: siapa memengaruhi siapa, dan siapa yang menanggung biaya perubahan.

   Dua istilah arah: upstream menyediakan sesuatu, downstream menggunakannya.

   4 pola hubungan antar bounded context dalam DDD (Domain-Driven Design):
   1. Partnership : Dua tim bekerja sama dan menyepakati perubahan model bersama. Contoh interface dan impelementasi nya.

   2. Downstream (Customer) meminta kebutuhan, upstream (Supplier) menyediakan layanan. Contoh Order Service membutuhkan API dari Payment Service.

   3. Conformists : Downstream mengikuti model upstream tanpa mengubahnya.
   Contoh API vendor mengembalikan format yang sama dari upstream, dan tidak ada perubahan sedikitpun di downstream.

   4. Anti-Corruption Layer (ACL) : Downstream menerjemahkan model upstream ke model internalnya sendiri. Contoh API vendor menggunakan nama field yang tidak sesuai domain upstream.

   jangan di lakukan:
   1. Gak pernah menggambar peta. Hubungan antar tim ada, cuma gak ada yang sadar dan gak ada yang memutuskan.
   2. Pasang ACL di semua hubungan, termasuk ke upstream yang bersih dan sama-sama dikontrol. Itu boilerplate tanpa manfaat.
   3. Menganggap pola itu urusan teknis saja. Customer-Supplier dan Partnership itu soal komunikasi dan prioritas antar tim, bukan cuma cara memanggil API.

   Tes Feynman: sebelum dua tim saling bergantung, tentukan siapa yang menyesuaikan diri ke siapa, dan taruh penerjemah di perbatasan kalau bahasanya beda.

   Aturan Emas: Jangan biarkan bahasa sistem lain merembes ke dalam kode lu; terjemahkan di tepi dan gagal keras kalau ada yang gak dikenal.

   Terapin: waktu baca field dari API atau tabel tim lain, tulis satu fungsi penerjemah dan tangani nilai tak dikenal dengan error, jangan default-nya diam.

   # Subdomain

   Core membedakan bisnis, supporting menopang, generic sudah umum.
   
   Strateginya: core dibangun serius, supporting dibangun sederhana, generic dibeli.

   Subdomain = masalah bisnis yang perlu diselesaikan.

   Bounded Context = batas tempat kita menerapkan model dan aturan bisnis dalam kode.

   Contoh: Sistem E-Commerce
      Subdomain (wilayah masalah bisnis):
      - Order: mengelola pesanan.
      - Payment: mengelola pembayaran.
      - Inventory: mengelola stok.

      Bounded Context (batas desain kode):
      - Order Context: punya aturan dan model Order.
      - Payment Context: punya aturan dan model Payment.
      - Inventory Context: punya aturan dan model ProductStock.
   
   Subdomain menjawab "Masalah bisnis apa yang kita selesaikan?"
   
   Bounded Context menjawab "Di mana model dan aturan bisnis kita berlaku?"

   prioritas subdomain:
   1. Core
      	Hal yang membuat bisnis lu unggul dari kompetitor
         Fokus, bangun sendiri dengan serius

   2. Supporting
         Mendukung bisnis berjalan, tapi bukan keunggulan utama
         Buat sederhana

   3. Generic
         Kebutuhan umum yang hampir semua bisnis punya
         Beli atau gunakan solusi siap pakai
   
   real world:
   Netflix menjalankan infrastrukturnya di cloud AWS, sementara sistem rekomendasi dikembangkan sendiri. Pembacaan gua lewat kacamata DDD: infrastruktur umum disewa, pembeda produk dibangun.

   jangan di lakukan:
   1. Menganggap yang paling sulit atau paling seru secara teknis itu core. Ukurannya nilai bisnis.
   2. Semua modul dikasih arsitektur yang sama beratnya, jadi core kebagian perhatian setara CRUD.
   3. Menentukan core sendirian dari meja engineer, tanpa tanya orang bisnis.

   Tes Feynman: kerjakan sendiri dengan sungguh-sungguh hanya bagian yang bikin orang memilih lu.

   Aturan Emas: Sebelum bikin sesuatu, tanya dulu apakah ada orang yang memilih kita karena itu.

   Terapin: waktu mau nulis library atau tool internal sendiri, sebut dulu solusi jadi yang sudah lu cek dan kenapa gak cukup.

   # Event Storming sebagai teknik discovery

   Event Storming adalah cara ngobrol bareng tim untuk memahami alur bisnis dari awal sampai akhir.

   Alur sederhananya:
      1. 🟡 Pembeli melakukan PlaceOrder (Command).
      2. 🟠 Sistem mencatat OrderPlaced (Domain Event).
      3. 🟣 Policy: jika order dibuat, minta pembayaran.
      4. 🔵 Pembeli melakukan PayOrder.
      5. 🟠 Sistem mencatat PaymentReceived.
      6. 🟣 Policy: jika pembayaran diterima, proses pengiriman.
      7. 🟠 Sistem mencatat OrderShipped.

   Fungsi masing-masing sticky note
      🟠 Domain Event : Apa yang sudah terjadi?	OrderPlaced
      🔵 Command : Apa yang ingin dilakukan?	PlaceOrder
      🟡 Actor	: Siapa yang melakukannya?	Pembeli
      🟣 Policy : Kalau terjadi X, selanjutnya apa? Jika dibayar, kirim barang
      🩷 External System : Sistem luar mana yang terlibat?	Payment Gateway
      💗 Hotspot : Apa yang belum jelas atau diperdebatkan?	Batas waktu pembayaran berapa lama?

   jangan di lakukan:
   1. Menulis event teknis (RowInserted, ApiCalled). Kalau orang bisnis gak peduli, itu bukan domain event.
   2. Cuma memetakan happy path, padahal biaya terbesar ada di cabang gagal.
   3. Langsung menganggap tiap kelompok sticky harus jadi microservice. Bounded context bisa tetap satu modul di satu aplikasi.

   Tes Feynman: ceritain apa yang terjadi, urut, bareng orang yang menjalaninya, lalu tanya apa yang bisa gagal di tiap langkah.

   Aturan Emas: Sebelum nanya "data apa yang disimpan", tanya dulu "apa yang terjadi, dan apa yang terjadi kalau itu gak terjadi".

   Terapin: pas terima requirement baru, tulis 5-10 event lampau dan satu cabang gagal tiap event sebelum bikin migration.


