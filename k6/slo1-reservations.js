// SCRUM-1134, SLO1: p95 of POST /api/reservations < 500 ms with 50 concurrent users.
//
// Each virtual user is a courier of its own (BR: one active reservation per courier). It looks up
// the reservable e-bikes of a station, reserves one and cancels it, so the bikes go back to the pool.
// A 409 (the bike was taken by another courier meanwhile) is a valid answer and counts in the p95.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { auth, BASE_URL, concurrentUsers, createUsers, expectStatus, summaryTo } from './lib.js';

const USERS = 50;

export const options = {
  scenarios: { reserve: concurrentUsers(USERS) },
  thresholds: {
    'http_req_duration{endpoint:reserve}': ['p(95)<500'],
    // The requests did what they should: not a fast 401 or 500 passing for a good time.
    checks: ['rate>0.99'],
  },
};

export function setup() {
  const stations = expectStatus(http.get(`${BASE_URL}/api/stations`), 200, 'list stations').json();
  return { couriers: createUsers('COURIER', USERS), stationIds: stations.map((s) => s.id) };
}

export default function (data) {
  const token = data.couriers[(__VU - 1) % data.couriers.length];
  const stationId = data.stationIds[Math.floor(Math.random() * data.stationIds.length)];

  const list = http.get(`${BASE_URL}/api/stations/${stationId}/ebikes`, { tags: { endpoint: 'list' } });
  check(list, { 'list e-bikes: 200': (r) => r.status === 200 });
  const bikes = list.status === 200 ? list.json() : [];
  if (bikes.length > 0) {
    const bike = bikes[Math.floor(Math.random() * bikes.length)];
    const res = http.post(
      `${BASE_URL}/api/reservations`,
      JSON.stringify({ ebikeCode: bike.code }),
      auth(token, { tags: { endpoint: 'reserve' }, responseCallback: http.expectedStatuses(201, 409) }),
    );
    check(res, { 'reserve: 201, or 409 when taken meanwhile': (r) => r.status === 201 || r.status === 409 });
    if (res.status === 201) {
      const cancel = http.del(`${BASE_URL}/api/reservations/${res.json('id')}`, null, auth(token, {
        tags: { endpoint: 'cancel' },
      }));
      check(cancel, { 'cancel reservation: 204': (r) => r.status === 204 });
    }
  }
  sleep(0.5 + Math.random());
}

export const handleSummary = summaryTo('slo1-reservations');
