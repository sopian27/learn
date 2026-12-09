# 3. Schema price_snapshot dan aturan penggunaannya

Tanggal: 2026-12-09

## Status

Proposed

Pindah ke Accepted setelah semua ini terpenuhi:

1. Verifikasi endpoint live: `last_updated_at` selalu ada dan bukan null untuk koin yang didukung dengan `include_last_updated_at=true`, dan selisihnya terhadap jam kita masih dalam toleransi 1 menit.
2. Daftar koin yang didukung ditetapkan.
3. Keputusan V1 `TIMESTAMP`: perbaiki lewat migration atau catat sebagai utang di ADR ini.
4. Angka ShedLock dikunci lewat perhitungan worst case (lihat kriteria 4 di bawah), bukan sampel latency.

### Hasil verifikasi live (2026-12-09), belum memenuhi kriteria

Sampel: 5 request dengan parameter yang sama seperti poller (`bitcoin,ethereum`, `vs_currencies=usd`, `include_last_updated_at=true`, `precision=full`), berjarak 2 detik, dari satu mesin, dalam rentang sekitar 17 detik.

- Kriteria 1 (sebagian): kelima respons HTTP 200, bentuknya `{id: {usd, last_updated_at}}`, `last_updated_at` ada dan bukan null untuk kedua koin. `last_updated_at` tertinggal 9-18 detik dari header `Date` server, tidak pernah di depannya. Jam lokal mesin dev tertinggal sekitar 55 detik dari `Date`, jadi jam lokal tidak boleh dipakai sebagai pembanding: ia membuat `last_updated_at` tampak di depan padahal sebenarnya di belakang. Skew belum diukur di rentang menit atau jam.
- Kriteria 2 (belum): hanya `bitcoin` dan `ethereum` yang diquery. Daftar koin yang didukung belum ditetapkan.
- Kriteria 4 (belum): latency 0,14 sampai 0,98 detik per request adalah waktu jaringan, bukan komputasi origin, karena respons dilayani dari cache edge (`x-runtime` sekitar 6 ms). Lima sampel bukan distribusi, jadi angka ShedLock dipegang lewat perhitungan worst case, bukan sampel: `ATTEMPTS` 2 x (connect timeout 2 detik + read timeout 2 detik) + backoff 500 ms = 8,5 detik, jauh di bawah `lockAtMostFor` 55 detik. Perhitungan ini mengasumsikan read timeout berlaku untuk satu bacaan socket; respons yang menetes pelan bisa lebih lama dan belum diuji. Rate limit free tier belum diuji.

Bukti cache (pengamatan 3 request berselang 20 detik dan 2 request berselang 5 detik): respons membawa `Cache-Control: max-age=30, public, s-maxage=60`, header `Age` naik sesuai jeda, dan `x-request-id` identik. Akibatnya poll tiap 60 detik bisa menerima data yang berumur sampai sekitar 60 detik, masih jauh di bawah batas STALE 5 menit.

Data mentah satu pengukuran (satu request, 2026-12-09): `Date` 07:18:31 GMT (epoch 1796800711), `date +%s` lokal 1796800656, `last_updated_at` bitcoin 1796800688, ethereum 1796800709. Jam lokal tertinggal 55 detik; bitcoin tertinggal 23 detik dan ethereum 2 detik dari `Date`. Angka 9-18 detik di atas berasal dari review, output mentahnya tidak ada di sini.

Selisih jam DB terhadap `Date` (2026-12-09, container `crypto-portfolio-service-postgres-1`, tiga putaran, tiap putaran `date +%s` lokal, `SELECT floor(extract(epoch from now()))`, lalu header `Date` CoinGecko):

| putaran | lokal | DB | `Date` CoinGecko |
|---|---|---|---|
| 1 | 1796800945 | 1796800945 | 1796800999 |
| 2 | 1796800947 | 1796800948 | 1796801002 |
| 3 | 1796800950 | 1796800951 | 1796801005 |

Ukur ulang setelah container di-restart (lima putaran, jeda 2 detik, `Date` dikonversi ke epoch dengan `date -d`):

| putaran | lokal | DB | `Date` CoinGecko | DB − `Date` |
|---|---|---|---|---|
| 1 | 1796801265 | 1796801265 | 1796801320 | -55 |
| 2 | 1796801268 | 1796801268 | 1796801323 | -55 |
| 3 | 1796801271 | 1796801271 | 1796801326 | -55 |
| 4 | 1796801274 | 1796801274 | 1796801328 | -54 |
| 5 | 1796801276 | 1796801277 | 1796801331 | -54 |

Selisih DB terhadap `Date` tetap 54-55 detik di kedua pengukuran, jadi tidak melebar selama pengukuran. Ini jam dev di host yang sama; produksi dan CI tidak diukur.

Jam DB sama dengan jam lokal (container memakai jam host) dan tertinggal 54-55 detik dari `Date` pada kedua pengukuran. Akibatnya `fetched_at` di dev tertinggal sekitar 55 detik dari waktu server, sehingga `last_updated_at` berada di depan `fetched_at` sebesar (54-55 detik) dikurangi ketertinggalannya terhadap `Date`. Dengan data mentah di atas (satu request: bitcoin tertinggal 23 detik, ethereum 2 detik) selisihnya 31-53 detik, sisa terhadap batas 1 menit 7-29 detik. Dengan angka 9-18 detik dari review (data mentahnya tidak ada di ADR) selisihnya 36-46 detik, sisa 14-24 detik. Kedua rentang masih di bawah batas 1 menit, tetapi sisanya tipis: koin yang paling segar paling dekat ke penolakan. Penyebabnya jam host dev yang tidak tersinkron; DB produksi atau CI tidak diukur, jadi anggapan bahwa NTP di produksi menghilangkan masalah ini belum diverifikasi. Belum diputuskan juga apakah toleransi 1 menit perlu diganti pembanding yang tidak bergantung jam DB.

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

Alasan aturan waktu di masa depan: `last_updated_at` yang melampaui `fetched_at` membuat umur harga negatif, sehingga baris itu tampak FRESH terus. Penolakan dilakukan dua lapis: poller (agar satu koin buruk tidak menggagalkan batch) dan `chk_price_snapshot_last_updated_not_future` di database sebagai pengaman terakhir. Toleransi 1 menit dipilih untuk menyerap selisih jam kita dengan CoinGecko. Angka itu tebakan beralasan, bukan hasil pengukuran: `last_updated_at` dari CoinGecko berupa UNIX timestamp detik, dan jam kita seharusnya disinkronkan NTP, jadi selisih normal hanya beberapa detik. Pengamatan live 2026-12-09 tidak menunjukkan `last_updated_at` di depan `Date` server (justru tertinggal 9-18 detik), jadi tidak ada bukti toleransi perlu dinaikkan. Selisih besar yang teramati hanya berasal dari jam lokal dev yang tertinggal sekitar 55 detik; itu relevan karena `fetched_at` diambil dari jam DB.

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
- Jika job berjalan lebih lama dari `lockAtMostFor`, lock lepas saat job masih jalan, replica kedua masuk, dan muncul baris dobel dengan `fetched_at` berbeda. Di sini terlindungi karena siklus terburuk 8,5 detik, jauh di bawah 55s. Jika timeout atau jumlah retry dinaikkan, hitung ulang.
- Kenapa `lockAtLeastFor` 30s, bukan 0: job normal selesai dalam hitungan detik dan lock langsung lepas. Dengan 0, replica yang tick-nya terlambat beberapa detik masih di menit yang sama akan mengambil lock dan memanggil CoinGecko lagi. 30s melebihi selisih tick antar replica yang masuk akal, dan tetap di bawah 60s agar tick menit berikutnya tidak terblokir. Angka 30s juga estimasi.
- `lockAtLeastFor` mencegah replica kedua menjalankan job di menit yang sama setelah replica pertama selesai cepat, termasuk bila jam kedua replica sedikit berbeda. Klaim "jam beda aman" ini hanya berlaku jika provider memakai `usingDbTime()`, sehingga waktu lock dihitung dari jam database, bukan jam JVM masing-masing replica. Tanpa itu, klaimnya tidak berlaku.
- Alternatif: membulatkan `fetched_at` ke menit lalu mengandalkan UNIQUE dan `ON CONFLICT DO NOTHING`. Lebih sederhana (tanpa dependensi), tetapi kedua replica tetap memanggil CoinGecko. Ditolak karena beban rate limit tetap dua kali lipat.

Pekerjaan yang harus ikut dikerjakan (belum ada di repo):

1. Migration **V3**: tabel `shedlock` (`name` PK, `lock_until`, `locked_at`, `locked_by`) sesuai skema ShedLock untuk JDBC. V3 dipakai untuk ini, jadi perbaikan tipe waktu V1 (lihat Consequences), jika dipilih, menjadi V4.
2. Dependensi `shedlock-spring` dan `shedlock-provider-jdbc-template`, ditambah `@EnableSchedulerLock` dan `@SchedulerLock` pada job poll.
3. `JdbcTemplateLockProvider` dikonfigurasi dengan `usingDbTime()`.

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
- Aturan alert belum dipasang. Ambang yang diputuskan: `price_snapshot_age_seconds > 300 or price_snapshot_age_seconds != price_snapshot_age_seconds or absent(price_snapshot_age_seconds)` (5 menit, sama dengan batas STALE). Dua klausa tambahan menangkap kasus yang tidak tertangkap `> 300`: di PromQL `NaN > 300` bernilai false, jadi tabel kosong (gauge `NaN`, lihat di atas) tidak akan pernah memicu alert; `x != x` hanya benar untuk `NaN`. `absent()` menangkap series yang hilang sama sekali (instance mati atau gauge tidak terdaftar). Perilaku ini berasal dari pengetahuan PromQL, belum dijalankan di Prometheus: uji `NaN > 300` dan `x != x` di Prometheus lokal sebelum aturan dipasang. Alasan: di titik itu harga yang disajikan ke pengguna mulai berstatus STALE, jadi alert menyala saat dampaknya mulai terlihat, bukan lebih awal. Angka 300 diturunkan dari batas STALE, bukan diukur; 180 detik (tiga siklus terlewat) ditolak sebagai tebakan yang akan menyala sebelum ada dampak.

## Consequences

- Snapshot terakhir per key selalu tersedia, selama baris itu pernah ditulis.
- Koin sepi bisa tampil STALE walau poller sehat (diterima, ada pemicu tinjau di bawah).
- V2 belum pernah diterapkan di DB bersama, jadi masih diedit langsung. Jika V2 pernah jalan di DB lokal, startup gagal dengan checksum mismatch: drop schema lokal atau `flyway repair` di lokal. Jangan lakukan itu di DB bersama. Setelah V2 diterapkan di mana pun yang dipakai bersama, V2 tidak boleh diedit lagi.
- Poller harus menaati dua aturan idempotency (satu `fetched_at` per siklus, `ON CONFLICT DO NOTHING`). Kedua aturan ada di `PriceSnapshotPoller`. Satu `fetched_at` per siklus dijaga oleh `storesBothCoinsWithOneSharedFetchedAtAndExactPrice`. `ON CONFLICT DO NOTHING` hanya dites di level skema (`PriceSnapshotSchemaTest`), belum lewat poller. Ini dicatat sebagai utang, bukan dites sekarang: `pollOnce()` mengambil `fetched_at` dari `SELECT now()` di DB tanpa seam jam yang bisa dibekukan, jadi dua panggilan selalu mendapat `fetched_at` berbeda dan konflik tidak bisa dipicu dari luar. Menutupnya butuh seam kecil di poller (mis. `fetched_at` disuntik) lalu satu tes yang memanggil `pollOnce()` dua kali dengan nilai sama dan mengharapkan `inserted == 0` pada panggilan kedua.
- Ada utang tipe waktu: V1 memakai `TIMESTAMP` (tanpa zona) untuk `created_at`, V2 memakai `TIMESTAMPTZ`. V1 sudah di-commit, jadi tidak diedit. Memperbaikinya butuh migration V4 (V3 dipakai tabel `shedlock`) dengan `ALTER COLUMN ... TYPE TIMESTAMPTZ USING created_at AT TIME ZONE '<zona penulisan V1>'`, dan zona itu harus dipastikan dulu dari konfigurasi JVM/DB tempat data V1 ditulis. Belum diputuskan: perbaiki di V4 atau catat sebagai utang. Sampai diputuskan, ini utang.

## Keputusan konsumsi harga

Keempat keputusan ini adalah pilihan desain, bukan hasil pengukuran. Belum dicek ke kode endpoint portofolio.

- **Status dihitung saat baca.** Redis (jika dipakai) hanya menyimpan harga dan `priceAsOf`; FRESH/STALE dihitung dari `priceAsOf` saat request. Dengan begitu TTL tidak memengaruhi benar-salahnya status. TTL hanya mengatur kapan Redis kosong dan jatuh ke DB (nilai stale yang sama), jadi TTL hanya soal beban DB. Jika suatu saat status disimpan di cache, TTL harus ≤ 5 menit (batas stale), kalau tidak data stale bisa terbaca FRESH.
- **UNAVAILABLE, bukan 0.** Koin tanpa snapshot tampil UNAVAILABLE. Nilai 0 terlihat seperti harga asli dan menurunkan total secara diam-diam. `totalValue` hanya menjumlah posisi yang berharga dan membawa penanda parsial.
- **`priceAsOf` per posisi dan di level atas.** Tiap koin punya `last_updated_at` sendiri sehingga dicatat per posisi. Di level atas dipakai yang paling lama, karena total hanya seaktual data terlamanya.
- **Tanpa circuit breaker di poller.** Pemanggilnya scheduler, bukan request user. Siklus gagal paling banyak membuang 8,5 detik per menit, dan endpoint baca dari DB. Breaker hanya menambah state tanpa melindungi apa pun.

## Di luar cakupan (belum diputuskan di ADR mana pun)

- Nilai TTL Redis belum ditetapkan; menunggu data beban DB (lihat keputusan TTL di atas).
- Ambang alert gauge umur snapshot sudah diputuskan (lihat di atas, `> 300`). Yang belum diputuskan: memasang aturannya di Prometheus/Grafana, dan pengamanan endpoint actuator.
- Non-goal: transaksi memakai harga yang dikirim client, bukan harga snapshot. Alasannya: transaksi harus mencatat harga yang benar-benar dipakai client saat bertransaksi, sedangkan snapshot bisa telat sampai satu menit atau berstatus STALE, sehingga memakainya mengubah catatan transaksi menjadi tebakan.

## Review Trigger

- Koin yang didukung menunjukkan STALE palsu.
- Jumlah koin atau frekuensi poll naik sehingga scan penuh purge tidak lagi murah.
- Verifikasi live menunjukkan `last_updated_at` bisa null atau hilang walau parameter dikirim.
- Verifikasi live menunjukkan selisih `last_updated_at` terhadap `fetched_at` yang sah melebihi 1 menit (CHECK akan menolak baris valid).
- Replica kedua akan dijalankan. ShedLock baru dites dengan satu pemanggil berurutan (`shedLockHoldsBackASecondPollWithinLockAtLeastFor`), belum dengan dua instance sungguhan.
