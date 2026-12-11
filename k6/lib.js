// SCRUM-1134: helpers shared by the k6 load tests of the SLOs (Product Specs 4.2).
import http from 'k6/http';
import { check, fail } from 'k6';

/** Where the stack answers: Nginx on port 80 by default, which also proxies /api. */
export const BASE_URL = (__ENV.BASE_URL || 'http://localhost').replace(/\/$/, '');

/** How long each test holds its peak load. */
export const HOLD = __ENV.HOLD || '1m';

const ADMIN_EMAIL = __ENV.ADMIN_EMAIL || 'admin@ua.test';
// Local demo password of the seeded synthetic accounts (docker-compose.yml, DEMO_PASSWORD).
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD || 'cantinago';
const PASSWORD = 'k6-load-test';

const JSON_HEADERS = { 'Content-Type': 'application/json' };

/** Ramp up to `users` concurrent users, hold them for HOLD, ramp down. */
export function concurrentUsers(users) {
  return {
    executor: 'ramping-vus',
    startVUs: 0,
    stages: [
      { duration: '15s', target: users },
      { duration: HOLD, target: users },
      { duration: '5s', target: 0 },
    ],
    gracefulRampDown: '5s',
  };
}

export function login(email, password) {
  const res = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({ email, password }), {
    headers: JSON_HEADERS,
    tags: { endpoint: 'login' },
  });
  if (res.status !== 200) {
    fail(`login of ${email} failed: ${res.status} ${res.body}`);
  }
  return res.json('token');
}

export function auth(token, extra = {}) {
  return { headers: { ...JSON_HEADERS, Authorization: `Bearer ${token}` }, ...extra };
}

/**
 * Creates `count` synthetic accounts with `role` in one bulk import (SCRUM-1133, max 200) and logs
 * each one in. Each test run gets fresh accounts, so no state is left over from an earlier run.
 */
export function createUsers(role, count) {
  const run = Date.now();
  const emails = Array.from({ length: count }, (_, i) => `k6-${run}-${role.toLowerCase()}-${i + 1}@ua.test`);
  const csv = ['name,email,password,roles']
    .concat(emails.map((email, i) => `k6 ${role} ${i + 1},${email},${PASSWORD},${role}`))
    .join('\n');
  const admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
  const res = http.post(
    `${BASE_URL}/api/users/import`,
    { file: http.file(csv, 'k6-accounts.csv', 'text/csv') },
    { headers: { Authorization: `Bearer ${admin}` }, tags: { endpoint: 'setup' } },
  );
  if (res.status !== 201) {
    fail(`importing the ${role} accounts failed: ${res.status} ${res.body}`);
  }
  return emails.map((email) => login(email, PASSWORD));
}

/** Fails the setup unless the response has the expected status. */
export function expectStatus(res, status, what) {
  if (!check(res, { [`${what}: ${status}`]: (r) => r.status === status })) {
    fail(`${what} failed: ${res.status} ${res.body}`);
  }
  return res;
}

/** Writes the k6 summary as JSON next to the scripts, besides the usual text on the console. */
export function summaryTo(name) {
  return (data) => ({
    [`results/${name}.json`]: JSON.stringify(data, null, 2),
    stdout: textSummary(data),
  });
}

/** One line per threshold: PASS or FAIL, the metric, the threshold and the measured values. */
function textSummary(data) {
  const lines = ['', 'Thresholds:'];
  for (const [name, metric] of Object.entries(data.metrics)) {
    for (const [expr, result] of Object.entries(metric.thresholds || {})) {
      lines.push(`  ${result.ok ? 'PASS' : 'FAIL'}  ${name}  ${expr}  (${describe(metric.values)})`);
    }
  }
  return lines.join('\n') + '\n';
}

function describe(values) {
  return Object.entries(values)
    .map(([k, v]) => `${k}=${typeof v === 'number' ? Math.round(v * 100) / 100 : v}`)
    .join(' ');
}
