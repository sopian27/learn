# AI Subtitle Translator

CLI untuk menerjemahkan subtitle `.srt` ke Bahasa Indonesia dengan model lokal lewat [Ollama](https://ollama.com).

> **Status:** test otomatis lulus dengan provider tiruan. Aplikasi **belum pernah diuji terhadap Ollama asli**, jadi format request `/api/chat`, kecukupan `num_ctx`, dan mutu terjemahan belum terbukti.

## Masalah dan solusi

Menerjemahkan subtitle dengan LLM terlihat mudah: tempel file, minta terjemahkan. Hasilnya sering merusak file: timestamp berubah, ada cue yang hilang, tag format ikut diterjemahkan.

Aplikasi ini tidak mempercayai model:

- Model hanya menerima nomor dan teks cue, tidak pernah timing.
- Tag (`<i>`, `{\an8}`) diganti placeholder `⟦0⟧` sebelum dikirim, lalu dikembalikan.
- Setiap jawaban divalidasi. Yang tidak lolos dicoba ulang, lalu batch dibelah.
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
| `translator.py` | batch, konteks, retry, split |
| `provider.py` | `LLMProvider` (Protocol) dan adapter Ollama |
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
python main.py translate movie.srt --model <model> --batch-size 10 --force --verbose
```

Hasilnya `movie.id.srt` di folder yang sama. File sumber tidak diubah.

| Opsi | Environment variable | Default | Batas |
|---|---|---|---|
| `--model` | `SUBTRANS_MODEL` | wajib | tidak kosong |
| `--endpoint` | `SUBTRANS_ENDPOINT` | `http://localhost:11434` | http/https, tanpa user:password |
| `--temperature` | `SUBTRANS_TEMPERATURE` | 0.2 | 0..2 |
| `--batch-size` | `SUBTRANS_BATCH_SIZE` | 20 | 1..100 |
| `--context-size` | `SUBTRANS_CONTEXT_SIZE` | 5 | 0..50 |
| `--timeout` | `SUBTRANS_TIMEOUT` | 120 detik | lebih dari 0 |
| `--target` | - | `id` | hanya `id` |
| `--force` | - | mati | timpa output |
| `--verbose` | - | mati | log INFO ke stderr |

Opsi mengalahkan environment variable. Endpoint selain komputer sendiri memunculkan peringatan, karena dialog dikirim lewat jaringan.

| Exit code | Arti |
|---|---|
| 0 | sukses |
| 1 | error yang dikenal (file, Ollama, jawaban model) |
| 2 | pemakaian atau konfigurasi salah |
| 130 | dibatalkan (Ctrl+C) |

## Test

```powershell
pytest
```

Test tidak memakai jaringan: provider diuji dengan `httpx.MockTransport`, translator dengan provider tiruan.

## Batasan v1

- Hanya `.srt` UTF-8 (dengan atau tanpa BOM), maksimal 5 MB, satu file per run.
- Satu cue yang terus gagal membatalkan seluruh run. Belum ada resume.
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
