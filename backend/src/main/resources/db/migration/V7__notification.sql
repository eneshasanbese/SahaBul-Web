CREATE TABLE notifications (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    user_id bigint NOT NULL,
    type varchar(40) NOT NULL,
    title varchar(150) NOT NULL,
    body varchar(500) NOT NULL,
    target_type varchar(40) NOT NULL,
    target_id bigint NOT NULL,
    read_at timestamptz,
    CONSTRAINT fk_notifications_user_id FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_notifications_type CHECK (type IN ('BOOKING_CONFIRMED', 'BOOKING_CANCELLED', 'REFUND_ISSUED', 'REVIEW_REPLIED', 'JOIN_REQUEST_RECEIVED', 'PARTICIPANT_LEFT', 'JOIN_REQUEST_ACCEPTED', 'JOIN_REQUEST_REJECTED', 'PARTICIPANT_REMOVED', 'AD_CANCELLED', 'NEW_BOOKING', 'BOOKING_CANCELLED_FOR_BUSINESS', 'APPLICATION_DECIDED', 'NEW_REVIEW')),
    CONSTRAINT ck_notifications_target_type CHECK (target_type IN ('BOOKING', 'AD', 'REVIEW', 'BUSINESS'))
);
CREATE INDEX ix_notifications_user_id_created_at ON notifications (user_id, created_at);
CREATE INDEX ix_notifications_user_id ON notifications (user_id) WHERE read_at IS NULL;
