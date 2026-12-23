create table riders(id bigint primary key, capacity int not null check(capacity>0),
  active_load int not null default 0, online boolean not null default true,
  last_seen timestamptz not null default now(), check(active_load between 0 and capacity));
create table orders(id bigint primary key, status text not null
  check(status in('PLACED','ACCEPTED','READY','PICKED_UP','DELIVERED','CANCELLED')),
  total numeric(12,2) not null check(total>0), rider_id bigint references riders);
create table rider_offers(id bigserial primary key, order_id bigint not null references orders,
  rider_id bigint not null references riders, status text not null default 'PENDING',
  expires_at timestamptz not null, unique(order_id,rider_id));
create unique index one_live_offer on rider_offers(order_id) where status='PENDING';
create index offers_by_rider on rider_offers(rider_id,status);
create table rider_assignments(order_id bigint primary key references orders,
  rider_id bigint not null references riders, offer_id bigint not null unique references rider_offers);
