# Payments API

REST API for recording and retrieving credit payments. It uses Java 17, Spring Boot 4.1.0, PostgreSQL 17.10, layered architecture, API-key authentication, and Docker Compose.

## Run with Docker

Requirements: Docker Engine with Docker Compose v2.

1. Create the local environment file:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Replace both `replace-with-...` placeholders in `.env`. Never commit this file.
3. Build and start the API and PostgreSQL:

   ```powershell
   docker compose up --build --wait
   ```

4. Open `http://localhost:8080/health`; the exact response is `OK`.

For subsequent starts, use `docker compose up`. Stop and remove containers with `docker compose down`; add `-v` only when the local database data may be deleted.

## Architecture

Payment requests follow one direction: `controller -> service -> repository -> PostgreSQL`. DTO mapping is isolated from transport, business, and persistence responsibilities.

```text
src/main/java/com/koa/payments
|-- health/HealthController.java
|-- payment
|   |-- controller/PaymentController.java
|   |-- dto/{CreatePaymentRequest,PaymentResponse}.java
|   |-- entity/PaymentEntity.java
|   |-- exception/{DuplicatePaymentException,PaymentsNotFoundException}.java
|   |-- mapper/PaymentMapper.java
|   |-- repository/PaymentRepository.java
|   `-- service/PaymentService.java
|-- security/{ApiKeyFilter,SecurityConfig}.java
|-- shared/exception/GlobalExceptionHandler.java
`-- PaymentsApiApplication.java
```

The production schema has a single source of truth at [`src/main/resources/schema.sql`](src/main/resources/schema.sql). Spring initializes it and Hibernate validates the entity mapping at startup.

## Endpoints

Only `GET /health` is public. Every other request requires the `X-API-KEY` header.

| Method | Path | Result |
|---|---|---|
| `GET` | `/health` | `200 OK` with plain-text `OK` |
| `POST` | `/payments` | `201 Created`, `400 Bad Request`, or `409 Conflict` |
| `GET` | `/payments/{numeroCredito}` | `200 OK` or `404 Not Found`; newest payments appear first |

### Create a payment

```powershell
curl.exe -i -X POST http://localhost:8080/payments `
  -H "Content-Type: application/json" `
  -H "X-API-KEY: <your-api-key>" `
  -d '{"numeroCredito":"12345","valor":250000,"fecha":"2026-02-18"}'
```

The first request returns `201`. Repeating the same `numeroCredito`, `fecha`, and `valor` returns `409 Conflict`. `valor` must be greater than zero and fit PostgreSQL `NUMERIC(19,2)`: at most 17 integer digits and 2 fractional digits. Unsupported values return `400`; the API never rounds them silently.

### List payments for a credit

```powershell
curl.exe -i http://localhost:8080/payments/12345 `
  -H "X-API-KEY: <your-api-key>"
```

The response is ordered by `fecha` descending, with `id` descending as a deterministic tie-breaker. An unknown credit returns `404`; a missing or incorrect API key returns `401`.

## Configuration

No secret is hardcoded or included in the image. Docker Compose requires every variable and fails during configuration when one is missing.

| Variable | Purpose |
|---|---|
| `DB_NAME` | PostgreSQL database created by Docker Compose |
| `DB_USERNAME` | PostgreSQL application user |
| `DB_PASSWORD` | PostgreSQL password |
| `API_KEY` | Expected value of the `X-API-KEY` header |
| `DB_URL` | JDBC URL; Docker Compose supplies it to the application |

For direct local execution, export `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `API_KEY`, then run `./mvnw spring-boot:run` or `.\mvnw.cmd spring-boot:run` on Windows.

## Tests

The test suite uses PostgreSQL 17.10 through Testcontainers, so Docker must be running.

```powershell
.\mvnw.cmd clean test
```

Tests cover schema constraints, validation, database-enforced idempotency, duplicate conflict handling, ordering, error responses, health, API-key security, and the delivered reporting SQL.

## SQL and indexes

The required reporting statements are in [`sql/queries.sql`](sql/queries.sql):

- total paid, grouped by `numero_credito`;
- top five credits by total paid within an inclusive date range, with deterministic tie ordering.

The unique B-tree created by `uk_payments_credit_date_value (numero_credito, fecha, valor)` is the authoritative idempotency mechanism, including concurrent requests. Its leading `numero_credito` column also narrows credit-history lookups before date ordering. `idx_payments_fecha_credito (fecha, numero_credito) INCLUDE (valor)` leads with the date-range predicate and covers the grouping key and aggregate value, which can avoid table reads during range reports. No unused indexes are added.

## Error contract

Validation and application errors use Spring `ProblemDetail` responses. Invalid or malformed requests return `400`, duplicates return `409`, missing payment histories return `404`, and unexpected failures return a generic `500` with an `errorId`. Missing or invalid API keys return `401`. Unexpected errors are logged with controlled metadata without returning stack traces to clients.

The delivered Compose configuration suppresses handled Hibernate tuple details and configures PostgreSQL to retain generic constraint errors without logging tuple details or failed statements. This privacy setting applies only to this Compose deployment; external PostgreSQL environments need equivalent logging configuration.

## Production analysis

### 1. Intermittent HTTP 500 errors

1. Correlate the response `errorId` with application logs and the request time.
2. Check exception type, affected endpoint, deployment version, and request rate.
3. Inspect container restarts, memory/CPU pressure, thread pools, and connection-pool exhaustion.
4. Compare failures with PostgreSQL availability, timeouts, locks, and network latency.
5. Confirm environment variables and recent deployments without exposing secrets.
6. Reproduce with sanitized inputs, then add a regression test before releasing the fix.

### 2. Slow database responses

1. Measure pool wait time and database latency before increasing timeouts or resources.
2. Identify slow statements with `pg_stat_statements` and inspect `EXPLAIN (ANALYZE, BUFFERS)` safely.
3. Check blocking locks, long transactions, connection count, CPU, memory, disk I/O, and storage capacity.
4. Verify statistics and autovacuum health; run `ANALYZE` when evidence shows stale statistics.
5. Compare predicates and sort/group operations with existing indexes; add an index only for a proven access pattern.
6. Reduce oversized queries or transaction scope, load-test the change, and monitor regression metrics.

### 3. Financial-system metrics

1. Request rate, success rate, and latency percentiles by endpoint and status code.
2. Payment creation totals and monetary value, plus duplicate, validation, and 401 rates.
3. Reconciliation discrepancies, failed writes, and data-integrity constraint violations.
4. Database latency, errors, locks, deadlocks, connection-pool usage, and replication lag when applicable.
5. JVM heap, garbage collection, threads, CPU, container memory, restarts, and availability.
6. Alert on SLO burn rate and unusual payment volume or value without placing sensitive data in labels or logs.

## Use of AI tools

AI tools were used as a pair-programming aid for requirement analysis, implementation suggestions, test-case design, Docker configuration, SQL review, and documentation. Every generated change was inspected against the technical-test document and the repository architecture. Validation included automated tests against real PostgreSQL, independent code/security reviews, and an end-to-end Docker Compose run covering authentication, creation, idempotency, ordering, not-found behavior, and both reporting queries.
