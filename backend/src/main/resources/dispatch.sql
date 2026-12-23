-- lockOrder
select status, rider_id from orders where id=? for update
-- expireForOrder
update rider_offers set status='EXPIRED' where order_id=? and status='PENDING' and expires_at<=clock_timestamp()
-- hasLive
select count(*) from rider_offers where order_id=? and status='PENDING'
-- lockRider
select capacity-active_load as free from riders where id=? and online and last_seen>clock_timestamp()-interval '60 seconds' for update skip locked
-- riderPending
select count(*) from rider_offers where rider_id=? and status='PENDING' and expires_at>clock_timestamp()
-- insertOffer
insert into rider_offers(order_id,rider_id,expires_at) values(?,?,clock_timestamp()+interval '30 seconds') on conflict do nothing returning id
-- lockOffer
select status, expires_at>clock_timestamp() as live from rider_offers where id=? and order_id=? and rider_id=? for update
-- takeCapacity
update riders set active_load=active_load+1 where id=? and online and last_seen>clock_timestamp()-interval '60 seconds' and active_load<capacity
-- assign
insert into rider_assignments(order_id,rider_id,offer_id) values(?,?,?)
-- acceptOffer
update rider_offers set status='ACCEPTED' where id=?
-- setRider
update orders set rider_id=? where id=?
-- reject
update rider_offers set status='REJECTED' where id=? and rider_id=? and status='PENDING'
-- sweep
update rider_offers set status='EXPIRED' where status='PENDING' and expires_at<=clock_timestamp() returning order_id
-- conflicts
select count(*) from orders n join users nr on nr.id=n.restaurant_id
join orders o on o.id<>n.id and ((o.rider_id=? and o.status in('READY','PICKED_UP')) or exists(select 1 from rider_offers f where f.order_id=o.id and f.rider_id=? and f.status='PENDING' and f.expires_at>clock_timestamp()))
join users r on r.id=o.restaurant_id
where n.id=? and (o.status='PICKED_UP' or km(nr.lat,nr.lng,r.lat,r.lng)>0.5 or km(n.lat,n.lng,o.lat,o.lng)>2)
