CREATE TABLE reviews (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    booking_id bigint NOT NULL,
    rating smallint NOT NULL,
    comment varchar(500) NOT NULL,
    removed_at timestamptz,
    CONSTRAINT uk_reviews_booking_id UNIQUE (booking_id),
    CONSTRAINT fk_reviews_booking_id FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5)
);

CREATE TABLE review_replies (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    review_id bigint NOT NULL,
    author_id bigint NOT NULL,
    is_business_reply boolean NOT NULL,
    text varchar(500) NOT NULL,
    removed_at timestamptz,
    CONSTRAINT fk_review_replies_review_id FOREIGN KEY (review_id) REFERENCES reviews (id),
    CONSTRAINT fk_review_replies_author_id FOREIGN KEY (author_id) REFERENCES users (id)
);
CREATE INDEX ix_review_replies_review_id_created_at ON review_replies (review_id, created_at);

CREATE TABLE complaints (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    reporter_id bigint NOT NULL,
    reporter_name varchar(100) NOT NULL,
    review_id bigint,
    reply_id bigint,
    ad_id bigint,
    reason varchar(40) NOT NULL,
    description varchar(300),
    result varchar(40),
    resolved_at timestamptz,
    CONSTRAINT uk_complaints_reporter_id_review_id UNIQUE (reporter_id, review_id),
    CONSTRAINT uk_complaints_reporter_id_reply_id UNIQUE (reporter_id, reply_id),
    CONSTRAINT uk_complaints_reporter_id_ad_id UNIQUE (reporter_id, ad_id),
    CONSTRAINT fk_complaints_reporter_id FOREIGN KEY (reporter_id) REFERENCES users (id),
    CONSTRAINT fk_complaints_review_id FOREIGN KEY (review_id) REFERENCES reviews (id),
    CONSTRAINT fk_complaints_reply_id FOREIGN KEY (reply_id) REFERENCES review_replies (id),
    CONSTRAINT fk_complaints_ad_id FOREIGN KEY (ad_id) REFERENCES player_ads (id),
    CONSTRAINT ck_complaints_target CHECK (num_nonnulls(review_id, reply_id, ad_id) = 1),
    CONSTRAINT ck_complaints_reason CHECK (reason IN ('INSULT', 'SPAM', 'MISLEADING', 'OTHER')),
    CONSTRAINT ck_complaints_result CHECK (result IN ('CONTENT_REMOVED', 'REJECTED')),
    CONSTRAINT ck_complaints_resolved CHECK ((result IS NULL) = (resolved_at IS NULL))
);
CREATE INDEX ix_complaints_review_id ON complaints (review_id);
CREATE INDEX ix_complaints_reply_id ON complaints (reply_id);
CREATE INDEX ix_complaints_ad_id ON complaints (ad_id);
CREATE INDEX ix_complaints_created_at ON complaints (created_at) WHERE result IS NULL;
