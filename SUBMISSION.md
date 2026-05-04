# Submission Package — Scenario A: The Unified Service Scheduler

**Candidate submission for the KeyProject Challenge**  
**Date:** April 28, 2026  
**Scenario chosen:** Scenario A — Appointment Scheduler  
**Implementation layer chosen:** **Backend** (RESTful API + persistent database)

---

## Table of Contents

1. [Requirements Coverage Checklist](#1-requirements-coverage-checklist)
2. [Deliverables Index](#2-deliverables-index)
3. [Project Structure](#3-project-structure)
4. [How to Build, Run & Test](#4-how-to-build-run--test)
5. [Live API Walkthrough](#5-live-api-walkthrough)
6. [Frontend Mock Contract (OpenAPI)](#6-frontend-mock-contract-openapi)
7. [Design Decisions Summary](#7-design-decisions-summary)
8. [Video Presentation Guide](#8-video-presentation-guide)
9. [AI Collaboration Narrative](#9-ai-collaboration-narrative)

---

## 1. Requirements Coverage Checklist

### Core Scenario Requirements

| # | Requirement | Status | Where implemented |
|---|-------------|--------|-------------------|
| 1 | **Resource Constrained Booking** — User requests appointment for a specific vehicle, service type, and dealership at a desired time | ✅ Implemented | `POST /api/appointments` → `AppointmentServiceImpl.bookAppointment()` |
| 2 | **Real-Time Availability Check** — Before confirming, check for availability of both a ServiceBay AND a qualified Technician for the full service duration | ✅ Implemented | `ServiceBayRepository.findAvailableBays()` + `TechnicianRepository.findAvailableTechnicians()` JPQL overlap queries |
| 3 | **Confirmed Appointment Record** — On success, create a persistent Appointment associating customer, vehicle, technician, and service bay | ✅ Implemented | `Appointment` JPA entity; persisted on `POST /api/appointments` with status `CONFIRMED` |

### Part 1 — System Design Document

| # | Requirement | Status | File |
|---|-------------|--------|------|
| 1.1 | Architecture diagram | ✅ | `SYSTEM_DESIGN.md` §1 |
| 1.2 | Component descriptions | ✅ | `SYSTEM_DESIGN.md` §2 |
| 1.3 | Data flow explanation | ✅ | `SYSTEM_DESIGN.md` §3 |
| 1.4 | Technology choices with justifications | ✅ | `SYSTEM_DESIGN.md` §4 |
| 1.4a | Java 21 language features | ✅ | `SYSTEM_DESIGN.md` §5 |
| 1.5 | Observability strategy | ✅ | `SYSTEM_DESIGN.md` §6 |
| 1.6 | AI collaboration in design phase | ✅ | `SYSTEM_DESIGN.md` §8 |

### Part 2 — Service Implementation (Backend)

| # | Requirement | Status | Details |
|---|-------------|--------|---------|
| 2.1 | Expose a RESTful API | ✅ | 8 endpoints across 3 controllers |
| 2.2 | Use a persistent database | ✅ | H2 (dev) / PostgreSQL-compatible schema via Hibernate JPA |
| 2.3 | Mock/stub client-side layer | ✅ | cURL examples in `README.md`; OpenAPI spec at `/api-docs` when running |
| 2.4 | Build for scalability | ✅ | Stateless API, HikariCP pooling, read-only TX routing, `@Version` OCC on updates + `PESSIMISTIC_WRITE` for booking INSERT |
| 2.5 | Build for performance | ✅ | LAZY loading, JPA indexes on time-range columns, JPQL overlap queries |
| 2.6 | Build for reliability | ✅ | `GlobalExceptionHandler`, transactional rollback, 4-step pessimistic lock pattern (`PESSIMISTIC_WRITE` + re-verify), `@Version` on Appointment |
| 2.7 | Build for maintainability | ✅ | Layered architecture, DTO/Entity separation, AOP logging, interface-based service |
| 2.8 | Build for observability | ✅ | Actuator + Micrometer metrics, structured Logback, AOP elapsed-time aspect |

### Deliverables

| # | Deliverable | Status |
|---|-------------|--------|
| 3.1 | System Design Document | ✅ `SYSTEM_DESIGN.md` |
| 3.2 | Working Code in Git repository | ✅ This repository |
| 3.3 | `README.md` with build/run/test instructions | ✅ `README.md` |
| 3.4 | AI Collaboration Narrative in README | ✅ `README.md` §AI Collaboration Narrative |
| 3.5 | Test suite validating core business logic | ✅ 32 tests — all passing |
| 3.6 | Video walkthrough (5–10 min) | 📋 Script in §8 of this document |

---

## 2. Deliverables Index

```
appointment-service/
├── SUBMISSION.md          ← THIS FILE — master delivery document
├── SYSTEM_DESIGN.md       ← Part 1: System Design Document
├── README.md              ← Part 2: Build/Run/Test guide + AI Narrative
└── src/
    ├── main/java/         ← Backend implementation
    └── test/java/         ← Test suite (32 tests)
```

### Document Map

| Document | Purpose | Audience |
|----------|---------|----------|
| `SUBMISSION.md` | Master delivery checklist + walkthrough | Evaluator |
| `SYSTEM_DESIGN.md` | Architecture, data flow, tech decisions | Evaluator / Architect |
| `README.md` | Developer guide: build, run, test, cURL, AI narrative | Developer / Evaluator |

---

## 3. Project Structure

```
src/
├── main/java/com/ntn/scheduler/
│   ├── ServiceSchedulerApplication.java    Entry point
│   │
│   ├── entity/                             JPA domain model
│   │   ├── Customer.java                   Customer profile
│   │   ├── Vehicle.java                    Vehicle owned by a customer
│   │   ├── Dealership.java                 Service dealership location
│   │   ├── ServiceType.java                Service offering (name + duration + buffer)
│   │   ├── ServiceBay.java                 Physical bay within a dealership
│   │   ├── Technician.java                 Staff member + qualified service types (M2M)
│   │   ├── Appointment.java                Core aggregate: booking record
│   │   └── AppointmentStatus.java          Enum: CONFIRMED / CANCELLED / EXPIRED / COMPLETED
│   │
│   ├── repository/                         Spring Data JPA repositories
│   │   ├── AppointmentRepository.java      + expireStaleAppointments / isBayOccupied queries
│   │   ├── ServiceBayRepository.java       + findAvailableBays(JPQL overlap)
│   │   ├── TechnicianRepository.java       + findAvailableTechnicians(JPQL overlap + qualification)
│   │   └── ...                             CustomerRepo, VehicleRepo, DealershipRepo, ServiceTypeRepo
│   │
│   ├── service/
│   │   ├── AppointmentService.java         Interface contract
│   │   └── impl/
  │       └── AppointmentServiceImpl.java ← Core booking logic
  │           • ownership validation
  │           • time window: [start, start+duration+buffer)
  │           • STEP 1: pre-filter read (no lock)
  │           • STEP 2: PESSIMISTIC_WRITE lock on bay + technician
  │           • STEP 3: re-verify availability under lock
  │           • STEP 4: @Transactional atomic INSERT
  │           • @Version on Appointment guards concurrent UPDATEs
│   │
│   ├── controller/
│   │   ├── AppointmentController.java      POST/GET/DELETE /api/appointments
│   │   ├── DealershipController.java       GET /api/dealerships + /availability
│   │   └── ServiceTypeController.java      GET /api/service-types
│   │
│   ├── dto/                                Java records — immutable request/response objects
│   │   ├── AppointmentRequest.java         record — @Validated booking input
│   │   ├── AppointmentResponse.java        record — Full booking details
│   │   ├── AvailabilityResponse.java       record — Bay + tech counts + names
│   │   ├── DealershipResponse.java         record
│   │   └── ServiceTypeResponse.java        record
│   │
│   ├── exception/
│   │   ├── SchedulerException.java         Abstract sealed base — permits the three domain exceptions
│   │   ├── ResourceNotFoundException.java  final → HTTP 404
│   │   ├── NoAvailabilityException.java    final → HTTP 409
│   │   ├── InvalidOperationException.java  final → HTTP 400
│   │   └── GlobalExceptionHandler.java     RFC 9457 ProblemDetail; pattern-matching switch over sealed hierarchy
│   │
│   ├── config/
│   │   ├── DataSeeder.java                 Auto-seeds reference data on startup
│   │   └── OpenApiConfig.java              SpringDoc API metadata
│   │
│   ├── scheduler/
│   │   └── AppointmentExpiryTask.java      @Scheduled task — auto-expires stale CONFIRMED appointments
│   │
│   └── aspect/
│       └── ServiceLoggingAspect.java       AOP: elapsed-time + entry/exit logging
│
├── main/resources/
│   └── application.properties             H2, JPA, Actuator, Logging config
│
└── test/java/com/ntn/scheduler/
    ├── ServiceSchedulerApplicationTests.java  1 — context loads + seeds correctly
    ├── service/
    │   ├── AppointmentServiceTest.java     11 — Mockito unit tests for booking logic
    │   └── AppointmentExpiryTest.java       6 — stale appointment expiry tests
    ├── repository/
    │   ├── ServiceBayRepositoryTest.java    4 — JPQL overlap query tests
    │   └── TechnicianRepositoryTest.java    3 — qualification + availability tests
    └── controller/
        └── AppointmentControllerIT.java     7 — full Spring context integration tests
```

---

## 4. How to Build, Run & Test

### Prerequisites

| Tool | Minimum version |
|------|----------------|
| Java JDK | 21 (LTS) |
| Maven | 3.9+ (or use included `mvnw` wrapper) |

### Quick Start (60 seconds)

```bash
# 1. Clone / navigate to project
cd appointment-service

# 2. Run (H2 in-memory DB auto-seeded on startup)
#    Windows:
mvnw.cmd spring-boot:run
#    Mac/Linux:
./mvnw spring-boot:run

# 3. Application starts on http://localhost:8080
```

### Useful URLs (once running)

| URL | Purpose |
|-----|---------|
| http://localhost:8080/swagger-ui.html | Interactive API explorer |
| http://localhost:8080/api-docs | Machine-readable OpenAPI 3 JSON spec |
| http://localhost:8080/actuator/health | Health check |
| http://localhost:8080/actuator/metrics | JVM + HTTP metrics |
| http://localhost:8080/h2-console | H2 DB browser (JDBC: `jdbc:h2:mem:scheduler`, user: `sa`) |

### Build & Package

```bash
# Compile only
mvnw.cmd compile

# Run all tests (32 tests)
mvnw.cmd test

# Package as JAR
mvnw.cmd package -DskipTests

# Run JAR directly
java -jar target/appointment-service-1.0.0.jar
```

### Run Tests

```bash
# All tests
mvnw.cmd test

# Specific test class
mvnw.cmd test -Dtest=AppointmentServiceTest
mvnw.cmd test -Dtest=ServiceBayRepositoryTest
mvnw.cmd test -Dtest=TechnicianRepositoryTest
```

### Test Summary

| Suite | Class | Tests | Validates |
|-------|-------|-------|-----------|
| Unit | `AppointmentServiceTest` | 13 | Booking happy path (verifies all 4 lock steps), bay taken under lock → 409, technician taken under lock → 409, customer-not-found, vehicle-not-found, vehicle wrong owner, no bays available, no techs available, cancel success, cancel already-cancelled, cancel completed, availability true, availability false |
| Repository | `ServiceBayRepositoryTest` | 4 | JPQL overlap: none booked, occupied excluded, cancelled doesn't block, adjacent window not blocked |
| Repository | `TechnicianRepositoryTest` | 3 | Qualification filter, busy technician excluded, both available |
| Integration | `AppointmentControllerIT` | 8 | Full Spring context: GET service-types, GET dealerships, book success, 409 no-availability, 400 validation, 404 not-found, cancel, **concurrent booking — 2 threads race for last slot — exactly one 201, one 409** |
| Expiry | `AppointmentExpiryTest` | 6 | Stale appointment expiry — grace period, count, cutoff logic |
| Application | `ServiceSchedulerApplicationTests` | 1 | Spring context loads and seeds correctly |
| **Total** | | **35** | **All passing ✅** |

---

## 5. Live API Walkthrough

All examples use the seeded reference data. Replace dates with any future date.

### Reference IDs (from auto-seeder)

| Resource | ID | Details |
|----------|----|---------|
| Customer | 1 | John Smith — ABC-1234 (2021 Toyota Camry), DEF-5678 (2019 Honda Civic) |
| Customer | 2 | Jane Doe — GHI-9012 (2022 Ford Mustang) |
| Customer | 3 | Carlos Ruiz — JKL-3456 (2020 BMW 3 Series) |
| Vehicle | 1 | ABC-1234 (belongs to customer 1) |
| Vehicle | 2 | DEF-5678 (belongs to customer 1) |
| Vehicle | 3 | GHI-9012 (belongs to customer 2) |
| Vehicle | 4 | JKL-3456 (belongs to customer 3) |
| ServiceType | 1 | Oil Change — 30 min |
| ServiceType | 2 | Tyre Rotation — 45 min |
| ServiceType | 3 | Brake Service — 90 min |
| ServiceType | 4 | Full Service — 180 min |
| Dealership | 1 | Downtown AutoCare — Bays: A1, A2, A3 — Techs: Alice Chen (all), Bob Martinez (oil/tyre), Carol Singh (brake/full) |
| Dealership | 2 | Northside Motors — Bays: B1, B2 — Techs: Dave Johnson (oil/tyre/brake), Eve Williams (full/brake) |

### Step 1 — List service types

```bash
curl -s http://localhost:8080/api/service-types | jq
```

### Step 2 — Check availability before booking

```bash
curl -s "http://localhost:8080/api/dealerships/1/availability?serviceTypeId=1&desiredStart=2026-06-01T10:00:00" | jq
```

**Expected response:**
```json
{
  "available": true,
  "availableBays": 3,
  "availableTechnicians": 2,
  "availableBayNumbers": ["A1", "A2", "A3"],
  "availableTechnicianNames": ["Alice Chen", "Bob Martinez"]
}
```

### Step 3 — Book an appointment

```bash
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": 1,
    "vehicleId": 1,
    "serviceTypeId": 1,
    "dealershipId": 1,
    "desiredStartTime": "2026-06-01T10:00:00"
  }' | jq
```

**Expected response (201 Created):**
```json
{
  "id": 1,
  "status": "CONFIRMED",
  "customerName": "John Smith",
  "vehicleLicensePlate": "ABC-1234",
  "vehicleDescription": "2021 Toyota Camry",
  "serviceTypeName": "Oil Change",
  "dealershipName": "Downtown AutoCare",
  "serviceBayNumber": "A1",
  "technicianName": "Alice Chen",
  "scheduledStart": "2026-06-01T10:00:00",
  "scheduledEnd": "2026-06-01T10:30:00"
}
```

### Step 4 — Confirm availability dropped

```bash
curl -s "http://localhost:8080/api/dealerships/1/availability?serviceTypeId=1&desiredStart=2026-06-01T10:00:00" | jq .availableBays
# Returns: 2 (A1 is now occupied)
```

### Step 5 — Retrieve the appointment

```bash
curl -s http://localhost:8080/api/appointments/1 | jq
```

### Step 6 — Cancel the appointment

```bash
curl -s -X DELETE http://localhost:8080/api/appointments/1/cancel | jq .status
# Returns: "CANCELLED"
```

### Step 7 — Confirm availability restored

```bash
curl -s "http://localhost:8080/api/dealerships/1/availability?serviceTypeId=1&desiredStart=2026-06-01T10:00:00" | jq .availableBays
# Returns: 3 (A1 freed up)
```

### Error scenario — no availability (409)

```bash
# Book until no qualified techs remain for Oil Change at dealership 1 at this slot
# (Only Alice + Bob can do Oil Change — 2 bookings exhausts all techs)
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"vehicleId":1,"serviceTypeId":1,"dealershipId":1,"desiredStartTime":"2026-06-02T09:00:00"}'

curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId":2,"vehicleId":3,"serviceTypeId":1,"dealershipId":1,"desiredStartTime":"2026-06-02T09:00:00"}'

# 3rd attempt → 409 Conflict
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId":3,"vehicleId":4,"serviceTypeId":1,"dealershipId":1,"desiredStartTime":"2026-06-02T09:00:00"}'
```

**Expected 409 response:**
```json
{
  "type": "/errors/no-availability",
  "status": 409,
  "detail": "No qualified technicians available at Downtown AutoCare for service 'Oil Change' at the requested time slot..."
}
```

### Error scenario — validation failure (400)

```bash
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{}' | jq
```

**Expected 400 response:**
```json
{
  "status": 400,
  "detail": "Validation failed",
  "fieldErrors": {
    "customerId": "Customer ID is required",
    "vehicleId": "Vehicle ID is required",
    "serviceTypeId": "Service type ID is required",
    "dealershipId": "Dealership ID is required",
    "desiredStartTime": "Desired start time is required"
  }
}
```

---

## 6. Frontend Mock Contract (OpenAPI)

The full OpenAPI 3.0 specification is served at runtime:

- **Interactive UI:** http://localhost:8080/swagger-ui.html
- **JSON spec:** http://localhost:8080/api-docs

To export the spec as a static file (for frontend teams):

```bash
# Start the app, then:
curl -s http://localhost:8080/api-docs | jq > openapi.json
```

### API Contract Summary

| Method | Path | Request | Success | Error |
|--------|------|---------|---------|-------|
| `GET` | `/api/service-types` | — | `200 [ServiceTypeResponse]` | — |
| `GET` | `/api/dealerships` | — | `200 [DealershipResponse]` | — |
| `GET` | `/api/dealerships/{id}` | — | `200 DealershipResponse` | `404` |
| `GET` | `/api/dealerships/{id}/availability` | `?serviceTypeId&desiredStart` | `200 AvailabilityResponse` | `404` |
| `POST` | `/api/appointments` | `AppointmentRequest` (JSON body) | `201 AppointmentResponse` | `400`, `404`, `409` |
| `GET` | `/api/appointments` | `?customerId` or `?dealershipId` | `200 [AppointmentResponse]` | — |
| `GET` | `/api/appointments/{id}` | — | `200 AppointmentResponse` | `404` |
| `DELETE` | `/api/appointments/{id}/cancel` | — | `200 AppointmentResponse` | `400`, `404` |

### Key Request/Response Schemas

**`AppointmentRequest` (POST /api/appointments)**
```json
{
  "customerId":     1,                    // required Long
  "vehicleId":      1,                    // required Long (must belong to customer)
  "serviceTypeId":  1,                    // required Long
  "dealershipId":   1,                    // required Long
  "desiredStartTime": "2026-06-01T10:00:00"  // required ISO-8601, must be future
}
```

**`AppointmentResponse`**
```json
{
  "id": 1,
  "customerId": 1,           "customerName": "John Smith",
  "vehicleId": 1,            "vehicleLicensePlate": "ABC-1234",
                             "vehicleDescription": "2021 Toyota Camry",
  "serviceTypeId": 1,        "serviceTypeName": "Oil Change",
  "dealershipId": 1,         "dealershipName": "Downtown AutoCare",
  "serviceBayId": 1,         "serviceBayNumber": "A1",
  "technicianId": 1,         "technicianName": "Alice Chen",
  "scheduledStart": "2026-06-01T10:00:00",
  "scheduledEnd":   "2026-06-01T10:30:00",
  "status": "CONFIRMED"
}
```

**`AvailabilityResponse`**
```json
{
  "available": true,
  "availableBays": 3,
  "availableTechnicians": 2,
  "availableBayNumbers": ["A1", "A2", "A3"],
  "availableTechnicianNames": ["Alice Chen", "Bob Martinez"],
  "requestedStart": "2026-06-01T10:00:00",
  "requestedEnd":   "2026-06-01T10:30:00",
  "durationMinutes": 30
}
```

---

## 7. Design Decisions Summary

### Why Backend over Frontend?

The core challenge of this scenario — resource-constrained, real-time availability checking with double-booking prevention — is fundamentally a backend concern. A frontend can only visualise availability; it cannot guarantee it. The backend owns the ACID transaction that makes or breaks the booking atomicity.

### Key Design Choices

#### 1. Availability query predicate
```sql
-- Overlap condition: appointment A overlaps window [start, end) if:
a.scheduledStart < :end AND a.scheduledEnd > :start
```
This single predicate correctly handles all 4 overlap cases:
- New window contains existing appointment
- Existing appointment contains new window
- New window starts during existing
- New window ends during existing

It also correctly **excludes adjacent slots** (e.g., an appointment ending at 10:30 does not block a slot starting at 10:30).

#### 2. Four-step double-booking protection

The naive approach (`@Transactional` + `@Version`) has a TOCTOU (check-then-act) race: two concurrent transactions can both read the same bay/technician as free, then both INSERT — `@Version` only fires on conflicting **updates** to an existing row, not on two new INSERTs.

The `bookAppointment()` method uses a **4-step pessimistic lock pattern**:

| Step | Operation | Protection |
|------|-----------|-----------|
| **1 — Pre-filter** | `findAvailableBays` / `findAvailableTechnicians` (no lock) | Fast early exit; read-only callers never blocked |
| **2 — Lock** | `lockById()` — `SELECT … FOR UPDATE` on chosen bay + technician rows | Competing transactions block here; cannot proceed while this transaction holds the lock |
| **3 — Re-verify** | `isBayOccupied` / `isTechnicianBusy` under lock | Detects any booking committed between steps 1 and 2 (the TOCTOU window) |
| **4 — INSERT** | `appointmentRepository.save(appointment)` | Safe: exclusive lock guarantees no concurrent insert for the same resource |

`@Transactional(timeout = 5)` prevents indefinite lock-wait. `@Version` on `Appointment` additionally guards concurrent **updates** to existing rows (e.g., two threads cancelling the same appointment).

#### 3. Technician qualification model
Technicians own a `@ManyToMany` to `ServiceType`. This allows:
- A technician to be qualified for multiple service types
- Availability queries to filter by both time availability AND service qualification in a single JPQL join — one round-trip to the database instead of two.

#### 4. Cancelled appointments free the slot
The availability query explicitly filters `a.status = 'CONFIRMED'`. A cancelled appointment does not block a bay or technician — verified by dedicated repository tests.

#### 5. Java 21 language features
The codebase targets Java 21 (LTS) and uses modern language features deliberately rather than as novelties:

| Feature | Applied to | Why |
|---------|-----------|-----|
| **Records** | All 5 DTOs | Immutable by design; enforces DTO/entity separation; eliminates Lombok on the API boundary |
| **Sealed classes** | Domain exception hierarchy | Compiler-verified exhaustiveness — adding a new exception type requires handling it or the switch won't compile |
| **Pattern-matching switch** | `GlobalExceptionHandler` | One `@ExceptionHandler` method handles all domain exceptions; cleaner than three separate methods |
| **Switch expression** | `cancelAppointment` status guard | Declarative guard; adding a new `AppointmentStatus` surfaces an unhandled case at compile time |
| **`Stream.toList()`** | All stream-to-collection sites | Unmodifiable list by default; intent-revealing |
| **`SequencedCollection.getFirst()`** | Bay/technician selection | Semantically correct replacement for `.get(0)` |
| **`var`** | Service layer local variables | Reduces clutter without obscuring types |

---

## 8. Video Presentation Guide

> **Target duration: 5–10 minutes**
> Suggested structure for the recording:

### Section 1 — Introduction (30 sec)
- Introduce yourself
- State scenario chosen: "Scenario A — Unified Service Scheduler — Backend implementation"
- Overview: "I built a Spring Boot 4 RESTful API that replaces manual vehicle service booking with real-time bay and technician availability checking"

### Section 2 — System Design Walkthrough (2 min)
- Open `SYSTEM_DESIGN.md`
- Walk through the architecture diagram: Client → Controller → Service → Repository → H2/DB
- Highlight the key data flow: "A booking request triggers two parallel availability queries — one for service bays, one for qualified technicians — both using an interval overlap predicate"
- Highlight the 4-step locking pattern: "pre-filter read → `PESSIMISTIC_WRITE` lock → re-verify under lock → safe INSERT — this eliminates the TOCTOU double-booking race that optimistic locking alone cannot prevent for concurrent INSERTs"
- Mention: `@Version` on `Appointment` as a complementary guard for concurrent updates (cancel, expiry)

### Section 3 — Implementation Highlights (2 min)
- Show `AppointmentServiceImpl.bookAppointment()` — point to the 4 steps:
  - Step 1 (pre-filter): `findAvailableBays()` / `findAvailableTechnicians()` — unlocked read, fast early exit
  - Step 2 (lock): `lockById()` — `SELECT … FOR UPDATE`; competitors block here
  - Step 3 (re-verify): `isBayOccupied()` / `isTechnicianBusy()` — authoritative check under lock
  - Step 4 (insert): `appointmentRepository.save()` — guaranteed no double-booking
- Show `lockById()` in `ServiceBayRepository` / `TechnicianRepository` — `@Lock(PESSIMISTIC_WRITE)`
- Show the JPQL overlap query in `ServiceBayRepository`
- Show `GlobalExceptionHandler` — RFC 9457 ProblemDetail for consistent errors

### Section 4 — Live Demo (2–3 min)
Run from terminal:
```bash
# Start app
mvnw.cmd spring-boot:run

# 1. Open Swagger UI in browser: http://localhost:8080/swagger-ui.html
# 2. Show service types and dealerships

# 3. Check availability (all free)
curl -s "http://localhost:8080/api/dealerships/1/availability?serviceTypeId=1&desiredStart=2026-06-01T10:00:00"

# 4. Book appointment → show CONFIRMED response + bay + tech assigned
curl -s -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"vehicleId":1,"serviceTypeId":1,"dealershipId":1,"desiredStartTime":"2026-06-01T10:00:00"}'

# 5. Check availability again → show bay + tech are now occupied
curl -s "http://localhost:8080/api/dealerships/1/availability?serviceTypeId=1&desiredStart=2026-06-01T10:00:00"

# 6. Show 409 when all techs are occupied
# 7. Cancel → show CANCELLED, availability restored
```

### Section 5 — AI Collaboration Story (1–2 min)
- "I used GitHub Copilot as a senior pair programmer, not an autopilot"
- "For each layer I gave it a constrained prompt — e.g., 'write the JPQL overlap query and explain every overlap case'"
- "I verified every output: compile errors caught the `spring-boot-starter-aop` BOM issue, repository tests validated the JPQL boundary conditions, and the integration test caught the `year` reserved-keyword bug against real H2"
- "The AI accelerated boilerplate by ~3× while I owned every design decision"

### Section 6 — Test Suite (30 sec)
```bash
mvnw.cmd test
# Show: 35 tests, 0 failures, BUILD SUCCESS
```

### Section 7 — What I learned (30 sec)
- Spring Boot 4 reorganised the testing module structure significantly (package moves for `@AutoConfigureMockMvc`, removal of `@DataJpaTest`)
- H2 2.x treats `year` as a reserved keyword — caught by enabling `spring.jpa.show-sql=true` during debugging
- Java 21 sealed classes + pattern-matching switch make the exception handler compiler-verified and self-documenting
- **`@Version` optimistic locking cannot prevent double-booking from concurrent INSERTs** — it only fires on conflicting updates to an existing row. The correct fix is a `PESSIMISTIC_WRITE` lock on the resource rows combined with a re-verify step under the lock (the 4-step pattern applied here)

---

## 9. AI Collaboration Narrative

*(Full narrative also in `README.md`)*

### Strategy

GitHub Copilot was used as a **constrained pair programmer** with three rules:
1. **One layer at a time** — entities first, then repos, then services, then controllers, then tests. Keeping context small kept output accurate.
2. **Constraint-driven prompts** — every prompt included explicit technical constraints: "use `@Transactional` atomic booking", "JPQL overlap predicate `scheduledStart < :end AND scheduledEnd > :start`", "return RFC 9457 `ProblemDetail` from exception handler".
3. **Test alongside** — for every service method generated, a Mockito test was written simultaneously. Discrepancies surfaced bugs immediately.

### Verification Process

| Problem discovered | How found | How fixed |
|--------------------|-----------|-----------|
| `spring-boot-starter-aop` not in Spring Boot 4 BOM | Maven compile error | Replaced with `org.aspectj:aspectjweaver` |
| `@DataJpaTest` / `@AutoConfigureMockMvc` packages moved in Spring Boot 4 | Test compile error | Inspected actual jar contents; updated to new `org.springframework.boot.webmvc.test.autoconfigure` package; switched to `@SpringBootTest(NONE)` |
| `year` is H2 2 reserved keyword — `CREATE TABLE vehicles` fails | Runtime error on context load; discovered by enabling `show-sql=true` | Added `@Column(name = "model_year")` |
| `LazyInitializationException` in `DealershipController.listAll()` | 500 response in live API test | Added `@Transactional(readOnly = true)` to controller list/get methods |

### Quality Assurance

Every AI-generated file was **read and understood** before acceptance. The test suite was designed to force correctness: the repository tests exercise the exact JPQL overlap predicates in four boundary conditions (none booked, occupied excluded, cancelled doesn't block, adjacent slot not blocked), making it impossible for the query to be subtly wrong without tests catching it.

---

*End of Submission — Scenario A: The Unified Service Scheduler*


