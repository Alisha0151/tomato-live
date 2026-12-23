# Tomato Live

A full-stack food delivery platform with customer ordering, restaurant
operations, rider workflows, order dispatch, payment-webhook handling,
support tools, and an admin dashboard.

> **Project status:** The application and its map-based interface are
> built. The map is not the same as automatic live GPS tracking:
> automatic rider GPS capture and continuously moving rider markers are
> **not currently available in the UI**. The backend contains
> rider-location and tracking-related components; see the feature-status
> table below for the distinction.

```{=html}
<p align="center">
```
`<img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" alt="Java 21">`{=html}
`<img src="https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?logo=springboot" alt="Spring Boot">`{=html}
`<img src="https://img.shields.io/badge/React-TypeScript-3178C6?logo=react" alt="React and TypeScript">`{=html}
`<img src="https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql" alt="PostgreSQL 17">`{=html}
`<img src="https://img.shields.io/badge/Redis-7-DC382D?logo=redis" alt="Redis 7">`{=html}
`<img src="https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker" alt="Docker Compose">`{=html}
```{=html}
</p>
```
## Contents

-   [Overview](#overview)
-   [User roles and capabilities](#user-roles-and-capabilities)
-   [Feature status and limitations](#feature-status-and-limitations)
-   [Technology stack](#technology-stack)
-   [Architecture](#architecture)
-   [Main workflows](#main-workflows)
-   [Data model](#data-model)
-   [API overview](#api-overview)
-   [Run locally](#run-locally)
-   [Configuration](#configuration)
-   [Demo accounts](#demo-accounts)
-   [Testing and verification log](#testing-and-verification-log)
-   [Security notes](#security-notes)
-   [AI usage disclosure](#ai-usage-disclosure)
-   [Project documentation](#project-documentation)

## Overview

Tomato Live is a multi-role food-delivery application. Customers can
discover restaurants, browse menus, manage a cart, apply coupons and
place orders. Restaurant users manage their menu and order workflow.
Riders work with delivery offers and delivery-related actions.
Administrators have access to operational views and analytics.

The backend is implemented as a Spring Boot modular monolith. PostgreSQL
stores persistent application data, Redis supports
dispatch/location-related operations, and the React frontend is served
through the Docker Compose setup.

## User roles and capabilities

  -----------------------------------------------------------------------
  Role                                Main capabilities
  ----------------------------------- -----------------------------------
  Customer                            Browse restaurants and menus,
                                      manage cart, apply coupons, place
                                      orders, view order information and
                                      use support features.

  Restaurant                          Manage restaurant/menu information
                                      and process incoming orders,
                                      including marking orders ready or
                                      rejecting them.

  Rider                               View and respond to delivery
                                      offers, manage delivery-related
                                      actions, and access rider
                                      history/earnings/issue-reporting
                                      features.

  Admin                               View operational analytics, order
                                      information and the map-based rider
                                      interface.
  -----------------------------------------------------------------------

The exact permissions are enforced by backend role and ownership checks.
See `ARCHITECTURE.md`.

## Feature status and limitations

This table deliberately distinguishes implemented application areas from
features that should not be represented as fully working when they are
not available in the current UI.

  -------------------------------------------------------------------------
  Area                    Status                  Notes
  ----------------------- ----------------------- -------------------------
  Customer, restaurant,   Built                   Separate role-based
  rider and admin areas                           application
                                                  workflows/screens are
                                                  present.

  Restaurant discovery    Built                   Demo seed data is
  and menus                                       provided; photographs are
                                                  optional and not bundled.

  Cart, coupons and       Built                   Backend checkout logic
  checkout                                        calculates order pricing
                                                  from menu data.

  Order status workflow   Built                   The backend defines order
                                                  states and role-based
                                                  transitions.

  Payment webhook         Built                   Signed webhook
  verification                                    verification and
                                                  idempotent event handling
                                                  are implemented. A real
                                                  payment-provider
                                                  integration is not
                                                  included.

  Rider offers and        Built                   Backend dispatch logic
  dispatch logic                                  includes offer expiry,
                                                  capacity checks and
                                                  safeguards against
                                                  duplicate assignment.

  Rider location API /    Present                 The backend includes
  backend location                                rider-location ingestion
  components                                      and Redis GEO-related
                                                  components.

  Map interface           Built                   A map-based interface is
                                                  present.

  Automatic rider GPS     **Not available in the  Do not describe the app
  capture from the device current UI**            as automatically
                                                  collecting a rider's GPS
                                                  location.

  Continuously moving     **Not available in the  A map screen alone does
  live rider marker for   current UI**            not mean end-to-end live
  customers                                       GPS tracking is
                                                  operational.

  SSE tracking endpoint   Backend component       See API and architecture
                          present                 documentation; do not
                                                  assume the complete
                                                  browser-to-device
                                                  live-tracking journey has
                                                  been demonstrated.

  AI support              Built as an integration Real model responses
                          point                   require valid LLM
                                                  configuration.
                                                  Tool-grounding/fallback
                                                  behaviour is described in
                                                  `ARCHITECTURE.md`.

  Real payment processing Not included            The project uses a mock
                                                  payment path for
                                                  local/evaluation
                                                  scenarios.

  Production deployment   Deployment              Configure secrets,
                          configuration required  database, Redis, CORS and
                                                  hosting before publishing
                                                  a live URL.
  -------------------------------------------------------------------------

## Technology stack

  -----------------------------------------------------------------------
  Layer                               Technologies
  ----------------------------------- -----------------------------------
  Frontend                            React, TypeScript, Vite, Tailwind
                                      CSS, shadcn/ui

  Backend                             Java 21, Spring Boot 3.4.5

  Database                            PostgreSQL 17

  Cache / dispatch / geo support      Redis 7

  API documentation                   OpenAPI / Swagger UI

  Containerization                    Docker and Docker Compose

  Testing / utilities                 Maven tests, JavaScript scripts,
                                      Python race-test script
  -----------------------------------------------------------------------

## Architecture

``` mermaid
flowchart TB
    C[Customer browser]
    R[Restaurant browser]
    D[Rider browser]
    A[Admin browser]
    N[Nginx / React frontend]
    API[Spring Boot REST API]
    AUTH[Authentication and role checks]
    ORDER[Order and checkout module]
    DISPATCH[Dispatch and offer module]
    PAY[Payment webhook module]
    SUPPORT[Support module]
    DB[(PostgreSQL)]
    REDIS[(Redis)]
    SSE[SSE tracking endpoint]

    C --> N
    R --> N
    D --> N
    A --> N
    N --> API
    API --> AUTH
    AUTH --> ORDER
    AUTH --> DISPATCH
    AUTH --> PAY
    AUTH --> SUPPORT
    ORDER --> DB
    DISPATCH --> DB
    DISPATCH --> REDIS
    PAY --> DB
    SUPPORT --> DB
    API --> SSE
    SSE --> DB
    SSE --> REDIS
```

### Backend modules

  -----------------------------------------------------------------------
  Module                              Responsibility
  ----------------------------------- -----------------------------------
  `api`                               REST endpoints,
                                      authentication/authorization, order
                                      status operations, rider endpoints,
                                      tracking endpoint, CORS and error
                                      handling.

  `dispatch`                          Rider offer creation,
                                      acceptance/rejection, expiry,
                                      capacity checks and dispatch
                                      coordination.

  `payment` / `shop`                  Menu/checkout operations, payment
                                      initiation and signed webhook
                                      processing.

  `support`                           Support tool calls, optional LLM
                                      integration, response grounding and
                                      delay classification.

  `admin`                             Admin seed/configuration and
                                      analytics-related operations.
  -----------------------------------------------------------------------

The backend is structured as a modular monolith rather than a collection
of independently deployed microservices.

## Main workflows

### 1. Customer order and payment workflow

``` mermaid
sequenceDiagram
    actor Customer
    participant UI as React application
    participant API as Spring Boot API
    participant DB as PostgreSQL
    participant Pay as Payment provider / mock

    Customer->>UI: Select restaurant and items
    UI->>API: Create order + Idempotency-Key
    API->>DB: Validate menu and calculate total
    DB-->>API: Persist order and payment
    API-->>UI: Order/payment response
    UI->>Pay: Start payment flow
    Pay->>API: Signed payment webhook
    API->>API: Verify signature and event id
    API->>DB: Update payment and order state
    API-->>Pay: Webhook response
```

### 2. Order state lifecycle

``` mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> ACCEPTED: Verified payment event
    ACCEPTED --> READY: Restaurant marks ready
    READY --> PICKED_UP: Assigned rider pickup
    PICKED_UP --> DELIVERED: Rider completes delivery
    PLACED --> CANCELLED: Customer cancellation
    ACCEPTED --> CANCELLED: Restaurant rejection / permitted cancellation
    READY --> CANCELLED: Admin cancellation where permitted
```

Allowed transitions and role restrictions are enforced by the backend.
Refer to `ARCHITECTURE.md` for implementation details.

### 3. Rider dispatch and offer workflow

``` mermaid
flowchart TD
    READY[Order becomes READY]
    QUEUE[Dispatch queue / Redis]
    WORKER[Scheduled dispatch worker]
    GEO[Find eligible nearby riders]
    LOCK[Lock order and candidate rider]
    OFFER[Create time-limited offer]
    ACCEPT{Rider accepts before expiry?}
    ASSIGN[Create assignment and reserve capacity]
    RETRY[Expire/reject offer and retry dispatch]
    DONE[Delivery workflow continues]

    READY --> QUEUE --> WORKER --> GEO --> LOCK --> OFFER --> ACCEPT
    ACCEPT -->|Yes| ASSIGN --> DONE
    ACCEPT -->|No| RETRY --> WORKER
```

### 4. Location and tracking boundary

The backend contains location-ingestion and tracking-related components.
The current frontend includes a map interface, but it does **not**
automatically obtain a rider's device GPS location and stream moving
coordinates to the customer as a complete live-tracking experience. Do
not treat the map screen as proof of automatic live GPS functionality.

## Data model

The main persistent entities/tables include:

  Table                      Purpose
  -------------------------- ------------------------------------------
  `users`                    User accounts and roles
  `restaurant_profiles`      Restaurant profile and configuration
  `menu_items`               Restaurant menu entries
  `orders`                   Customer orders and current state
  `order_items`              Items belonging to an order
  `order_status_history`     Audit trail of order state changes
  `riders`                   Rider profiles and capacity-related data
  `rider_offers`             Delivery offers sent to riders
  `rider_assignments`        Accepted rider/order assignments
  `payments`                 Payment records
  `payment_webhook_events`   Processed webhook event IDs
  `coupons`                  Coupon definitions
  `support_tool_calls`       Support assistant tool-call records

``` mermaid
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

The diagram is a conceptual overview. Consult the SQL
migrations/entities for exact column names, indexes and constraints.

## API overview

Interactive API documentation is exposed at `/docs` when the backend is
running.

  --------------------------------------------------------------------------------------------
  Method                  Endpoint                                     Purpose
  ----------------------- -------------------------------------------- -----------------------
  `POST`                  `/api/orders`                                Create an order; send
                                                                       the required
                                                                       `Idempotency-Key`
                                                                       header.

  `POST`                  `/api/orders/{id}/status`                    Request an order status
                                                                       transition.

  `GET`                   `/api/orders/{id}`                           Retrieve order details
                                                                       subject to
                                                                       authorization.

  `POST`                  `/api/riders/{id}/location`                  Submit rider location
                                                                       to the backend. This
                                                                       does not itself enable
                                                                       automatic device GPS
                                                                       capture in the UI.

  `GET`                   `/api/riders/{id}/offers`                    Retrieve rider offers.

  `POST`                  `/api/riders/{id}/offers/{offerId}/accept`   Accept a rider offer.

  `GET`                   `/api/orders/{id}/track`                     Tracking/SSE endpoint,
                                                                       subject to the
                                                                       implementation and
                                                                       authorization.

  `POST`                  `/api/payments/webhook`                      Receive and verify
                                                                       payment webhook events.

  `POST`                  `/api/support/ask`                           Ask the support
                                                                       assistant about an
                                                                       order.

  `POST`                  `/api/eval/actors`                           Create evaluation
                                                                       actors when evaluation
                                                                       endpoints are enabled.
  --------------------------------------------------------------------------------------------

**Important:** Check `/docs` for the exact request/response schemas and
any additional parameters in the current build. Do not assume that a
listed endpoint proves the entire end-to-end UI workflow is available.

## Run locally

### Prerequisites

-   macOS, Linux or Windows with Docker Desktop / Docker Engine
-   Docker Compose plugin
-   Git

### 1. Clone the repository

``` bash
git clone https://github.com/Alisha0151/tomato-live.git
cd tomato-live
```

### 2. Configure environment

``` bash
cp .env.example .env
```

Edit `.env` and replace development placeholders. Never commit `.env`.

### 3. Start the application

``` bash
docker compose config --quiet
docker compose up --build -d
```

For an assessment environment that specifically requires evaluation
hooks:

``` bash
ENABLE_EVAL_ENDPOINTS=true docker compose up --build -d
```

Do not enable evaluation-only behaviour on a public production
deployment unless the evaluator explicitly requires it and you
understand the security implications.

### 4. Inspect services

``` bash
docker compose ps
docker compose logs --tail=100 backend
docker compose logs --tail=100 frontend
```

### 5. Open the application

  Service            Local URL
  ------------------ ----------------------------
  Frontend           http://localhost:3000
  Backend API docs   http://localhost:8080/docs

Use `docker compose down` to stop the services. Use
`docker compose down -v` only when you intentionally want to delete the
local database volume and its data.

## Configuration

`.env.example` documents the environment variables expected by the
Compose setup. Common settings include:

  -----------------------------------------------------------------------
  Variable                            Purpose
  ----------------------------------- -----------------------------------
  `JWT_SECRET`                        Secret used for signing
                                      authentication tokens. Use a long,
                                      random value.

  `PAYMENT_WEBHOOK_SECRET`            Secret used to verify webhook
                                      signatures.

  `ADMIN_EMAIL`                       Local/admin account email
                                      configuration.

  `ADMIN_PASSWORD`                    Admin password. Replace the example
                                      value before deployment.

  `ENABLE_EVAL_ENDPOINTS`             Enables assessment-only endpoints
                                      and mock/evaluation behaviour.

  `LLM_API_KEY`                       Optional key for the configured LLM
                                      integration.

  `LLM_MODEL`                         Optional model identifier, if
                                      supported by the configured
                                      provider.

  `CORS_ORIGINS`                      Allowed frontend origins for
                                      cross-origin requests.

  `SEED_DEMO`                         Controls demo-data seeding where
                                      supported by the Compose
                                      configuration.
  -----------------------------------------------------------------------

The exact variables and defaults may evolve; `.env.example`,
`docker-compose.yml` and application configuration are the source of
truth.

**Assessment-only configuration:** If the supplied assessment
instructions require it, configure `ENABLE_EVAL_ENDPOINTS=true` and the
exact webhook secret specified by the evaluator. Do not expose these
settings or test credentials in a public production environment.

## Demo accounts

The repository's Compose configuration includes demo-seed settings and
local demo credentials. Check the current seed configuration and
`.env.example` before using them.

  Role         Example email
  ------------ ------------------------
  Customer     `customer@demo.tomato`
  Restaurant   `spice@demo.tomato`
  Rider        `rider1@demo.tomato`
  Admin        `admin@tomato.live`

The default local demo password shown in the current development
configuration is `demo1234` for seeded demo users. The admin password is
controlled by `ADMIN_PASSWORD`; set a new value locally. **Never reuse
these demo credentials in a public deployment.**

## Testing and verification log

The following is a record of checks reported as run on the developer's
Mac during local development. It is not a claim that every optional test
script or every browser-based workflow has passed in every environment.

  -----------------------------------------------------------------------
  Check                               Reported result / evidence
  ----------------------------------- -----------------------------------
  Docker Compose configuration        `docker compose config --quiet`
  validation                          completed successfully.

  Docker Compose build and startup    `docker compose up --build -d`
                                      completed successfully during local
                                      development.

  Backend startup                     Spring Boot 3.4.5 on Java 21
                                      started and connected to PostgreSQL
                                      17 in the local Docker environment.

  Database migrations                 Flyway migrations ran and
                                      application tables were created.

  Frontend production build           Vite / TypeScript production build
                                      completed successfully during local
                                      development.

  Swagger / OpenAPI UI                `/docs` opened locally.

  Restaurant API smoke test           Authenticated request to
                                      `/api/restaurants` returned HTTP
                                      200 in local testing.

  Restaurant menu smoke test          Authenticated request to
                                      `/api/restaurants/{id}/menu`
                                      returned HTTP 200 in local testing.

  Full browser-based multi-role       Do not infer a pass from the
  journey                             individual checks above; verify
                                      against the current build before
                                      claiming complete end-to-end
                                      coverage.

  Automatic live GPS tracking         Not available in the current UI.
  -----------------------------------------------------------------------

Useful commands for repeating checks:

``` bash
# Compose configuration
docker compose config --quiet

# Service state and logs
docker compose ps
docker compose logs --tail=150 backend

# Frontend production build (run from frontend/)
npm install
npm run build

# Backend tests (run from backend/)
mvn test
```

Additional project scripts are available in `tests/` and `scripts/`.
Read each script's prerequisites before running it; some require a
running stack, database setup, or evaluation endpoints.

## Security notes

-   Do not commit `.env`, access tokens, API keys, database passwords or
    private credentials.
-   Keep `.env.example` limited to placeholders and non-sensitive
    configuration.
-   Replace all local/demo passwords and secrets before deployment.
-   Use HTTPS and restrict CORS to the deployed frontend origin.
-   Keep database and Redis ports private; expose only the services
    required by the deployment.
-   Disable evaluation-only endpoints in ordinary production
    environments.
-   The local mock payment flow is not a substitute for a production
    payment provider.

## AI usage disclosure

AI tools were used as development assistance during implementation and
documentation. They helped with coding suggestions, debugging,
implementation iterations and documentation drafting. The project owner
integrated and tested the application locally and is responsible for
reviewing the submitted code and explaining the architecture, design
decisions, implemented functionality and known limitations during
evaluation.

This disclosure should be edited if it does not accurately describe the
tools or assistance used for the submitted version. Do not claim that AI
was not used.

## Project documentation

-   [`ARCHITECTURE.md`](ARCHITECTURE.md) --- backend modules, dispatch
    strategy, concurrency safeguards, location components, tracking and
    security design.
-   [`REQUIREMENTS_TRACEABILITY.md`](REQUIREMENTS_TRACEABILITY.md) ---
    requirement-by-requirement implementation and evidence status.
-   [`.env.example`](.env.example) --- environment variable template.
-   [`docker-compose.yml`](docker-compose.yml) --- local service
    orchestration.

## Repository

<https://github.com/Alisha0151/tomato-live>
