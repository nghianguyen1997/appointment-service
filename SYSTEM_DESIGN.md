# System Design Document — Unified Service Scheduler

## Scenario A: Appointment Scheduler Backend

---

## 1. Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────────────┐
│                          CLIENT LAYER (stubbed)                         │
│         cURL / Postman / Swagger UI / Future Web / Mobile App           │
└─────────────────────────┬───────────────────────────────────────────────┘
                          │  HTTP/REST (JSON)
                          ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                     SPRING BOOT APPLICATION (Port 8080)                 │
│                                                                         │
│  ┌──────────────────────────────────────────────────────────────────┐   │
│  │                     REST Controller Layer                        │   │
│  │  AppointmentController  DealershipController  ServiceTypeCtrl    │   │
│  └────────────────────────────┬─────────────────────────────────────┘   │
│                               │ @Valid DTOs                             │
│  ┌────────────────────────────▼─────────────────────────────────────┐   │
│  │  GlobalExceptionHandler (@RestControllerAdvice, RFC 9457)        │   │
│  └────────────────────────────┬─────────────────────────────────────┘   │
│                               │                                         │
│  ┌────────────────────────────▼─────────────────────────────────────┐   │
│  │                      Service Layer                               │   │
│  │  AppointmentServiceImpl                                          │   │
│  │  • Vehicle ownership validation                                  │   │
│  │  • Time window calculation (start + serviceDurationMinutes)      │   │
│  │  • Real-time ServiceBay availability query                       │   │
│  │  • Real-time Technician availability + qualification query       │   │
│  │  • 4-step double-booking guard:                                  │   │
│  │    1. Pre-filter read (no lock) · 2. PESSIMISTIC_WRITE lock      │   │
│  │    3. Re-verify under lock     · 4. @Transactional INSERT        │   │
│  │  • @Version on Appointment guards concurrent UPDATES (cancel)    │   │
│  └────────────────────────────┬─────────────────────────────────────┘   │
│          ▲   AOP Logging      │  Spring Data JPA                        │
│  ┌───────┴────────────────────▼─────────────────────────────────────┐   │
│  │                    Repository Layer                              │   │
│  │  AppointmentRepository  ServiceBayRepository  TechnicianRepo     │   │
│  │  CustomerRepository     VehicleRepository     DealershipRepo     │   │
│  │  ServiceTypeRepository                                           │   │
│  └────────────────────────────┬─────────────────────────────────────┘   │
│                               │  Hibernate ORM                          │
│  ┌────────────────────────────▼─────────────────────────────────────┐   │
│  │          Persistence Layer (H2 / PostgreSQL)                     │   │
│  │  customers  vehicles  dealerships  service_types  service_bays   │   │
│  │  technicians  technician_service_types  appointments             │   │
│  └──────────────────────────────────────────────────────────────────┘   │
│                                                                         │
│  ┌─────────────────────────────────────────────────────────────────┐    │
│  │  Observability                                                  │    │
│  │  Spring Boot Actuator  ·  Micrometer Metrics  ·  Logback SLF4J  │    │
│  │  AOP ServiceLoggingAspect  ·  SpringDoc OpenAPI 3               │    │
│  └─────────────────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Component Descriptions

### REST Controller Layer

Three controllers expose the HTTP surface:

| Controller | Responsibility |
|------------|----------------|
| `AppointmentController` | `/api/appointments` — book, retrieve, list, cancel appointments |
| `DealershipController` | `/api/dealerships` — list dealerships; `/api/dealerships/{id}/availability` — check real-time slot availability |
| `ServiceTypeController` | `/api/service-types` — read-only reference data for service offerings |

All controllers are thin — they validate the incoming request (Bean Validation `@Valid`) and delegate entirely to the service layer.

### GlobalExceptionHandler

A `@RestControllerAdvice` catches domain exceptions and maps them to RFC 9457 `ProblemDetail` responses with structured `timestamp` and `fieldErrors` properties. This ensures a uniform error contract across all endpoints.

### Service Layer — `AppointmentServiceImpl`

The core of the application. Orchestrates the booking saga:

1. Load and validate all referenced entities (customer, vehicle, service type, dealership)
2. Assert vehicle ownership
3. Compute the time window: `[desiredStart, desiredStart + durationMinutes + bufferMinutes)`
4. **Pre-filter read** — query available `ServiceBay` and `Technician` entities via JPQL overlap (no lock; fast early exit)
5. **Pessimistic lock** — `SELECT … FOR UPDATE` on the chosen bay and technician rows (`@Lock(PESSIMISTIC_WRITE)`)
6. **Re-verify under lock** — repeat `isBayOccupied` / `isTechnicianBusy` checks while the rows are locked; a competing transaction that committed between steps 4 and 5 is detected here
7. **Atomic INSERT** — `@Transactional` persist of the `Appointment`

An `@Version` field on `Appointment` additionally guards concurrent **updates** to existing rows (e.g., two threads cancelling the same appointment).

### Repository Layer

Extends `JpaRepository` with custom JPQL queries:

- `ServiceBayRepository.findAvailableBays(dealershipId, start, end)` — returns bays with no `CONFIRMED` overlap
- `TechnicianRepository.findAvailableTechnicians(dealershipId, serviceTypeId, start, end)` — returns qualified techs with no `CONFIRMED` overlap
- `AppointmentRepository.isBayOccupied` / `isTechnicianBusy` — point-in-time checks used in tests

The overlap predicate `a.scheduledStart < :end AND a.scheduledEnd > :start` correctly handles all overlap cases including containment and edge-adjacency.

### Persistence Layer

Nine tables managed by Hibernate with `create-drop` for development (switch to `validate` with an applied migration in production):

```
customers ──< vehicles
dealerships ──< service_bays
dealerships ──< technicians
technicians >──< service_types  (via technician_service_types)
appointments >── customer, vehicle, service_type, dealership, service_bay, technician
```

### Observability Components

| Component | Purpose |
|-----------|---------|
| Spring Boot Actuator | `/actuator/health`, `/actuator/metrics`, `/actuator/loggers` |
| Micrometer (built into Actuator) | JVM metrics, HTTP request latency, custom counters |
| `ServiceLoggingAspect` (AOP) | DEBUG-level entry/exit + elapsed time for every service method |
| Logback via SLF4J | Structured console log with timestamp/thread/level/logger pattern |
| SpringDoc OpenAPI 3 | Live API documentation at `/swagger-ui.html` and machine-readable spec at `/api-docs` |

---

## 3. Data Flow

### Booking Flow

```
Client  ──POST /api/appointments──►  AppointmentController
                                           │ @Valid AppointmentRequest
                                           ▼
                                    AppointmentServiceImpl  (@Transactional timeout=5s)
                                      ├─ load Customer           ◄─ CustomerRepository
                                      ├─ load Vehicle + ownership check  ◄─ VehicleRepository
                                      ├─ load ServiceType         ◄─ ServiceTypeRepository
                                      ├─ load Dealership          ◄─ DealershipRepository
                                      ├─ compute [start, effectiveEnd]
                                      │
                                      ├─ STEP 1 ── findAvailableBays()    ◄─ ServiceBayRepository (JPQL, no lock)
                                      │              └─ empty? → NoAvailabilityException → 409
                                      ├─ STEP 1 ── findAvailableTechnicians() ◄─ TechnicianRepository (JPQL, no lock)
                                      │              └─ empty? → NoAvailabilityException → 409
                                      │
                                      ├─ STEP 2 ── lockById(bayId)      ◄─ SELECT … FOR UPDATE (blocks competitors)
                                      ├─ STEP 2 ── lockById(techId)     ◄─ SELECT … FOR UPDATE (blocks competitors)
                                      │
                                      ├─ STEP 3 ── isBayOccupied()        ◄─ AppointmentRepository (re-verify under lock)
                                      │              └─ occupied? → NoAvailabilityException → 409
                                      ├─ STEP 3 ── isTechnicianBusy()     ◄─ AppointmentRepository (re-verify under lock)
                                      │              └─ busy?     → NoAvailabilityException → 409
                                      │
                                      ├─ STEP 4 ── appointmentRepository.save() ─► H2/PostgreSQL (safe INSERT)
                                      └─ toResponse(saved)  ──────► Client (201 Created)
```

### Availability Check Flow

```
Client  ──GET /api/dealerships/{id}/availability?serviceTypeId=&desiredStart=──►
                                    DealershipController
                                           │
                                           ▼
                                    AppointmentServiceImpl.checkAvailability()
                                      ├─ findAvailableBays()      ◄─ ServiceBayRepository
                                      ├─ findAvailableTechnicians() ◄─ TechnicianRepository
                                      └─ AvailabilityResponse { available, bayCount, techCount, names }
                                                              ──────► Client (200 OK)
```

---

## 4. Technology Choices

| Technology | Version | Justification |
|------------|---------|---------------|
| **Java 21** | LTS | Long-term support release with all modern language features actively used in this codebase: **records** (immutable DTOs), **sealed classes** (exception hierarchy), **pattern-matching switch** (exception handler), **`SequencedCollection.getFirst()`** (availability selection), **`Stream.toList()`**, and **`var`** type inference throughout |
| **Spring Boot 4** | 4.0.6 | Industry-standard opinionated framework; built-in auto-configuration, Actuator, validation |
| **Spring Data JPA + Hibernate** | (via Boot) | Type-safe JPQL, first-class `@Transactional`, avoids raw SQL for portability across H2 and PostgreSQL |
| **H2 (in-memory)** | 2.4.240 | Zero-config dev/test database; no Docker dependency for local runs |
| **PostgreSQL** (prod target) | 16+ | Production-grade RDBMS; fully supported by Hibernate; ACID guarantees for booking integrity |
| **Lombok** | (via Boot) | Eliminates boilerplate in JPA entity classes (`@Builder`, `@Data`, `@Slf4j`); DTOs use native Java records instead |
| **SpringDoc OpenAPI 3** | 2.8.8 | Generates interactive Swagger UI automatically from annotations; serves as frontend mock contract |
| **Spring Boot Actuator + Micrometer** | (via Boot) | Production-ready health checks and metrics with zero extra code; plugs into Prometheus/Grafana |
| **AspectJ Weaver** | (via Boot BOM) | Cross-cutting service-level logging without polluting business logic |
| **Bean Validation (Jakarta)** | (via Boot) | Declarative `@NotNull`, `@Future`, `@Email` constraints on record DTOs; integrated with Spring MVC |
| **JUnit 5 + Mockito + MockMvc** | (via Boot test) | Standard Java testing stack; `@SpringBootTest(NONE)` for repository layer, full `@SpringBootTest` for integration |

---

## 5. Java 21 Language Features Used

| Feature | Where used | Benefit |
|---------|-----------|---------|
| **Records** | All 5 DTOs (`AppointmentRequest`, `AppointmentResponse`, `AvailabilityResponse`, `DealershipResponse`, `ServiceTypeResponse`) | Immutable, concise data carriers — no boilerplate getters, equals, hashCode, or toString; zero Lombok on DTOs |
| **Sealed classes** | `SchedulerException` hierarchy (`ResourceNotFoundException`, `NoAvailabilityException`, `InvalidOperationException`) | Compiler-verified exhaustive handling; no unknown subtype can sneak into the exception handler |
| **Pattern-matching switch** | `GlobalExceptionHandler.handleSchedulerException()` | Single `@ExceptionHandler` dispatches to correct HTTP status/type via a `switch (ex) { case ResourceNotFoundException e → … }` expression — the compiler ensures all permitted subtypes are covered |
| **Switch expression** | `AppointmentServiceImpl.cancelAppointment()` | Status guard expressed as a switch expression; adding a new `AppointmentStatus` causes a compile warning until the case is handled |
| **`SequencedCollection.getFirst()`** | Selecting the first available bay / technician | Replaces `list.get(0)` with the semantically clear, null-safe `list.getFirst()` introduced in Java 21 |
| **`Stream.toList()`** | All stream-to-list collections in service and controllers | Shorter than `.collect(Collectors.toList())`; returns an unmodifiable list, making intent clear |
| **`var` type inference** | All local variables throughout the service layer | Removes clutter while keeping types fully inferred by the compiler |
| **`String.formatted()`** | Exception messages in `ResourceNotFoundException` and `AppointmentServiceImpl` | Instance-method style template interpolation; preferred over `String.format()` in Java 21 |

---

## 6. Observability Strategy

### Logging

- **Framework:** SLF4J + Logback (included via Spring Boot)
- **Format:** `%d{yyyy-MM-dd HH:mm:ss} [%thread] %-5level %logger{36} - %msg%n`
- **Levels:** `DEBUG` for `com.ntn.scheduler.*` (service entry/exit via AOP), `INFO` for Spring Web, `WARN`/`ERROR` for exceptions
- **AOP aspect (`ServiceLoggingAspect`):** Wraps every `service.*` method, logs method name + elapsed time on entry and exit; logs at `WARN` if an exception is thrown

### Metrics

Spring Boot Actuator exposes Micrometer metrics at `/actuator/metrics`, including:

| Metric | Description |
|--------|-------------|
| `http.server.requests` | Request count, latency, status codes per endpoint |
| `jvm.memory.used` | JVM heap/non-heap usage |
| `hikaricp.connections.*` | Connection pool utilisation |
| `process.uptime` | Application uptime |

In production, these metrics are scraped by **Prometheus** and visualised in **Grafana** with dashboards for booking rate, error rate, and p99 latency.

### Health Checks

`/actuator/health` returns detailed health including:
- `db` — datasource connectivity
- `diskSpace` — available disk
- `ping` — liveness probe

Kubernetes `livenessProbe` and `readinessProbe` map to `/actuator/health/liveness` and `/actuator/health/readiness` respectively.

### Tracing (Future)

Add `spring-boot-starter-actuator` + `micrometer-tracing-bridge-otel` + an OpenTelemetry exporter to propagate W3C trace context across service calls to a Jaeger or Zipkin backend. Each booking transaction would carry a `traceId` through logs, enabling end-to-end distributed tracing.

---

## 7. Scalability, Performance & Reliability Considerations

### Scalability

- **Stateless API** — No session state; all instances are equivalent. Horizontal scaling behind a load balancer is straightforward.
- **Connection pooling** — HikariCP (Spring Boot default) manages database connections efficiently.
- **Read replicas** — Read-heavy queries (`listAppointments`, `checkAvailability`) can be routed to a PostgreSQL read replica by annotating services with `@Transactional(readOnly = true)`.

### Concurrency & Double-Booking Prevention

`bookAppointment()` uses a **4-step pessimistic-lock pattern** to guarantee no double-booking:

| Step | What happens | Why |
|------|-------------|-----|
| **1 — Pre-filter read** | `findAvailableBays` / `findAvailableTechnicians` — unlocked JPQL | Fast early exit when no candidates exist; read-only callers (`checkAvailability`) are never blocked |
| **2 — Pessimistic lock** | `SELECT … FOR UPDATE` on chosen `ServiceBay` + `Technician` rows | Concurrent transactions trying to book the **same** resources will block here until this transaction commits or rolls back |
| **3 — Re-verify under lock** | `isBayOccupied` / `isTechnicianBusy` — authoritative check | Detects any booking that was committed between step 1 and step 2 (the classic TOCTOU gap) |
| **4 — INSERT** | `appointmentRepository.save(appointment)` | Safe: no other transaction can hold the same row lock simultaneously |

`@Transactional(timeout = 5)` on `bookAppointment()` prevents indefinite lock-wait under high contention.

**`@Version` on `Appointment`** (optimistic locking) guards a different scenario: two threads concurrently **updating** the same existing appointment row (e.g., both calling `cancelAppointment(id)`). The second write gets an `OptimisticLockException` → surfaced as a 409 response.

### Performance

- JPA indexes declared on `appointments(service_bay_id, scheduled_start, scheduled_end)` and `appointments(technician_id, scheduled_start, scheduled_end)` ensure the overlap queries execute in O(log n) rather than full table scans.
- `FetchType.LAZY` on all `@ManyToOne` relationships prevents N+1 queries; the service layer loads only what it needs.

### Reliability

- `GlobalExceptionHandler` ensures no uncaught exception leaks a 500 with a stack trace to the client.
- Transactional rollback on any unchecked exception preserves data consistency if the insert fails mid-operation.

### Buffer Time (Overrun Protection)

Real-world services routinely exceed their estimated duration, and bays need cleanup time between jobs. Each `ServiceType` carries a `bufferMinutes` field that reserves extra time after the service completes.

**Two timestamps on every `Appointment`:**

| Field | Formula | Used for |
|-------|---------|---------|
| `scheduledEnd` | `start + durationMinutes` | Customer-visible completion time |
| `effectiveEnd` | `scheduledEnd + bufferMinutes` | Resource blocking — bay and technician unavailable until this time |

All availability overlap queries use `effectiveEnd` so buffer is automatically enforced:
```sql
a.scheduledStart < :requestEnd AND a.effectiveEnd > :requestStart
```

Example — Oil Change at 10:00 (30 min service + 10 min buffer):
- Customer sees: `10:00 → 10:30`
- Bay blocked until: `10:40` — next booking cannot start before 10:40

Seeded buffer values:

| Service Type | Duration | Buffer | Effective Block |
|---|---|---|---|
| Oil Change | 30 min | 10 min | 40 min |
| Tyre Rotation | 45 min | 10 min | 55 min |
| Brake Service | 90 min | 15 min | 105 min |
| Full Service | 180 min | 30 min | 210 min |

---

## 8. AI Collaboration in the Design Phase

GitHub Copilot was used actively throughout the design phase, not just the implementation phase.

### Architecture

I described the scenario requirements in natural language to Copilot and asked it to suggest entity relationships. It proposed the `Technician ↔ ServiceType` many-to-many qualification model and the separate `ServiceBay` entity — both of which were adopted after evaluation. The `@Version` optimistic lock addition was prompted by asking "what are the double-booking risks in this design and how should they be mitigated?"

### Query Design

The JPQL interval overlap predicate `scheduledStart < :end AND scheduledEnd > :start` was derived by asking Copilot to "write a JPQL query to find appointments that overlap a given time window and explain why this predicate is correct". It explained all overlap cases (a contains b, b contains a, a starts in b, b starts in a) which gave me confidence in adopting it.

### Technology Selection Justifications

Copilot was used as a sounding board: "Compare Spring Data JPA with jOOQ for this use case" and "Should I use optimistic or pessimistic locking for an appointment booking system with moderate traffic?" — the responses informed the decisions documented in Section 4.

### Verification

All AI-generated design decisions were verified by:
- Cross-referencing with official Spring documentation
- Writing tests that explicitly validate the design assumption (e.g., the repository tests for the overlap query)
- Manually reasoning about edge cases (adjacent time slots, same customer double-booking, cancelled slot freeing up)


