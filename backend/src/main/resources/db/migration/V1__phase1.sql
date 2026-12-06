CREATE TABLE users (
    id uuid PRIMARY KEY,
    login_id varchar(30) NOT NULL,
    password_hash text NOT NULL,
    display_name varchar(40) NOT NULL,
    status varchar(20) NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT users_login_id_uk UNIQUE (login_id)
);

CREATE TABLE couples (
    id uuid PRIMARY KEY,
    display_name varchar(40),
    profile_image_path varchar(255),
    relationship_started_on date,
    timezone varchar(64) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE TABLE couple_members (
    couple_id uuid NOT NULL REFERENCES couples (id),
    user_id uuid NOT NULL UNIQUE REFERENCES users (id),
    nickname varchar(30) NOT NULL,
    joined_at timestamptz NOT NULL,
    PRIMARY KEY (couple_id, user_id)
);

CREATE TABLE couple_invitations (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    code_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    max_uses int NOT NULL,
    use_count int NOT NULL,
    created_by uuid NOT NULL REFERENCES users (id),
    revoked_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX couple_invitations_code_hash_idx ON couple_invitations (code_hash);

CREATE TABLE anniversaries (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    kind varchar(16) NOT NULL,
    title varchar(40) NOT NULL,
    recurrence varchar(16) NOT NULL,
    month integer,
    day integer,
    occurs_on date,
    subject_user_id uuid REFERENCES users (id),
    notify_enabled boolean NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX anniversaries_couple_idx ON anniversaries (couple_id);

CREATE TABLE SPRING_SESSION (
    PRIMARY_ID char(36) NOT NULL,
    SESSION_ID char(36) NOT NULL,
    CREATION_TIME bigint NOT NULL,
    LAST_ACCESS_TIME bigint NOT NULL,
    MAX_INACTIVE_INTERVAL int NOT NULL,
    EXPIRY_TIME bigint NOT NULL,
    PRINCIPAL_NAME varchar(100),
    CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID)
);

CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID);
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME);

CREATE TABLE SPRING_SESSION_ATTRIBUTES (
    SESSION_PRIMARY_ID char(36) NOT NULL,
    ATTRIBUTE_NAME varchar(200) NOT NULL,
    ATTRIBUTE_BYTES bytea NOT NULL,
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID) REFERENCES SPRING_SESSION (PRIMARY_ID) ON DELETE CASCADE
);
