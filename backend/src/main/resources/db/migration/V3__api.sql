create extension if not exists pgcrypto;
create sequence user_seq;
create table users(id bigint primary key default nextval('user_seq'), role text not null
  check(role in('CUSTOMER','RESTAURANT','RIDER','ADMIN')), email text unique, password_hash text, lat float8, lng float8);
create sequence order_seq;
alter table orders alter column id set default nextval('order_seq'),
  add customer_id bigint references users, add restaurant_id bigint references users,
  add lat float8, add lng float8, add idem_key text, add changed_at timestamptz not null default now(),
  add unique(customer_id,idem_key);
create table support_tool_calls(id bigserial primary key, order_id bigint references orders,
  tool text not null, result text not null, at timestamptz not null default now());
