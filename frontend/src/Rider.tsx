import { useEffect, useState } from 'react';
type Api = (path: string, token?: string, body?: unknown) => Promise<any>;

export function RiderExtras({ api, token, id }: { api: Api; token: string; id: string }) {
  const [route, setRoute] = useState<any[]>([]);
  const [hist, setHist] = useState<any>();
  useEffect(() => {
    const load = () => { api(`/riders/${id}/route`, token).then(r => setRoute(r.stops)).catch(() => {}); api(`/riders/${id}/history`, token).then(setHist).catch(() => {}); };
    load(); const t = setInterval(load, 5000); return () => clearInterval(t);
  }, []);
  return <div className="grid gap-3 md:grid-cols-2">
    <section className="card"><b>Route</b>{route.length === 0 && <p className="text-stone-500">No active stops.</p>}
      {route.map((s, i) => <p key={i} className="border-t py-1 text-sm">{i + 1}. {s.type === 'PICKUP' ? 'Pick up' : 'Drop off'} order {s.order_id}<span className="text-stone-400"> ({s.lat.toFixed(4)}, {s.lng.toFixed(4)})</span></p>)}</section>
    <section className="card"><b>Earnings</b>{hist && <>
      <p className="text-2xl font-bold">₹{hist.earnings}</p><p className="text-sm text-stone-500">{hist.completed} deliveries at ₹{hist.fee_per_delivery} each</p>
      {hist.deliveries.map((d: any) => <p key={d.id} className="border-t py-1 text-sm">Order {d.id} · ₹{d.total} · {d.delivered_at?.slice(0, 16)}</p>)}</>}</section>
  </div>;
}
