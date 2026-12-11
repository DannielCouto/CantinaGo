// SCRUM-1134, SLO3: p95 of POST /api/orders < 800 ms and error rate < 1 % with 100 concurrent users.
//
// Lunch time rush: each virtual user is a customer who orders a dish to a room on campus and then
// cancels it (US3.4), so the points of sale's queues do not fill up with test orders. The setup
// looks for a delivery time the rules accept (BR15 lead time, BR16 opening and ordering hours, the
// menu of that day), so the test runs on any day and at any hour.
import http from 'k6/http';
import { check, fail, sleep } from 'k6';
import { auth, BASE_URL, concurrentUsers, createUsers, expectStatus, summaryTo } from './lib.js';

const USERS = 100;

export const options = {
  scenarios: { order: concurrentUsers(USERS) },
  thresholds: {
    'http_req_duration{endpoint:order}': ['p(95)<800'],
    'http_req_failed{endpoint:order}': ['rate<0.01'],
    checks: ['rate>0.99'],
  },
};

/** Delivery times to try, in UTC: lunch and dinner, today and the next four days. */
function candidateTimes() {
  const times = [];
  const today = new Date();
  for (let day = 0; day <= 4; day++) {
    const date = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate() + day));
    const iso = date.toISOString().slice(0, 10);
    for (const hour of ['12:30', '13:00', '19:30']) {
      times.push({ date: iso, deliverAt: `${iso}T${hour}:00Z` });
    }
  }
  return times;
}

function placeOrder(token, order, tags) {
  return http.post(`${BASE_URL}/api/orders`, JSON.stringify(order), auth(token, { tags }));
}

function cancelOrder(token, id) {
  return http.post(`${BASE_URL}/api/orders/${id}/cancel`, null, auth(token, { tags: { endpoint: 'cancel' } }));
}

export function setup() {
  const customers = createUsers('CUSTOMER', USERS);
  const buildings = expectStatus(http.get(`${BASE_URL}/api/buildings`, auth(customers[0])), 200, 'list buildings')
    .json()
    .filter((b) => b.rooms.length > 0);
  const vendors = expectStatus(http.get(`${BASE_URL}/api/vendors`), 200, 'list vendors').json();

  for (const { date, deliverAt } of candidateTimes()) {
    for (const vendor of vendors) {
      const menu = http.get(`${BASE_URL}/api/vendors/${vendor.id}/products?date=${date}`, { tags: { endpoint: 'setup' } });
      const dishes = menu.status === 200 ? menu.json().filter((p) => p.available) : [];
      if (dishes.length === 0) continue;
      const order = {
        vendorId: vendor.id,
        lines: [{ productId: dishes[0].id, quantity: 1 }],
        location: { buildingId: buildings[0].id, room: buildings[0].rooms[0] },
        deliverAt,
      };
      const probe = placeOrder(customers[0], order, { endpoint: 'setup' });
      if (probe.status === 201) {
        cancelOrder(customers[0], probe.json('id'));
        console.log(`Ordering from ${vendor.name} for ${deliverAt}`);
        return { customers, buildings, vendorId: vendor.id, dishes: dishes.map((d) => d.id), deliverAt };
      }
    }
  }
  return fail('no point of sale takes orders in the next days: check the opening and ordering hours');
}

export default function (data) {
  const token = data.customers[(__VU - 1) % data.customers.length];
  const building = data.buildings[Math.floor(Math.random() * data.buildings.length)];
  const order = {
    vendorId: data.vendorId,
    lines: [{ productId: data.dishes[Math.floor(Math.random() * data.dishes.length)], quantity: 1 }],
    location: { buildingId: building.id, room: building.rooms[Math.floor(Math.random() * building.rooms.length)] },
    deliverAt: data.deliverAt,
  };
  const res = placeOrder(token, order, { endpoint: 'order' });
  check(res, { 'order: 201': (r) => r.status === 201 });
  if (res.status === 201) {
    check(cancelOrder(token, res.json('id')), { 'cancel order: 200': (r) => r.status === 200 });
  }
  sleep(1 + 2 * Math.random());
}

export const handleSummary = summaryTo('slo3-orders');
