CREATE TABLE bookings (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    pitch_id bigint NOT NULL,
    source varchar(40) NOT NULL,
    status varchar(40) NOT NULL,
    starts_at timestamptz NOT NULL,
    price numeric(10,2) NOT NULL,
    player_id bigint,
    hold_expires_at timestamptz,
    customer_name varchar(100),
    customer_phone varchar(13),
    created_by_user_id bigint,
    created_by_name varchar(100),
    cancelled_at timestamptz,
    cancelled_by_user_id bigint,
    cancelled_by_name varchar(100),
    cancelled_by_role varchar(40),
    cancel_reason varchar(500),
    CONSTRAINT fk_bookings_pitch_id FOREIGN KEY (pitch_id) REFERENCES pitches (id),
    CONSTRAINT fk_bookings_player_id FOREIGN KEY (player_id) REFERENCES users (id),
    CONSTRAINT fk_bookings_created_by_user_id FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_bookings_cancelled_by_user_id FOREIGN KEY (cancelled_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_bookings_source CHECK (source IN ('APP', 'PHONE')),
    CONSTRAINT ck_bookings_status CHECK (status IN ('HELD', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_bookings_cancelled_by_role CHECK (cancelled_by_role IN ('PLAYER', 'OWNER', 'EMPLOYEE', 'ADMIN')),
    CONSTRAINT ck_bookings_starts_at CHECK (extract(epoch FROM starts_at) % 3600 = 0),
    CONSTRAINT ck_bookings_app CHECK (num_nonnulls(player_id, hold_expires_at) = CASE source WHEN 'APP' THEN 2 ELSE 0 END),
    CONSTRAINT ck_bookings_phone CHECK (num_nonnulls(customer_name, customer_phone, created_by_user_id, created_by_name) = CASE source WHEN 'PHONE' THEN 4 ELSE 0 END),
    CONSTRAINT ck_bookings_cancelled CHECK (num_nonnulls(cancelled_at, cancelled_by_user_id, cancelled_by_name, cancelled_by_role) = CASE status WHEN 'CANCELLED' THEN 4 ELSE 0 END),
    CONSTRAINT ck_bookings_cancel_reason CHECK ((cancel_reason IS NOT NULL) = (cancelled_by_role IS NOT NULL AND cancelled_by_role <> 'PLAYER'))
);
CREATE UNIQUE INDEX uk_bookings_pitch_id_starts_at ON bookings (pitch_id, starts_at) WHERE status IN ('HELD', 'CONFIRMED');
CREATE UNIQUE INDEX uk_bookings_player_id ON bookings (player_id) WHERE status = 'HELD';
CREATE INDEX ix_bookings_pitch_id_starts_at ON bookings (pitch_id, starts_at);
CREATE INDEX ix_bookings_player_id_starts_at ON bookings (player_id, starts_at);

CREATE TABLE payments (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    booking_id bigint NOT NULL,
    request_id uuid NOT NULL,
    amount numeric(10,2) NOT NULL,
    status varchar(40) NOT NULL,
    decline_reason varchar(40),
    CONSTRAINT uk_payments_request_id UNIQUE (request_id),
    CONSTRAINT fk_payments_booking_id FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT ck_payments_status CHECK (status IN ('SUCCEEDED', 'DECLINED')),
    CONSTRAINT ck_payments_decline_reason CHECK (decline_reason IN ('INSUFFICIENT_FUNDS', 'CARD_DECLINED', 'NOT_TEST_CARD')),
    CONSTRAINT ck_payments_declined CHECK ((status = 'DECLINED') = (decline_reason IS NOT NULL))
);
CREATE UNIQUE INDEX uk_payments_booking_id ON payments (booking_id) WHERE status = 'SUCCEEDED';
CREATE INDEX ix_payments_booking_id ON payments (booking_id);

CREATE TABLE refunds (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    payment_id bigint NOT NULL,
    amount numeric(10,2) NOT NULL,
    CONSTRAINT uk_refunds_payment_id UNIQUE (payment_id),
    CONSTRAINT fk_refunds_payment_id FOREIGN KEY (payment_id) REFERENCES payments (id)
);
