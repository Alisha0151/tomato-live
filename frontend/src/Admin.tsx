import { Button } from './components/ui/button';
import { Input } from './components/ui/input';
import { Badge } from './components/ui/badge';
import { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
type Api = (path: string, token?: string, body?: unknown) => Promise<any>;
const FINAL = ['DELIVERED', 'CANCELLED'];

const COLOR: Record<string, string> = { offline: '#9ca3af', busy: '#f59e0b', available: '#16a34a' };
function RiderMap({ api, token }: { api: Api; token: string }) {
  const el = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const map = L.map(el.current!).setView([28.6139, 77.209], 12);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { attribution: '© OpenStreetMap' }).addTo(map);
    const layer = L.layerGroup().addTo(map);
    let fitted = false;
    const load = () => api('/admin/rider-map', token).then((riders: any[]) => {
      layer.clearLayers();
      const pts: [number, number][] = [];
      for (const r of riders) {
        if (r.lat == null) continue;
        pts.push([r.lat, r.lng]);
        L.circleMarker([r.lat, r.lng], { color: COLOR[r.status], fillOpacity: 0.8, radius: 9 }).addTo(layer)
          .bindTooltip(`Rider ${r.id} · ${r.status} · load ${r.active_load}/${r.capacity}` + r.orders.map((o: any) => ` · order ${o.order_id} ${o.status}`).join(''));
      }
      if (!fitted && pts.length) { map.fitBounds(pts, { maxZoom: 15, padding: [30, 30] }); fitted = true; }
    }).catch(() => {});
    load(); const t = setInterval(load, 5000);
    return () => { clearInterval(t); map.remove(); };
  }, []);
  return <section className="card"><b>Live riders</b> <span className="text-xs text-stone-500">green available · amber busy · grey offline</span><div ref={el} className="mt-2 h-80 rounded-xl" /></section>;
}

export function Admin({ api, token }: { api: Api; token: string }) {
  const [sum, setSum] = useState<any>();
  const [orders, setOrders] = useState<{ orders: any[]; has_more: boolean }>({ orders: [], has_more: false });
  const [riders, setRiders] = useState<any[]>([]);
  const [shops, setShops] = useState<any[]>([]);
  const [pays, setPays] = useState<any[]>([]);
  const [f, setF] = useState({ status: '', q: '', page: 0, pay: '' });
  const [note, setNote] = useState('');
  const load = () => Promise.all([
    api('/admin/summary', token).then(setSum),
    api(`/admin/orders?status=${f.status}&q=${encodeURIComponent(f.q)}&page=${f.page}`, token).then(setOrders),
    api('/admin/riders', token).then(setRiders), api('/admin/restaurants', token).then(setShops),
    api(`/admin/payments?status=${f.pay}`, token).then(setPays)]).catch(e => setNote(e.message));
  useEffect(() => { load(); const t = setInterval(load, 5000); return () => clearInterval(t); }, [f]);
  const cancel = (id: string) => api(`/orders/${id}/status`, token, { status: 'CANCELLED' }).then(load).catch(e => setNote(e.message));
  const minutes = (s?: number) => s ? (s / 60).toFixed(1) + ' min' : '–';
  const kpis = sum ? [['Total orders', sum.total_orders], ['Orders today', sum.orders_today], ['Active deliveries', sum.active_deliveries],
    ['Delayed orders', sum.delayed_orders], ['Failed payments', sum.failed_payments], ['Revenue', '₹' + Number(sum.revenue).toFixed(2)],
    ['Avg dispatch', minutes(sum.avg_dispatch_seconds)], ['Avg delivery', minutes(sum.avg_delivery_seconds)],
    ['Dispatch success', (sum.dispatch_success * 100).toFixed(0) + '%'], ['Riders available', sum.riders.available],
    ['Riders busy', sum.riders.busy], ['Riders offline', sum.riders.offline]] : [];
  const th = 'p-2 text-left text-xs uppercase text-stone-500', td = 'p-2';
  return <main className="mx-auto max-w-6xl space-y-4 p-4">
    <p className="text-red-600">{note}</p>
    <div className="grid grid-cols-2 gap-3 md:grid-cols-4">{kpis.map(([k, v]) => <div key={k as string} className="card"><p className="text-xs text-stone-500">{k}</p><p className="text-2xl font-bold">{v}</p></div>)}</div>
    {sum && <div className="grid gap-3 md:grid-cols-2">
      {([['Revenue, last 7 days', sum.revenue_by_day, 'day', 'revenue'], ['Orders by status', sum.by_status, 'status', 'count']] as const).map(([title, data, x, y]) =>
        <div key={title} className="card h-64"><b>{title}</b><ResponsiveContainer width="100%" height="85%"><BarChart data={data}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey={x} fontSize={11} /><YAxis fontSize={11} /><Tooltip /><Bar dataKey={y} fill="#dc2626" radius={[6, 6, 0, 0]} /></BarChart></ResponsiveContainer></div>)}
    </div>}
    <RiderMap api={api} token={token} />
    <section className="card space-y-2"><div className="flex flex-wrap gap-2"><b className="mr-auto">Orders</b>
      <select className="box" value={f.status} onChange={e => setF({ ...f, status: e.target.value, page: 0 })}><option value="">All statuses</option>{['PLACED', 'ACCEPTED', 'READY', 'PICKED_UP', 'DELIVERED', 'CANCELLED'].map(s => <option key={s}>{s}</option>)}</select>
      <Input className="box" placeholder="Search order id" onChange={e => setF({ ...f, q: e.target.value, page: 0 })} /></div>
      <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr>{['Order', 'Status', 'Total', 'Restaurant', 'Rider', 'Updated', ''].map(h => <th key={h} className={th}>{h}</th>)}</tr></thead>
        <tbody>{orders.orders.map(o => <tr key={o.id} className="border-t"><td className={td}>#{o.id}</td><td className={td}><Badge variant="secondary">{o.status}</Badge></td><td className={td}>₹{o.total}</td><td className={td}>{o.restaurant_id}</td><td className={td}>{o.rider_id ?? '–'}</td><td className={td}>{o.changed_at?.slice(0, 19)}</td>
          <td className={td}>{!FINAL.includes(o.status) && o.status !== 'PICKED_UP' && <Button variant="outline" size="sm" onClick={() => cancel(o.id)}>Cancel</Button>}</td></tr>)}</tbody></table></div>
      {orders.orders.length === 0 && <p className="text-center text-stone-500">No orders match.</p>}
      <div className="flex gap-2"><Button variant="outline" size="sm" disabled={f.page === 0} onClick={() => setF({ ...f, page: f.page - 1 })}>Previous</Button><span>Page {f.page + 1}</span><Button variant="outline" size="sm" disabled={!orders.has_more} onClick={() => setF({ ...f, page: f.page + 1 })}>Next</Button></div></section>
    <div className="grid gap-3 md:grid-cols-2">
      <section className="card"><b>Riders</b>{riders.map(r => <p key={r.id} className="border-t py-1 text-sm">Rider {r.id}: {!r.fresh ? 'offline' : r.active_load > 0 ? 'busy' : 'available'} · load {r.active_load}/{r.capacity}</p>)}</section>
      <section className="card"><b>Restaurants</b>{shops.map(r => <p key={r.id} className="border-t py-1 text-sm">Restaurant {r.id}: {r.orders} orders · ₹{Number(r.revenue).toFixed(2)} delivered</p>)}</section>
    </div>
    <section className="card"><div className="flex gap-2"><b className="mr-auto">Payments</b>
      <select className="box" onChange={e => setF({ ...f, pay: e.target.value })}><option value="">All</option>{['PENDING', 'SUCCEEDED', 'FAILED'].map(s => <option key={s}>{s}</option>)}</select></div>
      {pays.map(p => <p key={p.id} className="border-t py-1 text-sm">Order {p.order_id} · ₹{p.amount} · {p.status} · {p.created_at?.slice(0, 19)}</p>)}</section>
  </main>;
}
