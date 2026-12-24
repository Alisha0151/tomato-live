# Tomato Live — System Architecture

Tomato Live uses a **Spring Boot modular monolith** with a React + TypeScript frontend, PostgreSQL for persistent data, and Redis for geospatial rider discovery and dispatch coordination. The same backend application contains the API, order, shop, payment, dispatch, support, and admin modules.

## 1. High-level architecture

```mermaid
flowchart TB
  subgraph Actors
    C[Customer]
    R[Restaurant]
    D[Rider]
    A[Admin]
  end
  UI[React + TypeScript frontend]
  API[Spring Boot REST API]
  SEC[JWT authentication<br/>Role and ownership checks]
  subgraph Application Modules
    SHOP[Shop and menu]
    ORDER[Order lifecycle]
    PAYMENT[Payment and webhook]
    DISPATCH[Dispatch and rider offers]
    SUPPORT[Support workflow]
    ADMIN[Admin operations]
  end
  DB[(PostgreSQL)]
  REDIS[(Redis)]
  TRACK[SSE order tracking]
  C --> UI
  R --> UI
  D --> UI
  A --> UI
  UI <--> API
  API --> SEC
  SEC --> SHOP
  SEC --> ORDER
  SEC --> PAYMENT
  SEC --> DISPATCH
  SEC --> SUPPORT
  SEC --> ADMIN
  SHOP --> DB
  ORDER --> DB
  PAYMENT --> DB
  DISPATCH --> DB
  DISPATCH <--> REDIS
  SUPPORT --> DB
  ADMIN --> DB
  API --> TRACK
  TRACK --> DB
  TRACK --> REDIS
```

### Runtime and deployment
- **Frontend:** React application; deployed on Vercel. The local Docker Compose frontend container serves the built app through nginx.
- **Backend:** Java 21 / Spring Boot 3.4.5 REST API, deployed on Render.
- **Relational storage:** PostgreSQL 17 with Flyway-managed schema migrations.
- **Fast location and dispatch operations:** Redis 7, including Redis GEO commands.
- **API contract:** OpenAPI / Swagger UI at `/docs`.
- **Live order updates:** Server-Sent Events (SSE).

## 2. Module responsibilities

| Module | Responsibility |
|---|---|
| `api` | REST endpoints, JWT authentication, role and ownership checks, order status operations, rider endpoints, SSE tracking, CORS, rate limiting, and error responses |
| `shop` | Restaurant catalog, menu items, cart checkout, pricing, coupon application, and order creation |
| `payment` | Payment initiation and signed webhook verification / event processing |
| `dispatch` | Rider discovery, time-limited offers, acceptance/rejection, expiry, capacity management, route compatibility, and surge logic |
| `support` | Order-scoped support tool calls, optional LLM provider, answer grounding, and delay classification |
| `admin` | Admin seed/configuration, analytics queries, order views, and rider map data |

The modular-monolith approach keeps domain boundaries clear while allowing the complete backend to be deployed and operated as one application.

## 3. Data model

The following ER diagram shows the main domain relationships. Exact columns, constraints, indexes, and migration details are defined in the Flyway SQL migrations and application entities.

```mermaid
erDiagram
  USERS ||--o{ ORDERS : places
  RESTAURANT_PROFILES ||--o{ MENU_ITEMS : offers
  RESTAURANT_PROFILES ||--o{ ORDERS : receives
  ORDERS ||--|{ ORDER_ITEMS : contains
  ORDERS ||--o{ ORDER_STATUS_HISTORY : records
  ORDERS ||--o| PAYMENTS : has
  PAYMENTS ||--o{ PAYMENT_WEBHOOK_EVENTS : receives
  RIDERS ||--o{ RIDER_OFFERS : receives
  ORDERS ||--o{ RIDER_OFFERS : generates
  ORDERS ||--o| RIDER_ASSIGNMENTS : assigned
  RIDERS ||--o{ RIDER_ASSIGNMENTS : handles
  COUPONS }o--o{ ORDERS : discounts
```

| Entity / table | Purpose |
|---|---|
| `users` | Account identity, password hash, and role |
| `restaurant_profiles` | Restaurant profile and operational settings |
| `menu_items` | Restaurant menu catalog, pricing, and availability |
| `orders` | Customer order, restaurant, address, total, and current state |
| `order_items` | Immutable order line details and quantities |
| `order_status_history` | Audit trail for order state transitions |
| `riders` | Rider profile, online/last-seen state, and capacity |
| `rider_offers` | Time-limited delivery offers and their states |
| `rider_assignments` | Accepted rider-to-order assignment |
| `payments` | Payment state and provider/reference details |
| `payment_webhook_events` | Processed webhook event identifiers for idempotency |
| `coupons` | Coupon rules and discount configuration |
| `support_tool_calls` | Audit records for order-scoped support tool use |

## 4. Order lifecycle

```mermaid
stateDiagram-v2
  [*] --> PLACED
  PLACED --> ACCEPTED: Verified payment success
  ACCEPTED --> READY: Restaurant marks ready
  READY --> PICKED_UP: Assigned rider pickup
  PICKED_UP --> DELIVERED: Rider completes delivery
  PLACED --> CANCELLED: Customer cancellation
  ACCEPTED --> CANCELLED: Restaurant rejection
  READY --> CANCELLED: Admin cancellation where permitted
```

- Checkout calculates the total from server-side menu prices.
- Order creation accepts an `Idempotency-Key` unique per customer to prevent duplicate orders from retried requests.
- A verified successful payment event advances a placed order to `ACCEPTED`.
- Restaurant and rider actions are restricted by role, ownership, and valid state transitions.
- A database trigger records order state changes in `order_status_history`.

## 5. Payment flow and integrity

1. Checkout validates menu items and computes the order total on the server.
2. The order is stored with the supplied `Idempotency-Key`.
3. `/api/payments/initiate` returns the pending payment for that order.
4. The payment webhook verifies HMAC-SHA256 over the raw request bytes using constant-time comparison and a 300-second timestamp window.
5. The event ID is stored so duplicate webhook deliveries become no-ops.
6. The reported amount is checked against the order total.
7. Payment and order state changes are committed in one transaction; a rejected event rolls back.

The project includes a mock payment path for demonstration and testing. It is not a live third-party payment gateway integration.

## 6. Rider dispatch and concurrency

1. When an order becomes `READY`, it is queued in Redis for dispatch.
2. A scheduled worker retrieves waiting orders. A periodic sweep re-queues eligible orders that have no pending offer, providing recovery after rejection or expiry.
3. Redis GEO search finds nearby riders (5 km normally, extended to 8 km under surge).
4. Dispatch locks the order row and evaluates rider candidates using `FOR UPDATE SKIP LOCKED`.
5. Candidates must have available capacity, a recent location ping (within 60 seconds), and a compatible route.
6. A successful candidate receives a time-limited offer (30 seconds).
7. Acceptance re-checks the order, offer expiry, and rider capacity under database locks before creating the assignment.

### Concurrency safeguards
- A partial unique index permits only one pending offer per order.
- `rider_assignments.order_id` is the primary key, preventing multiple accepted assignments for one order.
- Acceptance revalidates all conditions while holding locks.
- Expiry uses `clock_timestamp()` after locks are acquired, so a late acceptance is rejected even if the expiry worker has not yet run.
- Capacity is enforced in the conditional update and backed by a database CHECK constraint.
- The lock order is consistently order → offer → rider to avoid deadlocks.

### Batching and surge
- A rider with an active delivery may receive another compatible order when pickups are within 0.5 km, drop-offs within 2 km, and no item has been picked up yet.
- `RoutePlanner` searches valid stop sequences with each pickup before its corresponding drop-off (exact search up to 10 stops).
- Surge is based on waiting orders divided by free riders, clamped by `surge.max`. During surge, search radius expands and riders already carrying a compatible order are considered first.

## 7. Location, tracking, and ETA

- Rider location pings update Redis GEO data and the rider's `last_seen` timestamp.
- Riders without a ping for 60 seconds are excluded from dispatch and shown as offline.
- Customer order tracking uses an owner-authorized SSE stream. It sends an initial snapshot and then updates every two seconds; the interval also acts as a heartbeat.
- ETA is an estimate based on straight-line distance (including the restaurant leg before pickup) at an assumed 20 km/h. It does not model road networks or traffic conditions.

## 8. Support workflow

Support tools are scoped to the authenticated user's authorized order. When `LLM_API_KEY` is configured, the model can select available tools. The generated answer is accepted only when numeric claims are grounded in tool results and the answer does not contradict the order status; otherwise, a deterministic response template is used. Tool calls are recorded in `support_tool_calls`. Traffic and address delay classifications depend on rider-reported issues.

## 9. Security

- JWT authentication and endpoint-level role checks.
- Order ownership checks before exposing or changing order data.
- Password hashing using bcrypt via pgcrypto.
- Rate limiting (120 requests per minute per caller) on login, orders, support, and location endpoints.
- HMAC-SHA256 webhook signature validation, timestamp window, amount validation, and event idempotency.
- `ENABLE_EVAL_ENDPOINTS` gates evaluation actors, client-supplied totals, and mock payment provider endpoints.
- Production deployments should use HTTPS, restricted CORS origins, private database/cache networking, and unique secrets.

## 10. Engineering trade-offs

| Decision | Why it was chosen | Trade-off |
|---|---|---|
| Modular monolith instead of microservices | One deployable backend keeps local setup, deployment, transactions, and debugging straightforward while preserving domain module boundaries. | Modules scale and deploy together; very high-load domains cannot be independently deployed without later extraction. |
| PostgreSQL as source of truth | Strong transactions, constraints, row locks, and indexes protect order, payment, and assignment integrity. | Contended workflows require careful lock ordering and query/index design. |
| Redis for geospatial lookup and dispatch queue | Fast nearby-rider search and low-latency coordination without scanning all riders in SQL. | Redis is not the durable source of truth; scheduled reconciliation re-queues eligible orders. |
| Database locks and constraints for assignment | Prevents double assignment and capacity oversubscription under concurrent rider actions. | Locking adds contention; consistent lock order is required. |
| SSE for customer tracking | Server-to-client updates are a natural fit for order status and location snapshots. | SSE is one-way; client actions still use REST, and reconnect handling is required. |
| Idempotency keys and webhook event IDs | Safe retries prevent duplicate orders and duplicate payment-event effects. | Clients and webhook providers must send stable identifiers. |
| Straight-line ETA | Simple, low-cost estimate using available location data. | Does not account for roads, traffic, or route conditions. |
| Mock payment path for demos | Allows checkout and payment-state workflows to be exercised without external payment credentials. | A real provider integration, production settlement, and provider-specific reconciliation are separate work. |

## 11. Key implementation locations

- `backend/src/main/java` — Spring Boot application and domain modules.
- `backend/src/main/resources/db/migration` — Flyway schema migrations.
- `frontend/src` — React role-based application, customer cart, restaurant menu manager, rider and admin interfaces.
- `docker-compose.yml` — local PostgreSQL, Redis, backend, and frontend orchestration.
- `.env.example` — environment configuration template.
