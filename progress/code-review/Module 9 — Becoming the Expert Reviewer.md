# Becoming the Expert Reviewer

   # Mentoring engineer lain lewat proses review

   Naikin bantuan bertahap: pertanyaan, petunjuk, contoh, solusi.

   Pertanyaan :
      arahin mata
      "Kalau ini jalan dua kali, apa yang terjadi?"
   
   petunjuk
      sebut konsep
      "Cek soal idempotency."

   contoh
      tunjuk kode serupa
      "Lihat cara PaymentService nyimpan request id."

   solusi
      kasih kodenya, jelasin alasannya
      "Ini versinya, karena..."

   jangan di lakukan:
   1. Nulis ulang kode author, lalu nganggep itu ngajarin.
   2. Nanya sok Socratic buat hal yang urgent.
   3. Semua PR junior harus lewat lu terus, tanpa rencana lepas.

   Tes Feynman: bantu orang nemuin sendiri masalahnya, supaya lain kali dia nemu tanpa lu.

   Aturan Emas: Perbaiki kodenya hari ini, tapi bekali orangnya buat besok.

   Terapin: sebelum nempel solusi di komentar, tanya dulu "pertanyaan apa yang bikin dia nemu ini sendiri?".

   # Menjalankan review calibration session (menyamakan standar antar reviewer)

   Calibration itu nyamain cara menilai antar reviewer: apa yang dianggap masalah dan seberat apa. Bukan nyari siapa yang paling jago.

   urutan :
   1. review sendiri-sendiri : Tulis temuan dan severity, jangan diskusi dulu
   2. jejer hasil :  bahas yang beda
   3. tulis keputusan + contoh : cek lagi di sesi berikutnya

   real world:
   Google mempublikasikan standar code review yang jadi jangkar bersama: reviewer sebaiknya approve kalau perubahan itu jelas memperbaiki kesehatan kode secara keseluruhan, walaupun belum sempurna.

   jangan di lakukan:
   1. Diskusi bareng dari awal, tanpa review mandiri.
   2. Selesai ngobrol, nggak ada yang nulis keputusannya.

   Tes Feynman: para penilai latihan bareng pakai contoh yang sama, supaya hasilnya nggak tergantung siapa yang kebetulan menilai.

   Aturan Emas: Samakan dulu ukurannya, baru nilai hasil kerjanya.

   Terapin: waktu lu dan rekan beda pendapat soal severity untuk kedua kalinya, stop debat di PR, bawa ke sesi calibration dan tulis keputusannya.

   # Mendorong engineering standards di seluruh organisasi

   Standar berangkat dari masalah nyata, kecil, dan beralasan.

   jangan di lakukan:
   1. Nyalain mode block ke seluruh repo di hari pertama.
   2. Nulis aturan tanpa alasan, jadi nggak ada yang bisa nilai kasus di luar contoh.
   3. Nggak ada pemilik, standarnya basi dan orang berhenti percaya.

   Tes Feynman: bikin orang paham kenapa, lalu bikin cara yang benar jadi cara paling gampang.

   Aturan Emas: Bikin yang benar jadi yang paling gampang, baru minta orang melakukannya.

   Terapin: sebelum ngusulin aturan baru, jawab dulu "apa yang gua sediakan supaya orang gampang nurutinnya?".

   # Studi kasus

   Empat perusahaan, empat penekanan:

   Google: kesehatan kode. 
   Standarnya: approve kalau perubahan jelas memperbaiki kesehatan kode, walau belum sempurna.
   
   Microsoft: apa yang sebenarnya terjadi. 
   Nemu bug memang motivasi utama tapi manfaat besarnya justru bukan itu tapi adalah transfer pengetahuan, kesadaran tim, dan solusi alternatif.

   Stripe: API diperlakukan khusus.
   API publik lewat API review yang jauh lebih ketat dari code review biasa karena customer sudah bergantung pada API itu, jadi salah desain susah ditarik.

   Netflix: tim bertanggung jawab penuh.
   Dikenal dengan model "full cycle developers" (yang bikin juga yang menjalankan).

   jangan di lakukan:
   1. Nyalin proses perusahaan besar tanpa tooling dan orang yang menopangnya.
   2. Percaya cerita "di Google begini" tanpa cek sumbernya.
   3. Nambah lapisan approval tiap habis incident, nggak pernah mencabut.

   Tes Feynman: pahami masalah yang dijawab sebuah praktik sebelum menirunya.

   Aturan Emas: Tiru alasannya, bukan bentuknya.

   Terapin: waktu ada yang bilang "perusahaan X begini", tanya "masalah apa yang mereka jawab, dan kita punya masalah itu nggak?".
