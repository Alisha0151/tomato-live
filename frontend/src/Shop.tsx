import { useEffect, useState } from 'react';
import { Button } from './components/ui/button';
import { Input } from './components/ui/input';
import { Cake, Clock, Flame, Pizza, Salad, Sandwich, Search, Soup, Star, UtensilsCrossed, type LucideIcon } from 'lucide-react';
type Api = (path: string, token?: string, body?: unknown, headers?: Record<string, string>) => Promise<any>;
type Item = { id: string; name: string; description: string; price: number; available: boolean; category: string; image_url?: string | null };
type Place = { id: string; name: string; cuisine: string; description: string; image_url?: string | null; rating: number; eta_min: number };
type Props = { api: Api; token: string; id: string; done: () => void };

const ICON: Record<string, LucideIcon> = { 'North Indian': Flame, Italian: Pizza, Chinese: Soup, Healthy: Salad, Burgers: Sandwich, Desserts: Cake };
const TINT: Record<string, string> = { 'North Indian': 'from-orange-500 to-red-600', Italian: 'from-red-500 to-rose-700', Chinese: 'from-amber-500 to-orange-700',
  Healthy: 'from-emerald-500 to-green-700', Burgers: 'from-yellow-500 to-orange-600', Desserts: 'from-pink-500 to-fuchsia-600' };
/** Curated, dish-specific photography with deterministic per-item fallbacks. */
const FOOD_PHOTOS: Record<string, string> = {
  'gulab jamun':'photo-1488477181946-6428a0291777',
  'red velvet':'photo-1578985545062-69928b1d9587',
  'chocolate brownie':'photo-1606313564200-e75d5e30476c',
  'vanilla bean ice cream':'photo-1501446529957-6226bd447c46',
  'ice cream':'photo-1501446529957-6226bd447c46',
  'chocolate cake':'photo-1578985545062-69928b1d9587',
  'cheesecake':'photo-1524351199678-941a58a3df50',
  'pancake':'photo-1528207776546-365bb710ee93',
  'waffle':'photo-1562376552-0d160a2f238d',
  'donut':'photo-1551024506-0cc7a7a5f2f0',
  'cookie':'photo-1499636136210-6f4ee915583e',
  'pastry':'photo-1509365465985-25d11c17e812',
  'samosa':'photo-1601050690597-df0568f70950',
  'gulab':'photo-1666190092159-4d9c5c3f4b5e',
  'biryani':'photo-1563379091339-03246963d96c',
  'butter chicken':'photo-1603894584373-5ac82b2ae398',
  'chicken curry':'photo-1603894584373-5ac82b2ae398',
  'paneer':'photo-1631452180519-c014fe946bc7',
  'dal makhani':'photo-1546833999-b9f581a1996d',
  'naan':'photo-1546833999-b9f581a1996d',
  'dosa':'photo-1589301760014-d929f3979dc3',
  'idli':'photo-1589301760014-d929f3979dc3',
  'pizza':'photo-1513104890138-7c749659a591',
  'margherita':'photo-1579751626657-72bc17010498',
  'pasta':'photo-1473093295043-cdd812d0e601',
  'lasagna':'photo-1574894709920-11b28e7367e3',
  'burger':'photo-1568901346375-23c9450c58cd',
  'cheeseburger':'photo-1550547660-d9450f859349',
  'fries':'photo-1573080496219-bb080dd4f877',
  'sandwich':'photo-1528735602780-2552fd46c7af',
  'hot dog':'photo-1612392062798-2dbaa9f8d7a8',
  'noodles':'photo-1569718212165-3a8278d5f624',
  'ramen':'photo-1569718212165-3a8278d5f624',
  'momos':'photo-1563245372-f21724e3856d',
  'dumpling':'photo-1563245372-f21724e3856d',
  'sushi':'photo-1579871494447-9811cf80d66c',
  'taco':'photo-1551504734-5ee1c4a1479b',
  'salad':'photo-1512621776951-a57141f2eefd',
  'soup':'photo-1547592180-85f173990554',
  'fish':'photo-1519708227418-c8fd9a32b7a2',
  'kebab':'photo-1529042410759-befb1204b468',
  'tikka':'photo-1567188040759-fb8a883dc6d8',
  'chicken':'photo-1604908176997-125f25cc6f3d',
};
const SPECIFIC_PHOTO_URLS: Record<string, string> = {
  'gulab jamun': 'https://images.pexels.com/photos/11887844/pexels-photo-11887844.jpeg?auto=compress&cs=tinysrgb&w=900',
  'vanilla bean ice cream': 'https://images.pexels.com/photos/2586924/pexels-photo-2586924.jpeg?auto=compress&cs=tinysrgb&w=900',
  'ice cream': 'https://images.pexels.com/photos/2586924/pexels-photo-2586924.jpeg?auto=compress&cs=tinysrgb&w=900',
  'red velvet': 'https://wildflourtogo.com/cdn/shop/products/ScreenShot2021-02-26at12.29.41AM.png?v=1643776227',
  'chocolate brownie': 'https://littlevitz.com/cdn/shop/articles/ChatGPT_Image_Oct_23_2025_02_07_37_PM_1_1_c31c9a79-e7c0-4a8e-8e62-324b0f3e0d25.png?v=1772664371',
};
const FOOD_FALLBACKS: Record<string, string[]> = {
  Desserts: ['photo-1499636136210-6f4ee915583e','photo-1509365465985-25d11c17e812','photo-1488477181946-6428a0291777','photo-1551024506-0cc7a7a5f2f0','photo-1524351199678-941a58a3df50','photo-1578985545062-69928b1d9587'],
  Cakes: ['photo-1578985545062-69928b1d9587','photo-1524351199678-941a58a3df50','photo-1606313564200-e75d5e30476c'],
  'Ice cream': ['photo-1501446529957-6226bd447c46','photo-1497034825429-c343d7c6a68f','photo-1560008581-09826d1de69e'],
  Indian: ['photo-1563379091339-03246963d96c','photo-1603894584373-5ac82b2ae398','photo-1631452180519-c014fe946bc7','photo-1589301760014-d929f3979dc3','photo-1601050690597-df0568f70950'],
  Burgers: ['photo-1568901346375-23c9450c58cd','photo-1550547660-d9450f859349','photo-1571091718767-18b5b1457add'],
  Italian: ['photo-1513104890138-7c749659a591','photo-1473093295043-cdd812d0e601','photo-1574894709920-11b28e7367e3'],
  Chinese: ['photo-1569718212165-3a8278d5f624','photo-1563245372-f21724e3856d','photo-1547592180-85f173990554'],
  Healthy: ['photo-1512621776951-a57141b2eefd','photo-1540189549336-e6e99c3679fe','photo-1490645935967-10de6ba17061'],
  Mains: ['photo-1504674900247-0877df9cc836','photo-1546549032-9571cd6b27df','photo-1498837167922-ddd27525d352'],
};
const RESTAURANT_PHOTOS = [
  'photo-1517248135467-4c7edcad34c4','photo-1414235077428-338989a2e8c0','photo-1555396273-367ea4eb4db5',
  'photo-1514933651103-005eec06c04b','photo-1559339352-11d035aa65de','photo-1552566626-52f8b828add9',
  'photo-1559329007-40df8a9345d8','photo-1515003197210-e0cd7184f8b5','photo-1550966871-3ed3cdb5ed0c',
];
function stableIndex(value: string, length: number) {
  let hash = 0;
  for (let i = 0; i < value.length; i++) hash = (hash * 31 + value.charCodeAt(i)) >>> 0;
  return hash % length;
}
function photoUrl(id: string) {
  return `https://images.unsplash.com/${id}?auto=format&fit=crop&w=900&q=85`;
}
function photoFor(cuisine: string, name?: string, kind?: 'restaurant') {
  const n = (name || cuisine || 'food').toLowerCase().replace(/[^a-z0-9 ]/g, ' ').replace(/\\s+/g, ' ').trim();
  if (kind === 'restaurant') return photoUrl(RESTAURANT_PHOTOS[stableIndex(n, RESTAURANT_PHOTOS.length)]);
  const exactPhoto = Object.keys(SPECIFIC_PHOTO_URLS).sort((a, b) => b.length - a.length).find(k => n.includes(k));
  if (exactPhoto) return SPECIFIC_PHOTO_URLS[exactPhoto];
  const match = Object.keys(FOOD_PHOTOS).sort((a, b) => b.length - a.length).find(k => n.includes(k));
  if (match) return photoUrl(FOOD_PHOTOS[match]);
  const category = FOOD_FALLBACKS[cuisine] || FOOD_FALLBACKS.Mains;
  return photoUrl(category[stableIndex(n, category.length)]);
}
function Art({ cuisine, src, name, kind, className }: { cuisine: string; src?: string | null; name?: string; kind?: 'restaurant'; className: string }) {
  const [failed, setFailed] = useState(false);
  const Icon = ICON[cuisine] ?? UtensilsCrossed;
  // Use the dish/restaurant-specific photo before any generic database image.
  const image = photoFor(cuisine, name, kind) || src;
  if (image && !failed) return <img src={image} alt={name || cuisine} loading="lazy" onError={() => setFailed(true)} className={`object-cover ${className}`} />;
  return <div className={`flex items-center justify-center bg-gradient-to-br ${TINT[cuisine] ?? 'from-stone-500 to-stone-700'} ${className}`}><Icon className="h-1/2 w-1/2 text-white/80" strokeWidth={1.5} /></div>;
}

export function Cart({ api, token, done }: Props) {
  const [places, setPlaces] = useState<Place[]>([]);
  const [cuisines, setCuisines] = useState<string[]>([]);
  const [q, setQ] = useState('');
  const [cuisine, setCuisine] = useState('');
  const [open, setOpen] = useState<Place>();
  const [menu, setMenu] = useState<Item[]>([]);
  const [cart, setCart] = useState<Record<string, number>>({});
  const [code, setCode] = useState('');
  const [coupon, setCoupon] = useState<{ code: string; percent: number; min_order: number }>();
  const [to, setTo] = useState({ address: '', lat: 28.62, lng: 77.215 });
  const [key, setKey] = useState(crypto.randomUUID());
  const [note, setNote] = useState('');
  const fail = (e: Error) => setNote(e.message);
  useEffect(() => { api('/restaurants', token).then((r: Place[]) => setCuisines([...new Set(r.map(p => p.cuisine))])).catch(fail); }, []);
  useEffect(() => { api(`/restaurants?q=${encodeURIComponent(q)}&cuisine=${encodeURIComponent(cuisine)}`, token).then(setPlaces).catch(fail); }, [q, cuisine]);
  useEffect(() => { setCart({}); setCoupon(undefined); if (open) api(`/restaurants/${open.id}/menu`, token).then(setMenu).catch(fail); }, [open]);
  useEffect(() => setKey(crypto.randomUUID()), [cart, to, coupon, open]);
  const change = (i: string, d: number) => setCart(c => ({ ...c, [i]: Math.max(0, Math.min(20, (c[i] ?? 0) + d)) }));
  const lines = menu.filter(m => cart[m.id] > 0);
  const subtotal = lines.reduce((s, m) => s + m.price * cart[m.id], 0);
  const discount = coupon && subtotal >= coupon.min_order ? Math.round(subtotal * coupon.percent) / 100 : 0;
  const apply = () => api(`/coupons/${encodeURIComponent(code.trim())}`, token).then(setCoupon).then(() => setNote('')).catch(() => { setCoupon(undefined); setNote('Coupon not found'); });
  const [placing, setPlacing] = useState(false);
  const order = async () => {
    if (placing) return;
    if (!open || lines.length === 0) { setNote('Please select a restaurant and add an item first.'); return; }
    if (!to.address.trim()) { setNote('Please enter your delivery address.'); return; }
    setPlacing(true);
    setNote('Placing your order…');
    try {
      await api('/orders', token, { restaurant_id: open.id, coupon: discount > 0 ? coupon!.code : '', items: lines.map(m => ({ id: m.id, quantity: cart[m.id] })), address: to.address.trim(), destination: { lat: to.lat, lng: to.lng } }, { 'Idempotency-Key': key });
      setCart({});
      setNote('Order placed. Pay for it in My orders below.');
      done();
    } catch (e) { fail(e as Error); }
    finally { setPlacing(false); }
  };
  const categories = [...new Set(menu.map(m => m.category))];
  return <div className="space-y-4">
    <div className="customer-hero"><div className="max-w-xl space-y-4">
      <span className="inline-flex items-center gap-1 rounded-full bg-white/20 px-3 py-1 text-xs font-medium"><Clock className="h-3 w-3" /> Delivery in about 30 minutes</span>
      <h2 className="text-4xl font-extrabold leading-tight sm:text-5xl">Your favourite food, delivered fresh.</h2>
      <p className="text-white/90">Order from local restaurants, apply a coupon at checkout and follow your rider live on the map.</p>
      {!open && <div className="relative"><Search className="absolute left-4 top-3.5 h-5 w-5 text-stone-400" />
        <Input className="h-12 rounded-full border-0 bg-white pl-12 text-stone-900" placeholder="Search restaurants, cuisines or dishes" value={q} onChange={e => setQ(e.target.value)} /></div>}
    </div></div>
    {!open ? <>
      <div className="flex flex-wrap gap-2">{['', ...cuisines].map(c => <Button key={c} size="sm" variant={c === cuisine ? 'default' : 'outline'} onClick={() => setCuisine(c)}>{c || 'All'}</Button>)}</div>
      {places.length === 0 && <p className="card text-center text-muted-foreground">No restaurants match.</p>}
      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">{places.map(p => <button key={p.id} className="group overflow-hidden rounded-2xl border bg-card text-left shadow-sm transition hover:-translate-y-1 hover:shadow-lg" onClick={() => setOpen(p)}>
        <div className="relative overflow-hidden"><Art cuisine={p.cuisine} src={p.image_url} name={p.name} kind="restaurant" className="h-40 w-full transition duration-300 group-hover:scale-105" />
          <span className="absolute right-3 top-3 inline-flex items-center gap-1 rounded-full bg-white px-2 py-1 text-xs font-semibold text-stone-900 shadow"><Star className="h-3 w-3 fill-amber-400 text-amber-400" />{p.rating}</span></div>
        <div className="space-y-1 p-4"><b className="text-lg">{p.name}</b><p className="flex items-center gap-3 text-sm text-muted-foreground"><span>{p.cuisine}</span><span className="inline-flex items-center gap-1"><Clock className="h-3 w-3" />{p.eta_min} min</span></p>
          <p className="line-clamp-2 text-sm text-muted-foreground">{p.description}</p></div></button>)}</div>
    </> : <div className="grid gap-4 lg:grid-cols-3">
      <div className="space-y-3 lg:col-span-2">
        <Button variant="ghost" size="sm" onClick={() => setOpen(undefined)}>← All restaurants</Button>
        <div className="card flex items-center gap-4"><Art cuisine={open.cuisine} src={open.image_url} name={open.name} kind="restaurant" className="h-20 w-20 rounded-xl" /><div><h3 className="text-xl font-bold">{open.name}</h3><p className="text-sm text-muted-foreground">{open.cuisine} · ⭐ {open.rating} · {open.eta_min} min</p></div></div>
        {categories.map(cat => <div key={cat} className="space-y-2"><h4 className="font-semibold">{cat}</h4>
          {menu.filter(m => m.category === cat).map(m => <div key={m.id} className="card flex items-center gap-3 p-3">
            <Art cuisine={open.cuisine} src={m.image_url} name={m.name} className="h-20 w-20 shrink-0 rounded-lg text-3xl" /><div className="mr-auto"><b>{m.name}</b><p className="text-sm text-muted-foreground">{m.description}</p><p className="font-medium">₹{m.price}</p></div>
            <Button variant="outline" size="sm" onClick={() => change(m.id, -1)}>−</Button><span className="w-5 text-center">{cart[m.id] ?? 0}</span><Button variant="outline" size="sm" onClick={() => change(m.id, 1)}>+</Button></div>)}</div>)}
      </div>
      <div className="card h-fit space-y-2"><b>Your order</b>
        {lines.length === 0 && <p className="text-sm text-muted-foreground">Your cart is empty.</p>}
        {lines.map(m => <p key={m.id} className="text-sm">{cart[m.id]} × {m.name} <span className="float-right">₹{(cart[m.id] * m.price).toFixed(2)}</span></p>)}
        {lines.length > 0 && <>
          <div className="flex gap-2"><Input placeholder="Coupon code" value={code} onChange={e => setCode(e.target.value)} /><Button variant="outline" onClick={apply}>Apply</Button></div>
          {coupon && discount === 0 && <p className="text-sm text-amber-600">{coupon.code} needs a minimum of ₹{coupon.min_order}.</p>}
          <p className="text-sm">Subtotal <span className="float-right">₹{subtotal.toFixed(2)}</span></p>
          {discount > 0 && <p className="text-sm text-green-700">{coupon!.code} ({coupon!.percent}% off) <span className="float-right">−₹{discount.toFixed(2)}</span></p>}
          <p className="border-t pt-2 font-bold">Total <span className="float-right">₹{(subtotal - discount).toFixed(2)}</span></p>
          <Input placeholder="Delivery address" value={to.address} onChange={e => setTo({ ...to, address: e.target.value })} />
          <Button type="button" className="w-full" disabled={!to.address.trim() || placing} onClick={order}>{placing ? 'Placing order…' : 'Place order'}</Button></>}
        <p className="text-sm">{note}</p></div>
    </div>}
    {!open && note && <p className="text-sm">{note}</p>}
  </div>;
}

export function MenuManager({ api, token, id }: Props) {
  const [menu, setMenu] = useState<Item[]>([]);
  const [item, setItem] = useState({ name: '', price: 100, description: '', category: 'Mains' });
  const [note, setNote] = useState('');
  const load = () => api(`/restaurants/${id}/menu`, token).then(setMenu).catch(e => setNote(e.message));
  useEffect(() => { load(); }, []);
  const send = (path: string, body: unknown) => api(path, token, body).then(load).catch(e => setNote(e.message));
  return <div className="card space-y-2"><b>Menu</b>
    {menu.map(m => <div key={m.id} className="flex items-center gap-3 rounded-xl border border-stone-100 p-2"><Art cuisine={m.category} name={m.name} src={m.image_url} className="h-14 w-14 shrink-0 rounded-lg" /><span className="mr-auto">{m.name} <span className="text-xs text-muted-foreground">{m.category}</span></span>
      <Input className="w-24" type="number" defaultValue={m.price} onBlur={e => send(`/menu/${m.id}`, { price: +e.target.value, available: m.available })} />
      <Button variant="outline" size="sm" onClick={() => send(`/menu/${m.id}`, { price: m.price, available: !m.available })}>{m.available ? 'Available' : 'Sold out'}</Button></div>)}
    <div className="grid gap-2 sm:grid-cols-4"><Input placeholder="New item" onChange={e => setItem({ ...item, name: e.target.value })} /><Input placeholder="Description" onChange={e => setItem({ ...item, description: e.target.value })} />
      <Input placeholder="Category" value={item.category} onChange={e => setItem({ ...item, category: e.target.value })} /><Input type="number" value={item.price} onChange={e => setItem({ ...item, price: +e.target.value })} /></div>
    <Button onClick={() => send('/menu', item)}>Add item</Button><p className="text-red-600">{note}</p></div>;
}
