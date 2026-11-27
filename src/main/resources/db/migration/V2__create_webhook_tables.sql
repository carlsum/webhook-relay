-- IDs are UUIDv7 (PostgreSQL 18+): unique without coordination, and ordered by creation time,
-- so new rows go at the end of the primary key index and IDs work as pagination cursors.

CREATE TABLE endpoints (
    id          uuid        PRIMARY KEY DEFAULT uuidv7(),
    url         text        NOT NULL,
    description text,
    event_types text[],                 -- NULL means every event type
    secret      text        NOT NULL,   -- signing key, Standard Webhooks format (whsec_...)
    enabled     boolean     NOT NULL DEFAULT true,
    created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE messages (
    id              uuid        PRIMARY KEY DEFAULT uuidv7(),
    event_type      text        NOT NULL,
    payload         jsonb       NOT NULL,
    idempotency_key text        UNIQUE,
    created_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE deliveries (
    id               uuid        PRIMARY KEY DEFAULT uuidv7(),
    message_id       uuid        NOT NULL REFERENCES messages (id) ON DELETE CASCADE,
    endpoint_id      uuid        NOT NULL REFERENCES endpoints (id) ON DELETE CASCADE,
    status           text        NOT NULL DEFAULT 'pending'
                                 CHECK (status IN ('pending', 'succeeded', 'failed')),
    attempts         integer     NOT NULL DEFAULT 0,
    last_status_code integer,
    last_error       text,
    job_id           bigint,     -- the current job in job_queue
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    UNIQUE (message_id, endpoint_id)
);

-- The dashboard lists deliveries newest first, optionally by status.
CREATE INDEX deliveries_by_status ON deliveries (status, id DESC);
CREATE INDEX deliveries_by_endpoint ON deliveries (endpoint_id);
-- Finds pending deliveries whose job died (see DeliveryRepository.failAbandoned).
CREATE INDEX deliveries_pending_jobs ON deliveries (job_id) WHERE status = 'pending';

CREATE TABLE delivery_attempts (
    id            bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    delivery_id   uuid        NOT NULL REFERENCES deliveries (id) ON DELETE CASCADE,
    attempt       integer     NOT NULL,
    status_code   integer,
    error         text,
    response_body text,
    duration_ms   integer     NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX delivery_attempts_by_delivery ON delivery_attempts (delivery_id, attempt);
