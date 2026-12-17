# DeviceFlow

![Build](https://github.com/aaditisinghal/DeviceFlow/actions/workflows/build.yml/badge.svg?branch=main)

**DeviceFlow** is a device procurement, inventory, and fulfillment platform that models operational workflows across a telecommunications supply chain.

The application is a modular Spring Boot service backed by PostgreSQL. Implemented workflows include inventory operations, vendor procurement receipts, customer order reservations, shipment processing, and inventory movement history.

## Core capabilities

- Inventory tracked by SKU and warehouse, with on-hand, reserved, and available quantities.
- Stock receipts and reservations protected by transactional persistence and pessimistic row locks.
- Purchase orders with vendor acknowledgement and line-level receipt tracking.
- Partial deliveries with outstanding-quantity validation.
- Idempotent vendor receipt events backed by a unique database constraint.
- Configurable low-stock and out-of-stock alerts based on available inventory.
- Customer orders that reserve multiple inventory lines atomically.
- Stable SKU/warehouse lock ordering for multi-line reservations.
- Order cancellation that releases the associated reservations.
- Shipment processing that atomically consumes reserved stock across every order line.
- Shipment-number idempotency and a one-shipment-per-order database constraint.
- Inventory movement records for receipts, reservations, releases, and shipments, with database-enforced quantity-delta and snapshot invariants.
- Flyway-managed schema and database-enforced quantity invariants.
- Spring Boot Actuator health/readiness probes and Prometheus inventory gauges.
- Per-request correlation IDs propagated through the `X-Request-ID` response header and application logs.
- Multi-stage API container image that runs as a non-root user and includes a readiness health check.

## Dependency maintenance

Dependency updates are handled as focused, reviewed changes and validated by the same CI workflow. Automated dependency pull requests are not enabled for this repository.

## Technology used

| Area | Technology |
|---|---|
| Language | Java 21 |
| Backend | Spring Boot 3.5 |
| API documentation | springdoc-openapi, Swagger UI |
| Frontend | React 19, TypeScript, Vite |
| Persistence | Spring Data JPA / Hibernate |
| Database | PostgreSQL 17 |
| Schema migrations | Flyway |
| Validation | Jakarta Bean Validation |
| Testing | JUnit 5, Mockito, Spring Boot Test, Playwright |
| Local environment | Docker Compose, Maven |
| Container runtime | Multi-stage Docker build, non-root JRE image |
| Metrics | Micrometer, Prometheus |
| CI | GitHub Actions |

## Architecture

DeviceFlow uses a **modular monolith**: one deployable Spring Boot application with business capabilities organized into focused packages. PostgreSQL is the source of truth for operational state.

```text
Client
  |
  v
REST Controllers
  |-----------------------------|
  v                             v
InventoryService          PurchaseOrderService
  |                             |
  |                        VendorReceiptEvents
  |
  +-------- CustomerOrderService
                 |
                 v
           InventoryService
                 |
                 v
             PostgreSQL
```

### Inventory model

Each inventory record is scoped to an SKU and warehouse.

`available = on_hand - reserved`

- `on_hand` is the physical quantity currently held.
- `reserved` is the quantity committed to demand.
- `available` is the quantity that can still be allocated.

A reservation does not reduce physical stock. Shipment processing decrements both on-hand and reserved quantities in the same transaction. Every stock change also writes an inventory movement containing before/after quantities and an optional business reference.

### Procurement and receiving

A purchase order moves through `CREATED → ACKNOWLEDGED → PARTIALLY_RECEIVED → RECEIVED`. Receipts are accepted only after acknowledgement. Each line tracks ordered, received, and outstanding quantities; the database prevents received quantities from exceeding ordered quantities.

Vendor receipt requests carry a stable `eventId`. The event record and inventory/purchase-order updates are committed in one database transaction. Replaying the same event with the same payload returns a duplicate response without applying stock a second time. Reusing an event ID with different data is rejected.

### Customer orders, reservations, and shipments

The React operations dashboard surfaces inventory levels, stock alerts, customer orders, vendor purchase orders, and recent inventory movements. Operators can create and acknowledge purchase orders, receive outstanding vendor quantities, reserve customer orders, and ship or cancel reserved orders.

Creating a customer order reserves every requested SKU/warehouse line in one transaction. If any line cannot be reserved, the transaction rolls back the order and all earlier reservations. Inventory rows are locked in stable SKU then warehouse order to reduce deadlock risk when concurrent orders contain overlapping products. Cancelling a reserved order releases each reservation in the same transaction.

Shipping a reserved order consumes every line's reserved and on-hand quantity in one transaction, changes the order status to `SHIPPED`, and creates a shipment record. Repeating the same shipment number for the same order returns the existing shipment without consuming stock again. A database uniqueness constraint also prevents a second shipment for the order.

Detailed rationale for the modular architecture, inventory locking, idempotency, pagination, and observability is documented in [Architecture decisions](docs/architecture-decisions.md).

## API

Base path: `/api/v1`

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/inventory` | List inventory records (legacy unpaged response) |
| `GET` | `/inventory/page?page=0&size=25` | Retrieve bounded, pageable inventory records |
| `GET` | `/inventory/{sku}?warehouse=ATL-01` | Retrieve one SKU at a warehouse |
| `POST` | `/inventory/receipts` | Add received stock directly |
| `POST` | `/inventory/reservations` | Reserve available stock directly |
| `GET` | `/inventory/movements` | List recent inventory movement history |
| `GET` | `/inventory/movements/page?page=0&size=25` | Retrieve bounded, pageable movement history |
| `GET` | `/inventory/movements?sku=PHONE-001&warehouse=ATL-01` | Filter movement history by SKU and warehouse |
| `GET` | `/inventory/alerts?threshold=5` | List low-stock and out-of-stock inventory alerts (legacy unpaged response) |
| `GET` | `/inventory/alerts/page?threshold=5&page=0&size=25` | Retrieve bounded, database-filtered inventory alerts |
| `POST` | `/purchase-orders` | Create a purchase order |
| `GET` | `/purchase-orders` | List purchase orders (legacy unpaged response) |
| `GET` | `/purchase-orders/page?page=0&size=25` | Retrieve bounded, pageable purchase orders |
| `GET` | `/purchase-orders/{orderNumber}` | Retrieve purchase order and lines |
| `POST` | `/purchase-orders/{orderNumber}/acknowledge` | Record vendor acknowledgement |
| `POST` | `/vendor-events/receipts` | Process a vendor receipt event |
| `POST` | `/orders` | Create an order and reserve all lines |
| `GET` | `/orders` | List customer orders (legacy unpaged response) |
| `GET` | `/orders/page?page=0&size=25` | Retrieve bounded, pageable customer orders |
| `GET` | `/orders/{orderNumber}` | Retrieve an order |
| `POST` | `/orders/{orderNumber}/cancel` | Cancel an order and release reservations |
| `POST` | `/orders/{orderNumber}/shipments` | Ship a reserved order using a unique shipment number |
| `GET` | `/shipments/{shipmentNumber}` | Retrieve shipment details |

Example: create an order with two inventory lines.

```bash
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -d '{"orderNumber":"ORD-2001","lines":[{"sku":"PHONE-001","warehouseCode":"ATL-01","quantity":2},{"sku":"TABLET-002","warehouseCode":"ATL-01","quantity":1}]}'
```

An insufficient-stock request returns `409 Conflict` and does not leave a partially reserved order. Every API response includes an `X-Request-ID` header. Clients may supply a safe request ID using the same header; otherwise, the API generates a UUID. The ID is also included in application log lines to help trace a request across service operations.

## API documentation

With the API running, interactive Swagger UI is available at `http://localhost:8080/swagger-ui.html`; the OpenAPI document is available at `http://localhost:8080/v3/api-docs`. Inventory, stock alerts, movement history, customer orders, and purchase orders have paginated endpoints. Page numbers are zero-based and page size is limited to 100. Movement SKU/warehouse filters must be provided together. The order endpoints fetch page IDs first and then load their lines in a separate query, avoiding collection-fetch pagination in the database. Existing unpaged list endpoints remain available for dashboard compatibility.

## Run locally

Prerequisites: Docker with Compose, Node.js 22+, and npm. Java 21 and Maven 3.9+ are needed when running tests or starting the API directly from your IDE.

1. Start the full backend and observability stack: `docker compose up --build -d`. This builds the API image and starts PostgreSQL, the API, Prometheus, and Grafana. The API waits for PostgreSQL readiness; Prometheus waits for the API readiness check.
2. Start the dashboard in a second terminal: `cd frontend && npm install && npm run dev`.
3. Open the dashboard at `http://localhost:5173`; Vite proxies `/api` requests to the API on port 8080.
4. Check API readiness: `curl http://localhost:8080/actuator/health/readiness`.
5. Scrape metrics directly: `curl http://localhost:8080/actuator/prometheus`.
6. Open Prometheus at `http://localhost:9090` and Grafana at `http://localhost:3000` (local default login: `admin` / `admin`).
7. Run backend tests: `mvn verify`.
8. Build the dashboard: `cd frontend && npm run build`.
9. Run dashboard browser tests: `cd frontend && npx playwright install chromium && npm run test:e2e`.

Optionally copy `.env.example` to `.env` and change the local values before starting Compose. Compose reads `.env` automatically; set `DB_PASSWORD` and `GRAFANA_ADMIN_PASSWORD` in the shell or file to override development defaults. The included credentials are for local development only. The API container uses a dedicated unprivileged user, a JRE-only runtime stage, and an Actuator readiness health check. Compose binds PostgreSQL, API, Prometheus, and Grafana ports to `127.0.0.1` so the development stack is not exposed on external network interfaces. Compose persists PostgreSQL, Prometheus, and Grafana data in named volumes.

To run the API from your IDE instead of the container, start PostgreSQL and Keycloak with `docker compose up -d postgres keycloak`, then run `PROMETHEUS_PASSWORD=metrics-local-only mvn spring-boot:run`. The same `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` environment variables can override the local database settings. Configure `PROMETHEUS_PASSWORD` in the environment whenever API security is enabled.

## Implementation roadmap

- [x] Spring Boot application and PostgreSQL configuration
- [x] Flyway inventory schema
- [x] Inventory read, receipt, and reservation endpoints
- [x] Availability invariant and pessimistic row locking
- [x] Purchase-order creation, acknowledgement, partial receipts, and idempotent vendor events
- [x] Customer order creation and atomic multi-line reservations
- [x] Order cancellation and reservation release
- [x] Shipment processing with duplicate protection
- [x] Inventory movement audit history
- [x] Low-stock and out-of-stock inventory alerts
- [x] React + TypeScript operations dashboard
- [x] Prometheus inventory gauges
- [x] Provisioned Grafana inventory dashboard
- [x] PostgreSQL-backed integration tests in GitHub Actions
- [x] Playwright browser tests for dashboard inventory, order reservation/shipping/cancellation, and procurement receiving
- [x] Live API/database browser test covering stock receipt, dashboard reservation, shipment, and persisted inventory balances
- [x] Paginated inventory, movement, customer-order, and purchase-order endpoints
- [x] Operations dashboard loads inventory, stock alerts, movement history, and order lists through bounded page APIs
- [x] Operations dashboard consumes paginated APIs and loads all order pages without unbounded list endpoints
- [x] OpenAPI documentation and bounded page-size validation
- [x] Non-root API container image and Compose health dependencies
- [x] Actuator readiness/liveness probes and graceful API shutdown
- [x] Request correlation IDs in API responses and application logs

## Remaining hardening

The core workflows and local operations stack are implemented. The following items are intentionally left as the next milestones before treating this as a production deployment:

- [x] Implement OIDC sign-in, JWT validation, and viewer/operator/admin API authorization (design recorded in [ADR-006](docs/architecture-decisions.md)).

- [ ] Load-test hot-SKU reservation contention, concurrent idempotent retries, and large paginated datasets.
- [ ] Add a deployment pipeline with managed PostgreSQL, environment-specific configuration, and managed secrets.
- [ ] Add distributed tracing and centralized log aggregation; request correlation IDs are currently available as a foundation.

The current Compose setup is a local development/demo environment. Its default credentials are not suitable for a publicly exposed deployment.

## Author

**Aaditi Singhal**

- GitHub: [@aaditisinghal](https://github.com/aaditisinghal)
- LinkedIn: [Aaditi Singhal](https://linkedin.com/in/aaditisinghal/)


## API authentication and authorization

The API now uses Spring Security's OAuth 2.0 Resource Server support. Authentication is enabled by default and the API validates JWT access tokens issued by an OpenID Connect provider. Configure these environment variables for the provider and API registration:

- `OIDC_ISSUER_URI`: exact issuer URL (local Keycloak issuer; default `http://localhost:8081/realms/deviceflow`).
- `OIDC_AUDIENCE`: expected API audience (default `deviceflow-api`).
- `OIDC_JWK_SET_URI`: optional signing-key endpoint override. Docker Compose uses the internal Keycloak hostname for key retrieval while validating the browser-visible issuer URL.
- `DASHBOARD_ORIGINS`: comma-separated allowed browser origins (default `http://localhost:5173`).
- `DEVICEFLOW_SECURITY_ENABLED`: defaults to `true`; only set to `false` for isolated local test harnesses that cannot yet obtain OIDC tokens. Never disable it in a deployed environment.
- `PROMETHEUS_USERNAME` and `PROMETHEUS_PASSWORD`: credentials for the scrape-only `ROLE_METRICS` account. The password is required whenever API security is enabled; Compose passes the same credentials to Prometheus.

The API validates token signature, issuer, expiry/not-before claims, and audience. Keycloak realm roles in `realm_access.roles` map to Spring authorities:

| Role | Access |
| --- | --- |
| `VIEWER` | Read inventory, alerts, movement history, purchase orders, orders, and shipments |
| `OPERATOR` | Viewer access plus operational API writes |
| `ADMIN` | Operator access; reserved for future administrative endpoints |

Health probes and OpenAPI documentation are public. Other unmatched routes are denied by default. Prometheus and other actuator endpoints are not made public by the API security rules.

The test profile disables the external identity-provider dependency so database-backed domain tests remain deterministic. Dedicated security integration tests exercise unauthenticated, viewer, operator, admin, and metrics-scraper requests against the real authorization filter chain. The CI live-dashboard harness explicitly disables API authentication to test dashboard workflows without provisioning Keycloak; the browser OIDC flow is implemented but is not yet covered by an end-to-end Keycloak login test.


## Local identity provider

The Compose stack includes Keycloak and imports the development-only `deviceflow` realm. Start the stack with:

```bash
docker compose up --build
```

- Dashboard: `http://localhost:5173` (start the Vite app from `frontend` with `npm install && npm run dev`).
- Keycloak administration: `http://localhost:8081`.
- Realm: `deviceflow`; SPA client: `deviceflow-dashboard`; API audience: `deviceflow-api`.
- Local-only demo accounts: `viewer / viewer-local-only` and `operator / operator-local-only`.

The imported realm is for local development only. Its demo credentials and bootstrap admin defaults must be changed or replaced before any shared or deployed environment. The SPA client is public and has no embedded client secret. Copy `frontend/.env.example` to `frontend/.env.local` to enable the browser login flow. Access tokens are held in application memory and are attached to API requests as bearer tokens; a full page reload requires signing in again. Keycloak issues tokens with the browser-visible issuer `http://localhost:8081/realms/deviceflow`; the API fetches signing keys over Compose's internal network using `OIDC_JWK_SET_URI`, while independently validating the exact issuer and audience.
