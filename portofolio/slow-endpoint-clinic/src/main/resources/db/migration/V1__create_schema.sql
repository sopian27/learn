DROP TABLE IF EXISTS transaksi, orders, users, penjualan_harian, omzet_bulanan, product_sales, employees, categories CASCADE;

-- 7.1 recursive CTE: kategori bertingkat
CREATE TABLE categories (
    id        int PRIMARY KEY,
    name      text NOT NULL,
    parent_id int REFERENCES categories(id)
);

-- 7.1 recursive CTE: struktur organisasi
CREATE TABLE employees (
    id         int PRIMARY KEY,
    name       text NOT NULL,
    manager_id int REFERENCES employees(id)
);

-- 7.2 ranking + top-N per grup (ada nilai kembar sengaja: 800 dan 500)
CREATE TABLE product_sales (
    id          serial PRIMARY KEY,
    category_id int  NOT NULL REFERENCES categories(id),
    name        text NOT NULL,
    total_sold  int  NOT NULL
);

-- 7.2 LAG/LEAD: perbandingan periode (bulan Mei sengaja turun)
CREATE TABLE omzet_bulanan (
    bulan date PRIMARY KEY,
    omzet numeric(14,2) NOT NULL
);

-- 7.2 running total + moving average. 9 dan 10 Okt sengaja bolong (tidak ada baris)
-- untuk lihat bedanya frame ROWS vs hari kalender.
CREATE TABLE penjualan_harian (
    tanggal   date PRIMARY KEY,
    penjualan numeric(14,2) NOT NULL
);

-- 7.2 "3 transaksi terbaru per user" dan deteksi duplikat
CREATE TABLE users (
    id   int PRIMARY KEY,
    name text NOT NULL
);

CREATE TABLE orders (
    id         serial PRIMARY KEY,
    user_id    int NOT NULL REFERENCES users(id),
    total      numeric(12,2) NOT NULL,
    category_id int  NOT NULL REFERENCES categories(id),
    created_at timestamp NOT NULL
);

-- 7.3 agregasi kondisional. Sengaja ada: diskon NULL, voucher dengan jumlah 0 (pembagi nol),
-- dan bulan Agustus tanpa refund (SUM CASE tanpa ELSE jadi NULL).
CREATE TABLE transaksi (
    id     serial PRIMARY KEY,
    bulan  date          NOT NULL,
    metode text          NOT NULL,
    status text          NOT NULL,
    jumlah numeric(12,2) NOT NULL,
    diskon numeric(12,2)
);