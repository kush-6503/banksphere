CREATE TABLE users (
 id BIGSERIAL PRIMARY KEY, full_name VARCHAR(150) NOT NULL, email VARCHAR(255) NOT NULL UNIQUE,
 password_hash VARCHAR(100) NOT NULL, role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER', created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 CONSTRAINT valid_role CHECK (role IN ('CUSTOMER','ADMIN'))
);
CREATE TABLE accounts (
 id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
 account_number VARCHAR(22) NOT NULL UNIQUE, account_type VARCHAR(12) NOT NULL,
 currency CHAR(3) NOT NULL DEFAULT 'USD', balance NUMERIC(19,2) NOT NULL DEFAULT 0,
 status VARCHAR(12) NOT NULL DEFAULT 'ACTIVE', version BIGINT NOT NULL DEFAULT 0,
 created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 CONSTRAINT valid_type CHECK (account_type IN ('CHECKING','SAVINGS')),
 CONSTRAINT positive_balance CHECK (balance >= 0),
 CONSTRAINT valid_account_status CHECK (status IN ('ACTIVE','FROZEN','CLOSED'))
);
CREATE TABLE transfers (
 id UUID PRIMARY KEY, initiated_by BIGINT NOT NULL REFERENCES users(id),
 source_account_id BIGINT NOT NULL REFERENCES accounts(id), destination_account_id BIGINT NOT NULL REFERENCES accounts(id),
 amount NUMERIC(19,2) NOT NULL, status VARCHAR(14) NOT NULL DEFAULT 'COMPLETED',
 idempotency_key VARCHAR(100) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 CONSTRAINT amount_positive CHECK (amount > 0), CONSTRAINT different_accounts CHECK (source_account_id <> destination_account_id),
 CONSTRAINT unique_request_key UNIQUE (initiated_by,idempotency_key)
);
CREATE TABLE ledger_entries (
 id BIGSERIAL PRIMARY KEY, transfer_id UUID NOT NULL REFERENCES transfers(id), account_id BIGINT NOT NULL REFERENCES accounts(id),
 entry_type VARCHAR(6) NOT NULL, signed_amount NUMERIC(19,2) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 CONSTRAINT valid_entry_type CHECK (entry_type IN ('DEBIT','CREDIT')),
 CONSTRAINT nonzero_entry CHECK (signed_amount <> 0),
 CONSTRAINT unique_transfer_account UNIQUE (transfer_id,account_id)
);
CREATE TABLE audit_events (
 id BIGSERIAL PRIMARY KEY, actor_id BIGINT REFERENCES users(id), action VARCHAR(70) NOT NULL,
 resource_type VARCHAR(60) NOT NULL, resource_id VARCHAR(80), created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE demo_fundings (
 id BIGSERIAL PRIMARY KEY, account_id BIGINT NOT NULL REFERENCES accounts(id), admin_id BIGINT NOT NULL REFERENCES users(id),
 amount NUMERIC(19,2) NOT NULL CHECK (amount > 0 AND amount <= 10000), created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_accounts_user ON accounts(user_id);
CREATE INDEX idx_transfers_source_time ON transfers(source_account_id,created_at DESC);
CREATE INDEX idx_transfers_destination_time ON transfers(destination_account_id,created_at DESC);
CREATE INDEX idx_audit_created ON audit_events(created_at DESC);
