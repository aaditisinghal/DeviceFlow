# DeviceFlow

DeviceFlow is a device procurement, inventory, and fulfillment platform built to model operational workflows for a telecommunications supply chain.

The project is being developed as a modular Spring Boot application backed by PostgreSQL. The initial implementation establishes the inventory API and database foundation; procurement, order reservation, fulfillment, and anomaly monitoring are planned next.

## Project goals

- Track inventory across products and warehouses.
- Record purchase orders and vendor receipts, including partial deliveries.
- Reserve stock safely when customer orders are placed.
- Prevent duplicate processing of vendor events.
- Track fulfillment and surface operational anomalies.
- Provide an operations dashboard and service observability.

## Technology

- Java 21 and Spring Boot
- Spring Data JPA and Bean Validation
- PostgreSQL and Flyway
- Spring Boot Actuator
- Maven and JUnit 5
- Docker Compose

## Architecture

The initial design is a modular monolith. Business capabilities are separated into focused packages while sharing one deployable application and a transactional PostgreSQL database. This keeps the system straightforward to run and test while preserving clear boundaries between inventory, procurement, orders, and fulfillment.

### Inventory invariant

Available inventory is derived as:

`available = on_hand - reserved`

Inventory-changing operations will be implemented transactionally so reservations cannot exceed on-hand stock.

## Getting started

Requirements: Java 21, Maven, and Docker.

Start PostgreSQL:

```bash
docker compose up -d
```

Run the application:

```bash
./mvnw spring-boot:run
```

If the Maven wrapper has not yet been added, use an installed Maven distribution:

```bash
mvn spring-boot:run
```

The application configuration uses environment variables for database credentials. See `src/main/resources/application.yml`.

## Implementation status

- [ ] Inventory API and persistence
- [ ] Procurement and vendor receipt workflows
- [ ] Transactional order creation and inventory reservations
- [ ] Fulfillment and shipment tracking
- [ ] Idempotent vendor event processing
- [ ] Anomaly detection and operations dashboard
- [ ] Automated integration tests and CI

This checklist will be updated as each capability is implemented and tested.

## Author

**Aaditi Singhal**

- GitHub: [aaditisinghal](https://github.com/aaditisinghal)
- LinkedIn: [Aaditi Singhal](https://linkedin.com/in/aaditi-singhal/)
