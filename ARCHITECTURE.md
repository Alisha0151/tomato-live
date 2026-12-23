# Tomato Live architecture
One Spring Boot application (modular monolith) with PostgreSQL, Redis and a React frontend served by nginx.

## Modules
| Package | Responsibility |
|---|---|
| `api` | JWT auth, orders, status machine, rider endpoints, SSE tracking, rate limit, CORS, error format |
| `dispatch` | Offer, accept, reject and expiry transactions (`dispatch.sql`), `RoutePlanner`, `Surge` |
| `payment` / `shop` | Menu, checkout, payment initiation, signed webhook (`Shop.java`, plain JDBC) |
| `support` | `SupportAgent`: tool calls, LLM provider, grounding check, delay classification |
| `admin` | Admin seed, analytics queries, live rider map |

## Order lifecycle
PLACED, then ACCEPTED (only by a verified `payment.succeeded` webhook), READY (restaurant), PICKED_UP and DELIVERED (assigned rider). CANCELLED: customer while PLACED, restaurant while ACCEPTED, admin before pickup. Every change is logged to `order_status_history` by a database trigger. Capacity is released on delivery or cancellation.

## Payment flow
Checkout prices the cart from the menu and stores the order under `Idempotency-Key` (unique per customer). `/api/payments/initiate` returns one pending payment per order (partial unique index). The webhook verifies HMAC-SHA256 over the raw bytes in constant time with a 300 s timestamp window, inserts the event id (duplicates become no-ops), checks the amount against the order total, then updates payment and order in one transaction. Errors roll back, so a rejected event does not consume its id.

## Dispatch
1. A READY order is added to a Redis set; a scheduled worker pops it. A 1-second sweep also re-adds READY orders with no pending offer, so a lost job, a rejection or an expiry always gets retried.
2. The worker runs a Redis GEO radius search (5 km, 8 km under surge) and calls `DispatchService.offer` with the nearest riders.
3. `offer` locks the order row, then tries riders with `FOR UPDATE SKIP LOCKED`. It needs free capacity (capacity minus load minus live offers), a ping within 60 s, and a compatible route (`conflicts` in `dispatch.sql`). It inserts a 30 s offer.
4. `accept` locks order, then offer, then takes capacity with a conditional UPDATE.

**Why there is no double assignment:** one partial unique index allows a single pending offer per order, `rider_assignments.order_id` is a primary key, and accept re-checks everything under the order lock.
**Late accept:** expiry is compared with `clock_timestamp()` after the locks are held, so a late accept gets 409 even if the sweeper has not run.
**Capacity:** `active_load < capacity` is part of the UPDATE, and a CHECK constraint backs it up. Lock order is always order, offer, rider, and offer creation never waits on a rider, so there are no deadlocks.
**Batching:** a second order is offered to a loaded rider only if pickups are within 0.5 km, drop-offs within 2 km, and nothing is picked up yet. `RoutePlanner` finds the shortest stop order with each pickup before its own drop-off (exact search, at most 10 stops).
**Surge:** multiplier = waiting orders / free riders, clamped to `surge.max`. Under surge the radius grows and riders already carrying a compatible order are tried first.

## Location
Each ping is a Redis GEOADD plus one `last_seen` UPDATE; no history rows. 100 riders is about 20 writes per second. To scale, keep `last_seen` in Redis, batch writes and shard the key by zone. Riders silent for 60 s are excluded by every dispatch query and shown offline.

## Tracking and ETA
SSE per order, owner only. An initial snapshot is sent at once and then every 2 s (this doubles as the heartbeat). ETA is straight-line distance (via the restaurant before pickup) at an assumed 20 km/h, so it ignores roads and traffic.

## Support
Tools are bound to the one authorised order. With `LLM_API_KEY` set, the model chooses tools; its answer is accepted only if every number comes from tool results and no contradicting status appears, otherwise a fixed template is used. Every tool call is stored in `support_tool_calls`. Traffic and address delays appear only when the rider reports them.

## Security
Roles are checked per endpoint, and ownership per order. Passwords use bcrypt (pgcrypto). Rate limit: 120 requests per minute per caller on login, orders, support and location. `ENABLE_EVAL_ENDPOINTS` gates the eval actors, client-supplied totals and the mock payment provider.
