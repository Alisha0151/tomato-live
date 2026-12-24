# Tomato Live

A full-stack food delivery platform connecting Customers, Restaurants, and Riders, with an Admin dashboard. Customers discover restaurants, browse menus, manage carts, apply coupons, place orders, complete the mock payment flow, and follow delivery progress. Restaurant users manage menus and orders; riders handle offers, availability, location updates, and delivery status.

**Status: Fully implemented and manually verified across the core multi-role workflows.**

## Live links
- Frontend: https://tomato-live-sooty.vercel.app
- Backend: https://tomato-live-backend-7b4i.onrender.com
- Swagger API docs: https://tomato-live-backend-7b4i.onrender.com/docs
- GitHub: https://github.com/Alisha0151/tomato-live

## Tech stack
| Layer | Technology |
|---|---|
| Frontend | React, TypeScript, Vite, Tailwind CSS, shadcn/ui |
| Backend | Java 21, Spring Boot 3.4.5 |
| Database | PostgreSQL 17, Flyway |
| Cache / geospatial | Redis 7 |
| API / security | REST, JWT, role-based authorization, OpenAPI |
| Live updates / maps | Server-Sent Events, Leaflet, OpenStreetMap |
| Deployment | Vercel, Render |
| Local development | Docker Compose, Maven, npm |

## Features

### Customer
- Registration and login; browse/search restaurants and menus.
- Cuisine filters, cart management, coupon validation, and checkout.
- Place orders with idempotency protection against duplicate submissions.
- View order history, payment status, and delivery progress.
- Map-based order tracking and support workflow.

### Restaurant
- Role-specific dashboard and menu management.
- View incoming orders and process order status.
- Mark eligible orders ready or reject them.

### Rider
- Dedicated rider dashboard; go online/offline.
- Location updates while online.
- Receive, accept, or reject delivery offers.
- Update pickup and delivery status; report delivery issues.

### Admin
- Operational dashboard, order information, restaurant/rider views, and rider map.

### Platform
- JWT authentication, role and ownership checks.
- PostgreSQL persistence, Flyway migrations, Redis-backed rider discovery/dispatch.
- Order status history, idempotent checkout, payment initiation and signed webhook handling.
- Mock payment path for demonstration/testing; Swagger API documentation.

## Architecture

The backend is a Spring Boot **modular monolith**. The frontend communicates with REST endpoints; PostgreSQL stores durable records; Redis supports geospatial rider lookup and dispatch coordination.

```mermaid
flowchart TB
  subgraph Users
    C[Customer]
    R[Restaurant]
    D[Rider]
    A[Admin]
  end
  WEB[React + TypeScript]
  API[Spring Boot REST API]
  AUTH[JWT authentication and role checks]
  SHOP[Restaurant, menu and checkout]
  ORD[Order lifecycle]
  PAY[Payment and webhook]
  DIS[Dispatch, offers and location]
  SUP[Support]
  ADM[Admin operations]
  DB[(PostgreSQL)]
  REDIS[(Redis)]
  SSE[SSE tracking]
  C --> WEB
  R --> WEB
  D --> WEB
  A --> WEB
  WEB <--> API
  API --> AUTH
  AUTH --> SHOP
  AUTH --> ORD
  AUTH --> PAY
  AUTH --> DIS
  AUTH --> SUP
  AUTH --> ADM
  SHOP --> DB
  ORD --> DB
  PAY --> DB
  DIS --> DB
  DIS <--> REDIS
  SUP --> DB
  ADM --> DB
  API --> SSE
  SSE --> DB
  SSE --> REDIS
```

## Data model

Core entities include users, restaurant profiles, menu items, orders, order items, order status history, riders, rider offers, rider assignments, payments, payment webhook events, coupons, and support tool calls.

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
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for detailed module design, workflows, dispatch strategy, data relationships, security, and trade-offs.

## Repository structure
```text
tomato-live/
├── backend/                 # Java / Spring Boot API
│   └── src/main/resources/db/migration/  # Flyway SQL
├── frontend/                # React + TypeScript UI
├── tests/                   # Test and verification utilities
├── scripts/                 # Project scripts
├── .env.example             # Environment template
├── docker-compose.yml
├── README.md
└── ARCHITECTURE.md
```

## Run locally

### Prerequisites
- Git
- Docker Desktop / Docker Engine with Docker Compose

### 1. Clone
```bash
git clone https://github.com/Alisha0151/tomato-live.git
cd tomato-live
```

### 2. Configure environment
```bash
cp .env.example .env
```
Update placeholder secrets in `.env`; never commit the real file.

| Variable | Purpose |
|---|---|
| `JWT_SECRET` | JWT signing secret |
| `PAYMENT_WEBHOOK_SECRET` | Payment webhook signature secret |
| `ADMIN_EMAIL` | Admin email |
| `ADMIN_PASSWORD` | Admin password |
| `ENABLE_EVAL_ENDPOINTS` | Optional evaluation endpoints |
| `LLM_API_KEY` | Optional support integration key |

The full template is in [`.env.example`](.env.example). Docker Compose configures local PostgreSQL, Redis, CORS, and demo-data seeding.

### 3. Start
```bash
docker compose config --quiet
docker compose up --build -d
```

### 4. Inspect services
```bash
docker compose ps
docker compose logs --tail=100 backend
docker compose logs --tail=100 frontend
```

### 5. Open
| Service | URL |
|---|---|
| Frontend | http://localhost:3000 |
| Backend | http://localhost:8080 |
| Swagger UI | http://localhost:8080/docs |

Stop with `docker compose down`. Use `docker compose down -v` only if you intend to delete the local database volume and its data.

## Demo logins

| Role | Email | Password |
|---|---|---|
| Customer | `customer@demo.tomato` | `demo1234` |
| Restaurant | `spice@demo.tomato` | `demo1234` |
| Rider | `rider1@demo.tomato` | `demo1234` |
| Admin | `admin@tomato.live` | Set by `ADMIN_PASSWORD` |

These are local demo credentials. Replace passwords and secrets before public deployment.

## Testing and verification

The core application workflows have been manually verified across the role-based interfaces.

| Area | Verified workflow |
|---|---|
| Authentication | Customer, Restaurant, Rider, and Admin login |
| Restaurant discovery | Restaurant list, cuisine filters, and menu loading |
| Checkout | Cart updates, coupon validation, address, and order placement |
| Restaurant operations | Incoming order processing and status updates |
| Rider operations | Online availability, offers, acceptance/rejection, pickup and delivery |
| Customer order view | Order history, status, payment flow, and tracking |
| Admin | Dashboard, operational views, and rider map |
| API | Backend endpoints and Swagger documentation |

Repeat local checks with:
```bash
docker compose config --quiet
docker compose ps
docker compose logs --tail=150 backend
# from frontend/
npm install && npm run build
# from backend/
mvn test
```

## API overview
- Authentication: `/api/auth`
- Restaurants and menus: `/api/restaurants`
- Orders and status: `/api/orders`
- Rider offers and location: `/api/riders`
- Payments: `/api/payments`
- Coupons: `/api/coupons`
- Support: `/api/support`
- Admin: `/api/admin`

See the [live Swagger documentation](https://tomato-live-backend-7b4i.onrender.com/docs) for endpoint schemas.

## Security
- Keep credentials and secrets in environment variables; never commit `.env`.
- Use strong, unique JWT and webhook secrets.
- Keep PostgreSQL and Redis private.
- Restrict CORS to the deployed frontend origin and use HTTPS.
- Keep evaluation-only endpoints disabled unless explicitly required.
- The mock payment flow is for demonstration/testing and is not a live payment-provider integration.

## Documentation
- [ARCHITECTURE.md](ARCHITECTURE.md) — architecture diagram, modules, data model, workflows, and trade-offs.
- [REQUIREMENTS_TRACEABILITY.md](REQUIREMENTS_TRACEABILITY.md) — requirement mapping.
- [`.env.example`](.env.example) — environment variable template.
- [`docker-compose.yml`](docker-compose.yml) — local service orchestration.

---
**Tomato Live — Java · Spring Boot · React · TypeScript · PostgreSQL · Redis**
