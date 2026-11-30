# AI Subtitle Translator

CLI untuk menerjemahkan subtitle `.srt` ke Bahasa Indonesia dengan model lokal lewat [Ollama](https://ollama.com).

> **Status:** test otomatis lulus dengan provider tiruan, dan satu smoke test 25 cue terhadap Ollama asli lulus. Belum diuji dengan file film penuh. Lihat [Hasil uji nyata](#hasil-uji-nyata).

## Masalah dan solusi

Menerjemahkan subtitle dengan LLM terlihat mudah: tempel file, minta terjemahkan. Hasilnya sering merusak file: timestamp berubah, ada cue yang hilang, tag format ikut diterjemahkan.

Aplikasi ini tidak mempercayai model:

- Model hanya menerima nomor dan teks cue, tidak pernah timing.
- Tag (`<i>`, `{\an8}`) diganti placeholder `⟦0⟧` sebelum dikirim, lalu dikembalikan. Tag di awal dan akhir kalimat tidak dikirim sama sekali.
- Kalimat yang terpotong ke beberapa cue digabung (maksimal 4) sebelum dikirim, lalu hasilnya dibagi lagi sebanding panjang cue sumber.
- Setiap jawaban divalidasi. Yang tidak lolos dicoba ulang, lalu batch dibelah. Cue yang tetap ditolak sendirian dibiarkan berisi teks asli dan nomornya dilaporkan di akhir.
- Output ditulis sekaligus di akhir. Run yang gagal tidak meninggalkan file.

## Alur

```
CLI -> Parser -> Translator -> [Provider -> Ollama]
                     |  ^
                     v  |
                  Validator (per jawaban batch)
CLI <- hasil lengkap
CLI -> Validator (cek akhir) -> Writer -> movie.id.srt
```

| Modul | Tanggung jawab |
|---|---|
| `parser.py` | baca file, tolak blok rusak (pysubs2 membuangnya diam-diam) |
| `tags.py` | sembunyikan dan kembalikan tag format |
| `sentences.py` | gabung potongan kalimat, bagi lagi hasilnya |
| `translator.py` | batch, konteks, retry, split |
| `provider.py` | `LLMProvider` (Protocol) dan adapter Ollama |
| `pronouns.py` | ubah "saya" jadi "aku" dan "Anda" jadi "kamu" |
| `validator.py` | aturan atas jawaban model dan cek akhir |
| `writer.py` | render dan tulis atomik |
| `config.py`, `cli.py`, `errors.py`, `models.py` | konfigurasi, perakitan, error, tipe `Cue` |

`translator.py` tidak tahu HTTP atau file, sehingga bisa diuji tanpa Ollama dan provider lain bisa ditambah tanpa mengubahnya.

## Instalasi

Butuh Python 3.12+ dan Ollama yang berjalan dengan satu model yang sudah di-`ollama pull`.

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -e ".[dev]"
```

## Pemakaian

```powershell
python main.py translate movie.srt --model <model>
python main.py translate movie.srt --model <model> --batch-size 5 --force --verbose
```

Hasilnya `movie.id.srt` di folder yang sama. File sumber tidak diubah.

| Opsi | Environment variable | Default | Batas |
|---|---|---|---|
| `--model` | `SUBTRANS_MODEL` | wajib | tidak kosong |
| `--endpoint` | `SUBTRANS_ENDPOINT` | `http://localhost:11434` | http/https, tanpa user:password |
| `--temperature` | `SUBTRANS_TEMPERATURE` | 0.2 | 0..2 |
| `--batch-size` | `SUBTRANS_BATCH_SIZE` | 10 | 1..100 |
| `--context-size` | `SUBTRANS_CONTEXT_SIZE` | 0 | 0..50 |
| `--timeout` | `SUBTRANS_TIMEOUT` | 120 detik | lebih dari 0 |
| `--target` | - | `id` | hanya `id` |
| `--force` | - | mati | timpa output |
| `--verbose` | - | mati | log INFO ke stderr |

Opsi mengalahkan environment variable. Endpoint selain komputer sendiri memunculkan peringatan, karena dialog dikirim lewat jaringan.

| Exit code | Arti |
|---|---|
| 0 | file ditulis; cue yang gagal diterjemahkan, kalau ada, disebut di peringatan |
| 1 | error yang dikenal (file, Ollama, jawaban model) |
| 2 | pemakaian atau konfigurasi salah |
| 130 | dibatalkan (Ctrl+C) |

## Test

```powershell
pytest
```

Test tidak memakai jaringan: provider diuji dengan `httpx.MockTransport`, translator dengan provider tiruan.

## Hasil uji nyata

29 November 2026. Ollama 0.40.19, model `gemma3:4b`, CPU saja (i5-1235U, RAM 16 GB). Input 25 cue dengan `{\an8}`, `<i>`, `<b>`, `♪`, dan cue dua baris. Masing-masing dijalankan satu kali.

| `--batch-size` | Durasi | Retry | Split | Hasil |
|---|---|---|---|---|
| 20 | 390 detik | 3 | 1 | exit 0, 25 cue, timing sama |
| 10 (default) | 109 detik | 0 | 0 | exit 0, 25 cue, timing sama |

- Di batch 20, model membuang placeholder di awal cue 1 dan 2. Validator menolak jawabannya, lalu batch dibelah sampai lolos.
- Karena itu default `--batch-size` adalah 10. Model lain mungkin sanggup batch lebih besar.
- Format request `/api/chat`, termasuk JSON schema di `format`, diterima.
- `num_ctx` 8192 cukup: batch 20 memakai sekitar 520 token prompt dan 400 token jawaban. Dialog yang lebih panjang dan batch yang lebih besar belum diukur.
- Perkiraan kasar dari angka batch 10: 1.000 cue butuh sekitar 70 menit di mesin ini.
- Mutu terjemahan (pemeriksaan sepintas, belum dinilai pembaca): bisa dipahami, tetapi perlu disunting. Contoh salah: "THREE YEARS EARLIER" menjadi "TIGA TAHUN KEMUDIAN" (artinya terbalik). Validator hanya memeriksa struktur, jadi kesalahan arti seperti ini lolos.

## Batasan v1

- Hanya `.srt` UTF-8 (dengan atau tanpa BOM), maksimal 5 MB, satu file per run.
- Cue yang jawabannya terus ditolak tetap berbahasa sumber. Run dibatalkan kalau semua cue ditolak, atau Ollama mati atau timeout. Belum ada resume.
- Pembagian terjemahan ke cue memakai panjang teks, jadi potongannya bisa tidak pas dengan ucapan. Cue bertag, lirik, dan dialog `-` tidak digabung.
- Validasi hanya struktural. Terjemahan yang salah arti, atau masih bahasa sumber, tidak terdeteksi.
- Nomor cue diberi ulang 1..n, akhir baris mengikuti OS, BOM dibuang.
- Koordinat posisi (`X1:..`) tidak dipertahankan.
- Dialog berisi `⟦`, `⟧`, atau teks literal `\N`, `\n`, `\h` ditolak.
- Blok yang baris timestamp-nya hilang sama sekali tidak terdeteksi.

REST API, database, autentikasi, Docker, dan CI: tidak ada. Tiga yang pertama tidak relevan untuk CLI satu pengguna; Docker dan CI belum dibuat.

## Kemungkinan pengembangan

- Resume run yang gagal di tengah.
- Bahasa tujuan lain dan provider lain.
- CI untuk menjalankan test.
