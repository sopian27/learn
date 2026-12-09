// Run: k6 run -e ENDPOINT=valuation|history|history_deep load-test/read.js
// Needs a DB seeded with load-test/seed-read.sql (ids 1-90 shallow, 91-100 deep). Read-only, safe to repeat.
// Overrides: -e BASE_URL=... -e RATE=50 -e DURATION=2m -e LIMIT=100
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8082';
const ENDPOINT = __ENV.ENDPOINT || 'valuation';
const LIMIT = __ENV.LIMIT || 100;

const ids = (from, to) => Array.from({ length: to - from + 1 }, (_, i) => from + i);
const TARGETS = {
  valuation: { ids: ids(1, 100), path: (id) => `/v1/portfolios/${id}/valuation` },
  history: { ids: ids(1, 90), path: (id) => `/v1/portfolios/${id}/report/history?limit=${LIMIT}` },
  history_deep: { ids: ids(91, 100), path: (id) => `/v1/portfolios/${id}/report/history?limit=${LIMIT}` },
};
const target = TARGETS[ENDPOINT];

// Rate and thresholds are assumptions, not an agreed SLO.
export const options = {
  scenarios: {
    reads: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 50),
      timeUnit: '1s',
      duration: __ENV.DURATION || '2m',
      preAllocatedVUs: 50,
      maxVUs: 200,
    },
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    http_req_duration: ['p(95)<300'],
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
    dropped_iterations: ['count==0'],
  },
};

export default function () {
  const id = target.ids[Math.floor(Math.random() * target.ids.length)];
  const res = http.get(BASE_URL + target.path(id));
  check(res, { 'status 200': (r) => r.status === 200 && r.json().length !== 0 });
}
