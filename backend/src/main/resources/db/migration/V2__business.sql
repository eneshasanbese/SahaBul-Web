CREATE TABLE provinces (
    id bigint PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    name varchar(50) COLLATE "tr-x-icu" NOT NULL,
    CONSTRAINT uk_provinces_name UNIQUE (name)
);

CREATE TABLE districts (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    province_id bigint NOT NULL,
    name varchar(50) COLLATE "tr-x-icu" NOT NULL,
    CONSTRAINT uk_districts_province_id_name UNIQUE (province_id, name),
    CONSTRAINT fk_districts_province_id FOREIGN KEY (province_id) REFERENCES provinces (id)
);

CREATE TABLE businesses (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    owner_id bigint NOT NULL,
    district_id bigint NOT NULL,
    name varchar(150) COLLATE "tr-x-icu" NOT NULL,
    phone varchar(13) NOT NULL,
    address varchar(500) NOT NULL,
    tax_number varchar(30) NOT NULL,
    status varchar(40) NOT NULL,
    rejection_reason varchar(500),
    submitted_at timestamptz NOT NULL,
    decided_at timestamptz,
    CONSTRAINT uk_businesses_owner_id UNIQUE (owner_id),
    CONSTRAINT fk_businesses_owner_id FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT fk_businesses_district_id FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT ck_businesses_tax_number CHECK (tax_number ~ '^[0-9]+$'),
    CONSTRAINT ck_businesses_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_businesses_rejection_reason CHECK ((status = 'REJECTED') = (rejection_reason IS NOT NULL)),
    CONSTRAINT ck_businesses_decided_at CHECK ((status <> 'PENDING') = (decided_at IS NOT NULL))
);
CREATE UNIQUE INDEX uk_businesses_tax_number ON businesses (tax_number) WHERE status <> 'REJECTED';
CREATE INDEX ix_businesses_district_id ON businesses (district_id);
CREATE INDEX ix_businesses_status_submitted_at ON businesses (status, submitted_at);

CREATE TABLE invitations (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    business_id bigint NOT NULL,
    wanted_count smallint NOT NULL,
    expires_at timestamptz NOT NULL,
    CONSTRAINT fk_invitations_business_id FOREIGN KEY (business_id) REFERENCES businesses (id)
);
CREATE INDEX ix_invitations_business_id ON invitations (business_id);

CREATE TABLE invitation_recipients (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    invitation_id bigint NOT NULL,
    full_name varchar(100) NOT NULL,
    email varchar(254) NOT NULL,
    code_hash varchar(100) NOT NULL,
    attempt_count smallint NOT NULL DEFAULT 0,
    code_sent_at timestamptz,
    accepted_at timestamptz,
    cancelled_at timestamptz,
    CONSTRAINT uk_invitation_recipients_invitation_id_email UNIQUE (invitation_id, email),
    CONSTRAINT fk_invitation_recipients_invitation_id FOREIGN KEY (invitation_id) REFERENCES invitations (id),
    CONSTRAINT ck_invitation_recipients_cancelled_at CHECK (accepted_at IS NULL OR cancelled_at IS NULL)
);
CREATE INDEX ix_invitation_recipients_email ON invitation_recipients (email);

CREATE TABLE employees (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    business_id bigint NOT NULL,
    user_id bigint NOT NULL,
    invitation_recipient_id bigint NOT NULL,
    ended_at timestamptz,
    CONSTRAINT uk_employees_invitation_recipient_id UNIQUE (invitation_recipient_id),
    CONSTRAINT fk_employees_business_id FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT fk_employees_user_id FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_employees_invitation_recipient_id FOREIGN KEY (invitation_recipient_id) REFERENCES invitation_recipients (id)
);
CREATE UNIQUE INDEX uk_employees_user_id ON employees (user_id) WHERE ended_at IS NULL;
CREATE INDEX ix_employees_business_id ON employees (business_id);
