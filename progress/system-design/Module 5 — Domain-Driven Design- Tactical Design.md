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

   
   

   # Repository pattern (DDD version, bukan Spring Data generik)

   # Anti-Corruption Layer implementasi nyata


