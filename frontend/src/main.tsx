import { Button } from './components/ui/button';
import { Card } from './components/ui/card';
import { Input } from './components/ui/input';
import { Bike } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import './index.css';
import { Cart, MenuManager } from './Shop';
import { Admin } from './Admin';
import { RiderExtras } from './Rider';

type Session = { id: string; token: string; role: string };
type Order = { id: string; status: string; total: number };
type Track = { status: string; rider: { lat: number; lng: number } | null; distance_km: number | null; eta_minutes: number | null; timestamp: string };
const HOME = { lat: 28.6139, lng: 77.209 };

async function api<T = any>(path: string, token?: string, body?: unknown, headers: Record<string, string> = {}): Promise<T> {
  const controller = new AbortController();
  const timeout = window.setTimeout(() => controller.abort(), 15000);
  let res: Response;
  try {
    res = await fetch('/api' + path, { method: body === undefined ? 'GET' : 'POST', body: body === undefined ? undefined : JSON.stringify(body),
      headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}), ...headers },
      signal: controller.signal });
  } catch (e) {
    if (controller.signal.aborted) throw new Error('Server response timed out. Please try again in a moment.');
    throw new Error('Unable to reach the server. Please check the connection and try again.');
  } finally {
    window.clearTimeout(timeout);
  }
  const raw = await res.text();
  let data: any = {};
  try { data = raw ? JSON.parse(raw) : {}; } catch { data = { error: { message: raw || `HTTP ${res.status}` } }; }
  if (!res.ok) throw new Error(data.error?.message ?? data.message ?? `Request failed (${res.status})`);
  return data;
}

function Login({ done }: { done: (s: Session) => void }) {
  const [f, set] = useState({ email: '', password: '', role: 'CUSTOMER' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const go = async (register: boolean) => {
    if (busy) return;
    setError('');
    if (!f.email.trim() || !f.password) { setError('Please enter your email and password.'); return; }
    setBusy(true);
    try {
      const r = await api(register ? '/auth/register' : '/auth/login', undefined,
        register ? { ...f, email: f.email.trim().toLowerCase(), ...HOME } : { ...f, email: f.email.trim().toLowerCase() });
      if (!r?.token) throw new Error('Server did not return a login token. Please try again.');
      const payload = r.token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
      const role = JSON.parse(atob(payload)).role;
      done({ ...r, role });
    } catch (e) { setError((e as Error)?.message || 'Unable to sign in. Please try again.'); }
    finally { setBusy(false); }
  };
  return <Card className="mx-auto mt-16 max-w-sm space-y-3 p-5">
    <h2 className="text-2xl font-bold">Welcome</h2>
    <form className="space-y-3" onSubmit={e => { e.preventDefault(); void go(false); }}>
      <Input placeholder="Email" value={f.email} onChange={e => set({ ...f, email: e.target.value })} />
      <Input type="password" placeholder="Password (8+ characters)" value={f.password} onChange={e => set({ ...f, password: e.target.value })} />
      <select className="box w-full" value={f.role} onChange={e => set({ ...f, role: e.target.value })}><option>CUSTOMER</option><option>RESTAURANT</option><option>RIDER</option></select>
      <div className="flex gap-2">
        <Button type="submit" disabled={busy}>{busy ? 'Please wait…' : 'Log in'}</Button>
        <Button type="button" disabled={busy} onClick={() => void go(true)}>Register</Button>
      </div>
    </form>
    <p className="min-h-5 text-sm text-red-600" role="alert">{error}</p>
    <p className="text-xs text-muted-foreground">Demo accounts (password demo1234):</p>
    <div className="flex flex-wrap gap-2">{[['Customer', 'customer@demo.tomato'], ['Restaurant', 'spice@demo.tomato'], ['Rider', 'rider1@demo.tomato']].map(([n, e]) => <Button key={n} type="button" variant="outline" size="sm" onClick={() => set({ ...f, email: e, password: 'demo1234' })}>{n}</Button>)}</div>
  </Card>;
}

function LiveTrack({ id, token }: { id: string; token: string }) {
  const [t, setT] = useState<Track>();
  const el = useRef<HTMLDivElement>(null);
  const map = useRef<L.Map>();
  const dot = useRef<L.CircleMarker>();
  useEffect(() => {
    map.current = L.map(el.current!).setView([HOME.lat, HOME.lng], 14);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { attribution: '© OpenStreetMap' }).addTo(map.current);
    const stop = new AbortController();
    (async () => {
      while (!stop.signal.aborted) {
        try {
          const res = await fetch(`/api/orders/${id}/track`, { headers: { Authorization: `Bearer ${token}` }, signal: stop.signal });
          if (!res.ok) return;
          const reader = res.body!.pipeThrough(new TextDecoderStream()).getReader();
          let buffer = '';
          for (let r = await reader.read(); !r.done; r = await reader.read()) {
            const parts = (buffer + r.value).split('\n\n');
            buffer = parts.pop()!;
            for (const part of parts) {
              const line = part.split('\n').find(l => l.startsWith('data:'));
              if (line) setT(JSON.parse(line.slice(5)));
            }
          }
        } catch { /* reconnect below */ }
        await new Promise(r => setTimeout(r, 2000));
      }
    })();
    return () => { stop.abort(); map.current?.remove(); dot.current = undefined; };
  }, [id, token]);
  useEffect(() => {
    if (!t?.rider || !map.current) return;
    dot.current ??= L.circleMarker([t.rider.lat, t.rider.lng], { color: '#dc2626', radius: 9 }).addTo(map.current);
    dot.current.setLatLng([t.rider.lat, t.rider.lng]);
    map.current.panTo([t.rider.lat, t.rider.lng]);
  }, [t]);
  return <div className="card space-y-2">
    <b>Order {id}: {t?.status ?? 'connecting…'}</b>
    <p>ETA {t?.eta_minutes ?? '–'} min · {t?.distance_km?.toFixed(2) ?? '–'} km · updated {t ? new Date(t.timestamp).toLocaleTimeString() : '–'}</p>
    <div ref={el} className="h-72 rounded-xl" />
  </div>;
}

function Dashboard({ s }: { s: Session }) {
  const [orders, setOrders] = useState<Order[]>([]);
  const [offers, setOffers] = useState<{ offer_id: string; order_id: string }[]>([]);
  const [online, setOnline] = useState(false);
  const [tracking, setTracking] = useState('');
  const [note, setNote] = useState('');
  const run = (p: Promise<unknown>) => p.catch(e => setNote(e.message));
  const load = () => run((async () => {
    setOrders(await api('/orders', s.token));
    if (s.role === 'RIDER') setOffers((await api(`/riders/${s.id}/offers`, s.token)).offers);
  })());
  useEffect(() => {
    load();
    const timer = setInterval(load, 3000);
    return () => clearInterval(timer);
  }, []);
  useEffect(() => {
    if (!online) return;
    const ping = () => navigator.geolocation.getCurrentPosition(
      p => run(api(`/riders/${s.id}/location`, s.token, { lat: p.coords.latitude, lng: p.coords.longitude })),
      e => setNote(e.message));
    ping();
    const timer = setInterval(ping, 5000);
    return () => clearInterval(timer);
  }, [online]);
  const move = (id: string, status: string) => run(api(`/orders/${id}/status`, s.token, { status }).then(load));
  const pay = (order: string, ok: boolean) => run(api('/payments/initiate', s.token, { order_id: order })
    .then(p => api(`/payments/mock/${p.payment_id}?success=${ok}`, s.token, {}))
    .then(() => { setNote(ok ? 'Payment successful' : 'Payment failed. You can retry.'); load(); }));
  const report = (order: string, type: string) => run(api(`/orders/${order}/issue`, s.token, { type }).then(() => setNote('Issue reported')));
  const button = (label: string, act: () => void) => <Button onClick={act}>{label}</Button>;
  return <main className="mx-auto max-w-5xl space-y-4 p-4">
    {s.role === 'CUSTOMER' && <Cart api={api} token={s.token} id={s.id} done={load} />}
    {s.role === 'RESTAURANT' && <MenuManager api={api} token={s.token} id={s.id} done={load} />}
    {s.role === 'RIDER' && <div className="card space-y-2">
      {button(online ? 'Go offline' : 'Go online', () => setOnline(!online))}
      {offers.map(o => <div key={o.offer_id} className="flex items-center justify-between">Offer for order {o.order_id}
        <span className="flex gap-2">{button('Accept', () => run(api(`/riders/${s.id}/offers/${o.offer_id}/accept`, s.token, {}).then(load)))}
        {button('Reject', () => run(api(`/riders/${s.id}/offers/${o.offer_id}/reject`, s.token, {}).then(load)))}</span></div>)}
    </div>}
    {s.role === 'RIDER' && <RiderExtras api={api} token={s.token} id={s.id} />}
    <p className="text-red-600">{note}</p>
    <h3 className="text-lg font-bold">{s.role === 'CUSTOMER' ? 'My orders' : 'Orders'}</h3>
    {orders.length === 0 && <p className="card text-center text-stone-500">No orders yet.</p>}
    {orders.map(o => <div key={o.id} className="card flex flex-wrap items-center gap-2">
      <span className="mr-auto"><b>#{o.id}</b> · ₹{o.total} · {o.status}</span>
      {s.role === 'CUSTOMER' && <>
        {o.status === 'PLACED' && button('Pay', () => pay(o.id, true))}
        {o.status === 'PLACED' && button('Simulate failed payment', () => pay(o.id, false))}
        {o.status === 'PLACED' && button('Cancel', () => move(o.id, 'CANCELLED'))}
        {button('Track', () => setTracking(o.id))}
        {button('Where is it?', () => run(api('/support/ask', s.token, { order_id: o.id }).then(r => setNote(r.answer))))}
      </>}
      {s.role === 'RESTAURANT' && o.status === 'ACCEPTED' && <>{button('Mark ready', () => move(o.id, 'READY'))}{button('Reject', () => move(o.id, 'CANCELLED'))}</>}
      {s.role === 'RIDER' && ['READY', 'PICKED_UP'].includes(o.status) && <>{button('Traffic', () => report(o.id, 'TRAFFIC'))}{button('Address problem', () => report(o.id, 'CUSTOMER_ADDRESS'))}</>}
      {s.role === 'RIDER' && o.status === 'READY' && button('Picked up', () => move(o.id, 'PICKED_UP'))}
      {s.role === 'RIDER' && o.status === 'PICKED_UP' && button('Delivered', () => move(o.id, 'DELIVERED'))}
      {s.role === 'ADMIN' && ['PLACED', 'ACCEPTED', 'READY'].includes(o.status) && button('Cancel', () => move(o.id, 'CANCELLED'))}
    </div>)}
    {tracking && <LiveTrack key={tracking} id={tracking} token={s.token} />}
  </main>;
}

function App() {
  const [s, setS] = useState<Session>();
  return <>
    <header className="flex items-center justify-between bg-white px-6 py-4 shadow-sm">
      <h1 className="flex items-center gap-2 text-xl font-extrabold text-primary"><Bike className="h-6 w-6" /> Tomato Live</h1>
      {s && <Button variant="ghost" onClick={() => setS(undefined)}>{s.role} · Log out</Button>}
    </header>
    {s ? (s.role === 'ADMIN' ? <Admin api={api} token={s.token} /> : <Dashboard s={s} />) : <Login done={setS} />}
  </>;
}
createRoot(document.getElementById('root')!).render(<App />);
