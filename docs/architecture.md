# BankSphere architecture (educational)

```mermaid
flowchart LR
 U[Customer browser] --> R[React and Nginx]
 R --> API[Spring Boot REST API]
 API --> SEC[Spring Security session and CSRF]
 API --> SV[Service layer: atomic transfer]
 SV --> JPA[Spring Data JPA]
 JPA --> PG[(PostgreSQL)]
 PG --> F[Flyway migrations]
```

The UI is untrusted: account ownership, balance rules, idempotency, admin access and transaction locks are enforced server-side. The React frontend uses same-origin `/api` routing in Docker. In Vite development, its proxy forwards calls to port 8080.

## Lock strategy

Each transfer locks the initiating **user row** before checking the scoped idempotency key, then locks both bank accounts in ascending ID order. This serializes concurrent transfers by one initiator and provides a consistent lock ordering across accounts. Java's `@Transactional` writes two balances, a transfer receipt, two ledger entries and audit metadata atomically. The PostgreSQL balance check provides a final safety barrier. This approach prioritizes correctness over throughput and is a learning implementation, not a scale-optimized payments engine.

## Ledger

Every simulated transfer creates a debit (-amount) and a credit (+amount); their sum is zero. Admin demo funding is a **separate virtual issuance operation** recorded in `demo_fundings`; it is not represented as a transfer or as real money movement.

## Security limitations

This is NOT a banking-grade security-certified application. It has session-based login, BCrypt, CSRF validation and role/ownership controls, but lacks email verification, account recovery, MFA, fraud monitoring, production hardening, traffic rate limits and penetration testing. Never use real credentials, actual financial data or publicly expose the demo administrator.
