// Real HTTP checks against a fresh stack started with ENABLE_EVAL_ENDPOINTS=true. Run: node scripts/e2e.js
const crypto = require('crypto'), { execSync } = require('child_process');
const BASE = process.env.BASE_URL || 'http://localhost:8080', SECRET = process.env.PAYMENT_WEBHOOK_SECRET || 'whsec_aiopen_r2_test';
const HOME = { lat: 28.6139, lng: 77.209 }, sleep = ms => new Promise(r => setTimeout(r, ms));
let failed = 0;
async function call(path, token, body, headers = {}) {
  const res = await fetch(BASE + path, { method: body === undefined ? 'GET' : 'POST', body: typeof body === 'string' ? body : body && JSON.stringify(body),
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }), ...headers } });
  const text = await res.text();
  let data; try { data = JSON.parse(text); } catch { data = text; }
  return { code: res.status, data };
}
function check(name, ok, info) { if (!ok) failed++; console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${ok ? '' : ' ' + JSON.stringify(info)}`); }
const register = async role => { const email = `${crypto.randomUUID()}@t.io`; return { email, ...(await call('/api/auth/register', null, { role, email, password: 'password123', ...HOME })).data }; };
function webhook(body, secret = SECRET) {
  const t = Math.floor(Date.now() / 1000), sig = crypto.createHmac('sha256', secret).update(`${t}.${body}`).digest('hex');
  return call('/api/payments/webhook', null, body, { 'X-Signature': `t=${t},v1=${sig}` });
}
(async () => {
  const demoLogin = email => call('/api/auth/login', null, { email, password: 'demo1234' });
  const customerDemo = await demoLogin('customer@demo.tomato');
  if (customerDemo.code !== 200) console.log('SKIP demo-data checks (start with SEED_DEMO=true)');
  else {
    const tok = customerDemo.data.token;
    for (const [role, email] of [['restaurant', 'spice@demo.tomato'], ['rider', 'rider1@demo.tomato']]) check(`demo ${role} login`, (await demoLogin(email)).code === 200);
    const admin0 = await call('/api/auth/login', null, { email: process.env.ADMIN_EMAIL || 'admin@tomato.live', password: process.env.ADMIN_PASSWORD || 'admin-local-1234' });
    check('admin login and admin API', admin0.code === 200 && (await call('/api/admin/summary', admin0.data.token)).code === 200, admin0);
    const places = (await call('/api/restaurants', tok)).data;
    check('six demo restaurants', ['Spice Route', 'Napoli Slice', 'Dragon Bowl', 'Green Leaf', 'Burger Barn', 'Sweet Tooth'].every(n => places.some(p => p.name === n)), places.map(p => p.name));
    const menus = await Promise.all(places.map(p => call(`/api/restaurants/${p.id}/menu`, tok)));
    check('26 demo dishes via the API', menus.flatMap(m => m.data).filter(d => d.description).length >= 26);
    check('coupon WELCOME20', (await call('/api/coupons/WELCOME20', tok)).data.percent === 20);
    check('dish search finds pizza', (await call('/api/restaurants?q=pizza', tok)).data.some(p => p.name === 'Napoli Slice'));
    const spice = places.find(p => p.name === 'Spice Route'), dal = menus[places.indexOf(spice)].data.find(d => d.name === 'Dal Makhani');
    const o = (await call('/api/orders', tok, { restaurant_id: spice.id, coupon: 'WELCOME20', items: [{ id: dal.id, quantity: 2 }], address: 'Demo', destination: HOME }, { 'Idempotency-Key': crypto.randomUUID() })).data;
    check('coupon order total is 304 (380 less 20%)', Number(o.total) === 304, o);
  }
  const shop = await register('RESTAURANT'), cust = await register('CUSTOMER'), rider = await register('RIDER');
  check('register', shop.token && cust.token && rider.token, shop);
  check('no token gives 401', (await call('/api/orders', null)).code === 401);
  await call('/api/menu', shop.token, { name: 'Thali', price: 120 });
  const menu = (await call(`/api/restaurants/${shop.id}/menu`, cust.token)).data;
  check('menu', menu.length === 1, menu);
  await call(`/api/riders/${rider.id}/location`, rider.token, HOME);
  const cart = { restaurant_id: shop.id, items: [{ id: menu[0].id, quantity: 2 }], address: 'A-1', destination: HOME };

  async function paidReadyOrder() {
    const key = { 'Idempotency-Key': crypto.randomUUID() };
    const a = (await call('/api/orders', cust.token, cart, key)).data, b = (await call('/api/orders', cust.token, cart, key)).data;
    check('idempotent checkout, total 240', a.id && a.id === b.id && Number(a.total) === 240, [a, b]);
    const early = await call(`/api/orders/${a.id}/status`, shop.token, { status: 'READY' });
    check('unpaid order cannot be READY', early.code === 409, early);
    const event = JSON.stringify({ id: `evt_${a.id}_${Date.now()}`, type: 'payment.succeeded', data: { order_id: a.id, amount: 240 } });
    check('forged webhook rejected', (await webhook(event, 'wrong')).code === 401);
    const p = (await call('/api/payments/initiate', cust.token, { order_id: a.id })).data;
    const f = await call(`/api/payments/mock/${p.payment_id}?success=false`, cust.token, {});
    check('failed payment', f.data.result === 'FAILED_RECORDED', f);
    const ok = await webhook(event), again = await webhook(event);
    check('signed webhook accepts, replay ignored', ok.data.result === 'ACCEPTED' && again.data.result === 'DUPLICATE', [ok, again]);
    await call(`/api/orders/${a.id}/status`, shop.token, { status: 'READY' });
    return a.id;
  }
  async function takeOffer(order) {
    for (let i = 0; i < 15; i++) {
      const offer = (await call(`/api/riders/${rider.id}/offers`, rider.token)).data.offers?.find(o => o.order_id === order);
      if (offer) {
        const res = await call(`/api/riders/${rider.id}/offers/${offer.offer_id}/accept`, rider.token, {});
        return check(`dispatch and accept order ${order}`, res.code === 200, res);
      }
      await sleep(1000);
    }
    check(`offer for order ${order}`, false, 'none within 15 s');
  }
  const first = await paidReadyOrder(); await takeOffer(first);
  const second = await paidReadyOrder(); await takeOffer(second); // same route, so batched

  const stop = new AbortController(), res = await fetch(`${BASE}/api/orders/${first}/track`, { headers: { Authorization: `Bearer ${cust.token}` }, signal: stop.signal });
  const chunk = new TextDecoder().decode((await res.body.getReader().read()).value);
  check('SSE sends rider and ETA', chunk.includes('"lat"') && chunk.includes('eta_minutes'), chunk); stop.abort();
  const help = await call('/api/support/ask', cust.token, { order_id: first, question: 'Where is my order?' });
  check(`support (${help.data.source})`, help.code === 200 && !!help.data.answer, help);
  check('unknown order is 404', (await call('/api/support/ask', cust.token, { order_id: '999999' })).code === 404);
  for (const status of ['PICKED_UP', 'DELIVERED']) {
    const r = await call(`/api/orders/${first}/status`, rider.token, { status });
    check(status, r.data.status === status, r);
  }
  const boss = await register('CUSTOMER'); // promote a test user; there is no admin seeding yet
  execSync(`docker compose exec -T db psql -U tomato -d tomato -c "update users set role='ADMIN' where id=${Number(boss.id)}"`);
  const admin = (await call('/api/auth/login', null, { email: boss.email, password: 'password123' })).data;
  const stats = await call('/api/ops/stats', admin.token);
  check('admin stats with surge', stats.data.surge_multiplier >= 1, stats);
  console.log(failed ? `${failed} FAILED` : 'ALL PASSED'); process.exit(failed ? 1 : 0);
})().catch(e => { console.error('CRASH', e); process.exit(1); });
