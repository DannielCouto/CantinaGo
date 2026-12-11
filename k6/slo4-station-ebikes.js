// SCRUM-1134, SLO4: p95 of GET /api/stations/{id}/ebikes < 300 ms with 50 concurrent users.
//
// Anyone can look up the reservable e-bikes of a station (BR1), with or without a type filter.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL, concurrentUsers, expectStatus, summaryTo } from './lib.js';

const USERS = 50;
const FILTERS = ['', '?type=NORMAL', '?type=CARGO'];

export const options = {
  scenarios: { browse: concurrentUsers(USERS) },
  thresholds: {
    'http_req_duration{endpoint:station-ebikes}': ['p(95)<300'],
    checks: ['rate>0.99'],
  },
};

export function setup() {
  const stations = expectStatus(http.get(`${BASE_URL}/api/stations`), 200, 'list stations').json();
  return { stationIds: stations.map((s) => s.id) };
}

export default function (data) {
  const stationId = data.stationIds[Math.floor(Math.random() * data.stationIds.length)];
  const filter = FILTERS[Math.floor(Math.random() * FILTERS.length)];
  const res = http.get(`${BASE_URL}/api/stations/${stationId}/ebikes${filter}`, {
    tags: { endpoint: 'station-ebikes' },
  });
  check(res, {
    'station e-bikes: 200': (r) => r.status === 200,
    'station e-bikes: a list': (r) => r.status === 200 && Array.isArray(r.json()),
  });
  sleep(0.5 + Math.random());
}

export const handleSummary = summaryTo('slo4-station-ebikes');
