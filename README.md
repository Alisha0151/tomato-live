<div align="center">

# 🍅 Tomato Live

### A Full-Stack Food Ordering & Delivery Management Platform

**Discover restaurants · Order food · Manage kitchens · Dispatch riders · Monitor operations**

<br/>

![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-TypeScript-61DAFB?logo=react&logoColor=black)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-blue.svg)

[**Repository**](https://github.com/Alisha0151/tomato-live) · [Report a Bug](https://github.com/Alisha0151/tomato-live/issues) · [Request a Feature](https://github.com/Alisha0151/tomato-live/issues)

</div>

---

## 📌 Table of Contents

- [Overview](#-overview)
- [Product Highlights](#-product-highlights)
- [Application Architecture](#-application-architecture)
- [Technology Stack](#-technology-stack)
- [Modules & User Roles](#-modules--user-roles)
- [Order Lifecycle](#-order-lifecycle)
- [Dispatch & Assignment Design](#-dispatch--assignment-design)
- [Database Design](#-database-design)
- [API Overview](#-api-overview)
- [Local Setup](#-local-setup)
- [Environment Configuration](#-environment-configuration)
- [Demo Data](#-demo-data)
- [Testing & Verification](#-testing--verification)
- [Security Considerations](#-security-considerations)
- [Current Scope & Limitations](#-current-scope--limitations)
- [Project Structure](#-project-structure)
- [Future Improvements](#-future-improvements)
- [Author](#-author)

---

## 🌶️ Overview

**Tomato Live** is a full-stack food ordering and delivery management application designed around the complete journey of an online food order.

Customers can discover restaurants, explore menus, add items to a cart, apply coupons and place orders. Restaurant users manage their menus and incoming orders. Riders work with delivery offers and delivery-related workflows. Administrators get an operational view with analytics, order management and a map-based rider overview.

The backend is built with **Java 21 and Spring Boot**, with **PostgreSQL** for persistent transactional data and **Redis** for location and dispatch-related operations. The frontend uses **React, TypeScript and Tailwind CSS**.

The project is structured as a modular monolith: one Spring Boot application with clearly separated business modules, rather than multiple independently deployed microservices.

> **Project note:** The map interface is part of the application. Automatic real-device rider GPS streaming and continuously moving live rider markers are not represented as completed functionality in this README. The map should not be mistaken for proof of production-grade GPS tracking.

---

## ✨ Product Highlights

| Area | Capabilities |
|---|---|
| Customer experience | Restaurant discovery, cuisine/dish search, menus, cart, coupons and checkout |
| Restaurant operations | Restaurant-specific access, menu management, incoming order workflow and READY/rejection actions |
| Rider operations | Delivery offers, accept/reject workflow, delivery status, issue reporting, history and earnings |
| Dispatch engine | Nearby rider discovery, expiring offers, capacity checks and assignment safeguards |
| Payments | Payment initiation and signed webhook processing |
| Administration | Dashboard analytics, order operations and map-based rider overview |
| Support | Order-aware support assistant with tool-grounded responses |
| Engineering | JWT authentication, PostgreSQL transactions, Redis, Docker Compose and API documentation |

---

## 🧭 Application Architecture

Tomato Live follows a modular-monolith architecture. The browser communicates with the React frontend and the Spring Boot REST API. PostgreSQL stores durable business data; Redis supports geospatial and dispatch operations.

```mermaid
flowchart TB
    subgraph CLIENTS["Client Applications"]
        C["Customer UI"]
        R["Restaurant UI"]
        D["Rider UI"]
        A["Admin Dashboard"]
    end

    subgraph APP["Application Layer"]
        WEB["React + TypeScript<br/>Tailwind CSS"]
        API["Spring Boot REST API<br/>Java 21"]
        AUTH["Authentication & Role Checks"]
        ORDER["Order & Checkout Module"]
        SHOP["Restaurant & Menu Module"]
        DISPATCH["Dispatch Module"]
        PAY["Payment & Webhook Module"]
        SUPPORT["AI Support Module"]
        ADMIN["Admin & Analytics Module"]
    end

    subgraph DATA["Data Layer"]
        PG[("PostgreSQL 17<br/>Users · Orders · Payments · Menus")]
        REDIS[("Redis 7<br/>Geo Index · Dispatch Queue")]
    end

    C --> WEB
    R --> WEB
    D --> WEB
    A --> WEB
    WEB --> API
    API --> AUTH
    AUTH --> ORDER
    AUTH --> SHOP
    AUTH --> DISPATCH
    AUTH --> PAY
    AUTH --> SUPPORT
    AUTH --> ADMIN
    ORDER --> PG
    SHOP --> PG
    DISPATCH --> PG
    DISPATCH <--> REDIS
    PAY --> PG
    SUPPORT --> PG
    ADMIN --> PG
    ADMIN --> REDIS
```

### Request and order-processing flow

```mermaid
sequenceDiagram
    autonumber
    actor Customer
    participant UI as React Client
    participant API as Spring Boot API
    participant DB as PostgreSQL
    participant Pay as Payment Provider / Webhook
    participant Worker as Dispatch Worker
    participant Redis
    actor Rider

    Customer->>UI: Select restaurant and items
    UI->>API: Create order + Idempotency-Key
    API->>DB: Validate prices, coupon and persist order
    DB-->>API: Order created (PLACED)
    API-->>UI: Order response
    UI->>API: Initiate payment
    API-->>UI: Payment initiation response
    Pay->>API: Signed payment webhook
    API->>API: Verify signature and event
    API->>DB: Mark payment/order state
    Note over Worker,Redis: READY orders enter dispatch processing
    Worker->>Redis: Find nearby available riders
    Redis-->>Worker: Candidate rider IDs
    Worker->>DB: Create time-limited offer
    Rider->>API: Accept offer
    API->>DB: Re-check offer, order and rider capacity
    DB-->>API: Assignment result
    API-->>Rider: Accepted / conflict response
```

---

## 🧰 Technology Stack

| Layer | Technology | Purpose |
|---|---|---|
| Frontend | React, TypeScript | Component-based user interface |
| Styling & UI | Tailwind CSS, shadcn/ui | Responsive styling and UI components |
| Backend | Java 21, Spring Boot 3.4.5 | REST APIs and business logic |
| Database | PostgreSQL 17 | Relational and transactional data |
| Cache / Geo | Redis 7 | Geospatial lookup and dispatch support |
| API documentation | OpenAPI / Swagger UI | API exploration and documentation |
| Containers | Docker, Docker Compose | Local multi-service environment |
| Build tools | Maven, npm | Backend and frontend builds |

---

## 👥 Modules & User Roles

### 1. Customer

- Browse restaurants and restaurant menus.
- Search restaurants, cuisines and dishes.
- Add menu items to the cart.
- Apply eligible discount coupons.
- Place orders and initiate payment.
- View order information and status.
- Access order-related support.

### 2. Restaurant

- Access restaurant-specific operations.
- Manage menu information.
- View incoming orders.
- Reject an order where permitted.
- Mark an order as ready for pickup.

### 3. Rider

- Access rider delivery workflows.
- View available delivery offers.
- Accept or reject offers.
- Progress through pickup and delivery statuses.
- Report delivery issues.
- Review delivery history and earnings.

### 4. Administrator

- View operational analytics.
- Review and manage orders.
- Access the administrative overview.
- View the map-based rider interface.

---

## 🔄 Order Lifecycle

The backend models order progression through explicit states. A status change is subject to role and transition checks.

```mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> ACCEPTED: Verified payment
    PLACED --> CANCELLED: Customer cancellation
    ACCEPTED --> READY: Restaurant marks ready
    ACCEPTED --> CANCELLED: Restaurant rejection
    READY --> PICKED_UP: Assigned rider pickup
    PICKED_UP --> DELIVERED: Rider completes delivery
    READY --> CANCELLED: Admin cancellation, if permitted
    ACCEPTED --> CANCELLED: Admin cancellation, if permitted
    DELIVERED --> [*]
    CANCELLED --> [*]
```

**Important rules**

- A verified successful payment event is used to move an order from `PLACED` to `ACCEPTED`.
- Restaurant operations move an accepted order to `READY`, or reject it where allowed.
- The assigned rider progresses the order through `PICKED_UP` and `DELIVERED`.
- Cancellation is restricted according to the order state and caller role.
- Order status history is recorded for auditability.

---

## 🚴 Dispatch & Assignment Design

The dispatch module is designed to find nearby eligible riders and create time-limited delivery offers.

### High-level dispatch flow

```mermaid
flowchart TD
    READY["Order becomes READY"] --> QUEUE["Add order to dispatch work queue"]
    QUEUE --> WORKER["Dispatch worker picks order"]
    WORKER --> GEO["Find nearby riders using Redis GEO"]
    GEO --> FILTER["Filter stale, unavailable or full riders"]
    FILTER --> RANK["Prioritise eligible nearby riders"]
    RANK --> OFFER["Create expiring rider offer"]
    OFFER --> DECISION{"Rider accepts in time?"}
    DECISION -->|Yes| LOCK["Lock and re-check order, offer and capacity"]
    LOCK --> ASSIGN["Create assignment"]
    DECISION -->|No / expired / rejected| NEXT["Try next eligible rider"]
    NEXT --> GEO
    ASSIGN --> DONE["Dispatch assigned"]
```

### Design safeguards

- A pending-offer uniqueness rule prevents multiple active offers for the same order.
- Assignment creation is protected by database constraints.
- Acceptance re-checks the order, offer expiry and rider capacity while holding the relevant locks.
- Rider eligibility considers availability, recent location activity and remaining capacity.
- Expired or rejected offers can be retried through the dispatch workflow.
- The architecture documentation describes the lock order and batching/surge decision logic.

### Dispatch concepts

| Concept | Purpose |
|---|---|
| Redis GEO lookup | Find riders near a restaurant or pickup point |
| Offer expiry | Avoid keeping a delivery offer open indefinitely |
| Capacity check | Prevent assigning more active work than a rider can carry |
| Row locking | Protect concurrent assignment attempts |
| Unique constraints | Add a database-level safety net against duplicate assignments |
| Retry/sweep | Revisit eligible READY orders that still need an offer |

For deeper implementation details, see [`ARCHITECTURE.md`](ARCHITECTURE.md).

---

## 🗃️ Database Design

PostgreSQL stores the application's durable entities and transactional records.

### Main entities

```mermaid
erDiagram
    USERS ||--o{ ORDERS : places
    USERS ||--o| RIDERS : "rider profile"
    RESTAURANT_PROFILES ||--o{ MENU_ITEMS : contains
    RESTAURANT_PROFILES ||--o{ ORDERS : receives
    ORDERS ||--|{ ORDER_ITEMS : contains
    ORDERS ||--o{ ORDER_STATUS_HISTORY : records
    ORDERS ||--o| PAYMENTS : has
    ORDERS ||--o| RIDER_ASSIGNMENTS : assigned
    RIDERS ||--o{ RIDER_ASSIGNMENTS : fulfils
    RIDERS ||--o{ RIDER_OFFERS : receives
    COUPONS ||--o{ ORDERS : applied_to
    PAYMENTS ||--o{ PAYMENT_WEBHOOK_EVENTS : processes
```

### Core tables

| Table | Responsibility |
|---|---|
| `users` | User accounts and roles |
| `restaurant_profiles` | Restaurant profiles |
| `menu_items` | Restaurant menu catalogue |
| `orders` | Order records and status |
| `order_items` | Items included in an order |
| `order_status_history` | Order transition audit trail |
| `riders` | Rider profile and capacity information |
| `rider_offers` | Time-limited delivery offers |
| `rider_assignments` | Accepted rider-to-order assignments |
| `payments` | Payment state and amount |
| `payment_webhook_events` | Webhook event idempotency |
| `coupons` | Discount coupon definitions |
| `support_tool_calls` | Support assistant tool-call records |

---

## 🔌 API Overview

The API is documented through OpenAPI/Swagger UI.

**Local documentation:** `http://localhost:8080/docs`

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/orders` | Create an order |
| `GET` | `/api/orders` | Retrieve orders available to the caller |
| `GET` | `/api/orders/{id}` | Retrieve order details |
| `POST` | `/api/orders/{id}/status` | Request an order status transition |
| `POST` | `/api/riders/{id}/location` | Submit rider location |
| `GET` | `/api/riders/{id}/offers` | Retrieve rider offers |
| `POST` | `/api/riders/{id}/offers/{offerId}/accept` | Accept a delivery offer |
| `GET` | `/api/orders/{id}/track` | Access the documented order tracking stream |
| `POST` | `/api/payments/webhook` | Process a signed payment webhook |
| `POST` | `/api/support/ask` | Ask the order-aware support assistant |

> Endpoint access depends on authentication, role and resource ownership. Refer to the generated OpenAPI specification for exact request schemas and response codes.

### Example: create an order

```http
POST /api/orders
Authorization: Bearer <JWT>
Idempotency-Key: <unique-client-generated-key>
Content-Type: application/json
```

Use a new idempotency key for each distinct checkout attempt. Reuse the same key when retrying the same request after a network failure.

---

## 🚀 Local Setup

### Prerequisites

Install the following before starting:

- [Docker Desktop](https://www.docker.com/products/docker-desktop/)
- [Git](https://git-scm.com/)
- Optional for running frontend commands directly: Node.js 20+
- Optional for running backend commands directly: Java 21 and Maven

### 1. Clone the repository

```bash
git clone https://github.com/Alisha0151/tomato-live.git
cd tomato-live
```

### 2. Configure environment variables

```bash
cp .env.example .env
```

Open `.env` and review the values. Never commit your real `.env` file or production credentials.

### 3. Start the application

Make sure Docker Desktop is running, then execute:

```bash
docker compose up --build -d
```

To enable assessment/demo evaluation hooks locally:

```bash
ENABLE_EVAL_ENDPOINTS=true docker compose up --build -d
```

### 4. Check service logs

```bash
docker compose ps
docker compose logs --tail=100 backend
docker compose logs --tail=100 frontend
```

### 5. Open the application

| Service | Local URL |
|---|---|
| Frontend | http://localhost:3000 |
| Backend API | http://localhost:8080 |
| Swagger / OpenAPI UI | http://localhost:8080/docs |

### 6. Stop the application

```bash
docker compose down
```

To remove local database volumes as well (this deletes local database data):

```bash
docker compose down -v
```

---

## ⚙️ Environment Configuration

The exact variables and defaults are defined in [`.env.example`](.env.example). Common configuration items include:

| Variable | Purpose |
|---|---|
| `JWT_SECRET` | JWT signing secret; use a strong random value |
| `ADMIN_EMAIL` | Local or deployment administrator email |
| `ADMIN_PASSWORD` | Administrator password |
| `CORS_ORIGINS` | Allowed frontend origins |
| `PAYMENT_WEBHOOK_SECRET` | HMAC webhook verification secret |
| `ENABLE_EVAL_ENDPOINTS` | Enables assessment-only endpoints and mock evaluation behaviour |
| `SEED_DEMO` | Controls demo-data seeding |
| `LLM_API_KEY` | Optional key for the configured language-model provider |
| `LLM_MODEL` | Model identifier used by the support integration |
| `RIDER_FEE` | Rider fee configuration, if enabled |

**Production safety checklist**

- Generate a unique, strong JWT secret.
- Set a unique administrator password.
- Set `SEED_DEMO=false` unless demo data is intentionally required.
- Configure `CORS_ORIGINS` to the deployed frontend domain.
- Store webhook and LLM secrets in the hosting provider's secret manager.
- Do not expose PostgreSQL or Redis publicly without appropriate network restrictions.
- Keep assessment-only endpoints disabled unless the evaluator explicitly requires them.

---

## 🧪 Testing & Verification

The repository includes test and verification utilities. Run the relevant checks in an environment with the required dependencies and services available.

| Check | Command | Requirement |
|---|---|---|
| Backend tests | `cd backend && mvn test` | Java 21, Maven, Docker for Testcontainers tests |
| Frontend production build | `cd frontend && npm install && npm run build` | Node.js 20+ |
| End-to-end workflow script | `node scripts/e2e.js` | Running application stack |
| Dispatch simulation | `node scripts/simulate-dispatch.js` | Running stack and evaluation endpoints |
| SQL race/concurrency tests | `python3 tests/race_test.py` | PostgreSQL and `psycopg[binary]` |
| Compose configuration check | `docker compose config --quiet` | Docker Compose |

Example commands:

```bash
docker compose config --quiet
cd frontend && npm install && npm run build
cd ../backend && mvn test
```

Run end-to-end and simulation scripts only after the application is started and configured.

---

## 🔐 Security Considerations

- JWT-based authentication and role-aware endpoint access.
- Order ownership checks for protected order operations.
- Password hashing in the database layer.
- Idempotency support for order creation and payment webhook event processing.
- HMAC-SHA256 verification for signed payment webhook events.
- Database transactions and constraints around payment and dispatch operations.
- Rate limiting on selected sensitive API operations.
- Evaluation endpoints are controlled by `ENABLE_EVAL_ENDPOINTS`.

This project is intended as a software engineering portfolio and demonstration application. Review the deployment configuration, threat model, secrets management and payment integration before using it with real customers or real money.

---

## ⚠️ Current Scope & Limitations

Transparency matters. The following distinctions should be kept clear when evaluating or extending the project:

- The admin interface includes a map-based rider overview.
- A map display alone does **not** establish automatic GPS tracking from a rider's physical device.
- Automatic background GPS collection, production-grade live rider marker movement, road-network routing and traffic-aware ETA should be treated as additional work unless separately implemented and verified in the current code.
- The ETA approach documented in the architecture is a straight-line estimate and does not account for real road conditions or traffic.
- The payment flow includes signed webhook handling and a mock/demo path; it is not a claim that a commercial payment gateway account is configured.
- Restaurant and menu photos depend on configured image URLs; image assets are not bundled by default.
- Free hosting plans can sleep, impose quotas or change their limits. They are suitable for demos, not a guarantee of production availability.

---

## 🗂️ Project Structure

```text
tomato-live/
├── backend/                    # Spring Boot application
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/            # API and business modules
│   │   │   └── resources/       # Configuration and database migrations
│   │   └── test/                # Backend tests
│   └── pom.xml
├── frontend/                   # React + TypeScript application
│   ├── src/
│   ├── public/
│   └── package.json
├── checks/                     # Verification helpers
├── scripts/                    # E2E and dispatch scripts
├── tests/                      # SQL/concurrency tests
├── .env.example                # Environment variable template
├── ARCHITECTURE.md             # Detailed technical architecture
├── REQUIREMENTS_TRACEABILITY.md# Requirement mapping and evidence notes
├── docker-compose.yml          # Local multi-container setup
└── README.md
```

---

## 🛣️ Future Improvements

Potential next steps for a production-oriented version:

- Device-permission-based rider GPS collection with explicit consent.
- Secure, authenticated real-time location delivery to the correct customer.
- Road-network routing and traffic-aware ETA.
- Production payment provider integration and reconciliation.
- Automated browser-based tests for customer, restaurant, rider and admin journeys.
- Observability with structured logs, metrics, tracing and alerting.
- CI pipeline for repeatable builds and automated tests.
- Production deployment profiles, health checks, backups and recovery procedures.

---

## 👩‍💻 Author

**Alisha Fatima**

B.Tech — Computer Science & Engineering

- GitHub: [@Alisha0151](https://github.com/Alisha0151)
- Project: [Tomato Live](https://github.com/Alisha0151/tomato-live)

---

<div align="center">

**Made with ❤️ and a lot of code.**

If you find this project interesting, consider giving the repository a ⭐.

</div>
