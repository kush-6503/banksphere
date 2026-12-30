# Database relationships

```mermaid
erDiagram
 USERS ||--o{ ACCOUNTS : owns
 USERS ||--o{ TRANSFERS : initiates
 ACCOUNTS ||--o{ TRANSFERS : debited
 ACCOUNTS ||--o{ TRANSFERS : credited
 TRANSFERS ||--|{ LEDGER_ENTRIES : records
 ACCOUNTS ||--o{ LEDGER_ENTRIES : has
 USERS ||--o{ AUDIT_EVENTS : performs
 ACCOUNTS ||--o{ DEMO_FUNDINGS : receives
 USERS ||--o{ DEMO_FUNDINGS : issues
```

Flyway migration: `backend/src/main/resources/db/migration/V1__initial.sql`. All amounts use `NUMERIC(19,2)` and Java `BigDecimal`. The database enforces nonnegative balances, unique emails, unique account numbers and unique user-scoped idempotency keys.
