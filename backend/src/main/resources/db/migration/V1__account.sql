CREATE TABLE users (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    full_name varchar(100) COLLATE "tr-x-icu" NOT NULL,
    email varchar(254) NOT NULL,
    phone varchar(13),
    password_hash varchar(100) NOT NULL,
    role varchar(40) NOT NULL,
    status varchar(40) NOT NULL,
    suspended_at timestamptz,
    returns_to_player boolean NOT NULL DEFAULT false,
    failed_login_count smallint NOT NULL DEFAULT 0,
    locked_until timestamptz,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('PLAYER', 'OWNER', 'EMPLOYEE', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('UNVERIFIED', 'ACTIVE', 'PASSIVE')),
    CONSTRAINT ck_users_phone CHECK ((role = 'ADMIN') = (phone IS NULL))
);
CREATE UNIQUE INDEX uk_users_phone ON users (phone) WHERE status <> 'UNVERIFIED';

CREATE TABLE sessions (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    user_id bigint NOT NULL,
    token_hash char(64) NOT NULL,
    last_used_at timestamptz NOT NULL,
    fcm_token varchar(512),
    CONSTRAINT uk_sessions_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_sessions_user_id FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE UNIQUE INDEX uk_sessions_fcm_token ON sessions (fcm_token) WHERE fcm_token IS NOT NULL;
CREATE INDEX ix_sessions_user_id ON sessions (user_id);

CREATE TABLE verification_codes (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    user_id bigint NOT NULL,
    purpose varchar(40) NOT NULL,
    code_hash varchar(100) NOT NULL,
    attempt_count smallint NOT NULL DEFAULT 0,
    expires_at timestamptz NOT NULL,
    pending_full_name varchar(100),
    pending_phone varchar(13),
    pending_password_hash varchar(100),
    pending_role varchar(40),
    CONSTRAINT uk_verification_codes_user_id_purpose UNIQUE (user_id, purpose),
    CONSTRAINT fk_verification_codes_user_id FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_verification_codes_purpose CHECK (purpose IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
    CONSTRAINT ck_verification_codes_pending_role CHECK (pending_role IN ('PLAYER', 'OWNER')),
    CONSTRAINT ck_verification_codes_pending CHECK (num_nonnulls(pending_full_name, pending_phone, pending_password_hash, pending_role) IN (0, 4))
);
