create table menu_items(id bigserial primary key, restaurant_id bigint not null references users, name text not null, price numeric(10,2) not null check(price>0), available boolean not null default true);
create table order_items(order_id bigint not null references orders, menu_item_id bigint not null references menu_items, name text not null, unit_price numeric(10,2) not null, quantity int not null check(quantity between 1 and 20), primary key(order_id,menu_item_id));
alter table orders add address text;
create table payments(id text primary key default gen_random_uuid()::text, order_id bigint not null references orders, amount numeric(12,2) not null, status text not null default 'PENDING' check(status in('PENDING','SUCCEEDED','FAILED')), created_at timestamptz not null default now());
create unique index one_pending_payment on payments(order_id) where status='PENDING';
