// Run: k6 run load-test/portfolio.js
// Overrides: -e BASE_URL=... -e PORTFOLIOS=100 -e RATE=50 -e DURATION=2m -e SYMBOLS=5
// Every run inserts rows; reset between comparisons: docker compose down -v && docker compose up -d
import http from 'k6/http';
import { check, fail } from 'k6';
import exec from 'k6/execution';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PORTFOLIOS = Number(__ENV.PORTFOLIOS || 100);
const PRICES = { BTC: 60000, ETH: 3000, SOL: 150, BNB: 550, ADA: 0.45 };
// SYMBOLS=1 with PORTFOLIOS=1 makes every write hit the same position row.
const SYMBOLS = Object.keys(PRICES).slice(0, Number(__ENV.SYMBOLS || 5));

// Rate and thresholds are assumptions, not an agreed SLO.
export const options = {
  scenarios: {
    mixed: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 50),
      timeUnit: '1s',
      duration: __ENV.DURATION || '2m',
      preAllocatedVUs: 50,
      maxVUs: 200,
    },
  },
  setupTimeout: '5m',
  summaryTrendStats: ['avg', 'p(50)', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    'http_req_duration{name:record}': ['p(95)<500'],
    'http_req_duration{name:positions}': ['p(95)<300'],
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
    dropped_iterations: ['count==0'],
  },
};

const json = (name, extra) => ({
  headers: Object.assign({ 'Content-Type': 'application/json' }, extra),
  tags: { name },
});

const pick = (list) => list[Math.floor(Math.random() * list.length)];

function transaction(symbol, type, quantity) {
  const price = PRICES[symbol] * (0.9 + Math.random() * 0.2);
  return JSON.stringify({ symbol, type, quantity, price: price.toFixed(8) });
}

function record(id, key, body) {
  return http.post(`${BASE_URL}/v1/portfolios/${id}/transactions`, body,
    json('record', { 'Idempotency-Key': key }));
}

export function setup() {
  const run = Date.now().toString(36);
  const ids = [];
  for (let i = 0; i < PORTFOLIOS; i++) {
    const res = http.post(`${BASE_URL}/v1/portfolios`,
      JSON.stringify({ name: `load-${run}-${i}` }), json('create'));
    if (res.status !== 201) fail(`create portfolio: ${res.status} ${res.body}`);
    const id = res.json('id');
    ids.push(id);
    // Large opening balance so later SELLs never hit 422 "Insufficient quantity".
    for (const symbol of SYMBOLS) {
      const seeded = record(id, `seed-${run}-${symbol}`, transaction(symbol, 'BUY', '1000000'));
      if (seeded.status !== 201) fail(`seed ${symbol}: ${seeded.status} ${seeded.body}`);
    }
  }
  return { run, ids };
}

// Mix: 60% read positions, 25% BUY, 14% SELL, 1% create portfolio.
// 4% of iterations (all SELL) also replay their request, sequentially, not concurrently.
export default function ({ run, ids }) {
  const id = pick(ids);
  const roll = Math.random();

  if (roll < 0.60) {
    const res = http.get(`${BASE_URL}/v1/portfolios/${id}/positions`, { tags: { name: 'positions' } });
    check(res, { 'positions 200': (r) => r.status === 200 && r.json().length > 0 });
    return;
  }
  if (roll >= 0.99) {
    const res = http.post(`${BASE_URL}/v1/portfolios`,
      JSON.stringify({ name: `load-${run}-extra` }), json('create'));
    check(res, { 'create 201': (r) => r.status === 201 });
    return;
  }

  const key = `${run}-${exec.scenario.iterationInTest}`;
  const body = transaction(pick(SYMBOLS), roll < 0.85 ? 'BUY' : 'SELL',
    (0.001 + Math.random()).toFixed(8));
  const first = record(id, key, body);
  check(first, { 'record 201': (r) => r.status === 201 });

  if (roll >= 0.95 && first.status === 201) {
    const again = record(id, key, body);
    check(again, { 'replay same id': (r) => r.status === 201 && r.json('id') === first.json('id') });
  }
}
