CREATE TABLE player_ads (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    booking_id bigint NOT NULL,
    note varchar(500),
    status varchar(40) NOT NULL,
    close_reason varchar(40),
    CONSTRAINT fk_player_ads_booking_id FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT ck_player_ads_status CHECK (status IN ('OPEN', 'FULL', 'CLOSED')),
    CONSTRAINT ck_player_ads_close_reason CHECK (close_reason IN ('OWNER', 'BOOKING_CANCELLED', 'SUSPENDED', 'REMOVED')),
    CONSTRAINT ck_player_ads_closed CHECK ((status = 'CLOSED') = (close_reason IS NOT NULL))
);
CREATE UNIQUE INDEX uk_player_ads_booking_id ON player_ads (booking_id) WHERE status IN ('OPEN', 'FULL');
CREATE INDEX ix_player_ads_booking_id ON player_ads (booking_id);

CREATE TABLE ad_positions (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    ad_id bigint NOT NULL,
    needed_count smallint NOT NULL,
    position varchar(40) NOT NULL,
    level varchar(40) NOT NULL,
    fee_per_person numeric(10,2) NOT NULL,
    CONSTRAINT uk_ad_positions_id_ad_id UNIQUE (id, ad_id),
    CONSTRAINT fk_ad_positions_ad_id FOREIGN KEY (ad_id) REFERENCES player_ads (id),
    CONSTRAINT ck_ad_positions_needed_count CHECK (needed_count BETWEEN 1 AND 10),
    CONSTRAINT ck_ad_positions_position CHECK (position IN ('GOALKEEPER', 'DEFENDER', 'MIDFIELDER', 'FORWARD', 'ANY')),
    CONSTRAINT ck_ad_positions_level CHECK (level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
    CONSTRAINT ck_ad_positions_fee_per_person CHECK (fee_per_person >= 0)
);
CREATE INDEX ix_ad_positions_ad_id ON ad_positions (ad_id);

CREATE TABLE join_requests (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    ad_id bigint NOT NULL,
    ad_position_id bigint NOT NULL,
    player_id bigint NOT NULL,
    status varchar(40) NOT NULL,
    status_changed_at timestamptz NOT NULL,
    CONSTRAINT uk_join_requests_ad_id_player_id UNIQUE (ad_id, player_id),
    CONSTRAINT fk_join_requests_ad_position_id_ad_id FOREIGN KEY (ad_position_id, ad_id) REFERENCES ad_positions (id, ad_id),
    CONSTRAINT fk_join_requests_player_id FOREIGN KEY (player_id) REFERENCES users (id),
    CONSTRAINT ck_join_requests_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'WITHDRAWN', 'LEFT', 'REMOVED', 'DROPPED'))
);
CREATE INDEX ix_join_requests_ad_position_id_status ON join_requests (ad_position_id, status);
CREATE INDEX ix_join_requests_player_id_status ON join_requests (player_id, status);
