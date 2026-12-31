# BankSphere: transactional banking demo

**Stack:** Java 21 · Spring Boot · PostgreSQL · Flyway · React · TypeScript · Docker · JUnit · Testcontainers

Java 21 and Spring Boot REST API with a React/TypeScript client and PostgreSQL. It moves **virtual money only** and exists to show correct transaction handling.

```mermaid
flowchart LR
  U[Browser] --> R[React + Nginx] --> API[Spring Boot REST API]
  API --> SEC[Session auth, CSRF, roles]
  API --> SV[Atomic transfer service] --> PG[(PostgreSQL, Flyway)]
```

## Engineering highlights
- Ordered row locks and user-scoped idempotency keys stop double spending and duplicate transfers
- Debit and credit ledger entries and audit records written in one transaction
- BCrypt, CSRF validation, ownership checks

More: [architecture](docs/architecture.md), [database schema](docs/schema.md).

## Tests
16 JUnit tests (7 unit, 6 database with Testcontainers, 3 HTTP security). All 16 passed in GitHub Actions (December 2026), including the PostgreSQL Testcontainers tests. CI runs them on every push.
```bash
cd backend && mvn -B verify          # Docker required for Testcontainers
cd frontend && npm ci && npm run build
```

## Run
```bash
cp .env.example .env                 # set your own passwords
docker compose up --build
```

Not a certified banking system: no MFA, rate limiting or penetration testing.
