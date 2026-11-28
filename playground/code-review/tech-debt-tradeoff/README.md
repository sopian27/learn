# Technical debt: jalan pintas vs satu sumber aturan

Companion Lesson 6.4. Simulasi kecil, tanpa DB atau payment gateway asli.

Run: `java Demo.java`

## Yang dilihat

* Aturan yang disalin ke dua tempat: satu lupa diperbarui, refund jadi salah tanpa error.
* Satu sumber aturan: charge dan refund tidak bisa berbeda.
* Tabel biaya: jalan pintas menang di awal, impas di partner ketiga, kalah sesudahnya.

Angka hari kerja hanya ilustrasi. Di proyek nyata, ambil dari riwayat PR dan insiden.
