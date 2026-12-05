EXPLAIN (ANALYZE, BUFFERS)
SELECT o.id, u.name AS user_name, o.total, o.created_at
FROM orders o
JOIN users u ON o.user_id = u.id
where o.user_id =1
order by created_at desc
limit 10;


QUERY PLAN                                                                                                                                  |
--------------------------------------------------------------------------------------------------------------------------------------------+
Limit  (cost=13635.04..13635.06 rows=10 width=27) (actual time=267.531..272.442 rows=10 loops=1)                                            |
  Buffers: shared hit=4848 read=2508                                                                                                        |
  ->  Sort  (cost=13635.04..13636.28 rows=497 width=27) (actual time=267.500..272.409 rows=10 loops=1)                                      |
        Sort Key: o.created_at DESC                                                                                                         |
        Sort Method: top-N heapsort  Memory: 26kB                                                                                           |
        Buffers: shared hit=4848 read=2508                                                                                                  |
        ->  Nested Loop  (cost=1000.28..13624.30 rows=497 width=27) (actual time=1.909..271.646 rows=500 loops=1)                           |
              Buffers: shared hit=4848 read=2508                                                                                            |
              ->  Index Scan using users_pkey on users u  (cost=0.28..8.29 rows=1 width=13) (actual time=0.228..0.236 rows=1 loops=1)       |
                    Index Cond: (id = 1)                                                                                                    |
                    Buffers: shared hit=3                                                                                                   |
              ->  Gather  (cost=1000.00..13611.03 rows=497 width=22) (actual time=1.678..271.187 rows=500 loops=1)                          |
                    Workers Planned: 2                                                                                                      |
                    Workers Launched: 2                                                                                                     |
                    Buffers: shared hit=4845 read=2508                                                                                      |
                    ->  Parallel Seq Scan on orders o  (cost=0.00..12561.33 rows=207 width=22) (actual time=2.961..249.219 rows=167 loops=3)|
                          Filter: (user_id = 1)                                                                                             |
                          Rows Removed by Filter: 333167                                                                                    |
                          Buffers: shared hit=4845 read=2508                                                                                |
Planning Time: 3.445 ms                                                                                                                     |
Execution Time: 273.026 ms                                                                                                                  |                                                                                                          |

penjelasan:
1. yang mahal adalah node
2. Parallel Seq Scan on orders: baca seluruh tabel.
3. Rows Removed by Filter: 333167 itu per loop, dan loops=3 (2 worker + 1 leader). Total sekitar 1 juta baris dibuang demi 500 baris.