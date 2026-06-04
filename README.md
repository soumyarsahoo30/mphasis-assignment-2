# Event Ledger System

Two Spring Boot microservices that process financial transaction events.

## Architecture

```
Client → Event Gateway (port 8080) → Account Service (port 8081)
```

**Event Gateway** (public-facing, port 8080):

* Receives transaction events, validates, enforces idempotency
* Stores events in its own H2 in-memory DB
* Calls Account Service to apply each new transaction
* Circuit breaker protects the Account Service call (returns 503 when Account Service is down)
* Generates a `X-Trace-Id` per request and propagates it downstream

**Account Service** (internal, port 8081):

* Manages account balances in its own separate H2 in-memory DB
* Applies transactions, computes balances
* Reads the `X-Trace-Id` header from Gateway and logs it

Both services have independent databases and can be started/stopped independently.

## Prerequisites

* Java 17+
* Maven 3.8+
* Docker + Docker Compose (optional)

## How to start both services

```

### Option 1: Manual (two terminals)

Terminal 1 — Account Service (start this first):

```bash
cd account-service
mvn spring-boot:run
# Starts on port 8081
```

Terminal 2 — Event Gateway:

```bash
cd event-gateway
mvn spring-boot:run
# Starts on port 8080
```

## How to run the tests

Gateway tests (includes integration + circuit breaker + trace propagation):

```bash
cd event-gateway
mvn test
```

Account Service tests:

```bash
cd account-service
mvn test
```

## API Endpoints

### Event Gateway (port 8080)

|Method|Endpoint|Description|
|-|-|-|
|POST|/events|Submit a transaction event|
|GET|/events/{id}|Get event by ID|
|GET|/events?account={accountId}|List events for account|
|GET|/accounts/{accountId}/balance|Get account balance (proxied to Account Service)|
|GET|/health|Health check|
|GET|/metrics|Request count per endpoint|

### Account Service (port 8081)

|Method|Endpoint|Description|
|-|-|-|
|POST|/accounts/{accountId}/transactions|Apply a transaction|
|GET|/accounts/{accountId}/balance|Get balance|
|GET|/accounts/{accountId}|Get account details + recent transactions|
|GET|/health|Health check|

## Sample Request

```bash
curl --location 'http://localhost:8080/events' \\

\--header 'Content-Type: application/json' \\

\--data '{

&#x20;   "eventId": "evt-002",

&#x20;   "accountId": "acct-001",

&#x20;   "type": "CREDIT",

&#x20;   "amount": 100000.00,

&#x20;   "currency": "INR",

&#x20;   "eventTimestamp": "2026-06-04T14:46:11Z",

&#x20;   "metadata": {

&#x20;       "source": "mainframe-batch",

&#x20;       "batchId": "B-9042"

&#x20;   }

}'```

## Resiliency Pattern: Circuit Breaker

The Gateway wraps all calls to the Account Service with a **Resilience4j Circuit Breaker**.

**How it works:**

* Tracks the last 5 calls (sliding window)
* If 50%+ fail, the circuit **opens** — subsequent calls immediately return 503 (no waiting)
* After 10 seconds, the circuit goes to **half-open** and allows 2 test calls through
* If those succeed, the circuit closes and normal operation resumes

**Why this pattern:**

* Prevents the Gateway's threads from stacking up waiting on a dead Account Service
* Gives the Account Service time to recover
* The client gets a clear 503 immediately instead of waiting for timeouts

**Graceful degradation:**

* `POST /events` → returns 503 when Account Service is down
* `GET /events/{id}` and `GET /events?account=...` → **still work** (Gateway DB only)
* `GET /accounts/{accountId}/balance` → returns 503 when Account Service is down

## Distributed Tracing

Every request through the Gateway gets a `X-Trace-Id` header (generated if not provided by client).

* The Gateway logs it in every log line via MDC
* The Gateway forwards it to the Account Service via the same `X-Trace-Id` header
* The Account Service logs it in every log line via MDC

This lets you trace a single client request across both services' logs.

## Structured Logging

Both services output JSON logs:

```json
{"timestamp":"2026-05-15 14:02:11.123","level":"INFO","service":"event-gateway","traceId":"abc-123","message":"Event saved"}
```

