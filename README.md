# Tomato Live

Food ordering, dispatch and live tracking: Spring Boot 3 (Java 21), PostgreSQL 17, Redis, React + TypeScript + Tailwind + shadcn/ui.
Customers browse restaurants and order; restaurants manage menus and orders; riders receive offers and deliver; admins see analytics and a live rider map.
Design details and the concurrency strategy are in `ARCHITECTURE.md`. What is verified and what is not is in `REQUIREMENTS_TRACEABILITY.md`.

## Run locally (macOS, Docker Desktop running)
    docker compose down -v                                   # optional: wipe the local database
    ENABLE_EVAL_ENDPOINTS=true docker compose up --build -d
    docker compose logs backend | tail -80
App: http://localhost:3000 · API docs: http://localhost:8080/docs

`ENABLE_EVAL_ENDPOINTS=true` turns on the assessment test hooks (`/api/eval/actors`), client-supplied order totals and the mock payment provider behind the Pay button. Leave it `false` for anything public.

## Demo accounts (`SEED_DEMO=true`, the Compose default; password `demo1234`)
| Role | Email |
|---|---|
| Customer | customer@demo.tomato |
| Restaurants | spice@demo.tomato (also napoli, dragon, green, burger, sweet) |
| Rider | rider1@demo.tomato, rider2@demo.tomato |
| Admin | admin@tomato.live / admin-local-1234 (`ADMIN_EMAIL`, `ADMIN_PASSWORD`) |
Demo data: six restaurants, 26 dishes, coupons WELCOME20 (20% off from ₹200) and FLAT10 (10% off from ₹100).

## Order flow
Customer places an order (prices and coupon are applied on the server), pays (mock provider, or a real provider that sends the signed webhook), and the verified webhook moves it to ACCEPTED. The restaurant marks it READY (or rejects it), the dispatch worker offers it to the nearest riders (30 s per offer), the rider accepts, picks up and delivers while the customer watches the live map. Riders keep their location fresh: the rider screen pings every 5 s while online.

## Images
Restaurants and dishes show a photo when `image_url` is set (tables `restaurant_profiles` and `menu_items`), otherwise a generated tile. No photographs are bundled, because I could not source licensed images. Example:
`update restaurant_profiles set image_url='https://your-cdn/spice-route.jpg' where name='Spice Route';`

## Tests
| Command | Needs |
|---|---|
| `python3 tests/race_test.py` (empty PostgreSQL, `DB_URL=...`; `pip install "psycopg[binary]"`) | SQL-level dispatch and concurrency |
| `node scripts/e2e.js` | running stack (demo data checks, checkout, payment, dispatch, tracking, support, admin) |
| `node scripts/simulate-dispatch.js` | running stack with eval endpoints |
| `cd backend && mvn test` | Docker (JUnit and Testcontainers `DispatchIT`) |
| `cd frontend && npm install && npm run build` | Node 20+ |

## Deployment
Copy `.env.example` to `.env` and set `JWT_SECRET` (32+ random characters), `PAYMENT_WEBHOOK_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `CORS_ORIGINS`, optionally `LLM_API_KEY`, `LLM_MODEL`, `RIDER_FEE`. Set `SEED_DEMO=false`. Run `docker compose up --build -d` behind HTTPS; expose 3000 (app) and 8080 (API and `/docs`); stop publishing port 5432. For the assessment deployment your brief requires `ENABLE_EVAL_ENDPOINTS=true` and `PAYMENT_WEBHOOK_SECRET=whsec_aiopen_r2_test`.

## Status
The Java backend and frontend have not been verified together by the author; see the traceability file for exactly which checks ran and which have not.
