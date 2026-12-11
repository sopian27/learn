# Domain-Driven Design: Tactical Design

   # Entity vs Value Object

   Entity = identitasnya tetap, meskipun datanya berubah.

   Value Object = tidak peduli objeknya yang mana, yang penting nilainya apa.

   jangan di lakukan:
   1. @Data Lombok di @Entity: equals/hashCode ikut semua field, termasuk relasi lazy.
   2. Semua dijadiin entity karena "tiap tabel butuh id". Bentuk tabel bukan bentuk domain; value object bisa disimpan sebagai @Embeddable.
   3. Value object dikasih setter, lalu satu Address dipakai dua order dan dua-duanya ikut berubah.

   kapan membutuhkan equals() dan hashCode():
   equals()	: Menentukan apakah dua Entity dianggap sama
   hashCode() : Menentukan kelompok/lokasi objek dalam struktur hash

   1. Saat menggunakan HashSet
   2. Saat menggunakan HashMap
   3. Saat membandingkan Entity

   Tes Feynman: entity dikenali dari siapa dia, value object dari apa isinya.

   Aturan Emas: Sebelum nulis equals(), tanya dulu apa yang bikin benda ini tetap "dia".

   Terapin: saat review PR ada @Data atau equals hasil generate, minta penulisnya jawab pertanyaan itu.

   # Aggregate & Aggregate Root

   Aggregate = sekumpulan objek yang harus konsisten bareng.

   Aggregate root = satu entity yang jadi pintu masuknya.

   Order (root)  ── id, version, limit
   ├── OrderLine     cuma diubah lewat Order
   ├── OrderLine
   └── customerId    cuma id, bukan objek Customer

   - Order → pintu masuk untuk mengubah data order.
   - OrderLine → tidak boleh diubah langsung dari luar Order.
   - customerId → cukup simpan ID Customer, bukan seluruh objek Customer.

   Invariant adalah aturan bisnis yang harus selalu benar.

   Contoh:
   Order.total <= Order.limit

   jangan di lakukan:
   1. Batas aggregate ngikutin relasi tabel atau @OneToMany, bukan invariant.
   2. Root cuma ngasih getLines() yang mutable, jadi aturan bisa dilompati.
   3. Satu @Transactional ngubah tiga aggregate karena "sekalian aja".

   Tes Feynman: yang aturannya nyatu, ditulis lewat satu pintu, dan pintunya sekecil mungkin.

   Aturan Emas: Tentukan batas dari aturan yang gak boleh dilanggar, bukan dari data yang kelihatannya berhubungan.

   Terapin: pas desain entity baru, tulis dulu invariant-nya satu kalimat sebelum nulis @OneToMany.

   # Domain Event

   Domain event = fakta bisnis yang sudah terjadi, past tense, immutable, lahir dari aggregate.

   Domain event itu internal. Yang keluar service adalah integration event dengan kontrak berversi.

   AFTER_COMMIT cegah efek dari transaksi batal.

   Outbox cegah event hilang.

   Idempotency tahan duplikat.

   1. Domain Event = fakta bisnis yang sudah terjadi.
   2. Aggregate menghasilkan event ketika state berubah.
   3. Integration Event = versi event untuk komunikasi antar-service.

   Analogi sederhananya: Domain Event adalah berita internal kantor bahwa pembayaran sudah berhasil. Integration Event adalah berita resmi yang dikirim ke kantor cabang lain.

   Tes Feynman: catat apa yang sudah terjadi, biar yang peduli bereaksi tanpa bisa membatalkannya.

   Pisahkan yang harus berhasil sekarang dari yang boleh menyusul.

   Terapin: sebelum nambah satu panggilan ke dalam transaksi, tanya apa yang batal kalau panggilan itu gagal.

   # Repository pattern (DDD version, bukan Spring Data generik)

   Repository DDD: satu per aggregate root, ambil dan simpan utuh.

   repository = pintu satu-satunya buat ambil dan simpan aggregate.

   Aggregate = sekelompok objek yang aturannya harus dijaga bareng. Contoh: Order + OrderLine. Aturan: total order nggak boleh lewat limit.

   aturannya:
   1. Satu repository per aggregate root, bukan per tabel.
   2. Yang keluar masuk selalu aggregate utuh, bukan potongannya.
   3. Interface-nya tinggal di domain, implementasinya di infrastructure.

   jangan di lakukan:
   1. Bikin OrderLineRepository "cuma buat baca", lalu enam bulan kemudian ada yang manggil save() di situ.
   2. Bikin BaseRepository<T> berisi semua CRUD, jadi setiap aggregate otomatis punya deleteAll().
   3. Naruh aturan bisnis di repository. Dia cuma ambil dan simpan; yang mikir aggregate-nya.

   Tes Feynman: repository adalah satu-satunya pintu buat ambil dan simpan sekumpulan data yang harus selalu konsisten, secara utuh.

   Aturan Emas: Jangan andalkan orang ingat aturan; tutup jalan yang bikin aturan itu bisa dilewati.

   Terapin: waktu nemu bug "lupa manggil validasi", cari pintu sampingnya, jangan cuma tambah validasi di tempat kedua.

   # Anti-Corruption Layer implementasi nyata

   ACL adalah satu lapisan yang menerjemahkan model luar ke model domain lu: interface di domain, client dan translator di infrastructure.

   A. Interface (Port) — Domain
   Tugas: Mendefinisikan kebutuhan domain menggunakan bahasa bisnis kita sendiri.

   B. Client / Adapter — Infrastructure
   Tugas: Menghubungkan domain dengan sistem legacy.

   C. Translator — Infrastructure
   Tugas: Mengubah model dan makna data legacy menjadi model domain kita.

   jangan di lakukan:
   1. DTO legacy tetap jadi return type interface domain. Namanya ACL, isinya terowongan.
   2. Translator pakai default yang nebak ("anggap aja unpaid"), jadi perubahan di legacy nggak pernah ketahuan.
   3. Naruh aturan bisnis di ACL. Dia cuma nerjemahin; keputusan "order di atas sekian perlu asuransi" tetap di domain.

   best case:
   1. integrasi ke sistem legacy atau vendor yang modelnya beda jauh dari domain lu.
   2. Lu nggak punya kontrol atas perubahan di sisi sana.

   Tes Feynman: taruh satu penerjemah di perbatasan, supaya bahasa aneh dari luar nggak nular ke dalam rumah.

   Aturan Emas: Kalau nggak paham, berhenti dan bilang; jangan nebak lalu jalan terus.

   Terapin: ketemu nilai status yang nggak ada di dokumentasi, bikin error dan tanya pemiliknya, jangan masukin ke cabang else.


