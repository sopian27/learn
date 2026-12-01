# Architectural Thinking & Quality Attribute Trade-offs

   # Strategic vs tactical decisions

   Strategic vs tactical itu spektrum: lihat planning, jumlah orang, dan jangka waktu, diperkuat biaya balik dan berat trade-off.

   Tactical Decision: Keputusan teknis untuk menyelesaikan masalah jangka pendek. Biasanya berdampak pada kode atau satu tim dan relatif mudah diubah. Diputusin tim dengan cepat.

   Strategic Decision: Keputusan yang menentukan arah dan fondasi sistem dalam jangka panjang. Biasanya berdampak lintas tim, memiliki trade-off besar, dan mahal untuk diubah. Butuh architect, tim terdampak, dan ADR.

   Semakin luas dampak, mahal biaya perubahan, dan besar trade-off, semakin strategis keputusan tersebut.

   jangan di lakukan:
   1. Debat lama soal hal yang gampang diganti
   2. Nganggep "strategic" artinya "diputusin architect sendirian".
   3. Lupa ngecek ulang: keputusan tactical bisa jadi strategic begitu banyak yang bergantung.

   Tes Feynman: makin banyak orang kena dan makin susah dibalik, makin lama lu harus mikir.

   Aturan Emas: Sebelum bilang "boleh", hitung dulu siapa yang bakal bergantung sama jawaban lu.

   Terapin: tim lain minta akses langsung ke tabel lu, jawab "gua cek dulu dampaknya", lalu pakai checklist di atas.

   # Fitness functions

   Fitness Function memastikan keputusan dan kualitas yang kita harapkan tetap terjaga seiring sistem berkembang.

   Maintainability : ArchUnit memeriksa dependency antar-package

   performance : JMeter mengukur P95 response time

   availability : Prometheus memantau availability

   security : OWASP Dependency-Check memindai dependency

   Evolutionary architecture intinya: arsitektur bakal terus berubah, jadi yang lu kunci adalah sifat yang wajib bertahan. Struktur boleh diubah selama fitness function tetap hijau.

   real world:
   Startup kecil cukup mulai dari satu ArchUnit test dan satu alert latency

   Tes Feynman: kalau suatu sifat penting, kasih cara ngecek yang jawabannya lulus atau gagal.

   Aturan Emas: Standar yang gak bisa dicek bakal pelan-pelan jadi saran.

   Terapin: pas lu nulis komentar "tolong jangan import itu dari sini" untuk kedua kalinya, ubah jadi test.

   # Studi kasus

   CAP menjelaskan apa yang harus dikorbankan ketika server-server tidak bisa saling berkomunikasi.

   Ada tiga konsep:

   | Konsep | Artinya | Contoh |
   |---|---|---|
   | **Consistency (C)** | Semua pembacaan mendapatkan data terbaru yang sama. | Saldo rekening Rp1 juta harus terlihat sama di semua replica. |
   | **Availability (A)** | Setiap request yang masuk ke server yang berfungsi tetap mendapatkan respons. | User tetap bisa membuka aplikasi meskipun ada server yang terputus. |
   | **Partition Tolerance (P)** | Sistem tetap bisa beroperasi meskipun komunikasi antarserver terputus. | Server Jakarta tidak bisa berkomunikasi dengan server Surabaya. |

   | Pilihan | Prioritas | Konsekuensi |
   |---|---|---|
   | **AP** | Sistem tetap melayani request | Data bisa berbeda sementara. |
   | **CP** | Data tetap konsisten | Sebagian request bisa ditolak atau ditunda. |

   jangan di lakukan:
   1. Nempel label "sistem kita AP" ke seluruh sistem, padahal tiap operasi beda.
   2. Nganggep eventual consistency beres sendiri tanpa aturan merge dan tanpa ngukur lag.
   3. Nyontek arsitektur Netflix tanpa punya masalah, skala, dan tim operasionalnya.

   Tes Feynman: pas dua salinan data gak bisa ngobrol, pilih tetap melayani atau tetap akurat.

   Aturan Emas: Putusin dari sekarang apa yang sistem lu lakukan pas dia gak yakin.

   Terapin: tiap desain yang punya salinan data, tulis satu baris "kalau putus, operasi ini ditolak atau diterima".

   # Anti-pattern arsitektur umum

   Big ball of mud :
	PartnerService memanggil ReportService, lalu ReportService memanggil kembali PartnerService. Perubahan satu modul bisa merusak modul lain.
   Pisahkan tanggung jawab, putus circular dependency, tentukan batas antarmodul.
   Penyebabnya wajar: deadline, kode sementara yang jadi permanen, pengalaman tim yang beda-beda. Jadi ini bukan soal orangnya bodoh. Tanpa dirawat terus, sistem condong ke sana.

   Accidental Complexity (kerumitan yang tidak perlu) :
   Untuk CRUD partner sederhana, kita membuat 5 layer abstraksi, 3 interface, generic repository, dan konfigurasi yang sebenarnya tidak diperlukan.
   Sederhanakan desain. Hapus abstraksi yang tidak memberikan manfaat nyata.

   Resume-driven Architecture :
   CRUD partner sebenarnya cukup menggunakan PostgreSQL, tetapi tim memilih MongoDB, Kafka, Redis, dan Kubernetes karena ingin mencoba teknologi baru.
   Mulai dari kebutuhan bisnis, ukur masalah, lalu pilih teknologi yang memang dibutuhkan.

   Essential = rumit karena masalah bisnisnya memang rumit.
   Accidental = rumit karena cara kita menyelesaikan masalahnya terlalu rumit.

   Aturan praktis :
   1. Sebut masalahnya dalam satu kalimat tanpa nama tool.
   2. Kasih angka (latency, throughput, frekuensi deploy, jumlah tim).
   3. Bandingin sama opsi paling membosankan.
   4. Hitung siapa yang bakal on-call buat ngerawatnya.

   Arsitektur harus cocok sama masalah dan kapasitas tim.

   jangan di lakukan:
   1. Mecah mud jadi microservice tanpa beresin batasnya dulu. Hasilnya distributed ball of mud, plus network call.
   2. Nganggep tiap abstraksi itu desain yang bagus. Interface dengan satu implementasi tanpa alasan sering cuma nambah klik.
   3. Nyalahin orang. Anti-pattern biasanya hasil tekanan dan keputusan kecil yang numpuk.

   Tes Feynman: kerumitan yang gak nyelesaiin masalah tetap harus dibayar tiap kali lu ubah sesuatu.

   Aturan Emas: Sebut masalahnya dulu, baru pilih alatnya.

   Terapin: pas ada yang usul tool baru (termasuk lu sendiri), tanya "ini nyelesaiin apa, dan kita tahu dari angka mana?"

   # Cara mempresentasikan keputusan arsitektur ke stakeholder non-teknis vs ke sesama engineer

   Stakeholder Non-Teknis (Architecture Proposal)

      Rekomendasi: 
         Kita perlu memindahkan proses pengiriman notifikasi pesanan ke proses terpisah (asynchronous).

         Saat ini, pelanggan bisa mengalami keterlambatan checkout ketika layanan email sedang lambat. Ini berpotensi meningkatkan jumlah pelanggan yang membatalkan transaksi.

         Dengan perubahan ini, proses checkout tidak perlu menunggu email selesai dikirim.

      Estimasi biaya:
         - Development: 5 hari kerja.
         - Infrastruktur: membutuhkan tambahan Kafka.
         - Testing: perlu pengujian ketika layanan notifikasi mengalami gangguan.

      Trade-off:
         - Checkout menjadi lebih cepat dan tidak terlalu bergantung pada layanan email.
         - Namun, notifikasi tidak selalu langsung diterima pelanggan. Bisa terlambat beberapa detik.

      Jika tidak dikerjakan:
         Ketika layanan email mengalami gangguan, proses checkout masih berpotensi ikut terdampak.

      Keputusan yang dibutuhkan:
         Persetujuan untuk implementasi asynchronous notification sebelum sprint berikutnya.

      Perhatikan: tidak ada pembahasan consumer, producer, partition, atau offset Kafka.
      
      Bukan karena stakeholder tidak mampu memahaminya, tetapi karena detail tersebut tidak diperlukan untuk keputusan bisnis mereka.
   
   Sesama Engineer (Mendokumentasikan alasan dan konsekuensi teknis)

      Contoh Architecture Decision Record (ADR):

      Context:
         Saat ini proses checkout memanggil Notification Service secara synchronous.

         Ketika Notification Service mengalami latency tinggi, request checkout ikut tertahan.

         Kondisi ini menciptakan coupling antara proses transaksi dan pengiriman notifikasi.

      Constraints:
         - Checkout tidak boleh bergantung pada availability Notification Service.
         - Notifikasi tidak boleh hilang ketika Notification Service mengalami gangguan.
         - Sistem harus mampu menangani retry.
         - Tidak boleh mengirim notifikasi duplikat.
         - Perubahan harus kompatibel dengan sistem yang sudah berjalan.
      
      Options:
         | Opsi | Kelebihan | Kekurangan |
         |---|---|---|
         | Tetap synchronous | Sederhana, mudah dipahami | Checkout ikut terdampak |
         | Asynchronous dengan Kafka | Decoupling, bisa retry | Infrastruktur dan operasional lebih kompleks |
         | Database Job Queue | Tidak perlu message broker baru | Database mendapat tambahan beban |
      
      Decision:
         Menggunakan Kafka sebagai message broker.

         Alur:
         1. Checkout menyimpan transaksi.
         2. Event OrderCreated dipublikasikan ke Kafka.
         3. Notification Consumer membaca event.
         4. Consumer mengirim email.
         5. Jika gagal, lakukan retry dengan batas tertentu.
         6. Event yang gagal terus-menerus masuk Dead Letter Queue (DLQ).

      Consequences:
         Positive:
            - Checkout tidak perlu menunggu Notification Service.
            - Notification Service bisa mengalami gangguan tanpa langsung menggagalkan checkout.
            - Consumer bisa di-scale secara independen.
         
         Negative:
            - Membutuhkan infrastruktur Kafka.
            - Status pengiriman notifikasi menjadi eventually consistent.
            - Perlu menangani duplicate message.
            - Perlu monitoring consumer lag.
            - Perlu mekanisme retry dan DLQ.
         
         Failure Mode:
            Skenario	Risiko	Mitigasi
            Kafka down	Event gagal dipublikasikan	Transactional Outbox
            Consumer down	Event menumpuk	Consumer recovery dan monitoring lag
            Consumer menerima event dua kali	Email terkirim duplikat	Idempotency
            Email provider down	Pengiriman gagal	Retry + DLQ

         Pertanyaan untuk Architecture Review:
            - Apakah kita membutuhkan Transactional Outbox?
            - Bagaimana menjamin idempotency?
            - Berapa batas retry sebelum masuk DLQ?
            - Bagaimana strategi recovery ketika consumer tertinggal jauh?
   
   jangan di lakukan:
   1. Buka dengan diagram dan nama tool ke orang yang harus mutusin anggaran.
   2. Cuma nawarin satu opsi, jadi diskusinya "iya atau enggak", bukan milih trade-off.
   3. Nganggep pertanyaan reviewer sebagai serangan ke diri lu.

   Tes Feynman: ceritain fakta yang sama sesuai keputusan yang harus dibuat pendengarnya.

   Aturan Emas: Sebelum ngomong, tahu dulu pendengar lu diminta mutusin apa.

   Terapin: sebelum rapat, tulis satu kalimat "habis ini gua mau mereka memutuskan ...".