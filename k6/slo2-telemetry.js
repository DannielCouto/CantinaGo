// SCRUM-1134, SLO2: delay between a telemetry reading and the e-bike state update < 5 s at
// 10 readings/s ("Teste k6 ou execução do simulador", Product Specs 4.2).
//
// k6 has no MQTT without a custom build, so the load comes from the fleet simulator itself: 30
// e-bikes every 3 s is 10 readings/s (README, "Testes de carga"). The backend measures the delay of
// every reading (US11.4); this test reads it from GET /api/kpis/technical while the simulator runs
// and checks both the delay and that the rate really was 10 readings/s.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Gauge } from 'k6/metrics';
import { auth, BASE_URL, HOLD, login, summaryTo } from './lib.js';

const delayP95 = new Gauge('telemetry_delay_p95_ms');
const delayMax = new Gauge('telemetry_delay_max_ms');
const rate = new Gauge('telemetry_readings_per_s');

export const options = {
  scenarios: { watch: { executor: 'constant-vus', vus: 1, duration: HOLD } },
  thresholds: {
    telemetry_delay_p95_ms: ['value<5000'],
    // 30 e-bikes every 3 s; a little under 10 for the time the simulator takes to publish a round.
    telemetry_readings_per_s: ['value>=9.5'],
    checks: ['rate>0.99'],
  },
};

function technical(token) {
  const res = http.get(`${BASE_URL}/api/kpis/technical`, auth(token, { tags: { endpoint: 'kpis' } }));
  check(res, { 'technical metrics: 200': (r) => r.status === 200 });
  return res.status === 200 ? res.json('telemetry') : null;
}

export function setup() {
  const token = login(__ENV.ADMIN_EMAIL || 'admin@ua.test', __ENV.ADMIN_PASSWORD || 'cantinago');
  // Let one round of readings arrive, so the window starts with the simulator running.
  sleep(5);
  const start = technical(token);
  return { token, readings: start ? start.readings : 0, at: Date.now() };
}

export default function (data) {
  sleep(5);
  const t = technical(data.token);
  if (!t) return;
  check(t, { 'readings are arriving': (x) => x.readings > data.readings });
  delayP95.add(t.p95Ms ?? 0);
  delayMax.add(t.maxMs ?? 0);
  rate.add((t.readings - data.readings) / ((Date.now() - data.at) / 1000));
}

export const handleSummary = summaryTo('slo2-telemetry');
