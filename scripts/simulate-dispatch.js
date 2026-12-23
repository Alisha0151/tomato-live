// Node 18+. Needs the stack running with ENABLE_EVAL_ENDPOINTS=true:  node scripts/simulate-dispatch.js
const crypto = require('crypto');
const BASE = process.env.BASE_URL || 'http://localhost:8080';
const SECRET = process.env.PAYMENT_WEBHOOK_SECRET || 'whsec_aiopen_r2_test';
const ORDERS = 200, RIDERS = 100, CAP = 2, near = { lat: 28.6139, lng: 77.209 };
const sleep = ms => new Promise(r => setTimeout(r, ms));
let errors = 0;

async function api(method, path, token, body, headers = {}) {
  const res = await fetch(BASE + path, { method, body: typeof body === 'string' ? body : body && JSON.stringify(body),
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }), ...headers } });
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${await res.text()}`);
  return res.json();
}

async function main() {
  const a = await api('POST', '/api/eval/actors', null, { riders: RIDERS, restaurants: 5, customers: 100, near, rider_capacity: CAP });
  const orders = new Map(), winners = new Map(), load = new Map(), latency = [];
  let done = 0, violations = 0, doubles = 0, ignored = 0;
  const fail = e => { errors++; if (errors <= 10) console.error(e.message); };

  const ping = () => a.riders.forEach(r => api('POST', `/api/riders/${r.id}/location`, r.token,
    { lat: near.lat + (Math.random() - 0.5) / 100, lng: near.lng + (Math.random() - 0.5) / 100 }).catch(fail));
  ping();
  const pings = setInterval(ping, 5000);

  async function deliver(order, rider) {
    for (const status of ['PICKED_UP', 'DELIVERED']) {
      await sleep(3000);
      if (status === 'DELIVERED') load.set(rider.id, load.get(rider.id) - 1);
      await api('POST', `/api/orders/${order}/status`, rider.token, { status });
    }
    done++;
  }

  const seen = new Set();
  async function ride(rider) {
    while (done < ORDERS && Date.now() < deadline) {
      try {
        for (const o of (await api('GET', `/api/riders/${rider.id}/offers`, rider.token)).offers) {
          if (seen.has(o.offer_id)) continue;
          seen.add(o.offer_id);
          if (Math.random() < 0.1) { ignored++; continue; } // let it time out
          await api('POST', `/api/riders/${rider.id}/offers/${o.offer_id}/accept`, rider.token);
          if (winners.has(o.order_id)) doubles++;
          winners.set(o.order_id, rider.id);
          load.set(rider.id, (load.get(rider.id) || 0) + 1);
          if (load.get(rider.id) > CAP) violations++;
          latency.push(Date.now() - orders.get(o.order_id));
          deliver(o.order_id, rider).catch(fail);
        }
      } catch (e) { fail(e); }
      await sleep(1000);
    }
  }

  const deadline = Date.now() + 10 * 60 * 1000;
  const riders = a.riders.map(ride);
  for (let i = 0; i < ORDERS; i++) {
    const c = a.customers[i % a.customers.length], r = a.restaurants[i % a.restaurants.length];
    const o = await api('POST', '/api/orders', c.token, { restaurant_id: r.id, total: 100, destination: near },
      { 'Idempotency-Key': crypto.randomUUID() });
    const body = JSON.stringify({ id: `evt_${crypto.randomUUID()}`, type: 'payment.succeeded', data: { order_id: o.id, amount: 100 } });
    const t = Math.floor(Date.now() / 1000);
    const sig = crypto.createHmac('sha256', SECRET).update(`${t}.${body}`).digest('hex');
    await api('POST', '/api/payments/webhook', null, body, { 'X-Signature': `t=${t},v1=${sig}` });
    orders.set(o.id, Date.now());
    await api('POST', `/api/orders/${o.id}/status`, r.token, { status: 'READY' });
  }
  await Promise.all(riders);
  clearInterval(pings);
  latency.sort((x, y) => x - y);
  const pct = p => latency[Math.floor((latency.length - 1) * p)];
  console.log({ assigned: winners.size, delivered: done, ignoredOffers: ignored, doubleAssignments: doubles,
    capacityViolations: violations, errors, latencyMsP50: pct(0.5), latencyMsP95: pct(0.95) });
  process.exit(done === ORDERS && !doubles && !violations && !errors ? 0 : 1);
}
main().catch(e => { console.error(e); process.exit(1); });
