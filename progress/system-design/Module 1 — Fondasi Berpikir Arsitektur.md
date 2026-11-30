# Fondasi Berpikir Arsitektur

   # Architecture vs Design

   Architecture adalah bagian dari design yang keputusan perubahannya berdampak besar dan membutuhkan biaya besar.

   Cara berpikirnya: pintu dua arah (reversible) dan pintu satu arah (irreversible atau sangat mahal).

   keputusan baru
      |
      +-- salah pun gampang dibalik?  -> putuskan cepat, belajar dari hasil
      |
      +-- mahal dibalik?              -> bandingkan opsi, cari bukti, catat alasan
                                       atau cari cara bikin dia lebih reversible

   Beli fleksibilitas hanya di titik yang kemungkinan berubahnya nyata atau biaya salahnya besar.

   Reversibility turun seiring waktu, karena data dan consumer terus numpuk. //karena udah live, otak atik sangat beresiko apalagi arsitektur.

   real world:
   Amazon: di surat ke pemegang saham tahun 2015, Jeff Bezos membedakan keputusan Type 1 (pintu satu arah, harus hati-hati) dan Type 2 (pintu dua arah, putuskan cepat). Poinnya: organisasi besar gampang jadi lambat karena memperlakukan semua keputusan seperti Type 1.

   Startup biasanya boleh agak longgar karena data dan consumer masih sedikit. Enterprise lebih ketat karena satu kontrak bisa dipakai puluhan tim. Tapi ID, format uang, dan model data tetap layak dipikirin serius sejak hari pertama.

   jangan di lakukan:
   1. Nganggep architecture = gambar kotak-kotak atau pilih microservices.
   2. Debat panjang soal hal yang murah diubah, lalu skip yang nempel di data
   3. Bilang "nanti tinggal ganti" tanpa ngecek siapa yang udah bergantung.

   Tes Feynman: Architecture itu pilihan yang susah dan mahal kalau mau diubah belakangan.

   Aturan Emas: Sebelum nanya "mana yang paling bagus", tanya dulu "berapa mahal kalau gua salah".

   Terapin: pas planning, sebut biaya baliknya sebelum mulai debat opsi.

   # Architecture characteristics ("-ilities")

   Characteristic menjelaskan sebaik apa sistem harus bekerja, bukan fiturnya.

   Scalability : Beban naik, masih kuat?
   Availability : Bisa dipakai saat dibutuhkan?
   Maintainability : Gampang diubah dengan aman?
   Testability : Gampang dibuktikan benar?

   Aturan praktisnya tiga langkah: pilih beberapa yang paling penting (3 cukup), kasih angka, tulis yang dikorbankan.

   jangan cari architecture terbaik, cari yang trade-off-nya paling bisa diterima.

   jangan di lakukan:
   1. Nulis daftar sepuluh "-ility" yang semuanya "high".
   2. Pakai kata sifat tanpa angka dan tanpa kondisi beban.
   3. Ngejar scalability untuk traffic yang belum ada, dibayar dengan maintainability hari ini.

   Tes Feynman: Nentuin sifat sistem itu milih apa yang paling penting dan rela ngalah di sisanya.

   Aturan Emas: Kalau semua prioritas, berarti belum ada prioritas.

   Terapin: pas dikasih requirement "harus cepat, aman, dan fleksibel", minta urutan tiga teratas plus angkanya.

   # Trade-off analysis

   Fondasi Berpikir Arsitektur
   1. Tulis keputusannya sebagai pertanyaan : "Gimana notifikasi dikirim setelah order dibayar?"
   2. syarat mati : Opsi yang gagal langsung coret
   3. kriteria dan bobot :  diambil dari characteristic teratas. Tentuin bobot sebelum kasih skor, biar gak diatur mundur.
   4. Skor 2-3 opsi, tiap skor punya alasan.
   5. Tulis yang dikorbankan dan kapan pilihan ini berubah.

   real world:
   Design doc di Google umum punya bagian "Alternatives considered": opsi yang ditolak ditulis beserta alasannya.

   Startup biasanya cukup satu tabel kecil di halaman design doc.

   jangan di lakukan:
   1. Cuma bawa satu opsi serius, sisanya orang-orangan sawah biar gampang ditolak.
   2. Ngutak-atik bobot sampai opsi favorit menang.
   3. Nulis kelebihan pilihan, tapi gak nulis harganya.

   Tes Feynman: Trade-off analysis itu nyoret yang gak mungkin, lalu milih berdasarkan hal yang udah disepakati penting.

   Aturan Emas: Sepakati dulu ukurannya, baru adu opsinya.

   Terapin: pas dua orang ngotot soal tool, tanya "kita lagi ngoptimalin apa?".

   # Architecture Decision Record (ADR)

   ADR adalah file teks pendek, satu keputusan satu file, disimpan bareng kode. Format Michael Nygard (2011):

   title : frasa pendek, bernomor
   "1. Tabel job untuk notifikasi order"

   status : proposed, accepted, deprected, superseded
   "Accepted"
   
   context : fakta dan tekanan saat itu, termasuk yang saling tarik
   "Vendor bisa mati, tim belum pegang Kafka"

   decision : Kalimat aktif: "Kami akan..."
   "Kami akan menulis job satu transaksi dengan order"

   Consequences : Semua akibat, yang enak dan yang gak
   "Worker polling, pengiriman harus idempotent"

   kapan di tulis:
   1. ireversibble (susah di balik) seperti : kontrak API, database, event
   2. ada opsi masuk akal yang ditolak
   3. bakal menimbulkan pertanyaan buat orang baru

   Jaga pendek: Nygard menyarankan satu sampai dua halaman.

   jangan di lakukan:
   1. Cuma nulis keputusannya, tanpa context. Delapan bulan lagi gak ada gunanya.
   2. Consequences isinya pujian doang.
   3. Ngedit ADR lama biar kelihatan dari dulu udah bener.
   4. nama variabel, library kecil yang gampang diganti, hal yang sudah diatur standar tim.

   Tes Feynman: ADR itu catatan pendek tentang sebuah pilihan dan alasannya, buat orang yang datang belakangan. 

   adr itu ibarat poneglyph buat seseorang di masa depan.

   Aturan Emas: Tulis alasannya selagi masih ingat, bukan setelah ditanya.

   Terapin: habis rapat yang mutusin sesuatu yang mahal, tulis ADR di hari yang sama.

   # C4 Model

   C4 punya empat level zoom: Context, Container, Component, Code.

   System Context Diagram

      Pertanyaan yang dijawab: Sistem kita berinteraksi dengan siapa saja?

      Di level ini, kita belum peduli apakah aplikasinya menggunakan Java, Spring Boot, atau PostgreSQL.

            [Pelanggan]
                  |
                  | Membuat pesanan
                  v
         +-------------------+
         |                   |
         |  Order Management |
         |      System       |
         |                   |
         +-------------------+
                  |
                  | Mengirim notifikasi
                  v
         [Notification Service]

      Penjelasan:
      - Pelanggan: pengguna yang membuat pesanan.
      - Order Management System: sistem yang kita bangun.
      - Notification Service: sistem eksternal untuk mengirim notifikasi.
      Kapan berguna?
      - Menjelaskan sistem kepada stakeholder.
      - Menentukan batas tanggung jawab sistem.
      - Mengidentifikasi ketergantungan dengan sistem eksternal.

   Container Diagram
      Pertanyaan yang dijawab: Aplikasi apa saja yang membentuk sistem dan bagaimana mereka berkomunikasi?

      Sekarang kita zoom ke dalam Order Management System.

                  +---------------------------+
                  |   Order Management System |
                  |                           |
      [Pelanggan]  |   +-------------------+   |
         ------->|   |    Order API      |   |
                  |   |  Spring Boot      |   |
                  |   +--------+----------+   |
                  |            |              |
                  |            | SQL           |
                  |            v              |
                  |   +-------------------+   |
                  |   |    PostgreSQL     |   |
                  |   +-------------------+   |
                  |            ^              |
                  |            |              |
                  |   +--------+----------+   |
                  |   | Notification     |   |
                  |   | Worker            |   |
                  |   | Spring Boot       |   |
                  |   +-------------------+   |
                  |            |              |
                  +------------|--------------+
                              |
                              v
                     [Notification Service]

      Penjelasan:
      Container	Teknologi	Tanggung jawab
      Order API	Spring Boot	Menerima dan mengelola pesanan
      PostgreSQL	PostgreSQL	Menyimpan data pesanan
      Notification Worker	Spring Boot	Memproses pengiriman notifikasi


      Catatan: Worker membaca data pekerjaan dari PostgreSQL dalam contoh sederhana ini.

      Kapan berguna?
      - Menentukan teknologi yang digunakan.
      - Memahami komunikasi antaraplikasi.
      - Menentukan deployment.
      - Memahami tempat penyimpanan data.

   Component Diagram
      Pertanyaan yang dijawab: Bagaimana struktur internal sebuah aplikasi?

      Sekarang kita zoom ke dalam satu container, yaitu Order API.
       +--------------------------------+
       |           Order API            |
       |                                |
       |  +--------------------------+  |
       |  |     OrderController      |  |
       |  +------------+-------------+  |
       |               |                |
       |               v                |
       |  +--------------------------+  |
       |  |       OrderService       |  |
       |  +------------+-------------+  |
       |               |                |
       |               v                |
       |  +--------------------------+  |
       |  |     OrderRepository      |  |
       |  +------------+-------------+  |
       |               |                |
       +---------------|----------------+
                       |
                       v
                 [PostgreSQL]

      Penjelasan:
      Component	Tanggung jawab
      OrderController	Menerima HTTP request
      OrderService	Menjalankan business logic
      OrderRepository	Mengakses database

      Kapan berguna?
      - Menjelaskan pembagian tanggung jawab.
      - Menentukan lokasi business logic.
      - Mengidentifikasi dependency.
      - Membantu developer memahami struktur aplikasi.

   Code Diagram
      Pertanyaan yang dijawab: Bagaimana detail implementasi di level kode?

      Sekarang kita zoom lebih dalam ke OrderService.

      Contohnya, relasi class:

       +----------------------+
       |     OrderService     |
       +----------------------+
       | - repository         |
       +----------------------+
       | + create()           |
       | + cancel()           |
       +----------+-----------+
                  |
                  | uses
                  v
       +----------------------+
       |   OrderRepository    |
       +----------------------+
       | + save()             |
       | + findById()         |
       +----------------------+
                  |
                  | extends
                  v
       +------------------------------+
       | JpaRepository<Order, Long>   |
       +------------------------------+

       Kapan berguna?
      - Menjelaskan relasi class.
      - Membahas implementasi tertentu.
      - Membantu memahami desain kode yang kompleks.
      Biasanya level ini tidak perlu dibuat manual karena IDE bisa membantu menampilkan struktur kode.

   jangan di lakukan:
   1. Panah tanpa label, atau cuma "uses".
   2. Bikin empat level penuh, lalu gak ada yang ngerawat.

   Tes Feynman: gambar sistem lu sedetail yang dibutuhkan pembacanya, jangan lebih.

   Aturan Emas: Tentukan siapa pembacanya sebelum menggambar kotak pertama.

   Terapin: sebelum buka tool diagram, tulis satu kalimat, "diagram ini buat siapa, jawab pertanyaan apa."

