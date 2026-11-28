# Architecture & Design-Level Review (Expert Territory)

   # Cara mereview design doc/RFC

   Review dari luar ke dalam: problem, goals, asumsi, alternatif, 
   failure, rollback, baru detail.

   Dari luar ke dalam maksudnya adalah mereview desain dari hal yang paling besar dan mendasar, kemudian secara bertahap masuk ke hal yang lebih teknis.

   Bayangkan kamu sedang memeriksa sebuah rumah.
      - Apakah rumah ini memang perlu dibangun?
      - Apakah fungsinya sudah jelas?
      - Apakah tanah dan anggarannya cukup?
      - Apakah desain bangunannya tepat?
      - Bagaimana kalau terjadi kebakaran atau gempa?
      - Bagaimana proses perbaikannya?
      - Baru periksa kabel, pipa, pintu, dan material.

   Fokus ke keputusan yang susah dibalik, dan label tiap komentar.

   Yang paling berbahaya biasanya bagian yang nggak ada di dokumen.

   Problem — Masalah siapa ini, buktinya apa?
      Tujuan: Memastikan masalahnya nyata sebelum membahas solusi.
      - Siapa yang mengalami masalah?
      - Apa bukti masalahnya?
      - Seberapa sering terjadi?
      - Apa dampaknya?
      Contoh:

      API reporting lambat hingga 15 detik karena query membaca jutaan transaksi.

      Komentar:
      blocking — Tunjukkan metrics response time dan bukti bottleneck database sebelum memilih solusi Kafka.

   Goals & Non-Goals — Apa yang diselesaikan dan tidak?
      Tujuan: Membatasi scope pekerjaan.
      - Goals: Apa hasil yang ingin dicapai?
      - Non-Goals: Apa yang sengaja tidak dikerjakan?
      Contoh:

      Goals:
      - Response time maksimal 3 detik.
      - Mendukung 100.000 transaksi/jam.
      Non-Goals:
      - Tidak membuat dashboard baru.
      - Tidak mengubah sistem transaksi utama.
      Komentar:
      question — Apakah export Excel termasuk scope fitur ini?

   Asumsi & Angka — Load, ukuran data, latency target berapa?
      Tujuan: Memastikan desain berdasarkan angka realistis.

      Periksa:
      - RPS (Request Per Second).
      - Jumlah data.
      - Concurrent users.
      - Latency P95.
      - Data growth.
      - Retention period.
      Contoh:
      Daily transaction : 2 juta
      Peak traffic      : 500 RPS
      Concurrent users  : 1.000
      Latency P95       : < 3 detik
      Retention         : 2 tahun

      Komentar:
      question — Angka 500 RPS berasal dari production metrics atau estimasi?

   Alternatives — Kenapa bukan cara lebih sederhana?
      Tujuan: Memastikan solusi yang dipilih memang paling tepat.

      Periksa alternatif:
      Solusi: Pertimbangan
      SQL Optimization : Tidak menambah infrastruktur
      Index : Mempercepat query tertentu
      Redis : Mengurangi query database
      Materialized View : Mempercepat reporting
      Kafka : Pemrosesan asynchronous

      Contoh:

      Penulis memilih Kafka untuk mengatasi query lambat.

      Komentar:
      suggestion — Apakah optimasi SQL dan index sudah dicoba sebelum menambah Kafka?

   Failure Mode — Kalau dependency mati 10 menit, terus apa?
      Tujuan: Memastikan sistem tetap aman ketika terjadi kegagalan.

      Periksa:
      Failure : Pertanyaan
      Database down: Bagaimana recovery?
      Redis down: Apakah aplikasi tetap berjalan?
      Kafka down: Apakah message hilang?
      Consumer crash: Bagaimana melanjutkan proses?
      Duplicate message: Bagaimana mencegah duplikasi?
      Timeout: Apakah ada retry dan timeout limit?

      Contoh:

      Kafka mengirim ulang message karena consumer crash.

      Komentar:
      blocking — Bagaimana consumer menjamin idempotency agar transaksi tidak diproses dua kali?

   Rollout & Rollback — Cara mundurnya gimana?
      Tujuan: Memastikan deployment aman dan bisa dipulihkan.

      Periksa:
      - Deployment bertahap atau langsung?
      - Ada feature flag?
      - Bagaimana monitoring?
      - Bagaimana rollback aplikasi?
      - Bagaimana rollback database?
      - Bagaimana nasib data baru setelah rollback?
      Contoh:

      Deployment schema baru menambahkan kolom cluster.

      Komentar:
      blocking — Apakah aplikasi versi lama tetap kompatibel dengan schema baru? Bagaimana menangani data yang sudah terlanjur masuk?

   Detail Desain — Schema, Contract, Naming
      Tujuan: Memastikan detail implementasi benar setelah keputusan besar disepakati.

      Periksa:
      Area : Yang dicek
      Database : Schema, index, constraint
      API: HTTP method, request, response
      Kafka: Event format, partition key
      Java: Class responsibility, naming
      Security: Authentication, authorization
      Testing: Unit, integration, failure testing

      Contoh:
      CREATE TABLE transaction_report (
         id BIGSERIAL PRIMARY KEY,
         transaction_id VARCHAR(100) NOT NULL
      );

      Komentar:
      suggestion — Tambahkan unique constraint pada transaction_id jika satu transaksi hanya boleh memiliki satu record.

   Label Komentar Review
      blocking : Ada masalah serius
      question : Butuh penjelasan
      suggestion : Rekomendasi perbaikan

   Reversibility — Mana yang sulit dibalik?
      Tujuan: Memprioritaskan energi review pada keputusan yang biaya perubahannya mahal.
      Sulit dibalik (High Impact)	Mudah dibalik (Low Impact)
      Database schema	Nama class
      Public API contract	Nama method
      Pilihan datastore	Nama variabel
      Kafka event format	Struktur package internal
      Authentication mechanism	Format log internal

      Contoh:

      Mengubah Kafka event format setelah digunakan 10 consumer jauh lebih mahal daripada mengganti nama private method.

      Prinsip: Semakin mahal biaya perubahan, semakin serius review-nya.

   Kapan butuh RFC:
      perubahan lintas service, susah dibalik, atau ada beberapa pendekatan yang masuk akal.
   
   jangan di lakukan:
   1. Sibuk di naming dan typo, sementara problem statement-nya belum pernah ditanya.
   2. Review dengan "kalau gua sih pakai X" tanpa nyambungin ke goal atau constraint.
   3. Review datang setelah kodenya sudah 80% jadi.

   Tes Feynman: cari kesalahan besar selagi memperbaikinya masih tinggal mengubah tulisan.

   Aturan Emas: Review dulu yang tidak ditulis, baru yang ditulis.

   Terapin: sebelum scroll ke diagram RFC berikutnya, tulis "kalau ini gagal di tengah, apa yang terjadi?"

   # Menilai trade-off arsitektur (bukan "benar/salah" tapi "cocok untuk konteks ini?")

   Nilai desain terhadap konteks yang tertulis, bukan terhadap idealisme.

   Bandingin opsi di sumbu yang sama dan sebut harganya, termasuk biaya operasional.

   cocok untuk konteks ini, dan harganya apa?

   1. kunci constraint, pakai angka. Load, latency target, toleransi data basi, availability, ukuran tim, deadline.
   2. bandingin opsi di sumbu yang sama.
      - freshness
      - third party down
      - latency
      - operasional
      - effort awal
   
   real world:
   Amazon punya cara pandang yang terkenal, ditulis Jeff Bezos di surat pemegang saham 2015: keputusan "pintu satu arah" (susah dibalik) diproses hati-hati, "pintu dua arah" diputus cepat. Michael Nygard mempopulerkan ADR: catatan pendek berisi konteks, keputusan, dan konsekuensi, supaya orang setahun lagi tahu kenapa, bukan cuma apa.
   
   jangan di lakukan:
   1. Nolak desain karena "best practice bilang gitu" tanpa nyebut constraint yang dilanggar.
   2. Cuma nulis kelebihan opsi favorit dan kekurangan opsi lawan.
   3. Pakai alasan "biar scalable" tanpa angka load.
   4. kalau ini bug, celah security, atau pelanggaran aturan yang jelas. Itu bukan trade-off, bilang aja salah.

   Tes Feynman: pilihan yang bagus itu yang kekurangannya sanggup lu tanggung di situasi lu.

   Aturan Emas: Sebelum bilang "salah", sebutkan dulu constraint mana yang dilanggar.

   Terapin: waktu gatel nulis "ini harusnya pakai X" di PR, ganti jadi "constraint apa yang bikin pilih ini? Gua khawatir soal Y."

   # Cross-service/cross-team impact review

   Tes Feynman: sebelum ubah sesuatu yang dipakai orang lain, cari dulu siapa mereka dan apa yang mereka anggap tetap.

   Aturan Emas: Sebelum approve perubahan yang keluar dari service lu, sebutkan siapa yang membacanya.

   terapin: di PR yang menyentuh event atau API, minta satu baris "Consumer terdampak: ..." di deskripsi.

   # Menimbang technical debt jangka panjang vs kecepatan delivery

   Nilai utang dari bunganya: seberapa sering disentuh, seberapa parah kalau salah, seberapa susah dibalik.

   jangan di lakukan:
   1. Nyebut semua hal yang nggak disukai sebagai "tech debt".
   2. Tiket TODO tanpa pemilik dan pemicu. Itu bukan rencana.
   3. Minta refactor besar di PR yang kecil dan mendesak.
   4. Nganggap utang gratis karena belum ada insiden.

   Tes Feynman: boleh nunda beres-beres kalau lu tahu ongkos nundanya dan kapan bakal diberesin.

   Aturan Emas: Utang teknis boleh diambil kalau ada nama pemilik dan pemicu bayarnya.

   Terapin: sebelum approve jalan pintas, minta dua baris itu di deskripsi PR.
