#!/usr/bin/env bash
# Seri bergantian jit off/on untuk laporan bulanan per kategori.
# Pakai: docker compose up -d --wait && ./scripts/bench-jit.sh
# Run 0 = pemanasan (dibuang), lalu off/on bergantian. Query harus sama dengan OrdersRepository.monthlyCategoryReport() (cek manual).
set -euo pipefail
cd "$(dirname "$0")/.."

QUERY='WITH monthly_category AS (  SELECT DATE_TRUNC('\''month'\'', o.created_at) AS bulan, o.category_id, c.name AS category_name,  COUNT(*) AS jumlah_order, SUM(o.total) AS omzet,  SUM(SUM(o.total)) OVER (PARTITION BY o.category_id) AS total_per_category  FROM orders o JOIN categories c ON o.category_id = c.id  GROUP BY DATE_TRUNC('\''month'\'', o.created_at), o.category_id, c.name) SELECT bulan, category_id AS "categoryId", category_name AS "categoryName", jumlah_order AS "jumlahOrder", omzet, total_per_category AS "totalPerCategory",  RANK() OVER (PARTITION BY bulan ORDER BY omzet DESC) AS "rankCategory" FROM monthly_category ORDER BY bulan, "rankCategory", category_id;'

# Satu sesi psql untuk semua run (satu backend), supaya inisialisasi JIT tidak dibayar ulang tiap run.
{
  echo "SET work_mem='64MB';"
  echo "SELECT current_setting('jit') AS jit, current_setting('jit_above_cost') AS cost \gset"
  echo '\echo SHOW jit=:jit jit_above_cost=:cost'
  for r in "0 off" "1 off" "2 on" "3 off" "4 on" "5 off" "6 on" "7 off" "8 on" "9 off" "10 on"; do
    set -- $r
    echo '\echo RUN '"$1 jit=$2"
    echo "SET jit=$2;"
    echo "EXPLAIN (ANALYZE, SETTINGS) $QUERY"
  done
} | docker compose exec -T postgres psql -U clinic -d clinic |
  grep -E "^SHOW|^RUN|Settings:|Functions:|Timing:|Execution Time:"
