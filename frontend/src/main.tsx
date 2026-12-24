import { Button } from './components/ui/button';
import { Card } from './components/ui/card';
import { Input } from './components/ui/input';
import { Bike, ArrowRight, Eye, EyeOff, LockKeyhole, Mail, ShieldCheck } from 'lucide-react';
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
  try {
    const res = await fetch('/api' + path, { method: body === undefined ? 'GET' : 'POST', body: body === undefined ? undefined : JSON.stringify(body),
      headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}), ...headers }, signal: controller.signal });
    const raw = await res.text();
    let data: any = {};
    try { data = raw ? JSON.parse(raw) : {}; } catch { data = { error: { message: raw || `HTTP ${res.status}` } }; }
    if (!res.ok) throw new Error(data.error?.message ?? data.message ?? `Request failed (${res.status})`);
    return data;
  } catch (e) {
    if (controller.signal.aborted) throw new Error('Server response timed out after 15 seconds. Please try again.');
    throw e;
  } finally {
    window.clearTimeout(timeout);
  }
}

function Login({ done }: { done: (s: Session) => void }) {
  const [f, set] = useState({ email: '', password: '', role: 'CUSTOMER' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [register, setRegister] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const go = async (isRegister: boolean) => {
    if (busy) return;
    setError('');
    if (!f.email.trim() || !f.password) { setError('Please enter your email and password.'); return; }
    if (f.password.length < 8) { setError('Password must be at least 8 characters.'); return; }
    setBusy(true);
    try {
      const r = await api(isRegister ? '/auth/register' : '/auth/login', undefined,
        isRegister ? { ...f, email: f.email.trim().toLowerCase(), ...HOME } : { ...f, email: f.email.trim().toLowerCase() });
      if (!r?.token) throw new Error('Server did not return a login token. Please try again.');
      const payload = r.token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
      const role = JSON.parse(atob(payload)).role;
      done({ ...r, role });
    } catch (e) { setError((e as Error)?.message || 'Unable to sign in. Please try again.'); }
    finally { setBusy(false); }
  };
  return <main className="auth-shell">
    <section className="auth-visual"><div className="auth-brand"><span className="brand-mark">🍅</span><span>tomato<span className="brand-light">live</span></span></div>
      <div className="auth-story"><span className="eyebrow">✦ FRESH. FAST. DELICIOUS.</span><h1>Good food.<br/><em>Good mood.</em><br/>Delivered.</h1><p>Discover the flavours you love, from the neighbourhood kitchens you’ll come back to.</p>
      <div className="auth-proof"><span>🥗　🍕　🍜</span><div><b>Made for food lovers</b><small>Fresh picks, just a few clicks away</small></div></div></div>
      <div className="auth-visual-footer">✦ A little joy in every delivery ✦</div>
    </section>
    <section className="auth-panel"><div className="auth-panel-top"><span className="mobile-brand">🍅 tomato<span>live</span></span><span className="secure-note"><ShieldCheck size={15}/> Secure access</span></div>
      <div className="auth-card"><div className="auth-heading"><span className="auth-kicker">{register ? 'JOIN THE TABLE' : 'WELCOME BACK'}</span><h2>{register ? 'Create your account' : 'Your next favourite meal'}<span>.</span></h2><p>{register ? 'A delicious experience is just one step away.' : 'Sign in and let something delicious find you.'}</p></div>
      <div className="auth-tabs"><button type="button" className={!register ? 'active' : ''} onClick={() => {setRegister(false);setError('');}}>Log in</button><button type="button" className={register ? 'active' : ''} onClick={() => {setRegister(true);setError('');}}>Create account</button></div>
      <form className="auth-form" onSubmit={e => {e.preventDefault();void go(register);}}>
        <label className="field-label">I AM JOINING AS</label><div className="role-grid">{[['CUSTOMER','🍽️','Customer'],['RESTAURANT','👨‍🍳','Restaurant'],['RIDER','🛵','Rider']].map(([id,emoji,label]) => <button type="button" key={id} className={f.role===id?'role-option selected':'role-option'} onClick={() => set({...f,role:id})}><span>{emoji}</span><b>{label}</b></button>)}</div>
        <label className="field-label" htmlFor="auth-email">EMAIL ADDRESS</label><div className="auth-input-wrap"><Mail size={18}/><Input id="auth-email" type="email" autoComplete="email" placeholder="you@example.com" value={f.email} onChange={e => set({...f,email:e.target.value})} required/></div>
        <div className="field-row"><label className="field-label" htmlFor="auth-password">PASSWORD</label><span className="field-hint">8 characters minimum</span></div>
        <div className="auth-input-wrap"><LockKeyhole size={18}/><Input id="auth-password" type={showPassword?'text':'password'} autoComplete={register?'new-password':'current-password'} placeholder="Enter your password" value={f.password} onChange={e => set({...f,password:e.target.value})} required minLength={8}/><button type="button" className="password-toggle" onClick={() => setShowPassword(!showPassword)} aria-label="Toggle password visibility">{showPassword?<EyeOff size={17}/>:<Eye size={17}/>}</button></div>
        <p className="auth-error" role="alert">{error}</p><Button className="auth-submit" type="submit" disabled={busy}>{busy?'Please wait…':register?'Create my account':'Sign in'} <ArrowRight size={18}/></Button>
      </form>
      <div className="demo-section"><div className="demo-title">QUICK DEMO ACCESS</div><p>Try the experience with a demo account</p><div className="demo-buttons">{[['Customer','customer@demo.tomato'],['Restaurant','spice@demo.tomato'],['Rider','rider1@demo.tomato']].map(([n,e])=><button key={n} type="button" onClick={()=>{set({...f,email:e,password:'demo1234',role:n.toUpperCase()});setRegister(false);setError('');}}>{n} <ArrowRight size={13}/></button>)}</div><small>Demo password: <b>demo1234</b></small></div>
      </div><div className="auth-bottom"><span>© 2026 Tomato Live</span><span>Made with <b>♥</b> for food lovers</span></div>
    </section>
  </main>;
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
