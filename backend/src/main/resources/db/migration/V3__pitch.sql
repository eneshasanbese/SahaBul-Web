CREATE TABLE pitches (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    business_id bigint NOT NULL,
    name varchar(100) COLLATE "tr-x-icu" NOT NULL,
    description varchar(1000),
    is_covered boolean NOT NULL,
    players_per_side smallint NOT NULL,
    has_shower boolean NOT NULL DEFAULT false,
    has_parking boolean NOT NULL DEFAULT false,
    weekday_day_price numeric(10,2),
    weekday_evening_price numeric(10,2),
    weekend_day_price numeric(10,2),
    weekend_evening_price numeric(10,2),
    evening_start_hour smallint,
    is_published boolean NOT NULL DEFAULT false,
    CONSTRAINT fk_pitches_business_id FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT ck_pitches_players_per_side CHECK (players_per_side BETWEEN 5 AND 11),
    CONSTRAINT ck_pitches_evening_start_hour CHECK (evening_start_hour BETWEEN 0 AND 23)
);
CREATE INDEX ix_pitches_business_id ON pitches (business_id);

CREATE TABLE pitch_photos (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    pitch_id bigint NOT NULL,
    sort_order smallint NOT NULL,
    image bytea NOT NULL,
    thumbnail bytea NOT NULL,
    CONSTRAINT uk_pitch_photos_pitch_id_sort_order UNIQUE (pitch_id, sort_order) DEFERRABLE INITIALLY IMMEDIATE,
    CONSTRAINT fk_pitch_photos_pitch_id FOREIGN KEY (pitch_id) REFERENCES pitches (id),
    CONSTRAINT ck_pitch_photos_sort_order CHECK (sort_order BETWEEN 1 AND 5)
);

CREATE TABLE pitch_working_hours (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    pitch_id bigint NOT NULL,
    day_of_week smallint NOT NULL,
    open_hour smallint,
    close_hour smallint,
    valid_from date NOT NULL,
    CONSTRAINT uk_pitch_working_hours_pitch_id_day_of_week_valid_from UNIQUE (pitch_id, day_of_week, valid_from),
    CONSTRAINT fk_pitch_working_hours_pitch_id FOREIGN KEY (pitch_id) REFERENCES pitches (id),
    CONSTRAINT ck_pitch_working_hours_day_of_week CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT ck_pitch_working_hours_open_hour CHECK (open_hour BETWEEN 0 AND 23),
    CONSTRAINT ck_pitch_working_hours_close_hour CHECK (close_hour BETWEEN 0 AND 23),
    CONSTRAINT ck_pitch_working_hours_hours CHECK ((open_hour IS NULL) = (close_hour IS NULL))
);

CREATE TABLE slot_closures (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    pitch_id bigint NOT NULL,
    starts_at timestamptz NOT NULL,
    closed_by_user_id bigint NOT NULL,
    closed_by_name varchar(100) NOT NULL,
    CONSTRAINT uk_slot_closures_pitch_id_starts_at UNIQUE (pitch_id, starts_at),
    CONSTRAINT fk_slot_closures_pitch_id FOREIGN KEY (pitch_id) REFERENCES pitches (id),
    CONSTRAINT fk_slot_closures_closed_by_user_id FOREIGN KEY (closed_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_slot_closures_starts_at CHECK (extract(epoch FROM starts_at) % 3600 = 0)
);

CREATE TABLE favorites (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    user_id bigint NOT NULL,
    pitch_id bigint NOT NULL,
    CONSTRAINT uk_favorites_user_id_pitch_id UNIQUE (user_id, pitch_id),
    CONSTRAINT fk_favorites_user_id FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_favorites_pitch_id FOREIGN KEY (pitch_id) REFERENCES pitches (id)
);
CREATE INDEX ix_favorites_pitch_id ON favorites (pitch_id);
