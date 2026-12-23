create table restaurant_profiles(user_id bigint primary key references users, name text not null, cuisine text not null, description text not null default '',
  image_url text, rating numeric(2,1) not null default 4.0, eta_min int not null default 35);
alter table menu_items add description text not null default '', add category text not null default 'Mains', add image_url text;
create table coupons(code text primary key, percent int not null check(percent between 1 and 90), min_order numeric(10,2) not null default 0, active boolean not null default true);
alter table orders add coupon_code text, add discount numeric(12,2) not null default 0;
