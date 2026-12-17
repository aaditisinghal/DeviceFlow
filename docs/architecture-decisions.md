# Architecture decisions

This document records the reasoning behind the main implementation choices in DeviceFlow.

## ADR-001: Start with a modular monolith

**Decision:** Keep inventory, procurement, customer orders, and fulfillment in one Spring Boot application, separated into focused packages.

**Context:** These workflows share transactional data and must update inventory consistently. Splitting them into networked services would introduce distributed transaction and deployment complexity before the domain boundaries have been proven.

**Consequences:**
- A workflow can update its order aggregate, inventory rows, and movement history in one PostgreSQL transaction.
- Modules remain independently understandable at the package and service level.
- The application is deployed and scaled as one unit. Service extraction can be reconsidered if independent scaling or ownership becomes necessary.

## ADR-002: Make PostgreSQL the source of truth for stock

**Decision:** Protect stock mutations with database transactions and pessimistic row locks.

**Context:** Inventory availability is derived as `on_hand - reserved`. Concurrent orders must not reserve the same available units, and a multi-line order or shipment must not partially apply.

**Implementation:**
- Lock inventory rows before reserve, release, or ship operations.
- For first receipts, insert the SKU/warehouse key with PostgreSQL `ON CONFLICT DO NOTHING`, then lock and update the single row. This avoids the race where two first receipts both observe a missing row.
- Process multi-line inventory changes in deterministic SKU then warehouse order to reduce deadlock risk.
- Keep order state, stock quantities, and movement audit writes inside the same transaction.
- Database constraints validate that each audit movement's quantity matches its before/after stock delta and that reserved quantities never exceed on-hand quantities in either snapshot.

**Consequences:** PostgreSQL provides the serialization point for stock changes and rejects malformed movement audit rows. The trade-off is row-lock contention for hot SKUs; metrics and load testing should guide any future move to finer-grained allocation strategies.

## ADR-003: Enforce idempotency with durable database keys

**Decision:** Give vendor receipt events and shipments stable business identifiers, and enforce uniqueness in PostgreSQL.

**Context:** External systems and operators may retry requests after timeouts. A retry must not add stock or consume reserved stock a second time.

**Implementation:**
- Vendor receipt event IDs are unique. The purchase-order row is locked and the event is rechecked after acquiring the lock; a matching replay returns the prior result, while payload reuse with different data is rejected.
- Shipment numbers and customer-order IDs are unique in the shipment table. The customer-order row is locked and the shipment number is rechecked before stock is consumed.
- Unique constraints remain the final guard if requests race across different aggregates.

**Consequences:** Retries of the same operation are safe and durable across process restarts. Callers must reuse the original event or shipment identifier when retrying.

## ADR-004: Bound list queries and avoid collection-fetch pagination

**Decision:** Expose zero-based page APIs with a maximum page size of 100 and stable sorting.

**Context:** Inventory, alerts, movements, and order history grow over time. Returning every row from every endpoint makes response size and database work unbounded.

**Implementation:**
- Inventory, stock alerts, movement history, customer orders, and purchase orders have paginated endpoints.
- Stock alerts are filtered in PostgreSQL using `on_hand - reserved <= threshold` before pagination.
- Customer and purchase order endpoints page parent IDs first, then fetch the page's lines separately. This avoids Hibernate's in-memory pagination behavior for collection fetch joins.
- Composite indexes on `(created_at DESC, id DESC)` support stable customer-order and purchase-order page traversal.
- The operations dashboard requests pages in batches of at most five concurrent page requests. Legacy unpaged endpoints remain for compatibility.

**Consequences:** Each API response is bounded and sorting is deterministic. The dashboard currently assembles all pages for its overview metrics and lists; a future very-large-data UI can move to user-driven page navigation or cursor-based pagination.

## ADR-005: Make operational behavior observable

**Decision:** Use Actuator health probes, Prometheus metrics, a provisioned Grafana dashboard, and request correlation IDs.

**Implementation:**
- Readiness and liveness endpoints support container orchestration health checks.
- Micrometer exposes Prometheus metrics for operational visibility.
- Prometheus and Grafana run in the local Compose stack with provisioned configuration.
- Every API response includes `X-Request-ID`. A safe incoming value is preserved; otherwise a UUID is generated. The ID is placed in the logging MDC and included in log lines.

**Consequences:** Operators can correlate a client-visible request ID with application logs and monitor basic service health and inventory metrics. Distributed tracing and centralized log aggregation are not currently configured.

## ADR-006: Authenticate API access with OIDC and enforce operational roles

**Status:** Accepted and implemented. End-to-end browser verification against a running Keycloak instance remains pending.

**Context:** DeviceFlow requires verifiable identity for operational read and write endpoints, and authorization must be enforced by the API rather than by hiding controls in the browser.

**Decision:**

- Use an external OpenID Connect identity provider. The React single-page application uses Authorization Code with PKCE; the API is an OAuth 2.0 resource server and validates signed access-token JWTs.
- Configure the API with an explicit issuer and expected audience. Validate signature, issuer, audience, and token time claims. Missing or invalid production identity-provider configuration must fail closed; do not silently fall back to permit-all or a shared static password.
- Keep access tokens in browser memory rather than local storage. The frontend may improve the user experience by hiding actions the current role cannot use, but backend authorization is authoritative.
- Map only trusted provider role claims to Spring authorities. For the local Keycloak development realm, roles are represented by `realm_access.roles`; role mapping is explicit and tested.
- Use three operational roles:
  - `ROLE_VIEWER`: read inventory, alerts, movement history, purchase orders, customer orders, and shipment details.
  - `ROLE_OPERATOR`: all viewer access plus stock receipts/reservations, purchase-order creation/acknowledgement/receiving, customer-order creation/cancellation, and shipment creation.
  - `ROLE_ADMIN`: all operator access plus future administrative endpoints. No privileged admin-only business endpoint is implied until one exists.
- Keep actuator health probes and API documentation intentionally public; restrict Prometheus metrics to a dedicated scrape-only `ROLE_METRICS` account using HTTP Basic authentication, rather than treating all actuator endpoints as public.
- Configure CORS with explicit dashboard origins. Do not use wildcard origins with credentials.
- Supply `PROMETHEUS_USERNAME` and `PROMETHEUS_PASSWORD` through environment-specific configuration. The monitoring account receives no operational API roles, and the API fails startup if its password is missing while security is enabled.
- Provide a disposable local identity-provider setup for development. Local demo users and credentials must be clearly marked as local-only and must never be production defaults.

**Consequences:**

- Authentication and role checks live at the API boundary and cannot be bypassed by directly calling REST endpoints.
- The identity provider owns passwords, MFA, account lifecycle, and token signing keys; DeviceFlow does not store user passwords or embed client secrets in the SPA.
- Local startup gains an identity-provider dependency. Tests must use isolated test identities/tokens and separately verify 401, 403, and authorized behavior.
- Deployment configuration must supply issuer, audience, and allowed frontend origins through environment-specific configuration or a secret/configuration manager.
- Provider-specific role claim mapping is isolated so another OIDC provider can be adopted without changing domain services.
