CREATE TABLE expense (
    id               BIGSERIAL PRIMARY KEY,
    title            VARCHAR(120)   NOT NULL,
    description      VARCHAR(1000),
    amount           NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    category         VARCHAR(20)    NOT NULL,
    expense_date     DATE           NOT NULL,
    status           VARCHAR(20)    NOT NULL,
    owner_id         VARCHAR(64)    NOT NULL,
    owner_username   VARCHAR(100)   NOT NULL,
    department       VARCHAR(50)    NOT NULL,
    submitted_at     TIMESTAMPTZ    NOT NULL,
    decided_by       VARCHAR(255),
    decided_at       TIMESTAMPTZ,
    decision_comment VARCHAR(500),
    version          BIGINT         NOT NULL DEFAULT 0
);

CREATE INDEX idx_expense_owner ON expense (owner_id);
CREATE INDEX idx_expense_department_status ON expense (department, status);

CREATE TABLE audit_event (
    id          BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMPTZ NOT NULL,
    actor       VARCHAR(255),
    source_ip   VARCHAR(255),
    action      VARCHAR(40) NOT NULL,
    target      VARCHAR(255),
    details     VARCHAR(500)
);

CREATE INDEX idx_audit_occurred_at ON audit_event (occurred_at DESC);
