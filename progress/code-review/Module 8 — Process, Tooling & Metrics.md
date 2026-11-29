# Process, Tooling & Metrics

   # Disiplin ukuran/scope PR

    Ukuran = berapa banyak yang harus dibaca. 
    
    Scope = berapa banyak tujuan yang dibawa. 
    
    Ukuran dan scope beda; dua-duanya harus dijaga.

   sekitar 100 baris biasanya ukuran yang wajar dan 1000 baris biasanya kegedean.

   teknik:
   Pisah Refactor Dulu
      Pisahkan perubahan struktur kode dari perubahan perilaku aplikasi.
      - PR 1: Rapikan kode tanpa mengubah hasil atau behavior.
      - PR 2: Implementasikan fitur atau perubahan behavior.
      Contoh: Pindahkan logic dari Controller ke Service terlebih dahulu. Setelah merge, baru ubah logic bisnisnya.

      Tujuan: Memudahkan review dan mengurangi risiko bug.

   Stacked PR
      Buat beberapa PR yang saling bergantung. PR berikutnya menggunakan hasil dari PR sebelumnya.
      - PR 1: Buat struktur dasar.
      - PR 2: Tambahkan business logic berdasarkan PR 1.
      - PR 3: Tambahkan API berdasarkan PR 2.
      Tujuan: Memecah perubahan besar menjadi bagian kecil yang mudah direview.

   Vertical Slice
      Implementasikan fitur secara end-to-end dalam satu alur kecil, dari API sampai database.

      Contoh: Membuat fitur registrasi user:
      - Controller menerima request.
      - Service memproses registrasi.
      - Repository menyimpan user.
      - Database menyimpan data.
      Tujuan: Menghasilkan fitur kecil yang sudah bisa digunakan, bukan menyelesaikan satu layer sekaligus.

   Feature Flag
      Gunakan kondisi (flag) untuk mengaktifkan atau menonaktifkan fitur tanpa perlu deploy ulang.

      Contoh:
      if (featureFlag.isEnabled("new-payment")) {
         newPaymentService.process();
      } else {
         oldPaymentService.process();
      }

      Fitur baru sudah masuk production, tetapi belum aktif untuk pengguna.

      Tujuan: Memisahkan proses deployment dengan perilisan fitur.

   Expand and Contract
      Teknik mengubah database schema secara bertahap agar aplikasi lama dan baru tetap kompatibel.

      Contoh: Mengganti kolom fullname menjadi full_name.
      1. Expand: Tambahkan kolom full_name.
      2. Migrate: Salin data dari fullname ke full_name.
      3. Switch: Ubah aplikasi agar menggunakan full_name.
      4. Contract: Hapus kolom fullname setelah tidak digunakan.
      Tujuan: Menghindari downtime dan menjaga kompatibilitas selama deployment.

   jangan di lakukan:
   1. Test ditaruh di PR terpisah "nanti". Reviewer jadi nggak punya bukti behavior-nya benar.
   2. Mecah per layer (semua entity, lalu semua service). Tiap PR nggak bisa dinilai sendirian.
   3. Hitung baris mentah, padahal setengahnya lock file.

   Tes Feynman: kalau yang dicek kebanyakan, yang dicek sebenarnya cuma sedikit.

   Aturan Emas: Susun PR buat orang yang harus membacanya, bukan buat orang yang menulisnya.

   Terapin: begitu mau ngetik "sekalian" di tengah task, catat di issue baru dan buka branch lain.

   # Static analysis sebagai first line of defense (SonarQube, Checkstyle/PMD/SpotBugs)

   Static analysis = tool yang baca kode (source atau bytecode) tanpa menjalankannya, lalu nyocokin ke pola yang diketahui bermasalah. Mesin nggak capek dan nggak sungkan. Manusia disimpan buat hal yang butuh konteks.

   jangan di lakukan:
   1. Nyalain semua rule dari hari pertama, lalu semua orang belajar mengabaikan hasilnya.
   2. Ngejar skor dashboard: nambah @SuppressWarnings massal biar hijau.
   3. Rule cuma jalan di laptop, nggak di CI.

   Tes Feynman: mesin ngecek yang polanya sudah dikenal, orang ngecek apakah maksudnya benar.

   Aturan Emas: Kalau mesin bisa mengeceknya, jangan habiskan perhatian manusia di situ.

   Terapin: komentar yang sama lu tulis tiga kali, ubah jadi rule di CI.

   # CI quality gate & review SLA

   Quality gate = syarat yang dicek mesin dan harus lulus sebelum merge. Kuncinya di kata "harus". Job CI yang hasilnya boleh diabaikan itu laporan, bukan gate. Di GitHub, ini dipasang lewat branch protection atau ruleset dengan required status checks.

   Review SLA = kesepakatan tim soal waktu balas. Bedakan respons pertama dengan selesai di-merge. Yang dijanjiin yang pertama, karena itu yang bisa dikontrol reviewer.

   syarat:
   1. Compile dan test lulus
   2. Nggak ada temuan serius baru
   3. Coverage kode baru minimal sekian persen
   4. Secret scan bersih
   5. Minimal satu approval

   jangan di lakukan:
   1. Gate dipasang di seluruh kode lama sekaligus, jadi semua PR merah.
   2. Coverage dikejar sebagai angka: test tanpa assertion.
   3. SLA ditulis tapi nggak ada yang tahu siapa reviewer-nya.

   Tes Feynman: mesin yang menahan yang jelas salah, janji waktu yang menjaga orang nggak nunggu tanpa ujung.

   Aturan Emas: Aturan yang penting dibuat otomatis, janji yang penting dikasih batas waktu.

   Terapin: kalau nggak bisa bantu hari ini, bilang kapan lu bisa, jangan diam.

   # Metrik review (turnaround time, defect escape rate)

   Aturan Emas: Pakai angka buat memperbaiki sistem, bukan buat menghakimi orang.

   Terapin: waktu angka memburuk, tanya "apa yang menghambat?", bukan "siapa yang lambat?".

