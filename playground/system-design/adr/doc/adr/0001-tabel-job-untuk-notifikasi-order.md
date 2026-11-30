# 1. Tabel job PostgreSQL untuk notifikasi order

Tanggal: 2026-11-30

## Status

Accepted

## Context

Setelah order dibayar, notifikasi dikirim lewat vendor pihak ketiga.
Checkout harus tetap jalan saat vendor mati, dan notifikasi tidak boleh hilang.
Tim kecil, sudah mengoperasikan PostgreSQL, belum mengoperasikan Kafka.
Baru satu consumer yang butuh event order.
REST sinkron gugur di dua syarat itu. Outbox + Kafka lolos, tetapi lebih berat dioperasikan.

## Decision

Kami akan menulis job notifikasi ke tabel di PostgreSQL dalam satu transaksi dengan order,
lalu worker memprosesnya.

## Consequences

Checkout tidak bergantung pada vendor. Worker harus polling dan database menanggung beban tambahan.
Job bisa diproses ulang, jadi pengiriman harus idempotent.
Tinjau lagi kalau loyalty, fraud, atau analytics juga perlu event order.
