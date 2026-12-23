"""Runs the statements in dispatch.sql under contention. Usage: DB_URL=... python race_test.py (empty database)."""
import os, pathlib, random, re
from concurrent.futures import ThreadPoolExecutor
import psycopg
root = pathlib.Path(__file__).parent.parent / "backend/src/main/resources"
Q = {b.split("\n",1)[0].strip(): b.split("\n",1)[1].strip().replace("?","%s")
     for b in re.split(r"(?m)^-- ", (root/"dispatch.sql").read_text()) if b.strip()}
URL = os.environ["DB_URL"]
def run(c, k, *a): return c.execute(Q[k], a)

def offer(order, riders):  # mirrors DispatchService.offer
    with psycopg.connect(URL) as c:
        status, assigned = run(c,"lockOrder",order).fetchone()
        if status != "READY" or assigned: return None
        run(c,"expireForOrder",order)
        if run(c,"hasLive",order).fetchone()[0]: return None
        for r in riders:
            free = run(c,"lockRider",r).fetchone()
            if not free or run(c,"riderPending",r).fetchone()[0] >= free[0]: continue
            if run(c,"conflicts",r,r,order).fetchone()[0]: continue
            row = run(c,"insertOffer",order,r).fetchone()
            if row: return row[0]

def accept(order, oid, rider):  # mirrors DispatchService.accept
    with psycopg.connect(URL) as c:
        status, assigned = run(c,"lockOrder",order).fetchone()
        row = run(c,"lockOffer",oid,order,rider).fetchone()
        if not row: return False
        if row[0] == "ACCEPTED": return True
        if row[0] != "PENDING" or not row[1] or status != "READY" or assigned: return False
        if run(c,"conflicts",rider,rider,order).fetchone()[0]: return False
        if run(c,"takeCapacity",rider).rowcount != 1: return False
        run(c,"assign",order,rider,oid); run(c,"acceptOffer",oid); run(c,"setRider",rider,order)
        return True

db = psycopg.connect(URL, autocommit=True)
one = lambda s: db.execute(s).fetchone()[0]
def reset(orders, riders):
    db.execute("truncate rider_assignments,rider_offers,orders,riders cascade")
    db.execute(f"insert into riders(id,capacity) select g,2 from generate_series(1,{riders}) g")
    db.execute(f"insert into orders(id,status,total) select g,'READY',100 from generate_series(1,{orders}) g")
pool = ThreadPoolExecutor(40)
for m in sorted((root/"db/migration").glob("V*.sql")): db.execute(m.read_text())

reset(1,2); o = offer(1,[1])
assert not accept(1,o,2)
assert all(pool.map(lambda _: accept(1,o,1), range(50)))
assert one("select active_load from riders where id=1") == 1
print("PASS 50 duplicate accepts take one slot; other rider refused")

reset(10,1)
ids = [(n, run(db,"insertOffer",n,1).fetchone()[0]) for n in range(1,11)]
assert sum(pool.map(lambda x: accept(x[0],x[1],1), ids)) == 2
print("PASS 10 competing accepts, capacity 2: exactly 2 win")

reset(1,2); o = offer(1,[1])
db.execute("update rider_offers set expires_at=now()-interval '1 second'")
assert not accept(1,o,1)
assert offer(1,[1,2]) and one("select rider_id from rider_offers where status='PENDING'") == 2
print("PASS late accept refused; next rider offered")

reset(300,100)
def dispatch(n): return offer(n, random.sample(range(1,101),100))
for _ in range(5): list(pool.map(dispatch, [n for n in range(1,301) for _ in range(2)]))
assert one("select count(*) from (select rider_id from rider_offers group by 1 having count(*)>2) x") == 0
rows = db.execute("select order_id,id,rider_id from rider_offers").fetchall()
list(pool.map(lambda r: accept(*r), rows*2))
assert one("select count(*) from rider_assignments") == len(rows) == 200
assert one("select count(*) from riders where active_load<>2") == 0
print("PASS 300 orders, 100 riders: 200 assigned, no capacity violations")

def pair(dest_lat):
    reset(2,1)
    db.execute("insert into users(id,role,lat,lng) values(1000,'RESTAURANT',28.61,77.2) on conflict do nothing")
    db.execute("update orders set restaurant_id=1000, lat=28.61, lng=77.2")
    db.execute("update orders set lat=%s where id=2", (dest_lat,))
    return offer(1,[1]), offer(2,[1])
assert all(pair(28.615))
a, b = pair(28.70)
assert a and b is None
print("PASS compatible orders batch; distant destination does not")

reset(1,2); o = offer(1,[1,2])
with psycopg.connect(URL) as c: assert run(c,"reject",o,1).rowcount == 1 and run(c,"reject",o,1).rowcount == 0
n = offer(1,[1,2])
assert n and one("select rider_id from rider_offers where id=%d" % n) == 2
assert offer(1,[1]) is None
print("PASS reject -> next rider; rejected rider is not offered again; second reject refused")
db.execute("insert into users(id,role,lat,lng) values(2000,'RESTAURANT',28.6,77.2) on conflict do nothing")
reset(1,1); db.execute("update orders set restaurant_id=2000,lat=28.6,lng=77.2")
o = offer(1,[1]); assert accept(1,o,1); db.execute("update orders set status='DELIVERED' where id=1")
rows = db.execute("select o.id::text, o.total, hd.at::text from rider_assignments a join orders o on o.id=a.order_id join order_status_history hd on hd.order_id=o.id and hd.status='DELIVERED' where a.rider_id=1").fetchall()
assert len(rows) == 1 and rows[0][1] == 100
db.execute("update orders set status='READY' where id=1")
assert len(db.execute("select o.id, r.lat, r.lng, o.lat, o.lng, o.status='PICKED_UP' from orders o join users r on r.id=o.restaurant_id where o.rider_id=1 and o.status in('READY','PICKED_UP')").fetchall()) == 1
print("PASS history and route queries return rows")
