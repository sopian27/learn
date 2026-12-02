# Layered, Hexagonal & Clean Architecture

   # Layered/N-tier Architecture klasik

   Presentation   Controller, DTO
         |
   Business       Service
         |
   Persistence    Repository, Entity JPA
         |
   Database

   Aturannya: panggilan cuma ngalir ke bawah.

   God Service
      Gejala: Satu service menangani terlalu banyak tanggung jawab bisnis.

      Akar masalah: Pembagian berdasarkan jenis teknis, bukan berdasarkan kemampuan bisnis.

      Misalnya, OrderService awalnya hanya menangani pembuatan order.

      Lama-lama fiturnya bertambah:
      - Membuat order.
      - Menghitung harga.
      - Memvalidasi stok.
      - Memproses pembayaran.
      - Mengirim notifikasi.
      - Menghitung diskon.
      - Membatalkan order.
      - Mengembalikan pembayaran.
      
      Prinsipnya: satu service sebaiknya memiliki tanggung jawab bisnis yang jelas, bukan menjadi tempat menampung semua logic aplikasi.

   Aturan Dobel atau Kelewat
      Gejala: Business rule hanya berada di service, sedangkan Entity cuma berisi getter dan setter.

      Akar masalah: Entity tidak menjaga aturan dan konsistensi datanya sendiri.

      Solusi: Letakkan aturan yang menjaga konsistensi state di dalam domain object.

      Tidak semua business logic harus masuk Entity. Aturan yang berkaitan dengan perubahan state dan invariant cocok berada di domain object. Proses yang melibatkan beberapa objek atau sistem bisa tetap berada di domain service atau application service.

   Susah di-Test
      Gejala: Business logic sulit diuji tanpa database.

      Akar masalah: Business layer terlalu bergantung pada persistence atau detail implementasi database.

      Solusi: Pisahkan business rule dari detail persistence.

      Intinya: Business rule seharusnya tidak perlu tahu apakah data disimpan di PostgreSQL, MySQL, MongoDB, atau bahkan belum disimpan sama sekali.
   
    Sinkhole (Anemic Service)
      Gejala: Method service hanya meneruskan panggilan ke repository tanpa menambahkan logic apa pun.

      Akar masalah: Terlalu banyak lapisan abstraksi yang tidak memberikan nilai tambah.

      Untuk CRUD sederhana, service seperti ini bisa saja cukup. Jangan membuat abstraksi tambahan hanya karena ingin semua layer terlihat sibuk.

      Namun, jika service tidak memberikan nilai tambah dan tidak dibutuhkan untuk kebutuhan aplikasi, kita perlu mempertanyakan apakah layer tersebut memang diperlukan.

    Service Saling Panggil (Circular Dependency)
      Gejala: Service saling bergantung dan akhirnya membentuk circular dependency.

      Akar masalah: Tidak ada aturan dependency antarfitur.

    alternatif :
      Closed layer (wajib lewat service) bikin perubahan terisolasi.
    
      Open layer (controller boleh langsung ke repository buat read simpel) lebih ringkas.

      Package by feature (order/, payment/) tetap boleh berlapis di dalamnya, dan sering udah cukup buat nahan god service.

      Hexagonal / Clean membalik dependency ke domain. Harganya: lebih banyak interface dan mapping.

     jangan di lakukan:
     1. Ngira udah "punya arsitektur" karena ada tiga folder.
     2. Mecah god service jadi OrderService2 atau OrderHelper tanpa mindahin tanggung jawab.
     3. Ngembaliin Entity JPA langsung dari controller.

     Tes Feynman: lapisan ngatur siapa manggil siapa, tapi gak otomatis ngatur di mana aturan bisnis tinggal.

     Aturan Emas: Aturan yang bisa dilewati, cepat atau lambat bakal dilewati.

     Terapin: pas review PR, cek tiap pemanggilan save() baru, aturan apa yang harusnya jalan sebelum itu.

   # Dependency Inversion Principle diterapkan di level arsitektur (bukan cuma DI Spring)

   DIP membalik arah import di kode, bukan alur eksekusi. Domain memiliki interface, infrastruktur meng-implement-nya.

   Dependency Inversion Principle (DIP) punya dua kalimat:

   1. Modul tingkat tinggi (aturan bisnis) gak boleh bergantung ke modul tingkat rendah (database, vendor). Keduanya bergantung ke abstraksi.
      before:
      CheckoutService
            |
            | bergantung langsung
            v
      StripeClient

      after:
            DOMAIN
      ┌─────────────────┐
      │                 │
      │ CheckoutService │
      │        |        │
      │        v        │
      │  PaymentPort   │◄────────┐
      │  (Interface)    │         │
      └─────────────────┘         │
                                    │ implements
                              INFRASTRUCTURE
                              ┌───────────────┐
                              │ StripeAdapter │
                              │               │
                              │ MidtransAdapter│
                              └───────────────┘

    2. Abstraksi gak boleh bergantung ke detail. Detail yang bergantung ke abstraksi.

    Satu interface per kemampuan bisnis (PaymentPort, OrderStore) lebih sehat daripada satu interface besar yang meniru seluruh API vendor.

    jangan di lakukan:
    1. Ngira @Autowired atau konstruktor injection sudah berarti DIP.
    2. Naruh interface di package yang sama dengan implementasinya.
    3. Bikin interface yang bentuknya fotokopi API vendor, jadi bocornya cuma pindah tempat.

    Tes Feynman: jangan biarin yang penting bergantung ke yang gampang diganti, biarin yang gampang diganti menyesuaikan diri ke yang penting.

    Aturan Emas: Yang paling penting jangan nunggu yang gampang diganti. Biar yang gampang diganti yang menyesuaikan.

    Terapin: sebelum nambah import di kode inti, tanya dulu: kalau hal ini diganti, kode inti ikut berubah gak?

   # Hexagonal Architecture (Ports & Adapters, Alistair Cockburn)

   Hexagonal Architecture (Alistair Cockburn, 2005), nama resminya Ports & Adapters. Bentuk segi enam cuma gambar supaya ada banyak sisi, bukan karena angka enam itu penting.

   Port adalah kontrak. Menentukan bagaimana aplikasi berkomunikasi dengan dunia luar.

   Adapter adalah penerjemah. Menghubungkan kontrak dengan teknologi tertentu.

   Domain adalah pusat bisnis. Tidak boleh tahu atau bergantung pada detail teknologi eksternal.

                 PRIMARY ADAPTERS
                   (Driving Side)
                         |
          +--------------+--------------+
          |              |              |
     REST API       Kafka Consumer   Automated Test
          |              |              |
          +--------------+--------------+
                         |
                         v
              +----------------------+
              |    PRIMARY PORT      |
              |  PlaceOrderUseCase   |
              +----------------------+
                         |
                         v
        +-------------------------------------+
        |          APPLICATION CORE           |
        |                                     |
        |       PlaceOrderService             |
        |               |                     |
        |       +-------+-------+             |
        |       |               |             |
        |       v               v             |
        |   Order Domain    Business Rules    |
        |       |                             |
        |       +------------------+          |
        |                          |          |
        |       SECONDARY PORTS    |          |
        |                          |          |
        |   +------------------+   |          |
        |   | OrderStore       |   |          |
        |   | PaymentPort      |   |          |
        |   | NotificationPort |   |          |
        |   +------------------+   |          |
        +-------------------------------------+
                    |       |       |
                    v       v       v
              +-------+ +--------+ +-----------+
              | JPA   | | Stripe | | Email     |
              |Adapter| |Adapter | | Adapter   |
              +-------+ +--------+ +-----------+
                  |        |           |
                  v        v           v
              PostgreSQL Payment     SMTP
                         Gateway     Server

              SECONDARY ADAPTERS
                  (Driven Side)


            com.example.order
            |
            +-- domain/
            |   |
            |   +-- model/
            |   |   +-- Order.java
            |   |
            |   +-- port/
            |       |
            |       +-- in/
            |       |   +-- PlaceOrderUseCase.java
            |       |
            |       +-- out/
            |           +-- OrderStore.java
            |           +-- PaymentPort.java
            |           +-- NotificationPort.java
            |
            +-- application/
            |   +-- PlaceOrderService.java
            |
            +-- adapter/
            |
            +-- in/
            |   |
            |   +-- web/
            |   |   +-- OrderController.java
            |   |
            |   +-- messaging/
            |       +-- OrderConsumer.java
            |
            +-- out/
                  |
                  +-- persistence/
                  |   +-- JpaOrderAdapter.java
                  |
                  +-- payment/
                  |   +-- StripeAdapter.java
                  |
                  +-- notification/
                        +-- EmailAdapter.java
   
   jangan di lakukan:
   1. Aturan bisnis masuk ke adapter (controller, consumer, mapper).
   2. Port yang bentuknya fotokopi API vendor, bukan kebutuhan domain.
   3. Bikin port untuk semua hal, termasuk java.time atau utilitas yang gak pernah berubah.
   4. Menamai package ports dan adapters lalu menganggap sudah hexagonal, padahal domain masih meng-import JPA dan Spring.

   Tes Feynman: bisnis di tengah, semua yang di luar nyolok lewat lubang standar, dan lubangnya milik bisnis.

   Aturan Emas: Satu aturan, satu rumah. Siapa pun yang datang, ketuk pintu yang sama.

   Terapin: sebelum nulis if bisnis di controller atau consumer, tanya dulu: kalau jalur lain butuh ini juga, aturannya harus ditulis ulang gak?

   # Clean Architecture (Robert C. Martin)

   Clean Architecture (Robert C. Martin, 2012) digambar sebagai lingkaran konsentris:

   Entities adalah pusat bisnis. Berisi aturan bisnis yang paling inti dan tidak bergantung pada aplikasi atau teknologi tertentu.

   Use Cases adalah aturan aplikasi. Mengatur bagaimana bisnis dijalankan dalam konteks aplikasi, termasuk urutan proses dan interaksi dengan boundary.

   Interface Adapters adalah penerjemah. Mengubah data dari format eksternal menjadi format yang dipahami use case, dan sebaliknya.

   Frameworks & Drivers adalah detail teknologi. Berisi Spring Boot, JPA, Kafka, database, REST API, dan teknologi eksternal lainnya.

   Dependency Rule: source code dependency hanya boleh mengarah ke lingkaran yang lebih dalam. Lingkaran dalam tidak boleh mengetahui detail lingkaran luar.

                    FRAMEWORKS & DRIVERS
                    (Outer Circle)

       +--------------------------------------+
       |                                      |
       |  Spring Boot       Kafka             |
       |  PostgreSQL        Stripe SDK        |
       |  Spring Data JPA   SMTP              |
       |                                      |
       |  +--------------------------------+  |
       |  |       INTERFACE ADAPTERS       |  |
       |  |                                |  |
       |  |  OrderController               |  |
       |  |  OrderConsumer                 |  |
       |  |  OrderPresenter                |  |
       |  |  JpaOrderGateway               |  |
       |  |  StripeGateway                 |  |
       |  |  EmailGateway                  |  |
       |  |                                |  |
       |  |  +------------------------+    |  |
       |  |  |       USE CASES        |    |  |
       |  |  |                        |    |  |
       |  |  |  PlaceOrderUseCase     |    |  |
       |  |  |  PlaceOrderInteractor  |    |  |
       |  |  |                        |    |  |
       |  |  |  Input Boundary        |    |  |
       |  |  |  Output Boundary       |    |  |
       |  |  |  OrderStore Gateway    |    |  |
       |  |  |  Payment Gateway       |    |  |
       |  |  |  Notification Gateway |    |  |
       |  |  |                        |    |  |
       |  |  |  +------------------+  |    |  |
       |  |  |  |     ENTITIES     |  |    |  |
       |  |  |  |                  |  |    |  |
       |  |  |  |   Order          |  |    |  |
       |  |  |  |   Business Rules |  |    |  |
       |  |  |  +------------------+  |    |  |
       |  |  +------------------------+    |  |
       |  +--------------------------------+  |
       +--------------------------------------+

              Dependency Rule:
                  OUTER → INNER

          
          INPUT / DRIVING SIDE

       REST API       Kafka Consumer      Test
           |                |               |
           v                v               v
    +-------------------------------------------+
    |            INTERFACE ADAPTERS             |
    |                                           |
    |  OrderController                          |
    |  OrderConsumer                            |
    +-------------------------------------------+
                         |
                         v
    +-------------------------------------------+
    |               USE CASES                   |
    |                                           |
    |           Input Boundary                  |
    |           PlaceOrderUseCase               |
    |                    |                      |
    |                    v                      |
    |           PlaceOrderInteractor            |
    |                                           |
    +-------------------------------------------+
                         |
                         v
    +-------------------------------------------+
    |                  ENTITIES                 |
    |                                           |
    |              Order Domain                 |
    |              Business Rules               |
    +-------------------------------------------+


                    USE CASES
                    |
                    v
       +---------------------------+
       |    OUTPUT BOUNDARIES      |
       |                           |
       |  OrderStore               |
       |  PaymentGateway           |
       |  NotificationGateway      |
       +---------------------------+
              |       |       |
              v       v       v
       +--------+ +--------+ +-----------+
       |  JPA   | | Stripe | |   Email   |
       | Gateway| | Gateway| |  Gateway  |
       +--------+ +--------+ +-----------+
           |         |           |
           v         v           v
       PostgreSQL Payment      SMTP
                  Provider     Server


      com.example.order
|
      +-- entities/
      |   |
      |   +-- Order.java
      |   +-- OrderBusinessRules.java
      |
      +-- usecases/
      |   |
      |   +-- placeorder/
      |   |   |
      |   |   +-- PlaceOrderUseCase.java
      |   |   +-- PlaceOrderInteractor.java
      |   |   +-- PlaceOrderRequest.java
      |   |   +-- PlaceOrderResponse.java
      |   |   +-- PlaceOrderOutputBoundary.java
      |   |
      |   +-- gateway/
      |       |
      |       +-- OrderStore.java
      |       +-- PaymentGateway.java
      |       +-- NotificationGateway.java
      |
      +-- adapters/
      |   |
      |   +-- controller/
      |   |   +-- OrderController.java
      |   |
      |   +-- presenter/
      |   |   +-- OrderPresenter.java
      |   |
      |   +-- gateway/
      |   |   |
      |   |   +-- JpaOrderGateway.java
      |   |   +-- StripeGateway.java
      |   |   +-- EmailGateway.java
      |   |
      |   +-- messaging/
      |       +-- OrderConsumer.java
      |
      +-- frameworks/
      |
      +-- persistence/
      |   +-- OrderJpaEntity.java
      |   +-- SpringDataOrderRepository.java
      |
      +-- payment/
      |   +-- StripeConfiguration.java
      |
      +-- messaging/
            +-- KafkaConfiguration.java

      HEXAGONAL ARCHITECTURE

            Fokus:
            Bagaimana aplikasi berkomunikasi
            dengan dunia luar?

            Konsep utama:
            Ports & Adapters

            Port = Kontrak
            Adapter = Penerjemah


      CLEAN ARCHITECTURE

            Fokus:
            Bagaimana memisahkan kebijakan bisnis
            dari detail implementasi?

            Konsep utama:
            Concentric Circles

            Entities = Aturan bisnis inti
            Use Cases = Aturan aplikasi
            Interface Adapters = Penerjemah
            Frameworks & Drivers = Detail teknologi

   jangan di lakukan:
   1. Use case ngembaliin ResponseEntity, entity JPA, atau objek vendor.
   2. Entity cuma getter dan setter, aturan bisnisnya numpuk di use case.
   3. Bikin keempat lingkaran buat service CRUD yang aturannya nyaris gak ada.
   4. Nulis nama package usecase, entity, adapter, tapi import-nya masih nunjuk keluar.
   5. Nganggap Clean dan Hexagonal itu pilihan "salah satu", lalu debat nama dibanding ngecek arah import.

   Tes Feynman: yang paling penting duduk di tengah, dan semua yang di luar boleh kenal yang di dalam, tapi gak boleh sebaliknya.

   Aturan Emas: Yang di dalam gak boleh kenal yang di luar. Yang di luar yang menyesuaikan.

   Terapin: sebelum nulis import di kelas inti, tanya dulu: apakah kelas ini harus ikut diubah kalau tampilan, database, atau framework-nya diganti?

   # Kapan pola ini *tidak* sepadan (overkill untuk CRUD service sederhana)

      Hexagonal dan Clean itu asuransi: premi harian (kelas, mapping), manfaat saat ada perubahan nyata.

      - **Aturan bisnis padat dan sering berubah:** Pilih Hexagonal/Clean agar aturan bisnis terpusat dan mudah dites.
      - **Lebih dari satu pintu masuk (REST, Kafka, Job):** Pilih Hexagonal/Clean agar aturan bisnis tidak diduplikasi.
      - **Dependency eksternal sering berganti:** Gunakan Port hanya pada bagian yang rawan berubah.
      - **CRUD, admin panel, laporan:** Gunakan Layered Architecture sederhana karena logika bisnis relatif minim.
      - **Prototipe, script, tim kecil, umur pendek:** Gunakan struktur paling sederhana agar tidak overengineering.

      lapisan boleh bertambah setelah rasa sakit nyata muncul, bukan sebelum. Mulai dari yang tipis, tarik aturan ke inti saat aturan itu mulai padat.

      jangan di lakukan:
      1. Memakai Clean untuk service CRUD lalu menyebutnya "best practice".
      2. Mapper tiga arah untuk satu field.
      3. Menolak struktur apa pun karena "ribet", padahal aturan bisnis sudah tersebar di empat tempat.
      4. Menunda lapisan terlalu lama sampai refactor jadi mustahil karena gak ada test.
      5. Memutuskan struktur dari tren, bukan dari rasa sakit yang terukur.

      Tes Feynman: pengaman dipasang sesuai nilai isinya, bukan sama rata di semua pintu.

      Aturan Emas: Bayar premi hanya untuk risiko yang nyata.

      Terapin: sebelum nambah port, mapper, atau lapisan baru, tanya dulu: apa yang berubah atau rusak kalau lapisan ini gak ada?




