# 3. Schema price_snapshot dan aturan penggunaannya

Tanggal: 2026-12-09

## Status

Accepted (2026-12-09)

Syarat Accepted, terpenuhi per tanggal ini dengan batas yang tertulis di tiap butir (bukti di bagian hasil verifikasi dan Consequences; `mvn test` hijau, 59 tes saat verifikasi, baris `Tests run:` di 0003-measurements.md; suite sekarang 73 tes setelah Redis dan endpoint valuasi, belum dicatat di file pengukuran):

1. Verifikasi endpoint live: `last_updated_at` selalu ada dan bukan null untuk koin yang didukung dengan `include_last_updated_at=true`, dan selisihnya terhadap jam DB (sumber `fetched_at`) masih dalam toleransi 1 menit.
2. Daftar koin yang didukung ditetapkan. **Diputuskan:** `bitcoin` (BTC) dan `ethereum` (ETH), sesuai `prices.coins` di `application.yml`. Keduanya terukur diperbarui sekitar tiap 2 menit pada 4 siklus live (07:48-07:52 UTC), jauh di bawah batas STALE 5 menit. Menambah koin berarti mengukur frekuensi update-nya terhadap batas 5 menit dulu. Koin sepi yang tidak memperbarui `last_updated_at` akan STALE palsu, jadi jangan ditambahkan tanpa pengukuran itu.
3. Keputusan V1 `TIMESTAMP`: **diputuskan diperbaiki lewat migration V4** (`V4__created_at_timestamptz.sql`), bukan dicatat sebagai utang. Lihat bagian Consequences.
4. Angka ShedLock dikunci lewat perhitungan worst case (lihat kriteria 4 di bawah), bukan sampel latency.

### Hasil verifikasi live (2026-12-09)

Sampel: 5 request dengan parameter yang sama seperti poller (`bitcoin,ethereum`, `vs_currencies=usd`, `include_last_updated_at=true`, `precision=full`), berjarak 2 detik, dari satu mesin, dalam rentang sekitar 17 detik.

- Kriteria 1 (terpenuhi dengan batas, lihat ringkasan run poller di bawah): kelima respons HTTP 200, bentuknya `{id: {usd, last_updated_at}}`, `last_updated_at` ada dan bukan null untuk kedua koin. Pada satu pengukuran (data mentah di 0003-measurements.md), `last_updated_at` tertinggal 2-23 detik dari header `Date` server, tidak di depannya. Jam lokal mesin dev tertinggal sekitar 55 detik dari `Date`, jadi jam lokal tidak boleh dipakai sebagai pembanding: ia membuat `last_updated_at` tampak di depan padahal sebenarnya di belakang. Skew belum diukur di rentang menit atau jam.
- Kriteria 2 (terpenuhi): hanya `bitcoin` dan `ethereum` yang diquery, dan itu sekarang ditetapkan sebagai daftar koin yang didukung (lihat daftar kriteria di atas).
- Kriteria 3 (terpenuhi untuk eksekusi dan konsistensi; zona asal tetap perkiraan): V4 dijalankan lewat Flyway di DB dev dan tipe kolom diperiksa (juga oleh tes). Perbandingan dengan backup hanya membuktikan V4 menghasilkan nilai yang konsisten, bukan bahwa nilai V1 tadinya jam Jakarta. Satu-satunya dasar zonanya adalah jam commit 15:01 +0700 terhadap baris 14:41-14:56: petunjuk kuat, bukan bukti. Lihat Consequences, butir V4.
- Kriteria 4 (terpenuhi lewat worst case, dengan dua batas yang tercatat di akhir butir ini): latency 0,14 sampai 0,98 detik per request adalah waktu jaringan, bukan komputasi origin, karena respons dilayani dari cache edge (`x-runtime` sekitar 6 ms). Lima sampel bukan distribusi, jadi angka ShedLock dipegang lewat perhitungan worst case, bukan sampel: `ATTEMPTS` 2 x (connect timeout 2 detik + read timeout 2 detik) + backoff 500 ms = 8,5 detik, jauh di bawah `lockAtMostFor` 55 detik. Batas 1: poller memakai `SimpleClientHttpRequestFactory`, jadi read timeout 2 detik berlaku per bacaan socket, bukan total. Respons yang menetes 1 byte per 1,9 detik tidak pernah timeout dan bisa melewati `lockAtMostFor` 55 detik, sehingga 8,5 detik hanya berlaku untuk server yang normal. Dicatat sebagai batas yang diterima, tanpa deadline total per siklus dan belum diuji (satu tes WireMock dengan dribble delay akan membuktikannya). Batas 2: rate limit free tier belum diuji.

Bukti cache (pengamatan 3 request berselang 20 detik dan 2 request berselang 5 detik): respons membawa `Cache-Control: max-age=30, public, s-maxage=60`, header `Age` naik sesuai jeda, dan `x-request-id` identik. Akibatnya poll tiap 60 detik bisa menerima data yang berumur sampai sekitar 60 detik, masih jauh di bawah batas STALE 5 menit.

Data mentah (header `Date`, jam lokal dan DB, tabel run poller sebelum dan sesudah sinkron, hasil `mvn test`) ada di [0003-measurements.md](0003-measurements.md). Ringkasannya:

- Jam dev yang belum sinkron tertinggal 54-55 detik dari `Date` CoinGecko dan stabil selama pengukuran. Pada run poller sebelum sinkron, satu siklus menerima `last_updated_at` 45,9 detik di depan `fetched_at`: diterima, sisa terhadap batas 1 menit hanya 14 detik. Itu artefak jam DB yang tertinggal.
- Setelah sinkron NTP, jam DB sama dengan `Date`. Empat siklus berturut-turut menulis BTC dan ETH tanpa penolakan, dan `last_updated_at` selalu di belakang `fetched_at` (7-20 detik pada siklus data baru, 67-80 detik pada siklus yang mengulang data cache). Itu bukan distribusi: empat siklus, dua koin. Produksi dan CI tidak diukur, jadi anggapan bahwa NTP di sana menghilangkan masalah ini belum diverifikasi.
- **Diputuskan:** toleransi 1 menit dipertahankan. Jika jam DB melenceng sampai baris sah ditolak, kegagalannya tertangkap gauge `price_snapshot_age_seconds` di 300 detik setelah alert dipasang (tidak ada data baru yang masuk). Pemicu tinjau ulang: jam DB tertinggal lebih dari 40 detik dari `Date` CoinGecko.

## Context

Service butuh harga terakhir per koin untuk menghitung nilai portfolio. Poller mengambil harga dari CoinGecko `/simple/price` sekali per menit dan menyimpannya di `price_snapshot`. Tabel ini dibaca endpoint, jadi snapshot terakhir yang valid tidak boleh hilang walau poller mati.

Judulnya "Schema", tetapi ADR ini juga memuat keputusan perilaku poller (validasi respons, aturan idempotency, ShedLock). Itu sengaja disatukan di sini karena schema dan aturan poller saling bergantung: constraint hanya berguna jika poller menaati syaratnya. Poller secara keseluruhan, cache Redis, dan bentuk response dibahas terpisah (lihat "Di luar cakupan").

## Decision

### Kolom `fetched_at` dan `last_updated_at`

- `fetched_at`: waktu kita mengambil data. Diambil **sekali per siklus poll** dan dipakai ulang untuk semua koin dan semua retry dalam siklus itu.
- `last_updated_at`: waktu harga menurut CoinGecko. Wajib ada (`NOT NULL`).
- Baris "terbaru" per `(symbol, vs_currency)` ditentukan oleh `fetched_at`: `ORDER BY fetched_at DESC LIMIT 1`. Status (FRESH/STALE) dan `priceAsOf` dihitung dari `last_updated_at` baris itu. Jika poll yang lebih baru membawa `last_updated_at` yang lebih lama, harga yang disajikan memang lebih lama. Itu diterima, dan hasilnya tetap jujur karena status mengikuti `last_updated_at`.

### Stale check memakai `last_updated_at`

Alasan: CoinGecko bisa menyajikan harga dari cache, sehingga `fetched_at` membuat harga lama tampak segar.

Status verifikasi klaim cache: **terbukti pada 2026-12-09**. Dokumentasi `/simple/price` memuat bagian "Cache / Update Frequency" dan menyarankan `include_last_updated_at=true` untuk memeriksa kesegaran harga. Pengamatan live mengonfirmasinya: respons membawa `Cache-Control: max-age=30, s-maxage=60`, header `Age` naik, dan `x-request-id` identik antar request. Alasan dicatat: tanpa bukti ini klaim cache hanya asumsi dari dokumentasi, dan angka interval (30/60 detik) menentukan seberapa tua data yang bisa diterima poller.

Konsekuensi yang diterima: jika CoinGecko tidak memperbarui koin yang sepi, status menjadi STALE padahal poller sehat. STALE palsu lebih aman daripada segar palsu. Daftar koin yang didukung **belum ditetapkan**, jadi klaim bahwa semuanya likuid tidak bisa dibuktikan sekarang. STALE palsu pada koin yang didukung tidak mengubah aturan secara otomatis; itu pemicu tinjau (lihat Review Trigger). Alasannya: pindah ke `fetched_at` membalik keputusan di atas dan membuat harga lama tampak segar, jadi perubahan itu harus diputuskan sadar, bukan terjadi karena satu gejala.

### Poller memvalidasi respons

Request wajib mengirim `include_last_updated_at=true`. Menurut dokumentasi CoinGecko, field `last_updated_at` hanya muncul dengan parameter itu. Terverifikasi ke endpoint live pada 2026-12-09: dengan parameter itu field selalu ada untuk `bitcoin` dan `ethereum`. 

Poller menolak koin yang field-nya hilang atau null, harganya `<= 0`, atau `last_updated_at > fetched_at + 1 menit`. Snapshot sebelumnya dipertahankan, tidak ada fallback ke `fetched_at`, dan satu koin yang buruk tidak menggagalkan batch.

Alasan aturan waktu di masa depan: `last_updated_at` yang melampaui `fetched_at` membuat umur harga negatif, sehingga baris itu tampak FRESH terus. Penolakan dilakukan dua lapis: poller (agar satu koin buruk tidak menggagalkan batch) dan `chk_price_snapshot_last_updated_not_future` di database sebagai pengaman terakhir. Toleransi 1 menit dipilih untuk menyerap selisih jam DB dengan CoinGecko. Angka itu tebakan beralasan, bukan hasil pengukuran: `last_updated_at` dari CoinGecko berupa UNIX timestamp detik, dan jam DB seharusnya disinkronkan NTP, jadi selisih normal hanya beberapa detik. Pengamatan live 2026-12-09 tidak menunjukkan `last_updated_at` di depan `Date` server (tertinggal 2-23 detik pada satu pengukuran). Namun jam DB dev tertinggal 54-55 detik dari `Date`, jadi terhadap `fetched_at` margin 1 menit hanya tersisa 7-29 detik pada jam yang belum sinkron (lihat perhitungan di atas; setelah sinkron margin ini tidak teramati menipis).

### Retensi: baris terbaru per key tidak pernah dihapus

```sql
DELETE FROM price_snapshot p
WHERE p.fetched_at < now() - interval '7 days'
  AND EXISTS (
      SELECT 1 FROM price_snapshot n
      WHERE n.symbol = p.symbol
        AND n.vs_currency = p.vs_currency
        AND n.fetched_at > p.fetched_at);
```

Jika poller mati lebih dari 7 hari, snapshot terakhir tetap ada dan disajikan sebagai STALE, bukan 503.

Siapa yang menjalankan: job terjadwal di setiap replica, **tanpa lock**. DELETE ini idempotent, jadi dua replica yang berjalan bersamaan tidak merusak apa pun. Biayanya hanya kerja ganda sekali sehari. Lock untuk job harian tidak sebanding dengan kompleksitasnya.

Sizing: 1 poll per menit = 1440 baris per hari per koin. Retensi 7 hari = sekitar 10.080 baris per koin. Dengan 50 koin sekitar 500 ribu baris, dua kali lipat jika dua replica memolling tanpa ShedLock. Index `(symbol, vs_currency, fetched_at)` tidak membantu filter `fetched_at` saja, jadi purge memindai seluruh tabel. Pada ukuran ini scan penuh masih murah. Cek ulang jika jumlah koin atau frekuensi poll naik jauh.

### Constraint UNIQUE tidak mencegah duplikat antar replica

`UNIQUE (symbol, vs_currency, fetched_at)` hanya menolak baris dengan `fetched_at` yang persis sama. Dua replica mengambil data pada milidetik berbeda, jadi kedua insert berhasil. Fungsi constraint ini ada dua:

1. Melayani lookup "terbaru per symbol" (btree dipindai mundur).
2. Membuat retry poll yang sama idempotent, **dengan dua syarat**: `fetched_at` diambil sekali per siklus dan dipakai ulang di retry, dan insert memakai `ON CONFLICT DO NOTHING`. Jika `fetched_at = now()` dipanggil ulang tiap retry, nilainya beda dan constraint tidak menolak apa-apa. Tanpa `ON CONFLICT`, duplikat justru melempar exception.

### Dua replica: ShedLock pada job poll

Tanpa ShedLock, dua replica masing-masing memanggil CoinGecko sekali per menit dan menulis satu baris per koin. Akibatnya: pemanggilan ke CoinGecko dua kali lipat (rate limit lebih cepat tercapai), baris dua kali lipat, dan dua baris untuk menit yang sama dengan `fetched_at` berbeda yang dianggap sah oleh constraint.

Keputusan yang diusulkan: ShedLock pada job poll, `lockAtMostFor = 55s`, `lockAtLeastFor = 30s`.

- Satu siklus terburuk: 8,5 detik (2 percobaan x (connect 2 detik + read 2 detik) + backoff 500 ms; perhitungan di kriteria 4). `lockAtMostFor` jauh di atas itu agar lock tidak lepas saat siklus lambat, tetapi di bawah interval 60 detik agar replica yang crash tidak menahan siklus berikutnya.
- Kenapa 55s, bukan 120s: dengan 120s, replica yang crash menahan lock melewati satu tick berikutnya, jadi minimal satu menit poll hilang dan harga bisa bergeser ke STALE. 55s habis sebelum tick berikutnya.
- Jika job berjalan lebih lama dari `lockAtMostFor`, lock lepas saat job masih jalan, replica kedua masuk, dan muncul baris dobel dengan `fetched_at` berbeda. Di sini terlindungi untuk server yang normal karena siklus terburuk 8,5 detik, jauh di bawah 55s; kecuali respons menetes, lihat batas 1 di kriteria 4. Jika timeout atau jumlah retry dinaikkan, hitung ulang.
- Kenapa `lockAtLeastFor` 30s, bukan 0: job normal selesai dalam hitungan detik dan lock langsung lepas. Dengan 0, replica yang tick-nya terlambat beberapa detik masih di menit yang sama akan mengambil lock dan memanggil CoinGecko lagi. 30s melebihi selisih tick antar replica yang masuk akal, dan tetap di bawah 60s agar tick menit berikutnya tidak terblokir. Angka 30s juga estimasi.
- `lockAtLeastFor` mencegah replica kedua menjalankan job di menit yang sama setelah replica pertama selesai cepat, termasuk bila jam kedua replica sedikit berbeda. Klaim "jam beda aman" ini hanya berlaku jika provider memakai `usingDbTime()`, sehingga waktu lock dihitung dari jam database, bukan jam JVM masing-masing replica. Tanpa itu, klaimnya tidak berlaku.
- Alternatif: membulatkan `fetched_at` ke menit lalu mengandalkan UNIQUE dan `ON CONFLICT DO NOTHING`. Lebih sederhana (tanpa dependensi), tetapi kedua replica tetap memanggil CoinGecko. Ditolak karena beban rate limit tetap dua kali lipat.

Sudah ada di repo: migration V3 (tabel `shedlock`) dan V4 (perbaikan tipe waktu V1), dependensi `shedlock-spring` dan `shedlock-provider-jdbc-template` di `pom.xml`, dan `JdbcTemplateLockProvider` dengan `usingDbTime()` di `PriceSchedulingConfig`.

Angka dikunci lewat worst case (kriteria 4), bukan sampel latency. Belum diuji dengan dua instance ShedLock sungguhan.

### `vs_currency` disimpan huruf kecil

Sama dengan parameter CoinGecko (`usd`). Dipaksa oleh `chk_price_snapshot_vs_currency_lower`, dan client menormalkan sebelum insert. `symbol` dipaksa huruf besar oleh `chk_price_snapshot_symbol_upper`.

### Gauge umur snapshot

Kegagalan poller hanya muncul di log (`log.error`), jadi dibutuhkan sinyal yang bisa di-alert. `PriceSnapshotAgeGauge` mengekspos gauge Micrometer `price.snapshot.age` (di Prometheus: `price_snapshot_age_seconds`) berisi `now() - max(fetched_at)` dalam detik.

- Umur dihitung dari DB, bukan dari field di memori poller. Karena ShedLock, hanya satu replica yang polling; replica lain tidak pernah mencatat sukses, sehingga gauge berbasis memori akan salah di sana. Jam yang dipakai juga jam DB (`now()`), konsisten dengan `usingDbTime()`.
- Tabel kosong menghasilkan `NaN`. Aturan alert harus memperlakukan `NaN` sebagai down, bukan sebagai sehat.
- Gauge ini ada di semua instance, termasuk yang `prices.poller.enabled=false`, karena membaca DB bersama.
- Gauge mengukur "ada snapshot baru atau tidak", bukan alasan gagalnya (provider down vs semua baris ditolak). Alasan tetap dilihat di log. Sadar dipilih: hasil siklus (`OK`/`PROVIDER_DOWN`/`ALL_REJECTED`) belum dicatat sebagai counter, jadi alert yang menyala belum bisa membedakan provider mati dari data ditolak. Tambahkan counter jika on-call butuh pembeda itu tanpa membaca log.
- Endpoint: actuator mengekspos `health,prometheus`. Belum ada konfigurasi security untuk endpoint ini.
- Query `max(fetched_at)` dijalankan setiap scrape dan belum diukur dengan `EXPLAIN`; tidak ada index khusus untuk `fetched_at` saja. Dengan sekitar 20 ribu baris (retensi 7 hari) diasumsikan murah.
- Aturan alert belum dipasang. Ambang yang diputuskan: `price_snapshot_age_seconds > 300 or price_snapshot_age_seconds != price_snapshot_age_seconds or absent(price_snapshot_age_seconds)` (5 menit, sama dengan batas STALE). Dua klausa tambahan menangkap kasus yang tidak tertangkap `> 300`: di PromQL `NaN > 300` bernilai false, jadi tabel kosong (gauge `NaN`, lihat di atas) tidak akan pernah memicu alert; `x != x` hanya benar untuk `NaN`. `absent()` menangkap series yang hilang sama sekali (instance mati atau gauge tidak terdaftar). Perilaku ini berasal dari pengetahuan PromQL, belum dijalankan di Prometheus: uji `NaN > 300` dan `x != x` di Prometheus lokal sebelum aturan dipasang. Alasan dan batasnya: gauge mengukur umur `fetched_at`, sedangkan STALE dihitung dari `last_updated_at`. Data CoinGecko bisa sudah berumur sampai sekitar 60 detik (cache) ditambah ketertinggalan `last_updated_at` saat diambil, jadi STALE muncul saat umur `fetched_at` mencapai 300 dikurangi L, dengan L (selisih `fetched_at` dan `last_updated_at`) maksimum yang teramati 80 detik pada run sinkron, jadi sekitar 220 detik atau lebih. Alert baru menyala di 300, telat sekitar 80 detik dari STALE. Angka 80 adalah batas atas dari L yang teramati dalam empat siklus, bukan dari spesifikasi CoinGecko. Alternatifnya mengganti gauge ke `max(last_updated_at)`; belum dipilih. Angka 300 diturunkan dari batas STALE, bukan diukur; 180 detik (tiga siklus terlewat) ditolak sebagai tebakan yang akan menyala sebelum ada dampak.

## Consequences

- Snapshot terakhir per key selalu tersedia, selama baris itu pernah ditulis.
- Koin sepi bisa tampil STALE walau poller sehat (diterima, ada pemicu tinjau di bawah).
- V2 belum pernah diterapkan di DB bersama, jadi masih diedit langsung. Jika V2 pernah jalan di DB lokal, startup gagal dengan checksum mismatch: drop schema lokal atau `flyway repair` di lokal. Jangan lakukan itu di DB bersama. Setelah V2 diterapkan di mana pun yang dipakai bersama, V2 tidak boleh diedit lagi.
- Poller harus menaati dua aturan idempotency (satu `fetched_at` per siklus, `ON CONFLICT DO NOTHING`). Kedua aturan ada di `PriceSnapshotPoller`. Satu `fetched_at` per siklus dijaga oleh `storesBothCoinsWithOneSharedFetchedAtAndExactPrice`. `ON CONFLICT DO NOTHING` hanya dites di level skema (`PriceSnapshotSchemaTest`), belum lewat poller. Ini dicatat sebagai utang, bukan dites sekarang: `pollOnce()` mengambil `fetched_at` dari `SELECT now()` di DB tanpa seam jam yang bisa dibekukan, jadi dua panggilan selalu mendapat `fetched_at` berbeda dan konflik tidak bisa dipicu dari luar. Menutupnya butuh seam kecil di poller (mis. `fetched_at` disuntik) lalu satu tes yang memanggil `pollOnce()` dua kali dengan nilai sama dan mengharapkan `inserted == 0` pada panggilan kedua.
- Utang tipe waktu V1 diperbaiki di migration V4. V1 memakai `TIMESTAMP` (tanpa zona) untuk `portfolio.created_at` dan `portfolio_transaction.created_at`, V2 memakai `TIMESTAMPTZ`. V1 sudah di-commit, jadi tidak diedit. `ALTER COLUMN ... TYPE` menulis ulang tabel dan menahan `ACCESS EXCLUSIVE` selama berjalan: aman untuk sekitar 40 ribu baris di dev (0,237 detik), tetapi untuk tabel besar jalankan di luar jam sibuk. V4 menjalankan `ALTER COLUMN ... TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'Asia/Jakarta'` pada kedua kolom (V3 sudah dipakai tabel `shedlock`).
  - Zona `Asia/Jakarta` adalah kesimpulan, bukan nilai yang terbaca dari konfigurasi. Zona default DB adalah UTC, tetapi driver pgjdbc mengirim zona JVM sebagai `TimeZone` sesi, sehingga `DEFAULT CURRENT_TIMESTAMP` pada kolom `TIMESTAMP` tertulis sebagai jam dinding zona JVM host dev (UTC+7). Buktinya: baris V1 di DB dev bertanggal 2026-12-08 14:41-14:56, sebelum commit load test pukul 15:01 +0700 pada hari yang sama. Kalau nilainya UTC, baris itu akan jatuh sekitar pukul 21:41, setelah commit tersebut.
  - Data V1 hanya hasil load test di DB dev lokal (1.669 baris `portfolio`, 40.349 baris `portfolio_transaction`). Database lain yang pernah menjalankan V1 dengan zona JVM berbeda akan salah dikonversi. Untuk database seperti itu, zona di V4 harus dicek dulu.
  - V4 sudah dijalankan lewat Flyway di DB dev (2026-12-09, `now at version v4`, 0,237 detik). Sebelumnya kolom di DB dev sudah berubah ke `TIMESTAMPTZ` di luar Flyway, jadi keduanya dikembalikan dulu ke `TIMESTAMP` (jam dinding Asia/Jakarta) dengan backup data, lalu V4 dijalankan. Hasil: `flyway_schema_history` berisi V1-V4 dengan `success = t`, jumlah baris tidak berubah (1.669 dan 40.349), rentang `created_at` menjadi 07:41:19-07:56:14 UTC (tepat 7 jam lebih awal dari jam dinding lama 14:41-14:56), dan indeks `idx_transaction_portfolio_created_at` masih ada. Pemeriksaan tambahan (psql, DB dev): `\d portfolio` dan `\d portfolio_transaction` menunjukkan `created_at` bertipe `timestamp with time zone`. Backup sebelum revert (pg_dump, berisi instan UTC) dibandingkan per `id` dengan nilai sesudah V4: 1.669 dari 1.669 baris `portfolio` dan 40.349 dari 40.349 baris `portfolio_transaction` sama persis. Di sesi dengan `TimeZone = Asia/Jakarta`, rentang sesudah V4 adalah 14:41:19.054712+07 sampai 14:56:13.766026+07 (`portfolio`) dan 14:41:19.161598+07 sampai 14:56:14.26469+07 (`portfolio_transaction`), sama dengan rentang jam dinding V1 14:41-14:56 yang tercatat sebelum V4. Batasnya: backup diambil setelah kolom sudah `TIMESTAMPTZ` (perubahan di luar Flyway), jadi ia bukan salinan jam dinding V1 asli per baris; perbandingan per baris terhadap nilai V1 asli tidak ada, hanya perbandingan rentang. Ini membuktikan hasil data di DB dev, bukan zona penulisan V1, yang tetap kesimpulan dari perbandingan dengan jam commit.
  - Tabel `shedlock` (V3) tetap `TIMESTAMP` dengan sengaja: dengan `usingDbTime()` ShedLock menulis jam dinding UTC.

## Keputusan konsumsi harga

Keempat keputusan ini adalah pilihan desain, bukan hasil pengukuran. Keputusan ini sudah diterapkan di `PortfolioValuationService` (status dihitung saat baca, `UNAVAILABLE` bukan 0, `totalValue` parsial dengan `complete`, `priceStatus` = status terburuk) dan dicakup `PortfolioValuationServiceTest` serta `PortfolioControllerTest`. Yang belum diukur: efek TTL Redis pada beban DB.

- **Status dihitung saat baca.** Redis (jika dipakai) hanya menyimpan harga dan `priceAsOf`; FRESH/STALE dihitung dari `priceAsOf` saat request. Dengan begitu TTL tidak memengaruhi benar-salahnya status. TTL hanya mengatur kapan Redis kosong dan jatuh ke DB (nilai stale yang sama), jadi TTL hanya soal beban DB. Jika suatu saat status disimpan di cache, TTL harus ≤ 5 menit (batas stale), kalau tidak data stale bisa terbaca FRESH.
- **UNAVAILABLE, bukan 0.** Koin tanpa snapshot tampil UNAVAILABLE. Nilai 0 terlihat seperti harga asli dan menurunkan total secara diam-diam. `totalValue` hanya menjumlah posisi yang berharga dan membawa penanda parsial (`complete: false`).
- **Semua harga kosong: 200, bukan 503; total null.** Jika ada posisi tetapi tidak satu pun berharga, endpoint valuasi tetap membalas 200 dengan `totalValue: null`, `priceAsOf: null`, `priceStatus: UNAVAILABLE`, `complete: false`. Total "0" tidak dipakai karena terlihat seperti nilai asli padahal tidak diketahui. 503 tidak dipilih karena kegagalan harga bersifat per koin dan klien tetap butuh daftar posisi dan kuantitasnya. "0" hanya muncul untuk portfolio tanpa posisi, yang memang bernilai 0. Konsisten dengan keputusan di atas bahwa snapshot lama disajikan sebagai STALE, bukan 503.
- **`priceStatus` di level atas.** Status terburuk di antara posisi (UNAVAILABLE > STALE > FRESH; FRESH jika tidak ada posisi). `complete` hanya menangkap UNAVAILABLE, jadi `priceStatus` membuat total yang sebagian STALE terlihat tanpa memindai `positions`. Field `warning` tidak ditambah karena `priceStatus` dan `complete` sudah cukup.
- **`priceAsOf` per posisi dan di level atas.** Endpoint valuasi mengisi keduanya; level atas null jika tidak ada posisi berharga. Tiap koin punya `last_updated_at` sendiri sehingga dicatat per posisi. Di level atas dipakai yang paling lama, karena total hanya seaktual data terlamanya.
- **Tanpa circuit breaker di poller.** Pemanggilnya scheduler, bukan request user. Siklus gagal paling banyak membuang 8,5 detik per menit, dan endpoint baca dari DB. Breaker hanya menambah state tanpa melindungi apa pun.

## Di luar cakupan (belum diputuskan di ADR mana pun)

- Nilai TTL Redis: sementara 30 detik (`prices.cache-ttl`), tebakan awal yang belum diukur terhadap beban DB. Cache dipakai `PriceService.latest` (cache-aside, Redis mati jatuh ke DB), yang dipanggil `GET /v1/portfolios/{id}/valuation`. Koin tanpa snapshot tidak di-cache (selalu ke DB).
- Ambang alert gauge umur snapshot sudah diputuskan (lihat di atas, `> 300`). Yang belum diputuskan: memasang aturannya di Prometheus/Grafana, dan pengamanan endpoint actuator.
- Non-goal: transaksi memakai harga yang dikirim client, bukan harga snapshot. Alasannya: transaksi harus mencatat harga yang benar-benar dipakai client saat bertransaksi, sedangkan snapshot bisa berumur sekitar 2,5 menit saat dibaca (cache CoinGecko sampai sekitar 60 detik, jeda poll sampai 60 detik, ditambah ketertinggalan `last_updated_at`; perkiraan, tidak diukur) atau berstatus STALE, sehingga memakainya mengubah catatan transaksi menjadi tebakan.

## Review Trigger

- Koin yang didukung menunjukkan STALE palsu.
- Jumlah koin atau frekuensi poll naik sehingga scan penuh purge tidak lagi murah.
- Verifikasi live menunjukkan `last_updated_at` bisa null atau hilang walau parameter dikirim.
- Verifikasi live menunjukkan selisih `last_updated_at` terhadap `fetched_at` yang sah melebihi 1 menit (CHECK akan menolak baris valid).
- Jam DB tertinggal lebih dari 40 detik dari `Date` CoinGecko.
- Replica kedua akan dijalankan. ShedLock baru dites dengan satu pemanggil berurutan (`shedLockHoldsBackASecondPollWithinLockAtLeastFor`), belum dengan dua instance sungguhan.
