alter table orders add issue text check(issue in('TRAFFIC','CUSTOMER_ADDRESS'));
create table order_status_history(id bigserial primary key, order_id bigint not null references orders, status text not null, at timestamptz not null default now());
create function log_status() returns trigger language plpgsql as $$ begin
  if tg_op='INSERT' or new.status is distinct from old.status then
    insert into order_status_history(order_id,status) values(new.id,new.status); end if;
  return new; end $$;
create trigger order_history after insert or update on orders for each row execute function log_status();
