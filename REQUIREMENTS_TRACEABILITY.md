# Requirements and verification status
Evidence levels: **RAN** = executed by the author against real PostgreSQL 16 or Node; **BUILT** = compiled or built; **WRITTEN** = source exists but was never executed by the author; **NONE** = not implemented.
The Spring application was never compiled or started by the author (Maven Central unreachable there). Earlier builds on the user's Mac compiled and started Priorities 1 to 3 (user report, not independently verified); code added afterwards is **WRITTEN**.

## Mandatory
| Req | Implementation | Evidence |
|---|---|---|
| M1 JWT and roles | Auth.java, Errors.java (hand-rolled HS256, not Spring Security) | WRITTEN; user reports login works |
| M2 State machine, idempotency | Api.java status(), Shop.checkout | Checkout idempotency RAN (ShopCheck); transitions WRITTEN, journey in DispatchIT not run |
| M3 Location, 60 s offline | Api.location, Redis GEO, dispatch.sql lockRider | Offline rule in SQL RAN; Redis path WRITTEN |
| M4 Dispatch under concurrency | DispatchService, dispatch.sql | SQL logic RAN (tests/race_test.py, 7 scenarios incl. 300 orders and 100 riders); Java and queue worker WRITTEN |
| M5 SSE and ETA | Api.track, snapshot() (2 s polling, straight-line ETA) | WRITTEN |
| M6 Webhook | WebhookVerifier, Shop.webhook, WebhookController | Signature and flow RAN (VerifierCheck, ShopCheck); HTTP user-reported ACCEPTED |
| M7 AI support | SupportAgent, Api.ask | Logic RAN with a fake LLM (SupportCheck, 17); real LLM and endpoint WRITTEN |
## Good to have and bonus
| Item | Evidence |
|---|---|
| G1 race tests | Python SQL test RAN; Java DispatchIT WRITTEN (never compiled or run) |
| G2 simulator | WRITTEN (syntax checked only) |
| Batching and route order | Batch rule in SQL RAN; RoutePlanner RAN (RouteCheck, 6); endpoint WRITTEN |
| Surge | Surge.multiplier RAN (JUnit); dispatch use WRITTEN |
| Rate limiting | RateLimit.java WRITTEN |
## Product features
| Feature | Evidence |
|---|---|
| Demo seed (6 restaurants, 26 dishes, 9 users, 2 coupons) | demo.sql loaded twice RAN through the same splitter DemoSeed uses (DemoCheck); DemoSeed and the API responses WRITTEN |
| Discovery search (name, cuisine, dish), cuisine filter | Query RAN on PostgreSQL; endpoint WRITTEN |
| Menus, descriptions, categories, optional photos | Menu management WRITTEN; no photographs bundled |
| Cart, coupons, checkout, payment initiation | Server pricing and coupons RAN (ShopCheck, 13); controllers WRITTEN |
| Customer homepage, restaurant, rider and admin screens, charts, live map | Frontend BUILT (tsc and Vite); never viewed in a browser |
| Rider reject, issue report, route, history and earnings (flat fee) | SQL RAN; endpoints WRITTEN |
| Admin analytics and API | Queries RAN; controller WRITTEN |
| Jakarta validation provider | spring-boot-starter-validation added to pom.xml; no `@Valid` annotations used yet (validation is manual) |
| Docker Compose, CORS, deployment notes, .env.example | WRITTEN; compose file parsed only |
## Known gaps
- Restaurant "accept" is the verified payment (PLACED to ACCEPTED); the restaurant can reject (cancel) or mark READY.
- Dispatch queue is a Redis set re-filled from the database, not Redis Streams.
- No automated test for SSE, ETA, the 60 s offline rule over HTTP, or the AI endpoint over HTTP.
- No Mockito tests, no production Spring profile, no backend health check.
- Admin cannot manage customers; order history is not itemised; no real photographs; no real payment provider.
- Not verified end to end: restaurant, customer, rider and admin workflows over HTTP. `scripts/e2e.js` is written to verify them and has not been run.
