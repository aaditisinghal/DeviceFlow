# DeviceFlow

**DeviceFlow** is a device procurement, inventory, and fulfillment platform that models operational workflows across a telecommunications supply chain.

The application is built as a modular Spring Boot service backed by PostgreSQL. The first vertical slice delivers inventory reads, stock receipts, and reservations, with transactional persistence and database-enforced invariants.

## Core capabilities

- Inventory tracked by SKU and warehouse.
- Stock receipts that increase physical on-hand quantity.
- Reservations that allocate available units without prematurely reducing physical stock.
- PostgreSQL row-level locking for competing inventory updates.
- Flyway-managed schema and database constraints.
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
REST API (InventoryController)
  |
  v
InventoryService ---- transaction boundary
  |
  v
InventoryRepository ---- pessimistic row lock
  |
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

## API

Base path: `/api/v1`

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/inventory` | List inventory records |
| `GET` | `/inventory/{sku}?warehouse=ATL-01` | Retrieve one SKU at a warehouse |
| `POST` | `/inventory/receipts` | Add received stock |
| `POST` | `/inventory/reservations` | Reserve available stock |

Example receipt:

```bash
curl -X POST http://localhost:8080/api/v1/inventory/receipts \
  -H "Content-Type: application/json" \
  -d '{"sku":"PHONE-001","warehouseCode":"ATL-01","quantity":25}'
```

Example reservation:

```bash
curl -X POST http://localhost:8080/api/v1/inventory/reservations \
  -H "Content-Type: application/json" \
  -d '{"sku":"PHONE-001","warehouseCode":"ATL-01","quantity":4}'
```

Insufficient stock returns `409 Conflict`; invalid request data returns `400 Bad Request`; a missing inventory record returns `404 Not Found`.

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
- [ ] Vendor and purchase-order lifecycle
- [ ] Idempotent vendor event processing and partial receipts
- [ ] Customer orders and multi-item reservations
- [ ] Shipment and fulfillment tracking
- [ ] Operational anomaly detection
- [ ] React + TypeScript operations dashboard
- [ ] Prometheus/Grafana dashboards and CI integration tests

## Author

**Aaditi Singhal**

- GitHub: [@aaditisinghal](https://github.com/aaditisinghal)
- LinkedIn: [Aaditi Singhal](https://linkedin.com/in/aaditisinghal/)
