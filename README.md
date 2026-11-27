# LedgerCore

A payments and **double-entry ledger** REST API built with **Java 21, Spring Boot 3, Spring Data JPA and PostgreSQL**.
It moves money between accounts **exactly once**, even when clients retry or many requests arrive at the same time.

## Features
- **Accounts** with an exact `BigDecimal` balance (never `double`)
- **Transfers** that are all-or-nothing (`@Transactional`)
- **Idempotency keys**: retrying a request with the same `Idempotency-Key` header returns the original transfer and never charges twice (plus a UNIQUE constraint in the database as a final guard)
- **Concurrency-safe**: account rows are locked with `SELECT ... FOR UPDATE`, always in ascending id order, so there are no lost updates, no overdrafts and no deadlocks
- **Double-entry ledger**: every transfer writes one DEBIT and one CREDIT entry of the same amount; entries are append-only (an audit trail), and each stores the balance after the entry
- **Validation and clean errors**: bean validation (`@Valid`), global `@RestControllerAdvice` returning JSON errors with 400 / 404 / 409 / 422
- **Tests**: Mockito unit tests + `@SpringBootTest` integration tests, including multithreaded tests (`ExecutorService`) that fire 10 parallel transfers and 8 parallel retries
- **CI**: GitHub Actions runs the build and all tests on every push

## Architecture
```
Client ─► Controller (web)  ─► Service (@Transactional)  ─► Repository (Spring Data JPA) ─► H2 / PostgreSQL
          AccountController      AccountService                AccountRepository
          TransferController     TransferService               TransferRepository
          GlobalExceptionHandler                               LedgerEntryRepository
```

| Package | What it holds |
|---|---|
| `account` | `Account` entity, repository (with a row lock), service |
| `transfer` | `Transfer` entity, repository, `TransferService` (the core logic) |
| `ledger` | `LedgerEntry` entity (append-only), `EntryType` |
| `web` | REST controllers and request/response DTOs |
| `common` | Exceptions, `ApiError`, `GlobalExceptionHandler` |

## How a transfer works (`TransferService.transfer`)
1. Validate: key present, accounts different, amount positive.
2. Lock both accounts with `SELECT ... FOR UPDATE`, **smaller id first** (A→B and B→A can never deadlock).
3. Check the idempotency key **after** locking: concurrent retries wait on the lock, then see the first request's transfer and return it (`replayed = true`).
4. Debit the sender (throws `InsufficientFundsException` if the balance is too low, which rolls everything back), credit the receiver, save the transfer and two ledger entries.

## Run it
Requirements: JDK 21 and Maven (IntelliJ IDEA includes Maven).

```bash
mvn test                 # run all tests
mvn spring-boot:run      # start on http://localhost:8080 with an in-memory H2 database
```
In IntelliJ: open the folder, let it import `pom.xml`, then run `LedgerCoreApplication` or right-click `src/test/java` ▸ Run All Tests.

**With PostgreSQL** (Docker):
```bash
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

## API
| Method | Path | Description |
|---|---|---|
| POST | `/api/accounts` | Open an account `{"ownerName":"Asha","openingBalance":1000.00}` → 201 |
| GET | `/api/accounts/{id}` | Account with its balance |
| GET | `/api/accounts/{id}/entries` | Account statement (ledger entries) |
| POST | `/api/transfers` | Transfer money (header `Idempotency-Key` required) → 201, or 200 with `replayed: true` on retry |
| GET | `/api/transfers/{id}` | One transfer |

Example:
```bash
curl -X POST localhost:8080/api/accounts -H "Content-Type: application/json" \
     -d '{"ownerName":"Asha","openingBalance":1000.00}'
curl -X POST localhost:8080/api/accounts -H "Content-Type: application/json" \
     -d '{"ownerName":"Ravi","openingBalance":0}'
curl -X POST localhost:8080/api/transfers -H "Content-Type: application/json" \
     -H "Idempotency-Key: order-1001" -d '{"fromAccountId":1,"toAccountId":2,"amount":250.00}'
curl localhost:8080/api/accounts/1/entries
```

Errors: `400` invalid input or missing header, `404` unknown account, `409` key reused for a different transfer, `422` insufficient funds.

## Roadmap
- Flyway migrations instead of `ddl-auto`
- Multi-currency accounts
- Paging for statements, OpenAPI (Swagger) docs
- Testcontainers PostgreSQL in integration tests
