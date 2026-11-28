# Design doc review: dual write vs outbox

Companion Lesson 6.1. Simulasi in-memory, tanpa DB atau Kafka asli.

Run: `java Demo.java`

## Cuplikan RFC v1 (fiktif)

> **Goal:** email konfirmasi terkirim setiap Order dibuat.
> **Design:** `OrderService` menyimpan Order, lalu publish `OrderCreated` ke Kafka.
> **Alternatives:** tidak ada.

Pertanyaan review: kalau publish gagal setelah commit, siapa yang tahu?

## Yang dilihat

* v1: Order tersimpan, event hilang walaupun broker sudah hidup lagi.
* v2: event menunggu di outbox, terkirim setelah broker hidup.
* Harga v2: tabel tambahan, relay yang harus dimonitor, kemungkinan event dobel.
