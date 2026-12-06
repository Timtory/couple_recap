CREATE TABLE photos (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    uploaded_by uuid NOT NULL REFERENCES users (id),
    original_filename varchar(255) NOT NULL,
    content_hash varchar(64) NOT NULL,
    byte_size bigint NOT NULL,
    mime_type varchar(64) NOT NULL,
    original_path varchar(255) NOT NULL,
    preview_path varchar(255),
    thumbnail_path varchar(255),
    taken_on date,
    counted_on date NOT NULL,
    caption varchar(500),
    status varchar(20) NOT NULL,
    deleted_at timestamptz,
    deleted_by uuid,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT photos_couple_hash_uk UNIQUE (couple_id, content_hash)
);

CREATE INDEX photos_couple_taken_idx ON photos (couple_id, taken_on, id);
CREATE INDEX photos_couple_counted_idx ON photos (couple_id, counted_on);

CREATE TABLE photo_metadata (
    photo_id uuid PRIMARY KEY REFERENCES photos (id) ON DELETE CASCADE,
    taken_at_local timestamp,
    taken_source varchar(16) NOT NULL,
    gps_latitude numeric(10, 7),
    gps_longitude numeric(10, 7),
    gps_source varchar(16) NOT NULL,
    altitude_m numeric(7, 2),
    camera_make varchar(80),
    camera_model varchar(80),
    orientation integer,
    width integer,
    height integer,
    exif_json text
);

CREATE TABLE photo_processing_jobs (
    photo_id uuid NOT NULL REFERENCES photos (id) ON DELETE CASCADE,
    job_type varchar(32) NOT NULL,
    status varchar(20) NOT NULL,
    attempts integer NOT NULL,
    available_at timestamptz NOT NULL,
    locked_at timestamptz,
    last_error varchar(300),
    PRIMARY KEY (photo_id, job_type)
);

CREATE TABLE photo_likes (
    photo_id uuid NOT NULL REFERENCES photos (id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users (id),
    created_at timestamptz NOT NULL,
    PRIMARY KEY (photo_id, user_id)
);

CREATE TABLE memories (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    author_user_id uuid NOT NULL REFERENCES users (id),
    title varchar(80) NOT NULL,
    body text,
    memory_date date NOT NULL,
    cover_photo_id uuid REFERENCES photos (id) ON DELETE SET NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX memories_couple_date_idx ON memories (couple_id, memory_date);

CREATE TABLE memory_photos (
    memory_id uuid NOT NULL REFERENCES memories (id) ON DELETE CASCADE,
    photo_id uuid NOT NULL UNIQUE REFERENCES photos (id) ON DELETE CASCADE,
    position integer NOT NULL,
    PRIMARY KEY (memory_id, photo_id)
);

CREATE TABLE memory_likes (
    memory_id uuid NOT NULL REFERENCES memories (id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users (id),
    created_at timestamptz NOT NULL,
    PRIMARY KEY (memory_id, user_id)
);

CREATE TABLE tags (
    id uuid PRIMARY KEY,
    couple_id uuid NOT NULL REFERENCES couples (id),
    name varchar(30) NOT NULL
);

CREATE UNIQUE INDEX tags_couple_name_uk ON tags (couple_id, lower(name));

CREATE TABLE memory_tags (
    memory_id uuid NOT NULL REFERENCES memories (id) ON DELETE CASCADE,
    tag_id uuid NOT NULL REFERENCES tags (id),
    PRIMARY KEY (memory_id, tag_id)
);

CREATE TABLE monthly_highlights (
    couple_id uuid NOT NULL REFERENCES couples (id),
    year integer NOT NULL,
    month integer NOT NULL,
    cover_photo_id uuid REFERENCES photos (id) ON DELETE SET NULL,
    cover_selected_by_user boolean NOT NULL,
    PRIMARY KEY (couple_id, year, month)
);

CREATE TABLE daily_memory_picks (
    couple_id uuid NOT NULL REFERENCES couples (id),
    pick_date date NOT NULL,
    slot varchar(32) NOT NULL,
    photo_id uuid REFERENCES photos (id) ON DELETE CASCADE,
    memory_id uuid REFERENCES memories (id) ON DELETE CASCADE,
    PRIMARY KEY (couple_id, pick_date, slot)
);
