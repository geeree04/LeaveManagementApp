-- Task #3: core tables. Rules that the database can guarantee on its own are
-- enforced here too, so bad data can't get in even if the API has a bug.

CREATE TABLE app_user (
    id            BIGSERIAL    PRIMARY KEY,
    email         VARCHAR(254) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,   -- BCrypt hash, never the plain password
    role          VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_app_user_email UNIQUE (email),
    CONSTRAINT ck_app_user_role  CHECK (role IN ('EMPLOYEE', 'MANAGER'))
);

CREATE TABLE leave_request (
    id               BIGSERIAL    PRIMARY KEY,
    employee_id      BIGINT       NOT NULL REFERENCES app_user (id),
    leave_type       VARCHAR(20)  NOT NULL,
    start_date       DATE         NOT NULL,  -- dates only, no time, to avoid time-zone shifts
    end_date         DATE         NOT NULL,
    note             VARCHAR(500),
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    decided_by       BIGINT       REFERENCES app_user (id),
    decided_at       TIMESTAMPTZ,
    decision_comment VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version          INTEGER      NOT NULL DEFAULT 0,  -- optimistic locking: first action wins (409)

    CONSTRAINT ck_leave_type   CHECK (leave_type IN ('ANNUAL', 'SICK', 'OTHER')),
    CONSTRAINT ck_leave_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_leave_dates  CHECK (end_date >= start_date),
    -- A decision always records who and when; an undecided request has neither.
    CONSTRAINT ck_leave_decision CHECK (
        (status IN ('APPROVED', 'REJECTED') AND decided_by IS NOT NULL AND decided_at IS NOT NULL)
        OR (status IN ('PENDING', 'CANCELLED') AND decided_by IS NULL AND decided_at IS NULL)
    ),
    -- A rejection must explain why.
    CONSTRAINT ck_leave_reject_comment CHECK (
        status <> 'REJECTED' OR (decision_comment IS NOT NULL AND length(trim(decision_comment)) > 0)
    )
);

-- "My requests" for an employee, and the manager's queue by status, oldest first.
CREATE INDEX ix_leave_request_employee ON leave_request (employee_id, start_date);
CREATE INDEX ix_leave_request_status   ON leave_request (status, created_at);
