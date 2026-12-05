INSERT INTO categories (id, name, parent_id) VALUES
    (1, 'Elektronik',     NULL),
    (2, 'Fashion',        NULL),
    (3, 'Rumah Tangga',   NULL),
    (4, 'Laptop',         1),
    (5, 'Smartphone',     1),
    (6, 'Gaming Laptop',  4),
    (7, 'Pria',           2),
    (8, 'Wanita',         2),
    (9, 'Dapur',          3);

INSERT INTO employees (id, name, manager_id) VALUES
    (1, 'Budi (CEO)',      NULL),
    (2, 'Sari (CTO)',      1),
    (3, 'Andi (CFO)',      1),
    (4, 'Dewi (Eng Mgr)',  2),
    (5, 'Rudi (Backend)',  4),
    (6, 'Lina (Backend)',  4),
    (7, 'Tono (Akuntan)',  3);

INSERT INTO product_sales (category_id, name, total_sold) VALUES
    (4, 'Laptop A', 900), (4, 'Laptop B', 800), (4, 'Laptop C', 800),
    (4, 'Laptop D', 700), (4, 'Laptop E', 300),
    (5, 'HP A', 1500), (5, 'HP B', 1200), (5, 'HP C', 500),
    (5, 'HP D', 500),  (5, 'HP E', 100),
    (7, 'Kemeja', 640), (7, 'Celana', 610), (7, 'Jaket', 400), (7, 'Topi', 150),
    (8, 'Dress', 720),  (8, 'Rok', 720),    (8, 'Blouse', 480),
    (9, 'Panci', 300),  (9, 'Wajan', 250);

INSERT INTO omzet_bulanan (bulan, omzet) VALUES
    ('2026-01-01', 100000000), ('2026-02-01', 110000000),
    ('2026-03-01', 125000000), ('2026-04-01', 130000000),
    ('2026-05-01',  95000000), ('2026-06-01', 120000000),
    ('2026-07-01', 140000000), ('2026-08-01', 150000000),
    ('2026-09-01', 148000000), ('2026-10-01', 170000000);

INSERT INTO penjualan_harian (tanggal, penjualan)
SELECT d::date, 800000 + (extract(day FROM d)::int * 137000 % 600000)
FROM   generate_series('2026-10-01'::date, '2026-10-20'::date, '1 day') AS d
WHERE  d::date NOT IN ('2026-10-09', '2026-10-10');

INSERT INTO users (id, name) 
SELECT g, 'user-' || g FROM generate_series(1, 2000) g;

-- seed random() supaya created_at sama tiap DB dibuat ulang (angka before/after bisa dibandingkan)
SELECT setseed(0.42);

INSERT INTO orders (user_id, total, category_id, created_at)
SELECT
    ((g - 1) % (SELECT COUNT(*) FROM users)) + 1,
    -- random(), bukan rumus g: user_id juga turunan g, jadi total ikut terkunci per user
    50000 + floor(random() * 2000)::int * 100,
    -- hanya kategori leaf; total parent didapat lewat roll-up di query
    -- power() sengaja bikin timpang: 5 ~45%, 8 ~19%, 7 ~14%, 9 ~12%, 6 ~11%
    (ARRAY[5, 8, 7, 9, 6])[1 + floor(power(random(), 2) * 5)::int],
    -- literal, bukan now(), supaya bisa diulang
    timestamp '2025-12-01'
        + (random() * 365 * interval '1 day')
FROM generate_series(1, 1000000) AS g;

INSERT INTO transaksi (bulan, metode, status, jumlah, diskon) VALUES
    ('2026-08-01', 'transfer', 'sukses', 500000, NULL),
    ('2026-08-01', 'transfer', 'sukses', 300000, 50000),
    ('2026-08-01', 'kartu',    'gagal',  200000, NULL),
    ('2026-08-01', 'kartu',    'sukses', 450000, NULL),
    ('2026-09-01', 'transfer', 'sukses', 700000, NULL),
    ('2026-09-01', 'kartu',    'sukses', 250000, 25000),
    ('2026-09-01', 'kartu',    'refund', 250000, NULL),
    ('2026-09-01', 'voucher',  'sukses', 0,      NULL),
    ('2026-10-01', 'transfer', 'gagal',  400000, NULL),
    ('2026-10-01', 'kartu',    'sukses', 600000, 60000),
    ('2026-10-01', 'voucher',  'sukses', 0,      NULL),
    ('2026-10-01', 'voucher',  'gagal',  0,      NULL);