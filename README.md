# DeviceFlow

**DeviceFlow** is a device procurement, inventory, and fulfillment platform that models operational workflows across a telecommunications supply chain.

The application is a modular Spring Boot service backed by PostgreSQL. Its current vertical slices cover inventory operations and vendor procurement receipts, including partial deliveries and idempotent event handling.

## Core capabilities

- Inventory tracked by SKU and warehouse.
- Stock receipts and reservations with transactional persistence.
- Pessimistic row locking for competing inventory updates.
- Purchase orders with vendor acknowledgement and line-level receipt tracking.
- Partial deliveries that preserve the outstanding quantity.
- Idempotent vendor receipt events backed by a unique database constraint.
- Flyway-managed schema and database-enforced quantity invariants.
- Health and application metrics through Spring Boot Actuator.

## Technology

| Area | Technology |
|---|---|
| Language | Java 21 |
| Backend | Spring Boot 3.5 |
| Persistence | Spring Data JPA / Hibernate |
| Database | PostgreSQL 17 |
| Schema migrations | Flyway |
| Validation | Jakarta Bean Validation |
| Observability foundation | Spring Boot Actuator |
| Testing | JUnit 5, Spring Boot Test |
| Local environment | Docker Compose, Maven |

## Architecture

DeviceFlow uses a **modular monolith**: one deployable Spring Boot application with business capabilities organized into focused packages. PostgreSQL is the source of truth for operational state.

```text
Client
  |
  v
REST Controllers
  |                         |
  v                         v
InventoryService       PurchaseOrderService
  |                         |
  v                         v
InventoryRepository    PurchaseOrderRepository
  |                         |
  +-----------+-------------+
              v
          PostgreSQL
```

### Inventory model

Each inventory record is scoped to a stock keeping unit (SKU) and warehouse.

`available = on_hand - reserved`

- `on_hand` is the physical quantity currently held.
- `reserved` is the quantity committed to demand.
- `available` is the quantity that can still be allocated.

A reservation does not reduce physical stock. Shipment processing will later decrement both on-hand and reserved quantities.

### Procurement and receiving

A purchase order moves through `CREATED → ACKNOWLEDGED → PARTIALLY_RECEIVED → RECEIVED`. Receipts are accepted only after acknowledgement. Each line tracks ordered, received, and outstanding quantities; the database prevents received quantities from exceeding ordered quantities.

Vendor receipt requests carry a stable `eventId`. The event record and inventory/PO updates are committed in one database transaction. Replaying the same event with the same payload returns a duplicate response without applying stock a second time. Reusing an event ID with different data is rejected.

## API

Base path: `/api/v1`

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/inventory` | List inventory records |
| `GET` | `/inventory/{sku}?warehouse=ATL-01` | Retrieve one SKU at a warehouse |
| `POST` | `/inventory/receipts` | Add received stock directly |
| `POST` | `/inventory/reservations` | Reserve available stock |
| `POST` | `/purchase-orders` | Create a purchase order |
| `GET` | `/purchase-orders` | List purchase orders |
| `GET` | `/purchase-orders/{orderNumber}` | Retrieve purchase order and lines |
| `POST` | `/purchase-orders/{orderNumber}/acknowledge` | Record vendor acknowledgement |
| `POST` | `/vendor-events/receipts` | Process a vendor receipt event |

Example: create a purchase order.

```bash
curl -X POST http://localhost:8080/api/v1/purchase-orders \
  -H "Content-Type: application/json" \
  -d '{"orderNumber":"PO-1001","vendorName":"Northstar Devices","lines":[{"sku":"PHONE-001","quantity":10}]}'
```

Acknowledge it, then receive a partial delivery.

```bash
curl -X POST http://localhost:8080/api/v1/purchase-orders/PO-1001/acknowledge

curl -X POST http://localhost:8080/api/v1/vendor-events/receipts \
  -H "Content-Type: application/json" \
  -d '{"eventId":"vendor-event-0001","orderNumber":"PO-1001","sku":"PHONE-001","warehouseCode":"ATL-01","quantity":4}'
```

A repeated request with the same event ID and payload is marked `duplicate: true`. A receipt larger than the outstanding quantity returns `409 Conflict`.

## Run locally

Prerequisites: Java 21, Maven 3.9+, and Docker with Compose.

1. Start PostgreSQL: `docker compose up -d`
2. Start the API: `mvn spring-boot:run`
3. Check health: `curl http://localhost:8080/actuator/health`
4. Run tests: `mvn test`

Database configuration can be overridden with `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. The included credentials are for local development only.

## Implementation roadmap

- [x] Spring Boot application and PostgreSQL configuration
- [x] Flyway inventory schema
- [x] Inventory read, receipt, and reservation endpoints
- [x] Availability invariant and pessimistic row locking
- [x] Unit tests for inventory calculations and reservation rules
- [x] Purchase-order creation, acknowledgement, and line-level receipt tracking
- [x] Partial receipts and duplicate vendor event protection
- [ ] Customer orders and multi-item reservations
- [ ] Shipment and fulfillment tracking
- [ ] Operational anomaly detection
- [ ] React + TypeScript operations dashboard
- [ ] Prometheus/Grafana dashboards and CI integration tests

## Author

**Aaditi Singhal**

- GitHub: [@aaditisinghal](https://github.com/aaditisinghal)
- LinkedIn: [Aaditi Singhal](https://linkedin.com/in/aaditisinghal/)
