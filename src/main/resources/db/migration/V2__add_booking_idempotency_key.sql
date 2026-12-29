-- Add optional per-user Idempotency-Key to prevent duplicate reservations on client retries
ALTER TABLE bookings ADD COLUMN idempotency_key VARCHAR(128);

ALTER TABLE bookings
    ADD CONSTRAINT uk_bookings_user_idempotency UNIQUE (user_id, idempotency_key);
