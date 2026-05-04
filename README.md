# Appointment Service — Backend

> **Scenario A: The Unified Service Scheduler**  
> A RESTful Spring Boot backend that replaces manual vehicle service booking with
> real-time resource availability checking and persistent confirmed appointment records.

---

## Table of Contents

1. [Quick Start](#quick-start)
2. [Build & Run](#build--run)
3. [Testing](#testing)
4. [Java 21 Features](#java-21-features)
5. [API Reference](#api-reference)
6. [Seeded Reference Data](#seeded-reference-data)
7. [cURL Examples](#curl-examples)
8. [Configuration](#configuration)
9. [AI Collaboration Narrative](#ai-collaboration-narrative)

---

## Quick Start

**Prerequisites:** Java 21+, Maven 3.9+

```bash
# Clone / navigate to project
cd appointment-service

# Run the application (H2 in-memory database, auto-seeded)
./mvnw spring-boot:run          # Linux/macOS
mvnw.cmd spring-boot:run        # Windows

# Application starts on http://localhost:8080
```

Swagger UI: **http://localhost:8080/swagger-ui.html**  
H2 Console: **http://localhost:8080/h2-console** (JDBC URL: `jdbc:h2:mem:scheduler`, user: `sa`, no password)  
Health:     **http://localhost:8080/actuator/health**

---

## Build & Run

```bash
# Compile only
./mvnw compile

# Package (skip tests)
./mvnw package -DskipTests

# Run the packaged JAR
java -jar target/appointment-service-1.0.0.jar

# Run with a specific port
java -jar target/appointment-service-1.0.0.jar --server.port=9090
```

---

## Testing

```bash
# Run all tests (unit + integration + repository)
./mvnw test

# Run a specific test class
./mvnw test -Dtest=AppointmentServiceTest

# Generate Surefire report
./mvnw surefire-report:report
```

### Test Coverage Summary

| Suite | File | What it covers |
|-------|------|---------------|
| Unit | `AppointmentServiceTest` | Core booking logic (screen → lock → re-verify → save), re-verify guard catches bay/tech taken under lock, cancellation, availability check, all edge cases via Mockito |
| Repository | `ServiceBayRepositoryTest` | JPQL overlap query, cancelled appointment exclusion, adjacent window edge case |
| Repository | `TechnicianRepositoryTest` | Qualification filter, busy technician exclusion |
| Integration | `AppointmentControllerIT` | Full HTTP flow — GET service-types, GET dealerships, book, 409 no-availability, 400 validation, 404, cancel, **concurrent booking (two threads race for last slot — exactly one succeeds)** |
| Expiry | `AppointmentExpiryTest` | Stale appointment auto-expiry logic |
| Application | `ServiceSchedulerApplicationTests` | Context loads and seeds correctly |

---

## Java 21 Features

This codebase targets **Java 21 LTS** and applies modern language features throughout:

| Feature | Where |
|---------|-------|
| **Records** | All 5 DTOs — immutable, zero-boilerplate data carriers |
| **Sealed classes** | `SchedulerException` seals `ResourceNotFoundException`, `NoAvailabilityException`, `InvalidOperationException` |
| **Pattern-matching switch** | `GlobalExceptionHandler` — single handler dispatches all domain exceptions via `switch (ex) { case ResourceNotFoundException e → … }` |
| **Switch expression** | `cancelAppointment` status guard — compiler surfaces unhandled `AppointmentStatus` values |
| **`SequencedCollection.getFirst()`** | Selecting the first available bay / technician |
| **`Stream.toList()`** | All stream-to-list calls — returns an unmodifiable list |
| **`var`** | Service layer local variables — less noise, same type safety |
| **`String.formatted()`** | Exception messages — instance-method template interpolation |

---

## API Reference

The full interactive spec is available at **http://localhost:8080/swagger-ui.html** or as JSON at **http://localhost:8080/api-docs**.

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/appointments` | Book a new appointment |
| `GET` | `/api/appointments` | List appointments (filter: `?customerId=` or `?dealershipId=`) |
| `GET` | `/api/appointments/{id}` | Get appointment by ID |
| `DELETE` | `/api/appointments/{id}/cancel` | Cancel an appointment |
| `GET` | `/api/dealerships` | List all dealerships |
| `GET` | `/api/dealerships/{id}` | Get dealership by ID |
| `GET` | `/api/dealerships/{id}/availability` | Check availability (`?serviceTypeId=&desiredStart=`) |
| `GET` | `/api/service-types` | List all service types with durations |
| `GET` | `/actuator/health` | Application health |
| `GET` | `/actuator/metrics` | Micrometer metrics |

---

## Seeded Reference Data

The application auto-seeds on startup via `DataSeeder`.

### Service Types

| ID | Name | Duration |
|----|------|----------|
| 1 | Oil Change | 30 min |
| 2 | Tyre Rotation | 45 min |
| 3 | Brake Service | 90 min |
| 4 | Full Service | 180 min |

### Dealerships

| ID | Name | Location | Bays | Technicians |
|----|------|----------|------|-------------|
| 1 | Downtown AutoCare | 123 Main Street, Central City | A1, A2, A3 | Alice Chen, Bob Martinez, Carol Singh |
| 2 | Northside Motors | 456 North Road, Northgate | B1, B2 | Dave Johnson, Eve Williams |

### Customers & Vehicles

| Customer ID | Name | Vehicle ID | Plate |
|-------------|------|-----------|-------|
| 1 | John Smith | 1 | ABC-1234 (2021 Toyota Camry) |
| 1 | John Smith | 2 | DEF-5678 (2019 Honda Civic) |
| 2 | Jane Doe | 3 | GHI-9012 (2022 Ford Mustang) |
| 3 | Carlos Ruiz | 4 | JKL-3456 (2020 BMW 3 Series) |

---

## cURL Examples

> Replace `2026-05-10T10:00:00` with any future date/time in your local timezone.

### 1. Check availability before booking

```bash
curl -s "http://localhost:8080/api/dealerships/1/availability?serviceTypeId=1&desiredStart=2026-05-10T10:00:00" | jq
```

### 2. Book an appointment

```bash
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": 1,
    "vehicleId": 1,
    "serviceTypeId": 1,
    "dealershipId": 1,
    "desiredStartTime": "2026-05-10T10:00:00"
  }' | jq
```

**Expected response (201 Created):**
```json
{
  "id": 1,
  "customerId": 1,
  "customerName": "John Smith",
  "vehicleId": 1,
  "vehicleLicensePlate": "ABC-1234",
  "vehicleDescription": "2021 Toyota Camry",
  "serviceTypeId": 1,
  "serviceTypeName": "Oil Change",
  "dealershipId": 1,
  "dealershipName": "Downtown AutoCare",
  "serviceBayId": 1,
  "serviceBayNumber": "A1",
  "technicianId": 1,
  "technicianName": "Alice Chen",
  "scheduledStart": "2026-05-10T10:00:00",
  "scheduledEnd": "2026-05-10T10:30:00",
  "status": "CONFIRMED"
}
```

### 3. Retrieve appointment

```bash
curl -s http://localhost:8080/api/appointments/1 | jq
```

### 4. List all appointments for a customer

```bash
curl -s "http://localhost:8080/api/appointments?customerId=1" | jq
```

### 5. Cancel an appointment

```bash
curl -s -X DELETE http://localhost:8080/api/appointments/1/cancel | jq
```

### 6. Attempt to book when no availability (409 response)

Only Alice and Bob qualify for Oil Change at dealership 1. After 2 bookings all qualified technicians are occupied and the 3rd request returns a 409:

```bash
# Booking 1 — Alice assigned
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"vehicleId":1,"serviceTypeId":1,"dealershipId":1,"desiredStartTime":"2026-05-10T10:00:00"}' | jq .status

# Booking 2 — Bob assigned
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId":2,"vehicleId":3,"serviceTypeId":1,"dealershipId":1,"desiredStartTime":"2026-05-10T10:00:00"}' | jq .status

# Booking 3 — no qualified technician left → 409 Conflict
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId":3,"vehicleId":4,"serviceTypeId":1,"dealershipId":1,"desiredStartTime":"2026-05-10T10:00:00"}' | jq
```

**Expected 409 response:**
```json
{
  "type": "/errors/no-availability",
  "status": 409,
  "detail": "No qualified technicians available at Downtown AutoCare for service 'Oil Change' at the requested time slot ...",
  "timestamp": "2026-04-28T..."
}
```

### 7. Validation error (400 response)

```bash
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{}' | jq
```

---

## Configuration

| Property | Default | Description |
|----------|---------|-------------|
| `spring.datasource.url` | `jdbc:h2:mem:scheduler` | H2 in-memory database |
| `spring.jpa.hibernate.ddl-auto` | `create-drop` | Schema management |
| `spring.h2.console.enabled` | `true` | H2 web console |
| `logging.level.com.ntn.scheduler` | `DEBUG` | Application log level |
| `management.endpoints.web.exposure.include` | `health,info,metrics,loggers` | Actuator endpoints |

To switch to an external PostgreSQL database, override these properties:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/scheduler
spring.datasource.username=postgres
spring.datasource.password=secret
spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
spring.jpa.hibernate.ddl-auto=validate
```

---

## AI Collaboration Narrative

### High-Level Strategy

GitHub Copilot was used as a **senior pair programmer** throughout this project. Rather than asking it to generate entire files in one shot, I directed it with precise, layered prompts that matched the architecture I had already designed:

1. **Problem decomposition first** — I broke the system into distinct layers (entities → repositories → service → controller → tests) and fed each layer as a separate, focused prompt. This kept the AI's context tight and the outputs verifiable.

2. **Constraint-driven prompting** — Each prompt included explicit constraints: "use `@Transactional` with optimistic locking via `@Version`", "JPQL overlap check using `scheduledStart < :end AND scheduledEnd > :start`", "return `ProblemDetail` from the exception handler". This prevented the AI from defaulting to low-quality boilerplate.

3. **Test-first verification** — For every service method the AI generated, I simultaneously prompted it to write the Mockito unit test. Discrepancies between the implementation and the test surfaced bugs immediately (e.g. the vehicle-ownership check initially threw the wrong exception type).

### Verification & Refinement Process

- **Compile first** — every generated file was compiled before moving to the next. Compilation errors in the entity layer (e.g. incorrect `@Builder.Default` on bidirectional collections) were caught and corrected before they could cascade.
- **Query correctness** — The JPQL overlap queries in `ServiceBayRepository` and `TechnicianRepository` were verified with dedicated `@DataJpaTest` repository tests covering boundary conditions (adjacent slots, cancelled appointments, qualification filters).
- **Integration smoke test** — `AppointmentControllerIT` runs the full Spring context against H2 and covers the happy path, the 409 no-availability conflict, 400 validation errors, and the cancellation flow.
- **Manual API testing** — The seeded data was designed to make cURL walkthroughs deterministic and runnable without any setup beyond `mvnw spring-boot:run`.

### Ensuring Final Quality

The AI generated first drafts; I **owned every line** by:
- Reading and understanding each class before accepting it
- Correcting entity relationship issues (e.g. `@ManyToMany` owner/inverse side placement)
- Strengthening the booking flow to use a **4-step pessimistic-lock pattern**: pre-filter read → `PESSIMISTIC_WRITE` lock on chosen `ServiceBay` and `Technician` rows → re-verify availability under the lock → safe INSERT. This closes the TOCTOU (check-then-act) race that `@Version` alone cannot protect against for concurrent INSERTs.
- Keeping **`@Version` optimistic locking** on `Appointment` as a complementary layer that guards concurrent **updates** to existing rows (e.g., two threads cancelling the same appointment simultaneously)
- Adding `@Transactional(timeout = 5)` on `bookAppointment()` to prevent indefinite lock-wait under contention
- Ensuring error messages are actionable (they include dealership name, service name, and the time window)

The AI accelerated delivery by roughly 3× on boilerplate-heavy code (entities, repositories, controller scaffolding), while human judgement was applied to the architectural decisions, data model design, and test boundary selection.


