# Giving Effective Feedback

   # Severity labeling (blocking vs nit vs suggestion)

   Komentar tanpa label bikin bug serius dan urusan selera kelihatan setara.

   format conventions:
      <label> (<decorations>): <subject>

      <discussion: kenapa, dan apa usulannya>

      Contoh Conventional Comments saat code review:

         ### 1. `issue` — Ada masalah nyata
         ```text
         issue (blocking): Connection bisa bocor

         Jika terjadi exception, connection tidak dikembalikan ke pool.
         Gunakan try-with-resources agar connection selalu ditutup.
         ```

         ### 2. `suggestion` — Usulan perbaikan
         ```text
         suggestion (non-blocking): Pertimbangkan menggunakan Set

         Data saat ini menggunakan List, padahal tidak membutuhkan duplikasi.
         Set bisa menghindari data duplikat secara otomatis.
         ```

         ### 3. `nitpick` — Hal sepele
         ```text
         nitpick: Nama variabel kurang jelas

         Sebaiknya gunakan `totalTransaction` daripada `total`.
         Agar lebih mudah dipahami.
         ```

         ### 4. `question` — Meminta klarifikasi
         ```text
         question: Kenapa menggunakan EAGER?

         Apakah relasi ini memang selalu dibutuhkan?
         Jika tidak, apakah bisa menggunakan LAZY untuk menghindari query berlebihan?
         ```

         ### 5. `todo` — Pekerjaan yang perlu dilakukan
         ```text
         todo (blocking): Tambahkan unit test

         Method ini belum memiliki test untuk kondisi input null.
         Tambahkan test untuk memastikan perilakunya sesuai.
         ```

         ### 6. `chore` — Pekerjaan pendukung
         ```text
         chore: Update dokumentasi API

         Endpoint baru belum tercantum di OpenAPI.
         Tambahkan dokumentasi request dan response.
         ```

         ### 7. `praise` — Apresiasi
         ```text
         praise: Penanganan concurrency sudah bagus

         Penggunaan AtomicInteger menghindari race condition
         saat beberapa thread mengakses counter secara bersamaan.
         ```

         **Intinya:**
         - `issue` → Ada yang salah.
         - `suggestion` → Ada yang bisa lebih baik.
         - `nitpick` → Hal kecil.
         - `question` → Minta penjelasan.
         - `todo/chore` → Ada pekerjaan.
         - `praise` → Ada yang bagus.
      
      jangan di lakukan:
      1. Semua jadi blocking. Author berhenti percaya labelnya, review molor.
      2. Bug serius dibungkus pertanyaan sopan. Kalau lu tahu itu bug, tulis issue, bukan "gimana ya?".
      3. nit: numpuk 20 biji. Label non-blocking tetap makan perhatian. Pilih, atau otomatisasi.

      Tes Feynman: kasih tahu bukan cuma apa yang salah, tapi seberapa penting itu dibenerin sekarang.

      Aturan Emas: Jangan suruh orang lain nebak seberapa mendesak maksud lu.

      Terapin: sebelum kirim komentar review atau chat minta tolong ke tim, tulis "wajib sebelum merge" atau "opsional".

   # Menulis feedback yang mendidik, bukan menghakimi

      Vonis bikin author nambal komentar; sebab-akibat bikin author benerin masalah.

      kerangkan empat bagian:
      1. observasi : apa yang terjadi di kode
      2. dampak :  kenapa itu penting
      3. usulan : jalan keluarnya apa
      4. ruang : apa mungkin ada yang saya belum tahu ?

      Polanya: subjeknya kode atau perilaku, bukan orangnya, dan selalu ada "karena".

      jangan di lakukan:
      1. Sopan tapi kabur. "Mungkin bisa dipertimbangkan lagi ya" untuk bug duit. Ramah bukan berarti samar.
      2. Ceramah. Lima paragraf teori buat satu baris kode. Kasih intinya, sisanya taruh link.
      3. Menyimpulkan orangnya. "Kurang teliti" itu tebakan soal karakter, bukan temuan di kode.

      Tes Feynman: jelasin apa yang bakal kejadian dan kenapa, supaya lain kali orangnya bisa lihat sendiri.

      Aturan Emas: Kritik perbuatannya, jelaskan akibatnya, sisakan ruang buat orangnya menjawab.

      Terapin: waktu rekan telat ngirim hasil, bilang "tes gua mundur sehari karena API-nya belum ada, ada kendala apa?" daripada "lu selalu telat".      

   # Menangani disagreement/pushback secara diplomatis

      Pertimbangkan dulu author benar; kalau iya, akui dan tutup.

      Langkah pertama: cek dulu apakah author yang benar. Mereka sering lebih dekat ke kodenya. Kalau argumennya masuk akal, bilang terus terang dan tutup.

      kalau masih belum sepakat:
      1. Ulang argumen mereka
      2. Pisahin yang disepakati
      3. Bawa bukti baru
      4. Sebut apa yang bisa ngubah pendapat lu

      jangan di lakukan:
      1. Ngulang komentar yang sama lebih keras. Nggak ada informasi baru, nggak ada alasan buat berubah.
      2. Approve sambil dongkol. Risikonya masuk codebase, ganjelannya juga nggak hilang.
      3. Diem-diem lapor ke atasan. Author ngerasa dijebak, review berikutnya jadi defensif.

      Tes Feynman: jangan adu yakin, cari hal yang bisa kalian cek berdua.

      Aturan Emas: Dengerin sampai lu bisa ngulang alasan mereka, baru bantah pakai sesuatu yang bisa dicek.

      Terapin: waktu estimasi lu ditolak di planning, ulang dulu keberatannya, lalu tunjukin data task serupa.

   # Mereview junior vs senior vs peer secara berbeda

      Standar sama untuk semua; yang disesuaikan cara dan porsi penjelasan.

      junior : Jelaskan alasan, kasih contoh, tandai mana yang wajib
      peer : Diskusi trade-off, to the point
      senior : Tanya asumsi, edge case, dampak ke sistem lain

      jangan di lakukan :
      1. Rubber stamp buat senior. Pengalaman ngurangin peluang salah, nggak ngilangin.
      2. Nulis ulang kode junior lewat komentar. PR cepat beres, orangnya nggak belajar.
      3. Nada beda kelas. Ke senior super sopan, ke junior memerintah. Orang lain baca thread-nya.

      Tes Feynman: satu standar buat kodenya, penjelasan yang pas buat orangnya.

      Aturan Emas: Periksa kodenya tanpa lihat jabatan, jelaskan temuannya sambil lihat orangnya.

      Terapin: waktu angka di laporan atasan nggak cocok, cek dengan teliti lalu tanyakan dengan angka pembandingnya, jangan diam karena sungkan.
