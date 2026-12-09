# Data ukur untuk ADR 0003

Data mentah pendukung [ADR 0003](0003-price-snapshot.md), dipindahkan dari bagian Status supaya ADR terbaca sebagai keputusan. Semua pengukuran 2026-12-09 di dev (container `crypto-portfolio-service-postgres-1`, CoinGecko sungguhan).

## Selisih jam DB, jam lokal, dan header `Date`, serta run poller

Data mentah satu pengukuran (satu request, 2026-12-09): `Date` 07:18:31 GMT (epoch 1796800711), `date +%s` lokal 1796800656, `last_updated_at` bitcoin 1796800688, ethereum 1796800709. Jam lokal tertinggal 55 detik; bitcoin tertinggal 23 detik dan ethereum 2 detik dari `Date`.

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

Jam DB sama dengan jam lokal (container memakai jam host) dan tertinggal 54-55 detik dari `Date` pada kedua pengukuran. Akibatnya `fetched_at` di dev tertinggal sekitar 55 detik dari waktu server, sehingga `last_updated_at` berada di depan `fetched_at` sebesar (54-55 detik) dikurangi ketertinggalannya terhadap `Date`. Dengan data mentah di atas (satu request: bitcoin tertinggal 23 detik, ethereum 2 detik) selisihnya 31-53 detik, sisa terhadap batas 1 menit 7-29 detik. Hasil ini dihitung dari satu request, bukan diukur langsung lewat poller. Rentangnya masih di bawah batas 1 menit, tetapi sisanya tipis: koin yang paling segar paling dekat ke penolakan. Penyebabnya jam host dev yang tidak tersinkron; DB produksi atau CI tidak diukur, jadi anggapan bahwa NTP di produksi menghilangkan masalah ini belum diverifikasi. Angka ini berlaku untuk jam dev yang belum sinkron; setelah sinkron selisihnya hilang (lihat run sinkron di bawah), dan keputusan toleransi 1 menit ada di akhir run itu.

Poller live (2026-12-09, aplikasi dijalankan dengan `mvn spring-boot:run` terhadap CoinGecko sungguhan dan DB dev, jam host tidak disinkronkan karena layanan Windows Time tidak berjalan dan tidak bisa dijalankan tanpa hak admin). Dua siklus berturut-turut menulis baris untuk BTC dan ETH, tidak ada koin yang ditolak. Mentah dari `price_snapshot`:

| symbol | `last_updated_at` | `fetched_at` | `fetched_at` − `last_updated_at` |
|---|---|---|---|
| BTC | 07:37:46+00 | 07:37:00.052525+00 | −45,9 detik |
| ETH | 07:37:46+00 | 07:37:00.052525+00 | −45,9 detik |
| BTC | 07:37:46+00 | 07:38:00.017408+00 | +14,0 detik |
| ETH | 07:37:46+00 | 07:38:00.017408+00 | +14,0 detik |

Siklus 07:37 (baris pertama) menerima `last_updated_at` yang 45,9 detik di depan `fetched_at`: diterima, tetapi sisa terhadap batas 1 menit hanya 14 detik. Ini kasus jam DB tidak sinkron yang diprediksi di atas, teramati lewat poller sebelum jam host disinkronkan. Siklus berikutnya membawa `last_updated_at` yang sama (data cache CoinGecko), jadi umurnya 14 detik terhadap `fetched_at`. Ini run sebelum sinkron (dua siklus); kasus jam tersinkron diukur di run berikutnya.

Poller live, jam host sudah tersinkron (2026-12-09 07:49-07:52 UTC). Layanan Windows Time berjalan, sinkron terakhir 14:47:20 waktu lokal dari `pool.ntp.org`. Sebelum run, `Date` dari CoinGecko dan jam host sama-sama 07:48:39 GMT, dan jam DB 07:52:13 saat host 07:52:13 (CoinGecko `Date` 07:52:14). Jadi selisih 54-55 detik yang tercatat di atas hilang setelah sinkron, dan jam DB tidak lagi tertinggal dari CoinGecko. Empat siklus berturut-turut menulis BTC dan ETH, tidak ada koin yang ditolak, dan log aplikasi tidak memuat ERROR atau rejected. Mentah dari `price_snapshot`:

| symbol | `last_updated_at` | `fetched_at` | `fetched_at` − `last_updated_at` |
|---|---|---|---|
| BTC | 07:48:45+00 | 07:49:00.067965+00 | +15,1 detik |
| ETH | 07:48:40+00 | 07:49:00.067965+00 | +20,1 detik |
| BTC | 07:48:45+00 | 07:50:00.012031+00 | +75,0 detik |
| ETH | 07:48:40+00 | 07:50:00.012031+00 | +80,0 detik |
| BTC | 07:50:46+00 | 07:51:00.013585+00 | +14,0 detik |
| ETH | 07:50:53+00 | 07:51:00.013585+00 | +7,0 detik |
| BTC | 07:50:46+00 | 07:52:00.013418+00 | +74,0 detik |
| ETH | 07:50:53+00 | 07:52:00.013418+00 | +67,0 detik |

Dengan jam tersinkron, `last_updated_at` selalu di belakang `fetched_at` (7-20 detik pada siklus yang membawa data baru, 67-80 detik pada siklus berikutnya yang membawa data cache yang sama), dan tidak pernah di depan. Pada empat siklus ini, jarak ke batas 1 menit di arah depan tidak teramati sama sekali, jadi kasus 07:37 di atas memang artefak jam DB yang tertinggal. Dua pembaruan CoinGecko teramati dalam empat siklus (sekitar tiap 2 menit), sehingga siklus genap selalu mengulang `last_updated_at` siklus sebelumnya; umur 80 detik tetap jauh di bawah batas STALE 5 menit. Ini hanya empat siklus dan dua koin: bukan distribusi. **Diputuskan:** toleransi 1 menit dipertahankan. Jika jam DB melenceng sampai baris sah ditolak, kegagalannya tertangkap gauge `price_snapshot_age_seconds` di 300 detik setelah alert dipasang (tidak ada data baru yang masuk). Pemicu tinjau ulang: jam DB tertinggal lebih dari 40 detik dari `Date` CoinGecko.

## Hasil `mvn test` (2026-12-09, setelah V4 dan tes tipe kolom)

Perintah `mvn test` di root proyek, selesai 2026-12-09 16:06 +0700, keluaran mentah baris ringkasnya:

```
[INFO] Tests run: 59, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  46.404 s
```

Rincian per kelas, dari laporan surefire run sebelumnya (jumlah sama, tes baru sudah ada):

```
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 -- CryptoPortfolioApplicationTest
Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- PortfolioControllerTest
Tests run: 34, Failures: 0, Errors: 0, Skipped: 0 -- PortfolioServiceTest
Tests run: 9, Failures: 0, Errors: 0, Skipped: 0 -- PriceSnapshotSchemaTest
Tests run: 12, Failures: 0, Errors: 0, Skipped: 0 -- PriceSnapshotPollerTest
```

Total 59 tes. `PriceSnapshotSchemaTest.createdAtColumnsAreTimestamptz` memeriksa `information_schema.columns` untuk kedua kolom `created_at`. Tes ini hanya membuktikan tipe kolom setelah V1-V4 di DB kosong; konversi data tidak diuji tes.
